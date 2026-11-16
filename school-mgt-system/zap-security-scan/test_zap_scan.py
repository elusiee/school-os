"""Tests for the GET-only authorization checks in zap_scan.py.

Run with:
    python -m unittest discover -s zap-security-scan -p "test_*.py" -v
"""

from __future__ import annotations

import json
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


if __name__ == "__main__":
    unittest.main(verbosity=2)
