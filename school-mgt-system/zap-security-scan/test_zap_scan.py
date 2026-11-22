"""Tests for the authorization checks in zap_scan.py.

Run with:
    python -m unittest discover -s zap-security-scan -p "test_*.py" -v
"""

from __future__ import annotations

import json
import os
import sys
import tempfile
import unittest
from datetime import datetime, timezone
from pathlib import Path
from unittest import mock

TOOL_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOL_DIR))

import zap_scan  # noqa: E402


class FakeClient:
    """Records every request and returns a deterministic HTTP status."""

    def __init__(self, statuses: dict[str, int] | None = None, default: int = 403):
        self.calls: list[dict] = []
        self.statuses = statuses or {}
        self.default = default

    def request(self, method, url, headers=None, body=None):
        self.calls.append({
            "method": method,
            "url": url,
            "headers": dict(headers or {}),
            "body": body,
        })
        status = self.default
        for marker, value in self.statuses.items():
            if marker in url:
                status = value
                break
        return zap_scan.HttpResponse(status=status, headers={}, body=b"")


class FailingClient:
    def __init__(self):
        self.calls = []

    def request(self, method, url, headers=None, body=None):
        self.calls.append({"method": method, "url": url, "headers": dict(headers or {})})
        raise RuntimeError("connection reset")


def make_session(
    surface="tenant",
    slug="greenfield-academy",
    token="token-a",
    org="org-a",
    branch="",
    branch_ids=None,
):
    return zap_scan.Session(
        surface=surface,
        email=f"{surface}@example.invalid",
        token=token,
        refresh_token="",
        user_id=f"user-{surface}",
        organization_id=org,
        branch_id=branch,
        roles=[],
        permissions=[],
        tenant_slug=slug,
        branch_ids=list(branch_ids or []),
    )


def make_endpoint(path, template=None, method="GET", slug="greenfield-academy"):
    return zap_scan.Endpoint(
        surface="tenant",
        method=method,
        path=path,
        url=f"http://localhost:8080/{slug}{path}",
        template=template if template is not None else path,
    )


def make_config(**scan_overrides):
    scan = {
        "maxRequestsPerMinute": 600,
        "authzMaxEndpoints": 5,
        "authzMaxAdminEndpoints": 2,
    }
    scan.update(scan_overrides)
    return {"schoolSlug": "greenfield-academy", "scan": scan}


def run_authz(
    client,
    endpoints,
    *,
    tenant=None,
    second=None,
    admin=None,
    branch_sessions=None,
    branches=None,
    config=None,
):
    tenant = tenant or make_session()
    with mock.patch("zap_scan.time.sleep"):
        return zap_scan.authz_checks(
            client,
            "http://localhost:8080",
            tenant,
            endpoints,
            second,
            admin,
            config or make_config(),
            branch_sessions=branch_sessions,
            organization_branches=branches,
        )


def records(results, check):
    return [item for item in results if item["check"] == check]


class ClassificationTests(unittest.TestCase):
    def test_denials_success_and_errors_are_classified(self):
        expectations = {
            200: (zap_scan.AUTHZ_REVIEW, "possible-bypass"),
            204: (zap_scan.AUTHZ_REVIEW, "possible-bypass"),
            401: (zap_scan.AUTHZ_PASS, "strong-denial"),
            403: (zap_scan.AUTHZ_PASS, "strong-denial"),
            404: (zap_scan.AUTHZ_PASS, "ambiguous-404"),
            500: (zap_scan.AUTHZ_FAIL, "server-error"),
            503: (zap_scan.AUTHZ_FAIL, "server-error"),
            400: (zap_scan.AUTHZ_REVIEW, "inconclusive"),
            302: (zap_scan.AUTHZ_REVIEW, "inconclusive"),
        }
        for status, (result, evidence) in expectations.items():
            with self.subTest(status=status):
                actual_result, actual_evidence, reason = (
                    zap_scan.classify_authz_status(status)
                )
                self.assertEqual(result, actual_result)
                self.assertEqual(evidence, actual_evidence)
                self.assertTrue(reason)

    def test_404_is_recorded_as_ambiguous_not_proof_of_isolation(self):
        result, evidence, reason = zap_scan.classify_authz_status(404)
        self.assertEqual(zap_scan.AUTHZ_PASS, result)
        self.assertEqual("ambiguous-404", evidence)
        self.assertIn("may mean the resource does not exist", reason)

    def test_admin_rejection_names_the_platform_boundary(self):
        result, _, reason = zap_scan.classify_admin_status(403)
        self.assertEqual(zap_scan.AUTHZ_PASS, result)
        self.assertIn("platform/tenant boundary", reason)
        self.assertIn("not a tenant permission failure", reason)

    def test_branch_metadata_success_is_intended_organization_scope(self):
        result, evidence, reason = zap_scan.classify_branch_metadata_status(
            200, "Annex Campus"
        )
        self.assertEqual(zap_scan.AUTHZ_PASS, result)
        self.assertEqual("intended-organization-scope", evidence)
        self.assertIn("intentionally readable across branches", reason)
        self.assertIn("not student or staff records", reason)

    def test_branch_metadata_denial_is_stricter_but_not_a_bypass(self):
        result, evidence, reason = zap_scan.classify_branch_metadata_status(
            403, "Annex Campus"
        )
        self.assertEqual(zap_scan.AUTHZ_PASS, result)
        self.assertEqual("stricter-than-policy", evidence)
        self.assertIn("not a branch-isolation failure", reason)


class CrossTenantTests(unittest.TestCase):
    def test_both_directions_use_their_own_tenant_url_and_token(self):
        primary = make_session(
            surface="tenant", slug="greenfield-academy", token="token-a", org="org-a"
        )
        second = make_session(
            surface="second-tenant", slug="riverside-college", token="token-b", org="org-b"
        )
        client = FakeClient(default=403)

        results = run_authz(
            client,
            [make_endpoint("/api/v1/students")],
            tenant=primary,
            second=second,
        )

        cross = records(results, "cross-tenant")
        self.assertEqual(2, len(cross))
        directions = {item["direction"] for item in cross}
        self.assertEqual(
            {
                "greenfield-academy->riverside-college",
                "riverside-college->greenfield-academy",
            },
            directions,
        )
        self.assertTrue(all(item["result"] == zap_scan.AUTHZ_PASS for item in cross))

        self.assertTrue(any(
            call["url"] == "http://localhost:8080/riverside-college/api/v1/students"
            and call["headers"].get("Authorization") == "Bearer token-a"
            for call in client.calls
        ))
        self.assertTrue(any(
            call["url"] == "http://localhost:8080/greenfield-academy/api/v1/students"
            and call["headers"].get("Authorization") == "Bearer token-b"
            for call in client.calls
        ))

    def test_a_token_never_carries_the_other_tenants_branch_header(self):
        primary = make_session(
            surface="tenant",
            slug="greenfield-academy",
            token="token-a",
            org="org-a",
            branch="branch-a1",
            branch_ids=["branch-a1"],
        )
        second = make_session(
            surface="second-tenant",
            slug="riverside-college",
            token="token-b",
            org="org-b",
            branch="branch-b1",
            branch_ids=["branch-b1"],
        )
        client = FakeClient(default=403)

        run_authz(
            client,
            [make_endpoint("/api/v1/students")],
            tenant=primary,
            second=second,
        )

        for call in client.calls:
            auth = call["headers"].get("Authorization")
            branch = call["headers"].get("X-Active-Branch")
            if auth == "Bearer token-a":
                self.assertNotEqual("branch-b1", branch)
            if auth == "Bearer token-b":
                self.assertNotEqual("branch-a1", branch)

        a_to_b = next(
            call for call in client.calls
            if call["url"].startswith("http://localhost:8080/riverside-college/")
            and call["headers"].get("Authorization") == "Bearer token-a"
        )
        b_to_a = next(
            call for call in client.calls
            if call["url"].startswith("http://localhost:8080/greenfield-academy/")
            and call["headers"].get("Authorization") == "Bearer token-b"
        )
        self.assertEqual("branch-a1", a_to_b["headers"].get("X-Active-Branch"))
        self.assertEqual("branch-b1", b_to_a["headers"].get("X-Active-Branch"))

    def test_missing_second_tenant_is_not_tested_in_both_directions(self):
        results = run_authz(
            FakeClient(),
            [make_endpoint("/api/v1/students")],
            second=None,
        )

        cross = records(results, "cross-tenant")
        self.assertEqual(2, len(cross))
        self.assertTrue(all(item["result"] == zap_scan.AUTHZ_NOT_TESTED for item in cross))
        self.assertTrue(all(item["evidence"] == "not-executed" for item in cross))

    def test_same_tenant_is_not_tested_instead_of_passing(self):
        primary = make_session(slug="greenfield-academy", org="org-a")
        second = make_session(
            surface="second-tenant", slug="greenfield-academy", org="org-a"
        )

        results = run_authz(
            FakeClient(),
            [make_endpoint("/api/v1/students")],
            tenant=primary,
            second=second,
        )

        cross = records(results, "cross-tenant")
        self.assertEqual(1, len(cross))
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, cross[0]["result"])
        self.assertIn("same tenant", cross[0]["reason"])

    def test_unauthenticated_success_is_review(self):
        client = FakeClient(default=200)
        results = run_authz(client, [make_endpoint("/api/v1/students")])

        unauth = records(results, "tenant-unauthenticated")
        self.assertEqual(1, len(unauth))
        self.assertEqual(zap_scan.AUTHZ_REVIEW, unauth[0]["result"])
        self.assertEqual("possible-bypass", unauth[0]["evidence"])


class SafetyTests(unittest.TestCase):
    def test_every_authorization_request_is_get(self):
        client = FakeClient(default=403)
        endpoints = [
            make_endpoint("/api/v1/students", method="GET"),
            make_endpoint("/api/v1/students/create", method="POST"),
        ]

        results = run_authz(
            client,
            endpoints,
            second=make_session(
                surface="second-tenant",
                slug="riverside-college",
                token="token-b",
                org="org-b",
            ),
            admin=make_session(surface="admin", slug="", token="admin-token", org=""),
        )

        self.assertTrue(all(call["method"] == "GET" for call in client.calls))
        self.assertFalse(any("/create" in call["url"] for call in client.calls))
        skipped = records(results, "endpoint-selection")
        self.assertTrue(any("not a GET request" in item["reason"] for item in skipped))

    def test_results_never_contain_tokens_headers_or_bodies(self):
        client = FakeClient(default=403)
        results = run_authz(
            client,
            [make_endpoint("/api/v1/students")],
            tenant=make_session(token="secret-token-a"),
            second=make_session(
                surface="second-tenant",
                slug="riverside-college",
                token="secret-token-b",
                org="org-b",
            ),
            admin=make_session(surface="admin", slug="", token="secret-admin", org=""),
        )

        serialized = json.dumps(results)
        self.assertNotIn("secret-token-a", serialized)
        self.assertNotIn("secret-token-b", serialized)
        self.assertNotIn("secret-admin", serialized)
        self.assertNotIn("Authorization", serialized)
        self.assertNotIn("body", serialized)

    def test_rate_limit_sets_the_delay(self):
        client = FakeClient(default=403)
        with mock.patch("zap_scan.time.sleep") as sleep:
            zap_scan.authz_checks(
                client,
                "http://localhost:8080",
                make_session(),
                [make_endpoint("/api/v1/students")],
                None,
                None,
                make_config(maxRequestsPerMinute=60),
            )
        sleep.assert_called_with(1.0)

    def test_transport_failure_is_fail_not_pass(self):
        results = run_authz(FailingClient(), [make_endpoint("/api/v1/students")])

        unauth = records(results, "tenant-unauthenticated")
        self.assertEqual(zap_scan.AUTHZ_FAIL, unauth[0]["result"])
        self.assertEqual("error", unauth[0]["evidence"])
        self.assertIn("RuntimeError", unauth[0]["reason"])


class EndpointSelectionTests(unittest.TestCase):
    def test_resource_specific_and_public_endpoints_are_skipped_with_reasons(self):
        endpoints = [
            make_endpoint("/api/v1/students"),
            make_endpoint(
                "/api/v1/students/00000000-0000-4000-8000-000000000001",
                template="/api/v1/students/{studentId}",
            ),
            make_endpoint("/api/v1/branding"),
            make_endpoint("/api/v1/finance/transactions"),
        ]

        selected, skipped = zap_scan.select_authz_endpoints(endpoints, limit=5)

        selected_paths = {endpoint.path for endpoint in selected}
        self.assertEqual(
            {"/api/v1/students", "/api/v1/finance/transactions"}, selected_paths
        )
        reasons = {item["path"]: item["reason"] for item in skipped}
        self.assertIn(
            "requires a resource identifier",
            reasons["/api/v1/students/{studentId}"],
        )
        self.assertIn("intentionally public", reasons["/api/v1/branding"])

    def test_one_endpoint_per_family_and_budget_is_respected(self):
        endpoints = [
            make_endpoint("/api/v1/students"),
            make_endpoint("/api/v1/students/templates/download"),
            make_endpoint("/api/v1/academics/subjects"),
            make_endpoint("/api/v1/academics/classes"),
            make_endpoint("/api/v1/grading/scores"),
            make_endpoint("/api/v1/finance/transactions"),
        ]

        selected, skipped = zap_scan.select_authz_endpoints(endpoints, limit=3)

        self.assertEqual(3, len(selected))
        families = [zap_scan.endpoint_family(endpoint.path) for endpoint in selected]
        self.assertEqual(len(families), len(set(families)))
        self.assertTrue(any(
            "budget" in item["reason"] for item in skipped
        ))

    def test_missing_path_parameter_is_reported(self):
        endpoints = [
            make_endpoint("/api/v1/students/{studentId}", template="/api/v1/students/{studentId}"),
        ]

        selected, skipped = zap_scan.select_authz_endpoints(endpoints, limit=5)

        self.assertEqual([], selected)
        self.assertIn("could not be resolved", skipped[0]["reason"])

    def test_include_all_selects_writes_and_public_endpoints_without_skips(self):
        endpoints = [
            make_endpoint("/api/v1/students", method="POST"),
            make_endpoint(
                "/api/v1/students/00000000-0000-4000-8000-000000000001",
                template="/api/v1/students/{studentId}",
                method="PATCH",
            ),
            make_endpoint("/api/v1/branding"),
        ]

        selected, skipped = zap_scan.select_authz_endpoints(
            endpoints, limit=1, include_all=True
        )

        self.assertEqual(endpoints, selected)
        self.assertEqual([], skipped)


class IncludeAllAuthzTests(unittest.TestCase):
    def test_write_endpoints_are_probed_with_their_own_method_and_body(self):
        endpoint = make_endpoint("/api/v1/students", method="POST")
        endpoint.body = '{"name":"ZAP"}'
        endpoint.headers = [
            "Content-Type: application/json",
            "Authorization: forged-token",
        ]
        client = FakeClient(default=403)

        results = run_authz(
            client,
            [endpoint],
            second=make_session(
                surface="second-tenant",
                slug="riverside-college",
                token="token-b",
                org="org-b",
            ),
            admin=make_session(
                surface="admin", slug="", token="admin-token", org=""
            ),
            config=make_config(authzIncludeAll=True),
        )

        self.assertEqual([], records(results, "endpoint-selection"))
        write_calls = [call for call in client.calls if call["method"] == "POST"]
        self.assertTrue(write_calls)
        self.assertTrue(all(
            call["headers"].get("Authorization") != "forged-token"
            for call in write_calls
        ))
        authenticated = [
            call for call in write_calls if call["headers"].get("Authorization")
        ]
        self.assertTrue(authenticated)
        self.assertEqual(b'{"name":"ZAP"}', authenticated[0]["body"])
        self.assertEqual(
            "application/json", authenticated[0]["headers"]["Content-Type"]
        )
        self.assertEqual(
            "Bearer token-a", authenticated[0]["headers"].get("Authorization")
        )

    def test_public_endpoint_is_executed_and_not_flagged_as_a_bypass(self):
        client = FakeClient(default=200)

        results = run_authz(
            client,
            [make_endpoint("/api/v1/branding")],
            config=make_config(authzIncludeAll=True),
        )

        self.assertEqual([], records(results, "endpoint-selection"))
        public = records(results, "tenant-unauthenticated")
        self.assertEqual(1, len(public))
        self.assertEqual(zap_scan.AUTHZ_PASS, public[0]["result"])
        self.assertEqual("intended-public", public[0]["evidence"])
        self.assertTrue(client.calls)


class BranchIsolationTests(unittest.TestCase):
    MAIN = "20000000-0000-4000-8000-000000000001"
    ANNEX = "20000000-0000-4000-8000-000000000002"

    def branch_endpoints(self):
        return [
            make_endpoint(
                f"/api/v1/branches/{branch_id}",
                template=zap_scan.AUTHZ_BRANCH_TEMPLATE,
            )
            for branch_id in (self.MAIN, self.ANNEX)
        ]

    def branches(self):
        return [
            {"id": self.MAIN, "name": "Main Campus"},
            {"id": self.ANNEX, "name": "Annex Campus"},
        ]

    def branch_session(self, branch, branch_ids=None):
        return make_session(
            surface="branch",
            branch=branch,
            branch_ids=branch_ids if branch_ids is not None else [branch],
        )

    def test_no_branch_identity_is_not_tested(self):
        results = run_authz(
            FakeClient(),
            self.branch_endpoints(),
            branches=self.branches(),
            branch_sessions=[],
        )

        branch = records(results, "branch-isolation")
        self.assertEqual(1, len(branch))
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, branch[0]["result"])
        self.assertIn("No branch-scoped identity", branch[0]["reason"])

    def test_one_branch_is_not_tested(self):
        results = run_authz(
            FakeClient(),
            self.branch_endpoints(),
            branches=[{"id": self.MAIN, "name": "Main Campus"}],
            branch_sessions=[self.branch_session(self.MAIN)],
        )

        branch = records(results, "branch-isolation")
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, branch[0]["result"])
        self.assertIn("Only 1 branch", branch[0]["reason"])

    def test_missing_branch_resource_endpoint_is_not_tested(self):
        results = run_authz(
            FakeClient(),
            [make_endpoint("/api/v1/students")],
            branches=self.branches(),
            branch_sessions=[self.branch_session(self.MAIN)],
        )

        branch = records(results, "branch-isolation")
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, branch[0]["result"])
        self.assertIn("does not expose at least two", branch[0]["reason"])

    def test_organization_scoped_identity_is_not_tested(self):
        results = run_authz(
            FakeClient(),
            self.branch_endpoints(),
            branches=self.branches(),
            branch_sessions=[self.branch_session("", branch_ids=[])],
        )

        branch = records(results, "branch-isolation")
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, branch[0]["result"])
        self.assertIn("organization-scoped", branch[0]["reason"])

    def test_configured_branch_must_be_one_of_the_identities_assignments(self):
        results = run_authz(
            FakeClient(),
            self.branch_endpoints(),
            branches=self.branches(),
            branch_sessions=[self.branch_session(self.ANNEX, branch_ids=[self.MAIN])],
        )

        branch = records(results, "branch-isolation")
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, branch[0]["result"])
        self.assertIn("not one of this identity's branch assignments", branch[0]["reason"])

    def test_cross_branch_metadata_denial_is_not_a_bypass(self):
        client = FakeClient(statuses={self.MAIN: 200, self.ANNEX: 403})

        results = run_authz(
            client,
            self.branch_endpoints(),
            branches=self.branches(),
            branch_sessions=[self.branch_session(self.MAIN)],
        )

        control = records(results, "branch-isolation-control")[0]
        self.assertEqual(zap_scan.AUTHZ_PASS, control["result"])

        metadata = records(results, zap_scan.AUTHZ_BRANCH_METADATA_CHECK)[0]
        self.assertEqual(zap_scan.AUTHZ_PASS, metadata["result"])
        self.assertEqual("stricter-than-policy", metadata["evidence"])
        self.assertIn("denied", metadata["reason"])
        self.assertIn("not a branch-isolation failure", metadata["reason"])
        self.assertFalse(records(results, "branch-isolation"))

    def test_cross_branch_branch_metadata_success_is_intended_pass(self):
        # BRANCH_VIEW is a school-level permission and BranchResponse contains
        # only branch reference data. A same-organization 2xx is therefore the
        # documented policy, not a possible branch-isolation bypass.
        client = FakeClient(statuses={self.MAIN: 200, self.ANNEX: 200})

        results = run_authz(
            client,
            self.branch_endpoints(),
            branches=self.branches(),
            branch_sessions=[self.branch_session(self.MAIN)],
        )

        metadata = records(results, zap_scan.AUTHZ_BRANCH_METADATA_CHECK)[0]
        self.assertEqual(zap_scan.AUTHZ_PASS, metadata["result"])
        self.assertEqual("intended-organization-scope", metadata["evidence"])
        self.assertIn("intentionally readable across branches", metadata["reason"])
        self.assertIn("Annex Campus", metadata["reason"])
        self.assertFalse(records(results, "branch-isolation"))

    def test_cross_branch_metadata_server_error_is_fail(self):
        client = FakeClient(statuses={self.MAIN: 200, self.ANNEX: 500})

        results = run_authz(
            client,
            self.branch_endpoints(),
            branches=self.branches(),
            branch_sessions=[self.branch_session(self.MAIN)],
        )

        metadata = records(results, zap_scan.AUTHZ_BRANCH_METADATA_CHECK)[0]
        self.assertEqual(zap_scan.AUTHZ_FAIL, metadata["result"])
        self.assertEqual("server-error", metadata["evidence"])

    def test_cross_branch_metadata_404_is_pass_but_ambiguous(self):
        client = FakeClient(statuses={self.MAIN: 200, self.ANNEX: 404})

        results = run_authz(
            client,
            self.branch_endpoints(),
            branches=self.branches(),
            branch_sessions=[self.branch_session(self.MAIN)],
        )

        metadata = records(results, zap_scan.AUTHZ_BRANCH_METADATA_CHECK)[0]
        self.assertEqual(zap_scan.AUTHZ_PASS, metadata["result"])
        self.assertEqual("ambiguous-404", metadata["evidence"])

    def test_a_branch_the_identity_is_assigned_to_is_not_a_cross_branch_target(self):
        # admin@greenfield is assigned to both Main and Annex, so access to
        # Annex is expected and must not be reported as a possible bypass.
        client = FakeClient(default=200)

        results = run_authz(
            client,
            self.branch_endpoints(),
            branches=self.branches(),
            branch_sessions=[
                self.branch_session(self.MAIN, branch_ids=[self.MAIN, self.ANNEX])
            ],
        )

        branch = records(results, "branch-isolation")[0]
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, branch["result"])
        self.assertIn("already assigned", branch["reason"])
        self.assertFalse(any(self.ANNEX in call["url"] for call in client.calls))

    def test_denied_control_makes_the_cross_branch_result_not_tested(self):
        # The Annex request succeeds, but the identity cannot even read its own
        # branch, so the scanner must not claim a branch-isolation failure/pass.
        client = FakeClient(statuses={self.MAIN: 403, self.ANNEX: 200})

        results = run_authz(
            client,
            self.branch_endpoints(),
            branches=self.branches(),
            branch_sessions=[self.branch_session(self.MAIN)],
        )

        control = records(results, "branch-isolation-control")[0]
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, control["result"])

        metadata = records(results, zap_scan.AUTHZ_BRANCH_METADATA_CHECK)[0]
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, metadata["result"])
        self.assertIn("cannot be attributed to branch isolation", metadata["reason"])


class AdminIsolationTests(unittest.TestCase):
    def test_missing_admin_session_is_not_tested(self):
        results = run_authz(
            FakeClient(),
            [make_endpoint("/api/v1/students")],
            admin=None,
        )

        admin = records(results, "admin-token-on-tenant-route")
        self.assertEqual(1, len(admin))
        self.assertEqual(zap_scan.AUTHZ_NOT_TESTED, admin[0]["result"])
        self.assertEqual("not-executed", admin[0]["evidence"])

    def test_admin_rejection_is_pass_with_platform_reason(self):
        admin = make_session(surface="admin", slug="", token="admin-token", org="")
        results = run_authz(
            FakeClient(default=403),
            [make_endpoint("/api/v1/students")],
            admin=admin,
        )

        admin_record = records(results, "admin-token-on-tenant-route")[0]
        self.assertEqual(zap_scan.AUTHZ_PASS, admin_record["result"])
        self.assertIn("platform/tenant boundary", admin_record["reason"])

    def test_admin_success_is_review(self):
        admin = make_session(surface="admin", slug="", token="admin-token", org="")
        results = run_authz(
            FakeClient(default=200),
            [make_endpoint("/api/v1/students")],
            admin=admin,
        )

        admin_record = records(results, "admin-token-on-tenant-route")[0]
        self.assertEqual(zap_scan.AUTHZ_REVIEW, admin_record["result"])

    def test_admin_requests_are_capped(self):
        admin = make_session(surface="admin", slug="", token="admin-token", org="")
        endpoints = [
            make_endpoint(f"/api/v1/family{index}/items") for index in range(6)
        ]
        client = FakeClient(default=403)
        run_authz(
            client,
            endpoints,
            admin=admin,
            config=make_config(authzMaxEndpoints=6, authzMaxAdminEndpoints=2),
        )

        admin_calls = [
            call for call in client.calls
            if call["headers"].get("Authorization") == "Bearer admin-token"
        ]
        self.assertEqual(2, len(admin_calls))


class BranchIdentityLoginTests(unittest.TestCase):
    def test_label_is_kept_and_incomplete_entries_are_skipped(self):
        config = {
            "schoolSlug": "greenfield-academy",
            "branchIdentities": [
                {
                    "label": "greenfield-main",
                    "email": "principal@greenfield.edu.ng",
                    "password": "local-only",
                    "branchId": "branch-main",
                },
                {"email": "missing-password@example.com", "password": ""},
            ],
        }
        with mock.patch.object(zap_scan, "login_tenant") as login:
            login.return_value = make_session(
                surface="branch:greenfield-main", branch="branch-main"
            )
            sessions, warnings = zap_scan.login_branch_identities(
                FakeClient(), config
            )

        self.assertEqual(1, len(sessions))
        self.assertEqual("branch:greenfield-main", sessions[0].surface)
        self.assertTrue(any("missing email or password" in item for item in warnings))
        login.assert_called_once()

    def test_transport_failure_becomes_a_warning_not_an_abort(self):
        config = {
            "schoolSlug": "greenfield-academy",
            "branchIdentities": [
                {
                    "label": "greenfield-main",
                    "email": "principal@greenfield.edu.ng",
                    "password": "local-only",
                    "branchId": "branch-main",
                }
            ],
        }
        with mock.patch.object(
            zap_scan, "login_tenant", side_effect=RuntimeError("connection reset")
        ):
            sessions, warnings = zap_scan.login_branch_identities(
                FakeClient(), config
            )

        self.assertEqual([], sessions)
        self.assertTrue(any("connection reset" in item for item in warnings))


class BackupBranchTests(unittest.TestCase):
    BACKUP = """\
COPY public.organizations (id, slug) FROM stdin;
org-1\tgreenfield-academy
\\.
COPY public.users (id, organization_id, email) FROM stdin;
user-1\torg-1\tadmin@example.com
user-2\torg-1\tteacher@example.com
\\.
COPY public.branches (id, organization_id, is_default) FROM stdin;
branch-1\torg-1\tt
branch-2\torg-1\tf
\\.
COPY public.user_role_assignments (user_id, branch_id) FROM stdin;
user-1\tbranch-1
user-1\tbranch-2
user-1\tbranch-1
\\.
"""

    def test_all_assignments_are_returned_not_just_the_first(self):
        with tempfile.TemporaryDirectory() as directory:
            backup = Path(directory) / "school_db_backup.sql"
            backup.write_text(self.BACKUP, encoding="utf-8")
            with mock.patch.object(zap_scan, "TENANT_BACKUP", backup):
                branches = zap_scan.backup_branch_ids_for(
                    "greenfield-academy", "admin@example.com"
                )

        self.assertEqual(["branch-1", "branch-2"], branches)

    def test_a_user_without_assignments_is_not_guessed_into_a_branch(self):
        with tempfile.TemporaryDirectory() as directory:
            backup = Path(directory) / "school_db_backup.sql"
            backup.write_text(self.BACKUP, encoding="utf-8")
            with mock.patch.object(zap_scan, "TENANT_BACKUP", backup):
                branches = zap_scan.backup_branch_ids_for(
                    "greenfield-academy", "teacher@example.com"
                )

        self.assertEqual([], branches)


class SampleIdBackupTests(unittest.TestCase):
    BACKUP = """\
COPY public.organizations (id, slug) FROM stdin;
org-1\tgreenfield-academy
org-2\triverside-college
\\.
COPY public.calendar_events (id, organization_id, name) FROM stdin;
event-1\torg-1\tGreenfield event
event-2\torg-2\tRiverside event
\\.
COPY public.internal_notifications (id, organization_id, title) FROM stdin;
note-1\torg-1\tGreenfield note
note-2\torg-2\tRiverside note
\\.
"""

    def test_delete_path_ids_come_from_real_backup_rows(self):
        with tempfile.TemporaryDirectory() as directory:
            tenant_backup = Path(directory) / "school_db_backup.sql"
            admin_backup = Path(directory) / "school_admin_db_backup.sql"
            tenant_backup.write_text(self.BACKUP, encoding="utf-8")
            admin_backup.write_text("", encoding="utf-8")
            with (
                mock.patch.object(zap_scan, "TENANT_BACKUP", tenant_backup),
                mock.patch.object(zap_scan, "ADMIN_BACKUP", admin_backup),
            ):
                tenant_mapping, _ = zap_scan.sample_ids_from_backups(
                    {"schoolSlug": "greenfield-academy"}
                )

        self.assertEqual(["event-1"], tenant_mapping["eventId"])
        self.assertEqual(["note-1"], tenant_mapping["notificationId"])


class ReportingFormatTests(unittest.TestCase):
    def test_summary_counts_do_not_treat_skipped_endpoints_as_checks(self):
        results = [
            {
                "check": "endpoint-selection",
                "direction": "n/a",
                "identity": "n/a",
                "method": "GET",
                "path": "/api/v1/students/{studentId}",
                "status": None,
                "result": zap_scan.AUTHZ_NOT_TESTED,
                "reason": "requires a resource identifier",
                "evidence": "not-executed",
            },
            {
                "check": "cross-tenant",
                "direction": "greenfield-academy->riverside-college",
                "identity": "tenant",
                "method": "GET",
                "path": "/riverside-college/api/v1/students",
                "status": 403,
                "result": zap_scan.AUTHZ_PASS,
                "reason": "denied",
                "evidence": "strong-denial",
            },
            {
                "check": "branch-isolation",
                "direction": "n/a",
                "identity": "branch-scoped",
                "method": "GET",
                "path": "",
                "status": None,
                "result": zap_scan.AUTHZ_NOT_TESTED,
                "reason": "No branch-scoped identity is configured.",
                "evidence": "not-executed",
            },
        ]

        with tempfile.TemporaryDirectory() as directory:
            run_dir = Path(directory)
            zap_scan.summarize_run(
                run_dir,
                [],
                {},
                [],
                [],
                datetime.now(timezone.utc),
                results,
                "passive",
            )
            summary_md = (run_dir / "summary.md").read_text(encoding="utf-8")
            summary_json = json.loads(
                (run_dir / "summary.json").read_text(encoding="utf-8")
            )

        authz = summary_json["authorizationSummary"]
        self.assertEqual(1, authz["executedChecks"])
        self.assertEqual(1, authz["notTestedChecks"])
        self.assertEqual(1, authz["skippedEndpoints"])
        self.assertEqual(
            {"PASS": 1, "FAIL": 0, "REVIEW": 0},
            authz["executedResults"],
        )
        self.assertEqual(
            {"NOT TESTED": 1},
            authz["notTestedResults"],
        )
        self.assertEqual(
            {"NOT TESTED": 1},
            authz["skippedEndpointResults"],
        )

        self.assertIn("| Executed checks | 1 |", summary_md)
        self.assertIn("| Selected checks NOT TESTED | 1 |", summary_md)
        self.assertIn("| Skipped endpoints (not executed) | 1 |", summary_md)
        self.assertIn("### Executed check results", summary_md)
        self.assertIn("| PASS | 1 |", summary_md)
        self.assertIn("| NOT TESTED | 1 |", summary_md)
        self.assertIn("1 endpoint(s) were skipped", summary_md)
        self.assertIn("requires a resource identifier", summary_md)
        self.assertIn("No branch-scoped identity is configured.", summary_md)

    def test_authorization_summary_counts_all_executed_results(self):
        results = [
            {
                "check": "cross-tenant",
                "result": zap_scan.AUTHZ_PASS,
            },
            {
                "check": "tenant-unauthenticated",
                "result": zap_scan.AUTHZ_REVIEW,
            },
            {
                "check": "cross-tenant",
                "result": zap_scan.AUTHZ_FAIL,
            },
            {
                "check": "endpoint-selection",
                "result": zap_scan.AUTHZ_NOT_TESTED,
            },
        ]

        summary = zap_scan.summarize_authorization_results(results)

        self.assertEqual(3, summary["executedChecks"])
        self.assertEqual(0, summary["notTestedChecks"])
        self.assertEqual(1, summary["skippedEndpoints"])
        self.assertEqual(
            {"PASS": 1, "FAIL": 1, "REVIEW": 1},
            summary["executedResults"],
        )


    def test_each_record_has_the_required_fields(self):
        results = run_authz(
            FakeClient(default=403),
            [make_endpoint("/api/v1/students")],
            second=make_session(
                surface="second-tenant",
                slug="riverside-college",
                token="token-b",
                org="org-b",
            ),
            admin=make_session(surface="admin", slug="", token="admin-token", org=""),
        )

        required = {
            "check", "direction", "identity", "method", "path", "status",
            "result", "reason", "evidence",
        }
        for item in results:
            self.assertEqual(required, set(item))
            self.assertIn(
                item["result"],
                {
                    zap_scan.AUTHZ_PASS,
                    zap_scan.AUTHZ_FAIL,
                    zap_scan.AUTHZ_REVIEW,
                    zap_scan.AUTHZ_NOT_TESTED,
                },
            )
            self.assertEqual("GET", item["method"])


class WriteConfigAndCliTests(unittest.TestCase):
    def test_write_mode_is_off_by_default(self):
        with mock.patch.dict(os.environ, {}, clear=True):
            config = zap_scan.load_config(None)
        self.assertFalse(config["scan"]["includeWrites"])
        self.assertEqual("write-fixtures.json", Path(config["scan"]["writeFixtures"]).name)

    def test_boolean_environment_override_is_parsed(self):
        with mock.patch.dict(os.environ, {"ZAP_INCLUDE_WRITES": "true"}, clear=True):
            config = zap_scan.load_config(None)
        self.assertTrue(config["scan"]["includeWrites"])

        with mock.patch.dict(os.environ, {"ZAP_INCLUDE_WRITES": "false"}, clear=True):
            config = zap_scan.load_config(None)
        self.assertFalse(config["scan"]["includeWrites"])

    def test_invalid_boolean_environment_override_is_rejected(self):
        with mock.patch.dict(os.environ, {"ZAP_INCLUDE_WRITES": "maybe"}, clear=True):
            with self.assertRaises(SystemExit):
                zap_scan.load_config(None)

    def test_cli_flags_are_parsed(self):
        args = zap_scan.parse_args([
            "scan", "--include-writes", "--mode", "active",
            "--write-fixtures", "custom-fixtures.json",
        ])
        self.assertTrue(args.include_writes)
        self.assertEqual("active", args.mode)
        self.assertEqual("custom-fixtures.json", str(args.write_fixtures))

    def test_active_mode_alone_does_not_enable_writes(self):
        with tempfile.TemporaryDirectory() as directory:
            config_path = Path(directory) / "config.json"
            config_path.write_text(
                json.dumps({"scan": {"mode": "passive", "includeWrites": False}}),
                encoding="utf-8",
            )
            with mock.patch.object(zap_scan, "run_scan", return_value=0) as runner:
                zap_scan.main([
                    "scan", "--config", str(config_path), "--mode", "active"
                ])
            config = runner.call_args.args[1]

        self.assertEqual("active", config["scan"]["mode"])
        self.assertFalse(config["scan"]["includeWrites"])

    def test_include_writes_cli_flag_sets_config(self):
        with tempfile.TemporaryDirectory() as directory:
            config_path = Path(directory) / "config.json"
            config_path.write_text(
                json.dumps({"scan": {"mode": "passive", "includeWrites": False}}),
                encoding="utf-8",
            )
            with mock.patch.object(zap_scan, "run_scan", return_value=0) as runner:
                zap_scan.main([
                    "scan", "--config", str(config_path), "--include-writes"
                ])
            config = runner.call_args.args[1]

        self.assertTrue(config["scan"]["includeWrites"])


def make_write_spec():
    return {
        "openapi": "3.0.3",
        "components": {
            "schemas": {
                "CreateStudent": {
                    "type": "object",
                    "required": ["firstName", "termId", "gender"],
                    "properties": {
                        "firstName": {"type": "string"},
                        "termId": {"type": "string", "format": "uuid"},
                        "gender": {"type": "string", "enum": ["MALE", "FEMALE"]},
                    },
                }
            }
        },
        "paths": {
            "/api/v1/students": {
                "post": {
                    "operationId": "createStudent",
                    "requestBody": {
                        "content": {
                            "application/json": {
                                "schema": {"$ref": "#/components/schemas/CreateStudent"}
                            }
                        }
                    },
                }
            }
        },
    }


WRITE_CONTEXT = {
    "baseUrl": "http://localhost:8080",
    "schoolSlug": "greenfield-academy",
    "organizationId": "org-1",
    "userId": "user-1",
    "email": "admin@example.invalid",
    "branchId": "branch-1",
}


class WriteEndpointTests(unittest.TestCase):
    def test_default_extraction_stays_get_only(self):
        endpoints, _ = zap_scan.build_endpoints(
            make_write_spec(), "tenant", "http://localhost:8080",
            "/greenfield-academy", {}, 50, [],
        )
        self.assertEqual([], endpoints)

    def test_write_extraction_generates_json_body_from_ref(self):
        report = zap_scan.new_write_report(True, zap_scan.WriteFixtures())
        endpoints, stats = zap_scan.build_endpoints(
            make_write_spec(), "tenant", "http://localhost:8080",
            "/greenfield-academy", {"termId": ["term-from-backup"]}, 50, [],
            include_writes=True,
            write_context=WRITE_CONTEXT,
            write_report=report,
        )

        self.assertEqual(1, stats["unique"])
        self.assertEqual(1, len(endpoints))
        endpoint = endpoints[0]
        self.assertEqual("POST", endpoint.method)
        self.assertEqual("application/json", endpoint.content_type)
        self.assertIn("Content-Type: application/json", endpoint.headers)
        body = json.loads(endpoint.body or "{}")
        self.assertEqual("term-from-backup", body["termId"])
        self.assertEqual("MALE", body["gender"])
        self.assertEqual("ZAP", body["firstName"])
        included, skipped = zap_scan.count_writes_in_report(report)
        self.assertEqual(1, included)
        self.assertEqual(0, skipped)

    def test_bodyless_and_multipart_writes_are_skipped_with_reasons(self):
        spec = {
            "paths": {
                "/api/v1/library/loans/{id}/return": {
                    "parameters": [
                        {"name": "id", "in": "path", "required": True,
                         "schema": {"type": "string"}}
                    ],
                    "post": {"operationId": "returnBook"}
                },
                "/api/v1/assets": {
                    "post": {
                        "operationId": "uploadAsset",
                        "requestBody": {
                            "content": {"multipart/form-data": {"schema": {"type": "object"}}}
                        },
                    }
                },
            }
        }
        report = zap_scan.new_write_report(True, zap_scan.WriteFixtures())
        endpoints, _ = zap_scan.build_endpoints(
            spec, "tenant", "http://localhost:8080", "/greenfield-academy",
            {"id": ["loan-from-backup"]}, 50, [],
            include_writes=True,
            write_context=WRITE_CONTEXT,
            write_report=report,
        )

        self.assertEqual([], endpoints)
        categories = {item["category"] for item in report["surfaces"]["tenant"]["skipped"]}
        self.assertEqual({"unsupported-body"}, categories)
        reasons = " ".join(
            item["reason"] for item in report["surfaces"]["tenant"]["skipped"]
        )
        self.assertIn("no requestBody", reasons)
        self.assertIn("multipart/form-data", reasons)

    def test_delete_requires_explicit_allow_list(self):
        spec = {
            "paths": {
                "/api/v1/calendar-events/{eventId}": {
                    "parameters": [
                        {"name": "eventId", "in": "path", "required": True,
                         "schema": {"type": "string"}}
                    ],
                    "delete": {"operationId": "deleteEvent"}
                }
            }
        }
        mapping = {"eventId": ["event-from-backup"]}
        report = zap_scan.new_write_report(True, zap_scan.WriteFixtures())
        endpoints, _ = zap_scan.build_endpoints(
            spec, "tenant", "http://localhost:8080", "/greenfield-academy",
            mapping, 50, [],
            include_writes=True,
            write_context=WRITE_CONTEXT,
            write_report=report,
        )
        self.assertEqual([], endpoints)
        self.assertIn(
            "DELETE requires an explicit allow-list entry",
            report["surfaces"]["tenant"]["skipped"][0]["reason"],
        )

        fixtures = zap_scan.WriteFixtures(
            delete_allow_list={"deleteEvent"}
        )
        report = zap_scan.new_write_report(True, fixtures)
        endpoints, _ = zap_scan.build_endpoints(
            spec, "tenant", "http://localhost:8080", "/greenfield-academy",
            mapping, 50, [],
            include_writes=True,
            write_context=WRITE_CONTEXT,
            fixtures=fixtures,
            write_report=report,
        )
        self.assertEqual(1, len(endpoints))
        self.assertEqual("DELETE", endpoints[0].method)
        self.assertIsNone(endpoints[0].body)

    def test_excluded_action_paths_are_skipped_even_for_writes(self):
        spec = {
            "paths": {
                "/api/v1/auth/logout": {
                    "post": {
                        "operationId": "logout",
                        "requestBody": {
                            "content": {"application/json": {"schema": {"type": "object"}}}
                        },
                    }
                }
            }
        }
        report = zap_scan.new_write_report(True, zap_scan.WriteFixtures())
        endpoints, _ = zap_scan.build_endpoints(
            spec, "tenant", "http://localhost:8080", "/greenfield-academy",
            {}, 50, [],
            include_writes=True,
            write_context=WRITE_CONTEXT,
            write_report=report,
        )
        self.assertEqual([], endpoints)
        self.assertEqual(
            "unsafe-path",
            report["surfaces"]["tenant"]["skipped"][0]["category"],
        )

    def test_disabled_write_mode_records_every_write_operation(self):
        report = zap_scan.new_write_report(False, zap_scan.WriteFixtures())
        zap_scan.record_disabled_writes(make_write_spec(), "tenant", report)
        skipped = report["surfaces"]["tenant"]["skipped"]
        self.assertEqual(1, len(skipped))
        self.assertIn("--include-writes", skipped[0]["reason"])
        self.assertTrue(any("--include-writes" in item for item in report["warnings"]))


class SchemaGenerationTests(unittest.TestCase):
    def test_nested_ref_enum_date_and_uuid_are_generated(self):
        spec = {
            "components": {
                "schemas": {
                    "Child": {
                        "type": "object",
                        "required": ["status", "startDate"],
                        "properties": {
                            "status": {"type": "string", "enum": ["PENDING", "APPROVE"]},
                            "startDate": {"type": "string", "format": "date"},
                        },
                    }
                }
            }
        }
        schema = {
            "type": "object",
            "required": ["child", "id", "organizationId"],
            "properties": {
                "child": {"$ref": "#/components/schemas/Child"},
                "id": {"type": "string", "format": "uuid"},
                "organizationId": {"type": "string"},
            },
        }
        body = zap_scan.generate_schema_value(
            schema, spec, {"organizationId": ["org-from-backup"]}, WRITE_CONTEXT
        )
        self.assertEqual("PENDING", body["child"]["status"])
        self.assertRegex(body["child"]["startDate"], r"^\d{4}-\d{2}-\d{2}$")
        self.assertEqual("org-from-backup", body["organizationId"])
        self.assertEqual(
            36, len(body["id"])
        )

    def test_unresolved_external_ref_is_reported_not_silent(self):
        with self.assertRaises(zap_scan.SchemaGenerationError):
            zap_scan.generate_schema_value(
                {"$ref": "https://example.invalid/schema.json"},
                {}, {}, WRITE_CONTEXT,
            )


class WriteFixtureTests(unittest.TestCase):
    def test_operation_id_fixture_overrides_generated_body(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "write-fixtures.json"
            path.write_text(json.dumps({
                "deleteAllowList": ["deleteEvent"],
                "endpoints": {
                    "createStudent": {
                        "contentType": "application/json",
                        "headers": ["X-ZAP-Scan: fixture"],
                        "body": {"firstName": "FixtureStudent"},
                    }
                },
            }), encoding="utf-8")
            fixtures = zap_scan.load_write_fixtures({"scan": {"writeFixtures": str(path)}})

        report = zap_scan.new_write_report(True, fixtures)
        endpoints, _ = zap_scan.build_endpoints(
            make_write_spec(), "tenant", "http://localhost:8080",
            "/greenfield-academy", {}, 50, [],
            include_writes=True,
            write_context=WRITE_CONTEXT,
            fixtures=fixtures,
            write_report=report,
        )
        self.assertEqual(
            {"firstName": "FixtureStudent"},
            json.loads(endpoints[0].body or "{}"),
        )
        self.assertIn("X-ZAP-Scan: fixture", endpoints[0].headers)
        self.assertEqual({"deleteEvent"}, fixtures.delete_allow_list)

    def test_skip_fixture_records_reason(self):
        fixtures = zap_scan.WriteFixtures(endpoints={
            "createStudent": {"skip": True, "reason": "needs a manual body"}
        })
        report = zap_scan.new_write_report(True, fixtures)
        endpoints, _ = zap_scan.build_endpoints(
            make_write_spec(), "tenant", "http://localhost:8080",
            "/greenfield-academy", {}, 50, [],
            include_writes=True,
            write_context=WRITE_CONTEXT,
            fixtures=fixtures,
            write_report=report,
        )
        self.assertEqual([], endpoints)
        self.assertEqual(
            "needs a manual body",
            report["surfaces"]["tenant"]["skipped"][0]["reason"],
        )


class PlanAndBackupTests(unittest.TestCase):
    def test_yaml_emits_body_header_and_authenticated_active_scan(self):
        endpoint = zap_scan.Endpoint(
            surface="tenant",
            method="POST",
            path="/api/v1/students",
            url="http://localhost:8080/greenfield-academy/api/v1/students",
            operation_id="createStudent",
            body='{"firstName":"ZAP"}',
            content_type="application/json",
            headers=["Content-Type: application/json"],
        )
        warnings: list[str] = []
        plan = zap_scan.build_plan(
            "tenant",
            "http://localhost:8080/greenfield-academy",
            r"http://localhost:8080/greenfield-academy/api/v1/.*",
            [],
            [endpoint],
            make_session(token="secret-token", branch="branch-1"),
            Path("reports/test"),
            make_config(mode="active", includeWrites=True),
            warnings,
        )
        context = plan["env"]["contexts"][0]
        self.assertEqual("manual", context["authentication"]["method"])
        self.assertEqual(
            "Bearer {%env:ZAP_AUTH_HEADER_VALUE%}",
            context["sessionManagement"]["parameters"]["Authorization"],
        )
        self.assertEqual(
            "branch-1", context["sessionManagement"]["parameters"]["X-Active-Branch"]
        )
        active = next(job for job in plan["jobs"] if job["type"] == "activeScan")
        self.assertEqual(zap_scan.AF_CONTEXT_USER, active["parameters"]["user"])

        request = next(
            item for job in plan["jobs"] if job["type"] == "requestor"
            for item in job["requests"]
        )
        self.assertEqual('{"firstName":"ZAP"}', request["data"])
        self.assertIn("Content-Type: application/json", request["headers"])

        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "plan.yaml"
            zap_scan.write_plan_yaml(plan, path)
            text = path.read_text(encoding="utf-8")

        self.assertIn("data: '{\"firstName\":\"ZAP\"}'", text)
        self.assertIn("Authorization: 'Bearer {%env:ZAP_AUTH_HEADER_VALUE%}'", text)
        self.assertIn("X-Active-Branch: 'branch-1'", text)
        self.assertIn(f"user: '{zap_scan.AF_CONTEXT_USER}'", text)
        # The requestor header intentionally carries the live token; the
        # dry-run path replaces it with <DRY_RUN_TOKEN> before the plan is kept.
        self.assertIn("Authorization: Bearer secret-token", text)

    def test_dry_run_backup_check_warns_but_does_not_fail(self):
        with tempfile.TemporaryDirectory() as directory:
            missing_tenant = Path(directory) / "tenant.sql"
            missing_admin = Path(directory) / "admin.sql"
            with mock.patch.object(zap_scan, "TENANT_BACKUP", missing_tenant), \
                    mock.patch.object(zap_scan, "ADMIN_BACKUP", missing_admin):
                warnings = zap_scan.verify_backups_for_mutations(True)
        self.assertTrue(any("not found" in item for item in warnings))

    def test_real_run_refuses_incomplete_backups(self):
        with tempfile.TemporaryDirectory() as directory:
            tenant = Path(directory) / "tenant.sql"
            tenant.write_text("COPY public.organizations", encoding="utf-8")
            admin = Path(directory) / "admin.sql"
            with mock.patch.object(zap_scan, "TENANT_BACKUP", tenant), \
                    mock.patch.object(zap_scan, "ADMIN_BACKUP", admin):
                with self.assertRaises(SystemExit) as caught:
                    zap_scan.verify_backups_for_mutations(False)
        self.assertIn("admin.sql", str(caught.exception))

    def test_summary_reports_write_counts(self):
        report = zap_scan.new_write_report(True, zap_scan.WriteFixtures())
        report["surfaces"]["tenant"] = {
            "included": [],
            "skipped": [],
            "counts": {"included": 2, "skipped": 3},
        }
        with tempfile.TemporaryDirectory() as directory:
            run_dir = Path(directory)
            summary = zap_scan.summarize_run(
                run_dir, [], {}, [], [], datetime.now(timezone.utc),
                None, "active", True, report,
            )
            markdown = (run_dir / "summary.md").read_text(encoding="utf-8")

        self.assertTrue(summary["includeWrites"])
        self.assertEqual({"included": 2, "skipped": 3}, summary["writeEndpoints"]["counts"])
        self.assertIn("## Write operations", markdown)
        self.assertIn("Included: 2", markdown)
        self.assertIn("Skipped: 3", markdown)


class OriginExemptionTests(unittest.TestCase):
    def test_token_and_header_are_read_from_environment(self):
        with mock.patch.dict(os.environ, {
            "ZAP_ORIGIN_EXEMPTION_TOKEN": "scan-secret",
            "ZAP_ORIGIN_EXEMPTION_HEADER": "X-Custom-Scan-Token",
        }, clear=False):
            config = zap_scan.load_config(None)

        self.assertEqual(
            {"X-Custom-Scan-Token": "scan-secret"},
            zap_scan.origin_exemption_headers(config),
        )

    def test_blank_token_fails_closed(self):
        config = zap_scan.load_config(None)
        self.assertEqual({}, zap_scan.origin_exemption_headers(config))
        config["scan"]["originExemption"]["token"] = "   "
        self.assertEqual({}, zap_scan.origin_exemption_headers(config))

    def test_http_client_sends_exemption_header_on_every_request(self):
        client = zap_scan.HttpClient(
            "http://localhost:8082",
            5,
            zap_scan.origin_exemption_headers({
                "scan": {"originExemption": {"header": "X-ZAP-Scan-Token", "token": "scan-secret"}}
            }),
        )
        response = mock.MagicMock()
        response.status = 200
        response.headers = {}
        response.read.return_value = b"{}"
        context = mock.MagicMock()
        context.__enter__.return_value = response

        with mock.patch("zap_scan.urllib.request.urlopen", return_value=context) as urlopen:
            client.request("GET", "http://localhost:8082/actuator/health")

        request = urlopen.call_args.args[0]
        self.assertIn("scan-secret", request.headers.values())

    def test_plan_includes_requestor_and_session_headers(self):
        config = make_config(
            mode="active",
            includeWrites=True,
            originExemption={
                "header": "X-ZAP-Scan-Token",
                "token": "scan-secret",
            },
        )
        endpoint = make_endpoint("/api/v1/students", method="POST")
        plan = zap_scan.build_plan(
            "tenant",
            "http://localhost:8080/greenfield-academy",
            r"http://localhost:8080/greenfield-academy/api/v1/.*",
            [],
            [endpoint],
            make_session(token="bearer", branch="branch-1"),
            Path("reports/test"),
            config,
            [],
        )
        context = plan["env"]["contexts"][0]
        self.assertEqual(
            "{%env:ZAP_ORIGIN_EXEMPTION_TOKEN%}",
            context["sessionManagement"]["parameters"]["X-ZAP-Scan-Token"],
        )
        request = next(
            item for job in plan["jobs"] if job["type"] == "requestor"
            for item in job["requests"]
        )
        self.assertIn("X-ZAP-Scan-Token: scan-secret", request["headers"])

        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "plan.yaml"
            zap_scan.write_plan_yaml(plan, path)
            text = zap_scan.redact_text(path.read_text(encoding="utf-8"))

        self.assertNotIn("scan-secret", text)
        self.assertIn("X-ZAP-Scan-Token: '{%env:ZAP_ORIGIN_EXEMPTION_TOKEN%}'", text)
        self.assertIn("- 'X-ZAP-Scan-Token: <redacted>'", text)

    def test_redaction_hides_environment_token(self):
        text = (
            "X-ZAP-Scan-Token: scan-secret\n"
            "ZAP_ORIGIN_EXEMPTION_TOKEN=scan-secret\n"
        )
        cleaned = zap_scan.redact_text(text)
        self.assertNotIn("scan-secret", cleaned)
        self.assertIn("<redacted>", cleaned)


if __name__ == "__main__":
    unittest.main(verbosity=2)
