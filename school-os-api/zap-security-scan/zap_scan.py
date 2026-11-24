#!/usr/bin/env python3
"""
OWASP ZAP security-scan orchestrator for the School Management System.

Default behaviour is deliberately conservative:
  * only HTTP GET requests are sent by the scan plan
  * POST/PUT/PATCH/DELETE require --include-writes in every mode, including
    --mode active/full
  * credentials are read from a local config file or environment variables
  * ZAP runs in an isolated home directory
  * output reports are redacted before they are kept

The script can also parse the two SQL backups to discover the real tenants,
users, roles, branches and platform administrators. Password hashes are never
read, printed or exported.
"""

from __future__ import annotations

import argparse
import base64
import csv
import json
import os
import re
import shutil
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Iterable
import uuid

# ---------------------------------------------------------------------------
# Paths
# ---------------------------------------------------------------------------

TOOL_DIR = Path(__file__).resolve().parent
PROJECT_ROOT = TOOL_DIR.parent
BACKUP_DIR = TOOL_DIR / "backups"
TENANT_BACKUP = BACKUP_DIR / "school_db_backup.sql"
ADMIN_BACKUP = BACKUP_DIR / "school_admin_db_backup.sql"
# Older checkouts kept the dumps one directory up; keep reading them if the
# managed backups/ directory has not been populated yet.
if not TENANT_BACKUP.exists() and (PROJECT_ROOT / "school_db_backup.sql").exists():
    TENANT_BACKUP = PROJECT_ROOT / "school_db_backup.sql"
if not ADMIN_BACKUP.exists() and (PROJECT_ROOT / "school_admin_db_backup.sql").exists():
    ADMIN_BACKUP = PROJECT_ROOT / "school_admin_db_backup.sql"
DEFAULT_CONFIG = TOOL_DIR / "zap-scan.config.json"
EXAMPLE_CONFIG = TOOL_DIR / "zap-scan.config.example.json"
DEFAULT_WRITE_FIXTURES = TOOL_DIR / "write-fixtures.json"
GENERATED_DIR = TOOL_DIR / "generated"
REPORTS_DIR = TOOL_DIR / "reports"
ZAP_HOME = TOOL_DIR / ".zap-home"
DEFAULT_ORIGIN_EXEMPTION_HEADER = "X-ZAP-Scan-Token"
ZAP_ORIGIN_EXEMPTION_ENV = "ZAP_ORIGIN_EXEMPTION_TOKEN"

DEFAULT_ZAP_PATH = Path(r"C:\Program Files\ZAP\Zed Attack Proxy")

# ---------------------------------------------------------------------------
# Small utilities
# ---------------------------------------------------------------------------


def now_utc() -> datetime:
    return datetime.now(timezone.utc)


def run_id() -> str:
    return now_utc().strftime("%Y%m%d-%H%M%S")


def eprint(*args: Any) -> None:
    print(*args, file=sys.stderr)


def safe_json_load(path: Path, default: Any) -> Any:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except FileNotFoundError:
        return default
    except json.JSONDecodeError as exc:
        raise SystemExit(f"Invalid JSON in {path}: {exc}") from exc


def deep_merge(base: dict[str, Any], overlay: dict[str, Any]) -> dict[str, Any]:
    result = dict(base)
    for key, value in overlay.items():
        if isinstance(value, dict) and isinstance(result.get(key), dict):
            result[key] = deep_merge(result[key], value)
        else:
            result[key] = value
    return result


def mask_email(email: str) -> str:
    """Return a non-secret display form of an e-mail address."""
    if not email or "@" not in email:
        return email or ""
    local, domain = email.split("@", 1)
    if len(local) <= 2:
        shown = local[:1] + "*"
    else:
        shown = local[:2] + "*" * min(4, len(local) - 2)
    return f"{shown}@{domain}"


def redact_text(text: str) -> str:
    """Remove secrets that might otherwise end up in a report or log."""
    if not text:
        return text

    patterns: list[tuple[re.Pattern[str], str]] = [
        # JWTs (header.payload.signature)
        (
            re.compile(r"eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}"),
            "<redacted-jwt>",
        ),
        # Authorization headers / JSON values
        (
            re.compile(r"(?i)(authorization\s*[:=]\s*)(bearer\s+)?[^\s\"',}]+"),
            r"\1<redacted>",
        ),
        (
            re.compile(r"(?i)(\"authorization\"\s*:\s*\")[^\"]+"),
            r"\1<redacted>",
        ),
        # password values in JSON / query strings / forms
        (
            re.compile(r"(?i)(\"password\"\s*:\s*\")[^\"]+"),
            r"\1<redacted>",
        ),
        (
            re.compile(r"(?i)(password=)[^&\s\"']+"),
            r"\1<redacted>",
        ),
        # refresh tokens and similar long opaque values in JSON
        (
            re.compile(r"(?i)(\"(?:accesstoken|refreshtoken|token)\"\s*:\s*\")[^\"]{20,}"),
            r"\1<redacted>",
        ),
        # ZAP auth header values
        (
            re.compile(r"(?i)(ZAP_AUTH_HEADER_VALUE\s*=\s*)[^\r\n]+"),
            r"\1<redacted>",
        ),
        # ZAP-only origin exemption token (default backend/header name)
        (
            re.compile(r"(?i)(X-ZAP-Scan-Token\s*[:=]\s*)[^\s\"',}\]]+"),
            r"\1<redacted>",
        ),
        (
            re.compile(r"(?i)(ZAP_ORIGIN_EXEMPTION_TOKEN\s*=\s*)[^\r\n]+"),
            r"\1<redacted>",
        ),
    ]
    result = text
    for pattern, replacement in patterns:
        result = pattern.sub(replacement, result)
    return result


def redact_file(path: Path) -> None:
    try:
        text = path.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return
    cleaned = redact_text(text)
    if cleaned != text:
        path.write_text(cleaned, encoding="utf-8")


def replace_text_in_file(path: Path, needle: str, replacement: str) -> bool:
    """Replace an exact string in a file, used to scrub live tokens."""
    if not needle:
        return False
    try:
        text = path.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return False
    if needle not in text:
        return False
    path.write_text(text.replace(needle, replacement), encoding="utf-8")
    return True


def redact_tree(root: Path) -> None:
    text_suffixes = {
        ".html", ".htm", ".json", ".md", ".txt", ".log", ".xml",
        ".yaml", ".yml", ".csv", ".sarif",
    }
    if not root.exists():
        return
    for path in root.rglob("*"):
        if path.is_file() and path.suffix.lower() in text_suffixes:
            redact_file(path)


# ---------------------------------------------------------------------------
# SQL backup reader (PostgreSQL COPY blocks)
# ---------------------------------------------------------------------------

COPY_RE = re.compile(
    r"^COPY public\.([a-zA-Z0-9_]+) \((.*?)\) FROM stdin;$"
)


def unescape_copy(value: str) -> str:
    if value == "\\N":
        return ""
    # PostgreSQL COPY text format escapes
    value = value.replace("\\\\", "\\")
    value = value.replace("\\t", "\t")
    value = value.replace("\\n", "\n")
    value = value.replace("\\r", "\r")
    return value


@dataclass
class SqlTable:
    name: str
    columns: list[str]
    rows: list[dict[str, str]] = field(default_factory=list)

    def column(self, name: str) -> list[str]:
        return [row.get(name, "") for row in self.rows]


def parse_copy_blocks(path: Path, only: set[str] | None = None) -> dict[str, SqlTable]:
    """Parse pg_dump COPY blocks without loading unrelated tables."""
    if not path.exists():
        return {}

    tables: dict[str, SqlTable] = {}
    current: SqlTable | None = None
    columns: list[str] | None = None

    with path.open("r", encoding="utf-8", errors="replace") as handle:
        for raw in handle:
            line = raw.rstrip("\r\n")

            if current is None:
                match = COPY_RE.match(line)
                if not match:
                    continue
                name = match.group(1)
                if only is not None and name not in only:
                    current = None
                    columns = None
                    continue
                columns = [c.strip().strip('"') for c in match.group(2).split(",")]
                current = SqlTable(name=name, columns=columns)
                tables[name] = current
                continue

            if line == "\\.":
                current = None
                columns = None
                continue

            values = line.split("\t")
            if columns is None:
                continue
            row: dict[str, str] = {}
            for index, column in enumerate(columns):
                row[column] = unescape_copy(values[index]) if index < len(values) else ""
            current.rows.append(row)

    return tables


# ---------------------------------------------------------------------------
# Discovery
# ---------------------------------------------------------------------------

TENANT_TABLES = {
    "organizations", "users", "branches", "roles", "user_role_assignments",
    "permissions", "role_permissions", "student_profiles", "classes",
    "class_sections", "subjects", "academic_sessions", "terms",
    "fee_structures", "transactions", "library_books", "announcements",
    "announcement_broadcasts", "announcement_broadcast_attachments",
    "support_tickets", "support_ticket_attachments", "assets", "grade_scales",
    "report_jobs", "parent_student_maps", "student_bills", "library_loans",
    "legal_documents", "legal_document_versions", "data_subject_requests",
    "calendar_events", "internal_notifications",
}

ADMIN_TABLES = {
    "platform_admins", "platform_roles", "platform_admin_roles",
    "platform_permissions", "platform_role_permissions", "feature_flags",
    "platform_settings", "plans", "subscriptions", "payments",
    "platform_jobs", "legal_documents", "legal_document_versions",
}

SCAN_ARTIFACT_EMAILS = {"zaproxy@example.com"}


@dataclass
class Identity:
    user_id: str
    email: str
    first_name: str
    last_name: str
    organizations: list[str] = field(default_factory=list)
    roles: list[dict[str, str]] = field(default_factory=list)

    @property
    def display_name(self) -> str:
        return " ".join(part for part in [self.first_name, self.last_name] if part).strip()

    @property
    def is_scan_artifact(self) -> bool:
        return self.email.lower() in SCAN_ARTIFACT_EMAILS


def build_discovery() -> dict[str, Any]:
    tenant_path = TENANT_BACKUP
    admin_path = ADMIN_BACKUP

    tenant = parse_copy_blocks(tenant_path, TENANT_TABLES)
    admin = parse_copy_blocks(admin_path, ADMIN_TABLES)

    def rows(name: str) -> list[dict[str, str]]:
        table = tenant.get(name) or admin.get(name)
        return table.rows if table else []

    orgs = rows("organizations")
    users = rows("users")
    branches = rows("branches")
    roles = rows("roles")
    assignments = rows("user_role_assignments")
    permissions = rows("permissions")
    role_permissions = rows("role_permissions")

    org_by_id = {row.get("id", ""): row for row in orgs}
    branch_by_id = {row.get("id", ""): row for row in branches}
    role_by_id = {row.get("id", ""): row for row in roles}

    role_permission_count: dict[str, int] = {}
    for row in role_permissions:
        role_id = row.get("role_id", "")
        role_permission_count[role_id] = role_permission_count.get(role_id, 0) + 1

    users_by_id = {row.get("id", ""): row for row in users}

    assignments_by_user: dict[str, list[dict[str, str]]] = {}
    for row in assignments:
        assignments_by_user.setdefault(row.get("user_id", ""), []).append(row)

    identities: list[Identity] = []
    for user in users:
        user_id = user.get("id", "")
        if not user_id:
            continue
        identity = Identity(
            user_id=user_id,
            email=user.get("email", ""),
            first_name=user.get("first_name", ""),
            last_name=user.get("last_name", ""),
        )
        for assignment in assignments_by_user.get(user_id, []):
            role = role_by_id.get(assignment.get("role_id", ""), {})
            branch = branch_by_id.get(assignment.get("branch_id", ""), {})
            identity.roles.append({
                "role": role.get("name", "UNKNOWN"),
                "scopeType": assignment.get("scope_type", ""),
                "branchId": assignment.get("branch_id", ""),
                "branchName": branch.get("name", ""),
                "organizationId": assignment.get("organization_id", ""),
                "permissionCount": str(role_permission_count.get(role.get("id", ""), 0)),
            })
        identities.append(identity)

    branches_by_org: dict[str, list[dict[str, str]]] = {}
    for branch in branches:
        branches_by_org.setdefault(branch.get("organization_id", ""), []).append({
            "id": branch.get("id", ""),
            "name": branch.get("name", ""),
            "isDefault": branch.get("is_default", "") == "t",
            "timezone": branch.get("timezone", ""),
        })

    orgs_out: list[dict[str, Any]] = []
    for org in orgs:
        org_id = org.get("id", "")
        org_users: list[dict[str, Any]] = []
        for identity in identities:
            relevant = [
                role for role in identity.roles
                if role.get("organizationId") == org_id
            ]
            if not relevant:
                continue
            org_users.append({
                "id": identity.user_id,
                "email": identity.email,
                "name": identity.display_name,
                "active": users_by_id.get(identity.user_id, {}).get("is_active", "") == "t",
                "roles": relevant,
                "scanArtifact": identity.is_scan_artifact,
            })

        org_users.sort(
            key=lambda item: (
                item["scanArtifact"],
                not item["active"],
                "SCHOOL_OWNER" not in [r["role"] for r in item["roles"]],
                "SCHOOL_ADMINISTRATOR" not in [r["role"] for r in item["roles"]],
                item["email"],
            )
        )

        orgs_out.append({
            "id": org_id,
            "name": org.get("name", ""),
            "slug": org.get("slug", ""),
            "email": org.get("email", ""),
            "hasBranches": org.get("has_branches", "") == "t",
            "defaultBranchId": org.get("default_branch_id", ""),
            "branches": branches_by_org.get(org_id, []),
            "users": org_users,
        })

    platform_admins: list[dict[str, Any]] = []
    platform_roles = {row.get("id", ""): row for row in rows("platform_roles")}
    admin_assignments: dict[str, list[str]] = {}
    for row in rows("platform_admin_roles"):
        admin_assignments.setdefault(row.get("admin_id", ""), []).append(row.get("role_id", ""))

    for admin_row in rows("platform_admins"):
        admin_id = admin_row.get("id", "")
        platform_admins.append({
            "id": admin_id,
            "email": admin_row.get("email", ""),
            "name": " ".join(
                part for part in [admin_row.get("first_name", ""), admin_row.get("last_name", "")]
                if part
            ),
            "status": admin_row.get("status", ""),
            "roles": [
                {
                    "role": platform_roles.get(role_id, {}).get("name", "UNKNOWN"),
                    "code": platform_roles.get(role_id, {}).get("code", ""),
                }
                for role_id in admin_assignments.get(admin_id, [])
            ],
        })
    platform_admins.sort(key=lambda item: (item["status"] != "ACTIVE", item["email"]))

    warnings: list[str] = []
    if any(item["scanArtifact"] for org in orgs_out for item in org["users"]):
        warnings.append(
            "The tenant backup contains a previous ZAP artifact user "
            "(zaproxy@example.com). It is listed for visibility but is not recommended."
        )
    if not tenant_path.exists():
        warnings.append(f"Tenant backup not found: {tenant_path}")
    if not admin_path.exists():
        warnings.append(f"Admin backup not found: {admin_path}")

    return {
        "generatedAt": now_utc().isoformat(),
        "tenantBackup": str(tenant_path),
        "adminBackup": str(admin_path),
        "tables": {
            "tenant": sorted(tenant.keys()),
            "admin": sorted(admin.keys()),
            "permissions": len(permissions),
            "rolePermissions": len(role_permissions),
            "platformPermissions": len(rows("platform_permissions")),
        },
        "organizations": orgs_out,
        "platformAdmins": platform_admins,
        "warnings": warnings,
    }


def print_discovery(discovery: dict[str, Any]) -> None:
    print("Tenant organizations")
    print("====================")
    for org in discovery["organizations"]:
        print(f"- {org['name']}  slug={org['slug']}  id={org['id']}")
        for branch in org["branches"]:
            default = " (default)" if branch["isDefault"] else ""
            print(f"    branch: {branch['name']}  id={branch['id']}{default}")
        if not org["users"]:
            print("    (no users found)")
            continue
        for user in org["users"]:
            flags = []
            if not user["active"]:
                flags.append("INACTIVE")
            if user["scanArtifact"]:
                flags.append("previous-scan-artifact")
            suffix = f"  [{', '.join(flags)}]" if flags else ""
            roles = ", ".join(
                f"{role['role']}/{role['scopeType']}"
                + (f"/{role['branchName']}" if role.get("branchName") else "")
                for role in user["roles"]
            )
            print(f"    {user['email']}  id={user['id']}{suffix}")
            print(f"        roles: {roles}")

    print()
    print("Platform administrators")
    print("=======================")
    if not discovery["platformAdmins"]:
        print("- (none found)")
    for admin in discovery["platformAdmins"]:
        roles = ", ".join(role["role"] for role in admin["roles"]) or "(no role)"
        print(f"- {admin['email']}  id={admin['id']}  status={admin['status']}")
        print(f"    roles: {roles}")

    print()
    print("Backup tables used for discovery")
    print("================================")
    print("tenant:", ", ".join(discovery["tables"]["tenant"]))
    print("admin :", ", ".join(discovery["tables"]["admin"]))
    print(
        "counts: permissions={permissions}, role_permissions={rolePermissions}, "
        "platform_permissions={platformPermissions}".format(**discovery["tables"])
    )

    if discovery["warnings"]:
        print()
        print("Warnings")
        print("========")
        for warning in discovery["warnings"]:
            print(f"- {warning}")

    print()
    print(
        "Passwords are stored as one-way hashes in the backups and are never "
        "recovered or printed. Supply the password for one of the accounts above "
        "in zap-scan.config.json or through environment variables."
    )


# ---------------------------------------------------------------------------
# Configuration
# ---------------------------------------------------------------------------

BASE_CONFIG: dict[str, Any] = {
    "baseUrl": "http://localhost:8080",
    "schoolSlug": "greenfield-academy",
    "tenant": {
        "email": "",
        "password": "",
        "branchId": "",
    },
    "admin": {
        "enabled": False,
        "email": "",
        "password": "",
    },
    "secondTenant": {
        "enabled": False,
        "schoolSlug": "",
        "email": "",
        "password": "",
    },
    # Optional branch-scoped identities used only for GET-only branch-isolation
    # checks. Each entry needs email/password; branchId is recommended when the
    # account has more than one branch assignment.
    "branchIdentities": [],
    "zap": {
        "path": str(DEFAULT_ZAP_PATH),
        "port": 18080,
        "timeoutMinutes": 45,
        "homeDirectory": str(ZAP_HOME),
    },
    "scan": {
        "mode": "passive",
        "includePublic": True,
        "includeTenant": True,
        "includeAdmin": False,
        "maxRequestsPerMinute": 45,
        "requestTimeoutSeconds": 30,
        "activeScanPolicy": "API",
        "maxActiveScanMinutes": 15,
        "authzChecks": False,
        "authzIncludeAll": False,
        "authzMaxEndpoints": 12,
        "authzMaxAdminEndpoints": 4,
        "maxEndpointsPerSurface": 250,
        # Opt-in all-methods mode. GET-only remains the default even in active
        # or full mode; mutation-capable requests require this flag explicitly.
        "includeWrites": False,
        "writeFixtures": str(DEFAULT_WRITE_FIXTURES),
        "deleteAllowList": [],
        # Set only for a disposable scan backend whose origin-exemption flag is on.
        "originExemption": {
            "header": DEFAULT_ORIGIN_EXEMPTION_HEADER,
            "token": "",
        },
    },
}

ENV_OVERRIDES = {
    "baseUrl": "ZAP_BASE_URL",
    "schoolSlug": "ZAP_SCHOOL_SLUG",
    "tenant.email": "ZAP_TENANT_EMAIL",
    "tenant.password": "ZAP_TENANT_PASSWORD",
    "tenant.branchId": "ZAP_TENANT_BRANCH_ID",
    "admin.email": "ZAP_ADMIN_EMAIL",
    "admin.password": "ZAP_ADMIN_PASSWORD",
    "secondTenant.schoolSlug": "ZAP_SECOND_SCHOOL_SLUG",
    "secondTenant.email": "ZAP_SECOND_TENANT_EMAIL",
    "secondTenant.password": "ZAP_SECOND_TENANT_PASSWORD",
    "zap.path": "ZAP_PATH",
    "scan.mode": "ZAP_SCAN_MODE",
    "scan.authzMaxEndpoints": "ZAP_AUTHZ_MAX_ENDPOINTS",
    "scan.authzMaxAdminEndpoints": "ZAP_AUTHZ_MAX_ADMIN_ENDPOINTS",
    "scan.authzIncludeAll": "ZAP_AUTHZ_INCLUDE_ALL",
    "scan.writeFixtures": "ZAP_WRITE_FIXTURES",
    "scan.originExemption.header": "ZAP_ORIGIN_EXEMPTION_HEADER",
    "scan.originExemption.token": "ZAP_ORIGIN_EXEMPTION_TOKEN",
}

BOOL_ENV_OVERRIDES = {
    "scan.includeWrites": "ZAP_INCLUDE_WRITES",
    "scan.authzIncludeAll": "ZAP_AUTHZ_INCLUDE_ALL",
}

TRUE_VALUES = {"1", "true", "yes", "on"}
FALSE_VALUES = {"0", "false", "no", "off"}


def parse_env_bool(name: str, value: str) -> bool:
    lowered = value.strip().lower()
    if lowered in TRUE_VALUES:
        return True
    if lowered in FALSE_VALUES:
        return False
    raise SystemExit(
        f"{name} must be one of {', '.join(sorted(TRUE_VALUES | FALSE_VALUES))}; got {value!r}"
    )


def set_dotted(config: dict[str, Any], dotted: str, value: Any) -> None:
    cursor = config
    parts = dotted.split(".")
    for part in parts[:-1]:
        cursor = cursor.setdefault(part, {})
    cursor[parts[-1]] = value


def load_config(path: Path | None) -> dict[str, Any]:
    config = json.loads(json.dumps(BASE_CONFIG))
    if path and path.exists():
        config = deep_merge(config, safe_json_load(path, {}))
    elif path and path != DEFAULT_CONFIG:
        raise SystemExit(f"Config file not found: {path}")

    for dotted, env_name in ENV_OVERRIDES.items():
        value = os.environ.get(env_name)
        if value:
            set_dotted(config, dotted, value)

    for dotted, env_name in BOOL_ENV_OVERRIDES.items():
        value = os.environ.get(env_name)
        if value:
            set_dotted(config, dotted, parse_env_bool(env_name, value))

    return config


def origin_exemption_headers(config: dict[str, Any]) -> dict[str, str]:
    """Return the ZAP-only origin-bypass header, or {} when no token is configured."""
    settings = (config.get("scan") or {}).get("originExemption") or {}
    if not isinstance(settings, dict):
        return {}
    header = str(settings.get("header") or DEFAULT_ORIGIN_EXEMPTION_HEADER).strip()
    token = str(settings.get("token") or "").strip()
    if not re.fullmatch(r"[A-Za-z0-9-]+", header):
        raise SystemExit(
            "scan.originExemption.header must be a valid HTTP header name; got "
            f"{header!r}"
        )
    return {header: token} if token else {}


def validate_config(config: dict[str, Any], need_auth: bool) -> list[str]:
    warnings: list[str] = []
    base = str(config.get("baseUrl", "")).rstrip("/")
    if not re.match(r"^https?://", base):
        raise SystemExit(f"baseUrl must start with http:// or https://: {base}")
    config["baseUrl"] = base

    mode = str(config.get("scan", {}).get("mode", "passive")).lower()
    if mode not in {"passive", "active", "full"}:
        raise SystemExit("scan.mode must be passive, active or full")

    if need_auth and config.get("scan", {}).get("includeTenant", True):
        if not config["tenant"].get("email") or not config["tenant"].get("password"):
            raise SystemExit(
                "Tenant credentials are required. Set tenant.email and tenant.password "
                "in zap-scan.config.json, or set ZAP_TENANT_EMAIL / ZAP_TENANT_PASSWORD."
            )
    if need_auth and config.get("scan", {}).get("includeAdmin"):
        if not config["admin"].get("email") or not config["admin"].get("password"):
            raise SystemExit(
                "Admin scanning is enabled but admin credentials are missing. "
                "Set admin.email/admin.password or disable scan.includeAdmin."
            )
    if need_auth and config.get("secondTenant", {}).get("enabled"):
        second = config["secondTenant"]
        if not second.get("schoolSlug") or not second.get("email") or not second.get("password"):
            raise SystemExit("secondTenant is enabled but incomplete.")

    zap_path = Path(config["zap"].get("path", ""))
    if need_auth and not zap_path.exists():
        raise SystemExit(
            f"ZAP installation not found: {zap_path}. Set zap.path in the config "
            "or the ZAP_PATH environment variable."
        )
    return warnings


# ---------------------------------------------------------------------------
# HTTP helpers
# ---------------------------------------------------------------------------


@dataclass
class HttpResponse:
    status: int
    headers: dict[str, str]
    body: bytes

    def json(self) -> Any:
        if not self.body:
            return None
        try:
            return json.loads(self.body.decode("utf-8", errors="replace"))
        except json.JSONDecodeError:
            return None

    def text(self) -> str:
        return self.body.decode("utf-8", errors="replace")


class HttpClient:
    def __init__(
        self,
        base_url: str,
        timeout: int = 30,
        default_headers: dict[str, str] | None = None,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout
        self.default_headers = dict(default_headers or {})

    def request(
        self,
        method: str,
        url: str,
        headers: dict[str, str] | None = None,
        body: bytes | None = None,
    ) -> HttpResponse:
        request_headers = {
            "Accept": "application/json",
            "Accept-Encoding": "identity",
            "User-Agent": "school-mgt-zap-scan/1.0",
        }
        request_headers.update(self.default_headers)
        if headers:
            request_headers.update(headers)
        parsed = urllib.parse.urlparse(url)
        if parsed.scheme.lower() not in {"http", "https"} or not parsed.netloc:
            raise RuntimeError(f"Refusing non-HTTP(S) URL: {url}")
        request = urllib.request.Request(url, data=body, headers=request_headers, method=method.upper())
        try:
            # nosemgrep: python.lang.security.audit.dynamic-urllib-use-detected.dynamic-urllib-use-detected
            with urllib.request.urlopen(request, timeout=self.timeout) as response:
                return HttpResponse(
                    status=response.status,
                    headers=dict(response.headers.items()),
                    body=response.read(4 * 1024 * 1024),
                )
        except urllib.error.HTTPError as exc:
            return HttpResponse(
                status=exc.code,
                headers=dict(exc.headers.items()) if exc.headers else {},
                body=exc.read(1024 * 1024),
            )
        except urllib.error.URLError as exc:
            raise RuntimeError(f"Could not reach {url}: {exc.reason}") from exc

    def get_json(self, path: str, headers: dict[str, str] | None = None) -> Any:
        url = path if path.startswith("http") else self.base_url + path
        response = self.request("GET", url, headers=headers)
        if response.status >= 400:
            raise RuntimeError(f"GET {path} returned HTTP {response.status}: {response.text()[:300]}")
        return response.json()

    def post_json(
        self,
        path: str,
        payload: dict[str, Any],
        headers: dict[str, str] | None = None,
    ) -> HttpResponse:
        url = path if path.startswith("http") else self.base_url + path
        request_headers = {"Content-Type": "application/json"}
        if headers:
            request_headers.update(headers)
        body = json.dumps(payload).encode("utf-8")
        return self.request("POST", url, request_headers, body)


# ---------------------------------------------------------------------------
# Authentication
# ---------------------------------------------------------------------------


def decode_jwt_claims(token: str) -> dict[str, Any]:
    try:
        payload = token.split(".")[1]
        payload += "=" * (-len(payload) % 4)
        return json.loads(base64.urlsafe_b64decode(payload.encode("ascii")))
    except Exception:
        return {}


@dataclass
class Session:
    surface: str
    email: str
    token: str
    refresh_token: str
    user_id: str
    organization_id: str
    branch_id: str
    roles: list[str]
    permissions: list[str]
    tenant_slug: str = ""
    branch_ids: list[str] = field(default_factory=list)
    organization_scoped: bool = False


def recaptcha_enabled(client: HttpClient) -> bool:
    try:
        payload = client.get_json("/api/v1/public/config")
        return bool(payload.get("recaptchaEnabled"))
    except Exception:
        return False


def backup_branch_ids_for(school_slug: str, email: str) -> list[str]:
    """Return every branch assignment for one user, according to the SQL backup.

    The login response normally carries the assignment scopes, but if it does
    not, a branch-scoped account still needs a valid ``X-Active-Branch`` value
    and the branch-isolation check needs to know which branches are legitimately
    assigned. Returning all assignments (not just the first) prevents the
    scanner from treating access to an already-assigned branch as a bypass.

    Only real assignment rows are returned. A user with no branch assignment is
    treated as organization-scoped rather than guessed into the default branch.
    """
    tables = parse_copy_blocks(
        TENANT_BACKUP,
        {"organizations", "users", "user_role_assignments", "branches"},
    )
    organization_id = ""
    for org in _backup_rows(tables, "organizations"):
        if org.get("slug") == school_slug:
            organization_id = org.get("id", "")
            break
    if not organization_id:
        return []

    user_id = ""
    for user in _backup_rows(tables, "users"):
        if (
            user.get("organization_id") == organization_id
            and user.get("email", "").lower() == email.lower()
        ):
            user_id = user.get("id", "")
            break
    if not user_id:
        return []

    branch_ids: list[str] = []
    for assignment in _backup_rows(tables, "user_role_assignments"):
        branch_id = assignment.get("branch_id", "")
        if assignment.get("user_id") == user_id and branch_id and branch_id not in branch_ids:
            branch_ids.append(branch_id)
    return branch_ids


def login_tenant(client: HttpClient, config: dict[str, Any], school_slug: str, label: str = "tenant") -> Session:
    email = config["tenant"]["email"]
    password = config["tenant"]["password"]
    url = f"/{school_slug}/api/v1/auth/login"
    response = client.post_json(
        url,
        {"email": email, "password": password, "recaptchaToken": "zap-security-scan"},
    )
    if response.status >= 400:
        detail = response.text()[:500]
        raise SystemExit(
            f"{label} login failed for {mask_email(email)} at {url} "
            f"(HTTP {response.status}). {detail}"
        )

    payload = response.json() or {}
    token = payload.get("accessToken")
    if not token:
        raise SystemExit(f"{label} login response did not contain an accessToken.")

    claims = decode_jwt_claims(token)
    organization_id = str(claims.get("organization_id", ""))
    user_id = str(claims.get("sub", ""))
    user = payload.get("user") or {}
    assignments = user.get("assignments") or []

    roles: list[str] = []
    permissions: list[str] = []
    branch_ids: list[str] = []
    has_org_scope = False
    for assignment in assignments:
        role = assignment.get("role") or {}
        role_name = role.get("name") or role.get("roleName")
        if role_name:
            roles.append(str(role_name))
        for permission in assignment.get("permissions") or []:
            permissions.append(str(permission))
        scope = assignment.get("scope") or {}
        scope_type = str(scope.get("type", ""))
        if scope_type == "ORGANIZATION":
            has_org_scope = True
        branch = scope.get("branch") or {}
        if branch.get("id"):
            branch_ids.append(str(branch["id"]))

    configured_branch = str(config["tenant"].get("branchId") or "").strip()
    if configured_branch:
        branch_id = configured_branch
    elif has_org_scope:
        branch_id = ""
    elif branch_ids:
        branch_id = branch_ids[0]
    else:
        branch_ids = backup_branch_ids_for(school_slug, email)
        branch_id = branch_ids[0] if branch_ids else ""

    return Session(
        surface=label,
        email=email,
        token=token,
        refresh_token=str(payload.get("refreshToken", "")),
        user_id=user_id,
        organization_id=organization_id,
        branch_id=branch_id,
        roles=sorted(set(roles)),
        permissions=sorted(set(permissions)),
        tenant_slug=school_slug,
        branch_ids=sorted(set(branch_ids)),
        organization_scoped=has_org_scope,
    )


def login_admin(client: HttpClient, config: dict[str, Any]) -> Session:
    email = config["admin"]["email"]
    password = config["admin"]["password"]
    response = client.post_json(
        "/api/v1/admin/auth/login",
        {"email": email, "password": password},
    )
    if response.status >= 400:
        detail = response.text()[:500]
        raise SystemExit(
            f"Admin login failed for {mask_email(email)} "
            f"(HTTP {response.status}). {detail}"
        )

    payload = response.json() or {}
    token = payload.get("accessToken")
    if not token:
        raise SystemExit("Admin login response did not contain an accessToken.")

    claims = decode_jwt_claims(token)
    user = payload.get("user") or {}
    assignments = user.get("assignments") or []
    roles: list[str] = []
    permissions: list[str] = []
    for assignment in assignments:
        role_name = assignment.get("roleName") or assignment.get("roleCode")
        if role_name:
            roles.append(str(role_name))
        for permission in assignment.get("permissions") or []:
            if isinstance(permission, dict):
                code = permission.get("code")
                if code:
                    permissions.append(str(code))
            else:
                permissions.append(str(permission))

    return Session(
        surface="admin",
        email=email,
        token=token,
        refresh_token=str(payload.get("refreshToken", "")),
        user_id=str(claims.get("sub", user.get("id", ""))),
        organization_id="",
        branch_id="",
        roles=sorted(set(roles)),
        permissions=sorted(set(permissions)),
    )


def describe_session(session: Session) -> str:
    parts = [
        f"surface={session.surface}",
        f"email={mask_email(session.email)}",
        f"user={session.user_id or 'unknown'}",
    ]
    if session.organization_id:
        parts.append(f"organization={session.organization_id}")
    if session.branch_id:
        parts.append(f"branch={session.branch_id}")
    if session.roles:
        parts.append(f"roles={','.join(session.roles)}")
    if session.tenant_slug:
        parts.append(f"slug={session.tenant_slug}")
    parts.append(f"permissions={len(session.permissions)}")
    return " | ".join(parts)


def login_branch_identities(
    client: HttpClient, config: dict[str, Any]
) -> tuple[list[Session], list[str]]:
    """Log in optional branch-scoped identities for GET-only branch checks.

    Entries are entirely optional. A login failure is reported as a warning and
    turns the branch checks into NOT TESTED instead of aborting the whole run.
    """
    sessions: list[Session] = []
    warnings: list[str] = []
    entries = config.get("branchIdentities") or []
    if not isinstance(entries, list):
        return sessions, [
            "branchIdentities must be a list; branch-isolation checks will be NOT TESTED."
        ]

    for index, entry in enumerate(entries, 1):
        if not isinstance(entry, dict):
            warnings.append(f"branchIdentities[{index}] is not an object and was ignored.")
            continue
        email = str(entry.get("email") or "").strip()
        password = str(entry.get("password") or "").strip()
        if not email or not password:
            warnings.append(
                f"branchIdentities[{index}] is missing email or password and was ignored."
            )
            continue
        tenant_config = {
            "tenant": {
                "email": email,
                "password": password,
                "branchId": str(entry.get("branchId") or "").strip(),
            }
        }
        entry_label = str(entry.get("label") or "").strip()
        surface = f"branch:{entry_label}" if entry_label else "branch"
        try:
            session = login_tenant(
                client, tenant_config, str(config["schoolSlug"]), label=surface
            )
        except (SystemExit, Exception) as exc:  # noqa: BLE001 - warn and continue
            warnings.append(
                f"Branch-identity login failed for {mask_email(email)}: {exc}"
            )
            continue
        sessions.append(session)
    return sessions, warnings


# ---------------------------------------------------------------------------
# OpenAPI endpoint extraction and path-parameter resolution
# ---------------------------------------------------------------------------

HTTP_METHODS = {"get", "head", "options"}
WRITE_METHODS = {"post", "put", "patch", "delete"}
ALL_METHODS = HTTP_METHODS | WRITE_METHODS
MUTATING_METHODS = {"POST", "PUT", "PATCH", "DELETE"}
SAFE_METHODS = {"GET", "HEAD", "OPTIONS"}
AF_CONTEXT_USER = "zap-scan-user"


@dataclass
class Endpoint:
    surface: str
    method: str
    path: str
    url: str
    operation_id: str = ""
    summary: str = ""
    template: str = ""
    body: str | None = None
    content_type: str | None = None
    headers: list[str] = field(default_factory=list)


def load_spec(
    client: HttpClient,
    group: str,
    fallback: Path | None,
    warnings: list[str],
    *,
    allow_fallback: bool = True,
) -> dict[str, Any] | None:
    try:
        spec = client.get_json(f"/v3/api-docs/{group}")
        if isinstance(spec, dict) and spec.get("paths"):
            return spec
        warnings.append(f"Live OpenAPI group '{group}' was empty; trying bundled fallback.")
    except Exception as exc:
        warnings.append(f"Could not fetch live OpenAPI group '{group}': {exc}")

    if fallback and fallback.exists() and allow_fallback:
        try:
            spec = json.loads(fallback.read_text(encoding="utf-8"))
            if isinstance(spec, dict) and spec.get("paths"):
                warnings.append(f"Using bundled fallback spec for '{group}': {fallback.name}")
                return spec
        except Exception as exc:
            warnings.append(f"Could not read bundled fallback {fallback}: {exc}")
    elif fallback and not allow_fallback:
        warnings.append(
            f"Live OpenAPI group '{group}' is required for write mode; the bundled "
            f"read-only fallback {fallback.name} was intentionally not used."
        )
    return None


def _backup_rows(tables: dict[str, SqlTable], name: str) -> list[dict[str, str]]:
    table = tables.get(name)
    return table.rows if table else []


def _backup_ids(
    tables: dict[str, SqlTable],
    table: str,
    column: str = "id",
    filter_column: str = "organization_id",
    filter_value: str = "",
) -> list[str]:
    """Collect unique non-empty values, optionally scoped to one organization.

    Tables without the filter column are not excluded: ``row.get`` returns an
    empty string and the row is kept, which is what we want for global tables.
    """
    result: list[str] = []
    for row in _backup_rows(tables, table):
        if filter_value and filter_column:
            value = row.get(filter_column, "")
            if value not in {"", filter_value}:
                continue
        cell = row.get(column, "")
        if cell and cell not in result:
            result.append(cell)
    return result


def target_organization_id(config: dict[str, Any], tables: dict[str, SqlTable]) -> str:
    organizations = _backup_rows(tables, "organizations")
    for org in organizations:
        if org.get("slug") == config.get("schoolSlug"):
            return org.get("id", "")
    return organizations[0].get("id", "") if organizations else ""


def sample_ids_from_backups(
    config: dict[str, Any],
) -> tuple[dict[str, list[str]], dict[str, list[str]]]:
    """Collect real IDs from the backups so path templates can be resolved.

    Tenant and platform surfaces get separate maps: a tenant role UUID must
    never be pasted into an admin URL (and vice versa).
    """
    tenant = parse_copy_blocks(TENANT_BACKUP, TENANT_TABLES)
    admin = parse_copy_blocks(ADMIN_BACKUP, ADMIN_TABLES)

    org_ids = _backup_ids(tenant, "organizations", filter_column="")
    org_id = target_organization_id(config, tenant)

    # Terms have no organization_id; scope them through the org's sessions.
    session_ids = _backup_ids(tenant, "academic_sessions", filter_value=org_id)
    session_id_set = set(session_ids)
    term_ids = [
        row.get("id", "")
        for row in _backup_rows(tenant, "terms")
        if row.get("academic_session_id", "") in session_id_set and row.get("id")
    ]

    # Public legal documents are addressed by doc_key, not by UUID.
    public_doc_keys = [
        row.get("doc_key", "")
        for row in _backup_rows(tenant, "legal_documents")
        if row.get("is_public", "") == "t" and row.get("doc_key")
    ]
    if not public_doc_keys:
        public_doc_keys = [
            row.get("doc_key", "")
            for row in _backup_rows(tenant, "legal_documents")
            if row.get("doc_key")
        ]

    tenant_mapping: dict[str, list[str]] = {
        "organizationId": org_ids,
        "userId": _backup_ids(tenant, "users", filter_value=org_id),
        "studentId": _backup_ids(tenant, "student_profiles", filter_value=org_id),
        "studentProfileId": _backup_ids(tenant, "student_profiles", filter_value=org_id),
        "branchId": _backup_ids(tenant, "branches", filter_value=org_id),
        "sessionId": session_ids,
        "academicSessionId": session_ids,
        "termId": term_ids,
        "sectionId": _backup_ids(tenant, "class_sections", filter_value=org_id),
        "classSectionId": _backup_ids(tenant, "class_sections", filter_value=org_id),
        "classId": _backup_ids(tenant, "classes", filter_value=org_id),
        "subjectId": _backup_ids(tenant, "subjects", filter_value=org_id),
        "feeStructureId": _backup_ids(tenant, "fee_structures", filter_value=org_id),
        "studentBillId": _backup_ids(tenant, "student_bills", filter_column=""),
        "roleId": _backup_ids(tenant, "roles", filter_value=org_id),
        "transactionId": _backup_ids(tenant, "transactions", filter_value=org_id),
        "bookId": _backup_ids(tenant, "library_books", filter_value=org_id),
        "broadcastId": _backup_ids(tenant, "announcement_broadcasts", filter_value=org_id),
        "announcementId": _backup_ids(tenant, "announcements", filter_value=org_id),
        "ticketId": _backup_ids(tenant, "support_tickets", filter_value=org_id),
        "attachmentId": (
            _backup_ids(tenant, "support_ticket_attachments", filter_column="")
            + _backup_ids(tenant, "announcement_broadcast_attachments", filter_column="")
        ),
        "assetId": _backup_ids(tenant, "assets", filter_value=org_id),
        "gradeScaleId": _backup_ids(tenant, "grade_scales", filter_value=org_id),
        "reportJobId": _backup_ids(tenant, "report_jobs", filter_value=org_id),
        "eventId": _backup_ids(tenant, "calendar_events", filter_value=org_id),
        "notificationId": _backup_ids(
            tenant, "internal_notifications", filter_value=org_id
        ),
        "parentId": _backup_ids(
            tenant, "parent_student_maps", column="parent_user_id", filter_column=""
        ),
        "billId": _backup_ids(tenant, "student_bills", filter_column=""),
        "loanId": _backup_ids(tenant, "library_loans", filter_value=org_id),
        "documentId": _backup_ids(tenant, "legal_documents", filter_column=""),
        "versionId": _backup_ids(tenant, "legal_document_versions", filter_column=""),
        "requestId": _backup_ids(tenant, "data_subject_requests", filter_column=""),
        "key": public_doc_keys,
        "group": ["EMAIL", "SMS", "IN_APP"],
    }

    admin_mapping: dict[str, list[str]] = {
        "organizationId": org_ids,
        "adminId": _backup_ids(admin, "platform_admins", filter_column=""),
        "roleId": _backup_ids(admin, "platform_roles", filter_column=""),
        "permissionId": _backup_ids(admin, "platform_permissions", filter_column=""),
        "planId": _backup_ids(admin, "plans", filter_column=""),
        "subscriptionId": _backup_ids(admin, "subscriptions", filter_column=""),
        "paymentId": _backup_ids(admin, "payments", filter_column=""),
        "jobId": _backup_ids(admin, "platform_jobs", filter_column=""),
        "documentId": _backup_ids(admin, "legal_documents", filter_column=""),
        "versionId": _backup_ids(admin, "legal_document_versions", filter_column=""),
        "ticketId": _backup_ids(admin, "support_tickets", filter_column=""),
        "key": _backup_ids(
            admin, "platform_settings", column="setting_key", filter_column=""
        ),
        "segment": ["users", "branches", "audit-logs", "payments", "subscription"],
        "status": ["PENDING", "RUNNING", "COMPLETED", "FAILED"],
    }

    def clean(mapping: dict[str, list[str]]) -> dict[str, list[str]]:
        return {key: [value for value in values if value] for key, values in mapping.items()}

    return clean(tenant_mapping), clean(admin_mapping)


def organization_branches(
    config: dict[str, Any], school_slug: str
) -> list[dict[str, str]]:
    """Return the discovered branches for one organization from the backup.

    The list is used only to decide whether a meaningful branch-isolation test
    exists. Missing data yields an empty list, which the caller reports as
    NOT TESTED rather than inventing branch IDs.
    """
    tables = parse_copy_blocks(TENANT_BACKUP, {"organizations", "branches"})
    org_id = ""
    for org in _backup_rows(tables, "organizations"):
        if org.get("slug") == school_slug:
            org_id = org.get("id", "")
            break
    if not org_id:
        return []

    branches: list[dict[str, str]] = []
    for branch in _backup_rows(tables, "branches"):
        if branch.get("organization_id") != org_id or not branch.get("id"):
            continue
        branches.append({
            "id": branch.get("id", ""),
            "name": branch.get("name", "") or branch.get("id", ""),
            "isDefault": branch.get("is_default", "") == "t",
        })
    return branches


def infer_generic_id(path: str, mapping: dict[str, list[str]]) -> list[str]:
    """Resolve the many OpenAPI paths that simply use {id}."""
    if "/library/books/" in path:
        return mapping.get("bookId", [])
    if "/grade-scales/" in path:
        return mapping.get("gradeScaleId", [])
    if "/communication/announcements/" in path:
        return mapping.get("announcementId", [])
    if "/reports/jobs/" in path:
        return mapping.get("reportJobId", [])
    if "/admin/admins/" in path:
        return mapping.get("adminId", [])
    if "/admin/roles/" in path:
        return mapping.get("roleId", [])
    if "/admin/organizations/" in path:
        return mapping.get("organizationId", [])
    if "/admin/branches/" in path:
        return mapping.get("branchId", [])
    if "/admin/plans/" in path:
        return mapping.get("planId", [])
    if "/admin/subscriptions/" in path:
        return mapping.get("subscriptionId", [])
    if "/admin/payments/" in path:
        return mapping.get("paymentId", [])
    if "/admin/jobs/" in path:
        return mapping.get("jobId", [])
    if "/admin/legal/documents/" in path:
        return mapping.get("documentId", [])
    if "/admin/legal/versions/" in path:
        return mapping.get("versionId", [])
    if "/admin/support/tickets/" in path:
        return mapping.get("ticketId", [])
    if "/admin/audit-logs/" in path:
        return mapping.get("organizationId", [])
    return []


def schema_examples(parameter: dict[str, Any]) -> list[str]:
    schema = parameter.get("schema") or {}
    values: list[str] = []
    enum = schema.get("enum")
    if isinstance(enum, list):
        values.extend(str(item) for item in enum if item is not None)
    for key in ("example", "default"):
        value = parameter.get(key)
        if value is None:
            value = schema.get(key)
        if value is not None:
            values.append(str(value))
    return values


def resolve_parameter(
    parameter: dict[str, Any],
    path: str,
    mapping: dict[str, list[str]],
) -> list[str]:
    name = str(parameter.get("name", ""))
    values = schema_examples(parameter)
    if values:
        return values

    if name in mapping and mapping[name]:
        return mapping[name]

    if name == "id":
        values = infer_generic_id(path, mapping)
        if values:
            return values

    if name == "segment":
        return mapping.get("segment", [])
    if name == "status":
        return mapping.get("status", ["PENDING", "RUNNING", "COMPLETED", "FAILED"])
    if name in {"type", "category", "scope", "scopeType", "role", "audience"}:
        return []

    return []


# ---------------------------------------------------------------------------
# Opt-in write support: fixtures, schema-driven bodies and inclusion policy
# ---------------------------------------------------------------------------


class SchemaGenerationError(Exception):
    """Raised when a request body cannot be safely instantiated offline."""


@dataclass
class WriteFixtures:
    path: Path | None = None
    endpoints: dict[str, dict[str, Any]] = field(default_factory=dict)
    delete_allow_list: set[str] = field(default_factory=set)
    warnings: list[str] = field(default_factory=list)


def new_write_report(include_writes: bool, fixtures: WriteFixtures) -> dict[str, Any]:
    return {
        "generatedAt": now_utc().isoformat(),
        "includeWrites": include_writes,
        "fixturesFile": str(fixtures.path) if fixtures.path else None,
        "deleteAllowList": sorted(fixtures.delete_allow_list),
        "surfaces": {},
        "warnings": list(fixtures.warnings),
    }


def ensure_write_surface(report: dict[str, Any], surface: str) -> dict[str, Any]:
    return report["surfaces"].setdefault(surface, {
        "included": [],
        "skipped": [],
        "counts": {"included": 0, "skipped": 0},
    })


def record_write_skip(
    report: dict[str, Any],
    surface: str,
    method: str,
    template: str,
    operation_id: str,
    reason: str,
    category: str,
) -> None:
    entry = ensure_write_surface(report, surface)
    item = {
        "method": method.upper(),
        "template": template,
        "operationId": operation_id,
        "reason": reason,
        "category": category,
    }
    if item not in entry["skipped"]:
        entry["skipped"].append(item)
        entry["counts"]["skipped"] += 1


def record_write_include(
    report: dict[str, Any],
    surface: str,
    method: str,
    template: str,
    operation_id: str,
    content_type: str | None,
    body_source: str,
    body: Any,
) -> None:
    entry = ensure_write_surface(report, surface)
    body_keys: list[str] = []
    if isinstance(body, dict):
        body_keys = sorted(str(key) for key in body)
    entry["included"].append({
        "method": method.upper(),
        "template": template,
        "operationId": operation_id,
        "contentType": content_type,
        "bodySource": body_source,
        "bodyKeys": body_keys,
    })
    entry["counts"]["included"] += 1


def count_write_operations(spec: dict[str, Any]) -> int:
    return sum(
        1
        for path_item in (spec.get("paths") or {}).values()
        if isinstance(path_item, dict)
        for method, operation in path_item.items()
        if method in WRITE_METHODS and isinstance(operation, dict)
    )


def count_writes_in_report(report: dict[str, Any]) -> tuple[int, int]:
    included = sum(
        surface["counts"]["included"] for surface in report["surfaces"].values()
    )
    skipped = sum(
        surface["counts"]["skipped"] for surface in report["surfaces"].values()
    )
    return included, skipped


def record_disabled_writes(
    spec: dict[str, Any], surface: str, report: dict[str, Any]
) -> None:
    """Explicitly account for write operations that were discovered but not requested."""
    paths = spec.get("paths") or {}
    found = 0
    for template, path_item in paths.items():
        if not isinstance(path_item, dict):
            continue
        for method, operation in path_item.items():
            if method not in WRITE_METHODS or not isinstance(operation, dict):
                continue
            found += 1
            record_write_skip(
                report,
                surface,
                method,
                template,
                str(operation.get("operationId", "")),
                "--include-writes was not supplied; --mode active/full alone does "
                "not enable write requests.",
                "not-requested",
            )
    if found:
        report["warnings"].append(
            f"{surface}: {found} write operation(s) were discovered but not "
            "included. Pass --include-writes to opt in."
        )


def resolve_write_fixture_path(value: str | Path) -> Path:
    path = Path(value).expanduser()
    return path if path.is_absolute() else TOOL_DIR / path


def load_write_fixtures(config: dict[str, Any]) -> WriteFixtures:
    """Load optional local overrides; a missing default fixture file is normal."""
    configured = str(config.get("scan", {}).get("writeFixtures") or "")
    path = resolve_write_fixture_path(configured or DEFAULT_WRITE_FIXTURES)
    fixtures = WriteFixtures(path=path)

    if not path.exists():
        if configured and path != DEFAULT_WRITE_FIXTURES:
            fixtures.warnings.append(f"Write fixture file not found: {path}")
        return fixtures

    payload = safe_json_load(path, {})
    if not isinstance(payload, dict):
        raise SystemExit(f"Write fixtures must be a JSON object: {path}")

    endpoints = payload.get("endpoints") or {}
    if not isinstance(endpoints, dict):
        raise SystemExit(f"'endpoints' must be a JSON object in {path}")
    for key, value in endpoints.items():
        if isinstance(value, dict):
            fixtures.endpoints[str(key)] = value
        else:
            fixtures.warnings.append(
                f"Ignoring write fixture '{key}': expected an object."
            )

    allow_list = payload.get("deleteAllowList") or []
    if not isinstance(allow_list, list):
        raise SystemExit(f"'deleteAllowList' must be a JSON array in {path}")
    fixtures.delete_allow_list = {
        str(item) for item in allow_list if isinstance(item, str) and item
    }

    configured_allow = config.get("scan", {}).get("deleteAllowList") or []
    if isinstance(configured_allow, list):
        fixtures.delete_allow_list.update(
            str(item) for item in configured_allow if isinstance(item, str) and item
        )
    elif configured_allow:
        fixtures.warnings.append("scan.deleteAllowList must be an array; ignored.")
    return fixtures


def fixture_keys(
    surface: str, method: str, template: str, operation_id: str
) -> list[str]:
    """Return fixture keys from most specific to least specific."""
    keys = [
        f"{surface}:{method.upper()} {template}",
        f"{method.upper()} {template}",
    ]
    if operation_id:
        keys += [f"{surface}:{operation_id}", operation_id]
    return keys


def find_fixture(
    fixtures: WriteFixtures,
    surface: str,
    method: str,
    template: str,
    operation_id: str,
) -> dict[str, Any] | None:
    for key in fixture_keys(surface, method, template, operation_id):
        value = fixtures.endpoints.get(key)
        if isinstance(value, dict):
            return value
    return None


def resolve_local_ref(
    spec: dict[str, Any], value: Any, label: str
) -> dict[str, Any]:
    """Resolve a local OpenAPI $ref chain without loading external documents."""
    seen: set[str] = set()
    current = value
    while isinstance(current, dict) and "$ref" in current:
        ref = str(current.get("$ref", ""))
        if not ref.startswith("#/"):
            raise SchemaGenerationError(f"{label}: external $ref is not supported: {ref}")
        if ref in seen:
            raise SchemaGenerationError(f"{label}: circular $ref: {ref}")
        seen.add(ref)
        target: Any = spec
        for part in ref[2:].split("/"):
            part = part.replace("~1", "/").replace("~0", "~")
            if not isinstance(target, dict) or part not in target:
                raise SchemaGenerationError(f"{label}: unresolved $ref: {ref}")
            target = target[part]
        current = target
    if not isinstance(current, dict):
        raise SchemaGenerationError(f"{label}: expected an object after $ref resolution")
    return current


def _schema_type(schema: dict[str, Any]) -> str:
    value = schema.get("type")
    if isinstance(value, list):
        for item in value:
            if item and item != "null":
                return str(item)
        return "null"
    return str(value or "")


def _safe_enum_value(enum: list[Any]) -> Any:
    unsafe = {
        "approve", "reject", "cancel", "refund", "publish", "archive",
        "send", "activate", "deactivate", "suspend", "finalize", "reset",
        "verify", "test", "delete",
    }
    for value in enum:
        if str(value).lower() not in unsafe:
            return value
    return enum[0]


def _has_literal_example(schema: dict[str, Any]) -> bool:
    return any(
        schema.get(key) is not None
        for key in ("example", "default", "enum")
    )


def _seeded_value_for_field(
    name: str,
    mapping: dict[str, list[str]],
    context: dict[str, str],
) -> Any | None:
    lower = name.lower()
    lower_mapping = {key.lower(): values for key, values in mapping.items()}

    for key in (name, lower):
        values = mapping.get(key) or lower_mapping.get(key) or []
        if values:
            return values[0]

    exact_context = {
        "schoolslug": "schoolSlug",
        "slug": "schoolSlug",
        "organizationid": "organizationId",
        "orgid": "organizationId",
        "tenantid": "organizationId",
        "userid": "userId",
        "branchid": "branchId",
        "activebranch": "branchId",
        "activebranchid": "branchId",
        "email": "email",
        "baseurl": "baseUrl",
    }
    context_key = exact_context.get(lower)
    if context_key and context.get(context_key):
        return context[context_key]

    if lower.endswith("id"):
        base = lower[:-2]
        for candidate in (lower, base + "id", base.rstrip("_") + "id"):
            values = lower_mapping.get(candidate) or []
            if values:
                return values[0]

    seeded_text = {
        "name": "ZAP Security Scan",
        "firstname": "ZAP",
        "lastname": "Scan",
        "title": "ZAP Scan Record",
        "description": "Created by an opt-in ZAP write scan.",
        "reason": "Automated ZAP security scan.",
        "subject": "ZAP security scan",
        "message": "Automated ZAP security scan message.",
        "body": "Automated ZAP security scan body.",
        "code": "ZAP-SCAN-001",
        "address": "1 Test Street",
        "phone": "+15550000000",
        "phonenumber": "+15550000000",
        "username": "zap-scan",
        "password": "ZapScan-Pass123!",
    }
    if lower in seeded_text:
        return seeded_text[lower]
    return None


def generate_schema_value(
    schema: dict[str, Any],
    spec: dict[str, Any],
    mapping: dict[str, list[str]],
    context: dict[str, str],
    *,
    field_name: str = "value",
    depth: int = 0,
) -> Any:
    """Generate one realistic value for an OpenAPI schema, without external I/O."""
    if depth > 8:
        raise SchemaGenerationError(f"{field_name}: schema nesting limit reached")

    schema = resolve_local_ref(spec, schema, field_name)

    for key in ("example", "default"):
        if schema.get(key) is not None:
            return schema[key]
    enum = schema.get("enum")
    if isinstance(enum, list) and enum:
        return _safe_enum_value(enum)

    variants = schema.get("oneOf") or schema.get("anyOf") or []
    if isinstance(variants, list) and variants:
        errors: list[str] = []
        for index, variant in enumerate(variants):
            try:
                return generate_schema_value(
                    variant, spec, mapping, context,
                    field_name=f"{field_name}[{index}]", depth=depth + 1,
                )
            except SchemaGenerationError as exc:
                errors.append(str(exc))
        raise SchemaGenerationError(
            f"{field_name}: no oneOf/anyOf variant could be generated: {'; '.join(errors)}"
        )

    all_of = schema.get("allOf")
    if isinstance(all_of, list) and all_of:
        merged: dict[str, Any] = {"type": "object", "properties": {}, "required": []}
        for index, part in enumerate(all_of):
            resolved = resolve_local_ref(spec, part, f"{field_name}.allOf[{index}]")
            merged["properties"].update(resolved.get("properties") or {})
            merged["required"].extend(resolved.get("required") or [])
            if resolved.get("type") and resolved.get("type") != "object":
                merged["type"] = resolved["type"]
            for key in ("example", "default", "enum"):
                if merged.get(key) is None and resolved.get(key) is not None:
                    merged[key] = resolved[key]
        merged["required"] = list(dict.fromkeys(merged["required"]))
        return generate_schema_value(
            merged, spec, mapping, context, field_name=field_name, depth=depth + 1
        )

    schema_type = _schema_type(schema)
    properties = schema.get("properties")
    if schema_type == "object" or (not schema_type and isinstance(properties, dict)):
        result: dict[str, Any] = {}
        required = set(schema.get("required") or [])
        for prop_name, prop_schema in (properties or {}).items():
            is_required = prop_name in required
            if not is_required and not _has_literal_example(prop_schema or {}):
                continue
            try:
                result[prop_name] = generate_schema_value(
                    prop_schema if isinstance(prop_schema, dict) else {},
                    spec, mapping, context,
                    field_name=prop_name, depth=depth + 1,
                )
            except SchemaGenerationError as exc:
                if is_required:
                    raise SchemaGenerationError(
                        f"{field_name}.{prop_name}: {exc}"
                    ) from exc
        return result

    if schema_type == "array":
        item_schema = schema.get("items") or {}
        try:
            item = generate_schema_value(
                item_schema if isinstance(item_schema, dict) else {},
                spec, mapping, context,
                field_name=f"{field_name}[]", depth=depth + 1,
            )
        except SchemaGenerationError as exc:
            raise SchemaGenerationError(f"{field_name}[]: {exc}") from exc
        return [item]

    seeded = _seeded_value_for_field(field_name, mapping, context)
    if seeded is not None:
        return seeded

    if schema_type == "string":
        fmt = str(schema.get("format") or "").lower()
        today = now_utc().date()
        if fmt == "uuid":
            return str(uuid.uuid5(uuid.NAMESPACE_URL, f"zap-scan/{field_name}"))
        if fmt == "date":
            offset = 1
            if "start" in field_name.lower():
                offset = 0
            elif "end" in field_name.lower():
                offset = 30
            return (today + timedelta(days=offset)).isoformat()
        if fmt in {"date-time", "datetime"}:
            return now_utc().isoformat()
        if fmt == "email":
            return context.get("email") or "zap-scan@example.invalid"
        if fmt in {"uri", "url"}:
            return context.get("baseUrl") or "http://localhost:8080"
        return "ZAP"

    if schema_type == "integer":
        return 1
    if schema_type == "number":
        return 1.0
    if schema_type == "boolean":
        return True
    if schema_type == "null":
        return None

    # An untyped required field is still better represented by a short stable
    # string than silently omitted; this keeps validation failures explicit.
    return "ZAP"


def write_body_from_fixture(value: Any) -> str:
    if isinstance(value, str):
        return value
    return json.dumps(value, separators=(",", ":"))


def request_body_schema(
    operation: dict[str, Any], spec: dict[str, Any]
) -> tuple[dict[str, Any] | None, str | None, str | None]:
    """Return ``(schema, content_type, error)`` for a JSON request body."""
    request_body = operation.get("requestBody")
    if not request_body:
        return None, None, "operation has no requestBody; supply a write fixture"
    try:
        request_body = resolve_local_ref(spec, request_body, "requestBody")
    except SchemaGenerationError as exc:
        return None, None, str(exc)

    content = request_body.get("content") or {}
    json_types = [
        str(name) for name in content
        if name == "application/json" or str(name).endswith("+json")
    ]
    if not json_types:
        found = ", ".join(sorted(str(name) for name in content)) or "none"
        return None, None, f"unsupported requestBody content type(s): {found}"

    content_type = "application/json" if "application/json" in json_types else json_types[0]
    media = content.get(content_type) or {}
    schema = media.get("schema")
    if not isinstance(schema, dict):
        return None, None, f"{content_type} has no request body schema"
    return schema, content_type, None


def is_singleton_delete(path: str, operation_id: str) -> bool:
    """Return True for DELETE routes that could remove whole-tenant configuration."""
    haystack = f"{path} {operation_id}".lower()
    markers = (
        "organization", "settings", "config", "branding", "subscription",
        "plan", "permission", "role", "admin", "tenant", "legal",
    )
    return any(marker in haystack for marker in markers)


def assess_write_endpoint(
    endpoint: Endpoint,
    operation: dict[str, Any],
    spec: dict[str, Any],
    mapping: dict[str, list[str]],
    context: dict[str, str],
    fixtures: WriteFixtures,
    report: dict[str, Any],
) -> Endpoint | None:
    """Apply the write policy and attach a generated or fixture-supplied body."""
    method = endpoint.method.upper()
    template = endpoint.template or endpoint.path
    operation_id = endpoint.operation_id

    def skip(reason: str, category: str) -> None:
        record_write_skip(
            report, endpoint.surface, method, template, operation_id,
            reason, category,
        )

    fixture = find_fixture(
        fixtures, endpoint.surface, method, template, operation_id
    )
    if fixture and fixture.get("skip") is True:
        skip(str(fixture.get("reason") or "explicitly skipped in write fixtures"), "fixture")
        return None

    segments = {segment.lower() for segment in template.split("/") if segment}
    if segments & EXCLUDE_SEGMENTS:
        skip("path contains an action, auth, file, admin or documentation segment", "unsafe-path")
        return None

    allow_keys = fixture_keys(endpoint.surface, method, template, operation_id)
    if method == "DELETE":
        if not (set(allow_keys) & fixtures.delete_allow_list):
            detail = (
                "DELETE requires an explicit allow-list entry in write-fixtures.json "
                "(deleteAllowList) or scan.deleteAllowList"
            )
            if is_singleton_delete(template, operation_id):
                detail += "; this route targets singleton/critical state"
            skip(detail, "delete-not-allow-listed")
            return None

    content_type: str | None = None
    body_payload: Any = None
    body_source = "none"

    if fixture and "body" in fixture:
        body_payload = fixture["body"]
        content_type = str(
            fixture.get("contentType") or fixture.get("content_type") or "application/json"
        )
        endpoint.body = None if body_payload is None else write_body_from_fixture(body_payload)
        body_source = "fixture"
    elif fixture and fixture.get("noBody") is True:
        content_type = fixture.get("contentType") or None
        body_source = "fixture-no-body"
    elif method == "DELETE":
        body_source = "none"
    else:
        schema, generated_type, error = request_body_schema(operation, spec)
        if error or schema is None:
            skip(error or "could not read request body schema", "unsupported-body")
            return None
        try:
            body_payload = generate_schema_value(schema, spec, mapping, context)
        except SchemaGenerationError as exc:
            skip(f"could not generate a safe request body: {exc}", "body-generation")
            return None
        endpoint.body = json.dumps(body_payload, separators=(",", ":"))
        content_type = generated_type
        body_source = "openapi-schema"

    endpoint.content_type = str(content_type) if content_type else None
    headers: list[str] = []
    if fixture:
        fixture_headers = fixture.get("headers") or []
        if isinstance(fixture_headers, dict):
            headers.extend(f"{key}: {value}" for key, value in fixture_headers.items())
        elif isinstance(fixture_headers, list):
            headers.extend(str(item) for item in fixture_headers if item)
    if endpoint.body is not None and endpoint.content_type:
        headers.append(f"Content-Type: {endpoint.content_type}")
    endpoint.headers = headers

    record_write_include(
        report, endpoint.surface, method, template, operation_id,
        endpoint.content_type, body_source, body_payload,
    )
    return endpoint


def build_endpoints(
    spec: dict[str, Any],
    surface: str,
    base_url: str,
    prefix_path: str,
    mapping: dict[str, list[str]],
    max_endpoints: int,
    warnings: list[str],
    *,
    include_writes: bool = False,
    write_context: dict[str, str] | None = None,
    fixtures: WriteFixtures | None = None,
    write_report: dict[str, Any] | None = None,
) -> tuple[list[Endpoint], dict[str, int]]:
    paths = spec.get("paths") or {}
    methods = ALL_METHODS if include_writes else HTTP_METHODS
    fixtures = fixtures or WriteFixtures()
    write_context = write_context or {}
    endpoints: list[Endpoint] = []
    skipped = 0
    expanded = 0

    for path, path_item in paths.items():
        if not isinstance(path_item, dict):
            continue
        if not any(method in path_item for method in methods):
            continue

        shared_parameters = path_item.get("parameters") or []
        for method, operation in path_item.items():
            if method not in methods or not isinstance(operation, dict):
                continue

            # Skip operations that are explicitly protected when we intend to
            # scan anonymously; the caller decides this via surface.
            params: list[dict[str, Any]] = []
            for parameter in list(shared_parameters) + list(operation.get("parameters") or []):
                if isinstance(parameter, dict):
                    params.append(parameter)

            path_params = [p for p in params if p.get("in") == "path"]
            required_query = [
                p for p in params
                if p.get("in") == "query" and p.get("required") is True
            ]

            value_lists: list[list[str]] = []
            unresolved = False
            for parameter in path_params:
                values = resolve_parameter(parameter, path, mapping)
                if not values:
                    unresolved = True
                    warnings.append(
                        f"Skipping {surface} {method.upper()} {path}: no sample value for "
                        f"path parameter '{parameter.get('name')}'."
                    )
                    break
                value_lists.append(values[:6])

            if unresolved:
                skipped += 1
                if include_writes and method in WRITE_METHODS and write_report is not None:
                    record_write_skip(
                        write_report,
                        surface,
                        method,
                        path,
                        str(operation.get("operationId", "")),
                        "no sample value for a required path parameter",
                        "unresolved-path",
                    )
                continue

            # Expand a small cartesian product for enum/id alternatives.
            combinations: list[dict[str, str]] = [{}]
            for parameter, values in zip(path_params, value_lists):
                next_combinations: list[dict[str, str]] = []
                for combination in combinations:
                    for value in values:
                        item = dict(combination)
                        item[str(parameter.get("name"))] = value
                        next_combinations.append(item)
                combinations = next_combinations[:8]

            query_parts: list[str] = []
            for parameter in required_query:
                values = resolve_parameter(parameter, path, mapping)
                if not values:
                    values = schema_examples(parameter)
                if values:
                    query_parts.append(
                        f"{urllib.parse.quote(str(parameter.get('name')))}="
                        f"{urllib.parse.quote(values[0])}"
                    )

            for combination in combinations:
                resolved_path = path
                for name, value in combination.items():
                    resolved_path = resolved_path.replace(
                        "{" + name + "}", urllib.parse.quote(str(value), safe="")
                    )
                if "{" in resolved_path:
                    skipped += 1
                    continue

                query = ("?" + "&".join(query_parts)) if query_parts else ""
                full_path = prefix_path.rstrip("/") + resolved_path + query
                endpoint = Endpoint(
                    surface=surface,
                    method=method.upper(),
                    path=resolved_path,
                    url=base_url.rstrip("/") + full_path,
                    operation_id=str(operation.get("operationId", "")),
                    summary=str(operation.get("summary", "")),
                    template=path,
                )
                if include_writes and method in WRITE_METHODS:
                    if write_report is None:
                        warnings.append(
                            f"{surface} {method.upper()} {path}: write report missing; skipping."
                        )
                        skipped += 1
                        continue
                    endpoint = assess_write_endpoint(
                        endpoint, operation, spec, mapping, write_context,
                        fixtures, write_report,
                    )
                    if endpoint is None:
                        skipped += 1
                        continue
                endpoints.append(endpoint)
                expanded += 1

    # Deduplicate while preserving order.
    seen: set[tuple[str, str]] = set()
    unique: list[Endpoint] = []
    for endpoint in endpoints:
        key = (endpoint.method, endpoint.url)
        if key in seen:
            continue
        seen.add(key)
        unique.append(endpoint)

    if len(unique) > max_endpoints:
        warnings.append(
            f"{surface}: capped endpoint list at {max_endpoints} "
            f"(from {len(unique)}) to keep the scan bounded."
        )
        if include_writes and write_report is not None:
            dropped = unique[max_endpoints:]
            for endpoint in dropped:
                if endpoint.method not in MUTATING_METHODS:
                    continue
                record_write_skip(
                    write_report,
                    surface,
                    endpoint.method,
                    endpoint.template or endpoint.path,
                    endpoint.operation_id,
                    "dropped by maxEndpointsPerSurface cap after body generation",
                    "endpoint-cap",
                )
                for item in list(
                    ensure_write_surface(write_report, surface)["included"]
                ):
                    if (
                        item["method"] == endpoint.method
                        and item["template"] == (endpoint.template or endpoint.path)
                        and item["operationId"] == endpoint.operation_id
                    ):
                        included = ensure_write_surface(write_report, surface)
                        included["included"].remove(item)
                        included["counts"]["included"] -= 1
                        break
        unique = unique[:max_endpoints]

    return unique, {"generated": expanded, "unique": len(unique), "skipped": skipped}


# Path segments that indicate a request could change state, return a file or
# belong to an authentication flow. Matching is done on whole path segments so
# a data value such as the legal document key ``REFUND_POLICY`` is not mistaken
# for a refund action.
EXCLUDE_SEGMENTS = {
    "logout",
    "refresh-token",
    "forgot-password",
    "reset-password",
    "change-password",
    "register",
    "impersonate",
    "export",
    "exports",
    "print",
    "receipt",
    "receipts",
    "content",
    "logo",
    "download",
    "downloads",
    "upload",
    "uploads",
    "attachments",
    "attachment",
    "activate",
    "deactivate",
    "suspend",
    "publish",
    "archive",
    "reactivate",
    "retry",
    "cancel",
    "refund",
    "refunds",
    "generate",
    "send",
    "broadcast",
    "reset",
    "finalize",
    "approve",
    "reject",
    "assign",
    "transfer",
    "test",
    "verify",
    "webhook",
    "webhooks",
    "swagger",
    "swagger-ui",
    "actuator",
    "v3",
    "api-docs",
}


def filter_safe_endpoints(endpoints: list[Endpoint], warnings: list[str]) -> list[Endpoint]:
    safe: list[Endpoint] = []
    for endpoint in endpoints:
        if endpoint.method not in SAFE_METHODS:
            continue
        segments = {
            segment.lower()
            for segment in endpoint.path.split("/")
            if segment
        }
        if segments & EXCLUDE_SEGMENTS:
            continue
        safe.append(endpoint)
    return safe


def filter_scan_endpoints(
    endpoints: list[Endpoint], include_writes: bool, warnings: list[str]
) -> list[Endpoint]:
    """Keep safe GETs and, in opt-in mode, writes already vetted by policy.

    Write endpoints have already passed the action/singleton and body checks in
    :func:`assess_write_endpoint`, so they are not filtered again here.
    """
    if not include_writes:
        return filter_safe_endpoints(endpoints, warnings)

    result: list[Endpoint] = []
    for endpoint in endpoints:
        if endpoint.method in SAFE_METHODS:
            segments = {
                segment.lower()
                for segment in endpoint.path.split("/")
                if segment
            }
            if segments & EXCLUDE_SEGMENTS:
                continue
        result.append(endpoint)
    return result


# ---------------------------------------------------------------------------
# ZAP plan generation
# ---------------------------------------------------------------------------


def yaml_quote(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def build_plan(
    surface: str,
    context_url: str,
    include_regex: str,
    exclude_regexes: list[str],
    endpoints: list[Endpoint],
    session: Session | None,
    report_dir: Path,
    config: dict[str, Any],
    warnings: list[str],
) -> dict[str, Any]:
    scan_config = config["scan"]
    mode = str(scan_config.get("mode", "passive")).lower()
    include_writes = bool(scan_config.get("includeWrites", False))
    batch_size = max(1, min(40, int(scan_config.get("maxRequestsPerMinute", 45)) - 5))
    delay_seconds = 60

    headers: list[str] = []
    if session and session.token:
        headers.append(f"Authorization: Bearer {session.token}")
    if session and session.branch_id:
        headers.append(f"X-Active-Branch: {session.branch_id}")
    exemption_headers = origin_exemption_headers(config)
    for header_name, token in exemption_headers.items():
        headers.append(f"{header_name}: {token}")

    context: dict[str, Any] = {
        "name": f"{surface}-api",
        "urls": [context_url],
        "includePaths": [include_regex],
        "excludePaths": exclude_regexes,
    }
    if session and session.token:
        # Active scans must be associated with an authenticated context user.
        # The token itself is injected as a process environment variable at run
        # time so no secret is written into the saved YAML plan.
        session_parameters: dict[str, str] = {
            "Authorization": "Bearer {%env:ZAP_AUTH_HEADER_VALUE%}",
        }
        if session.branch_id:
            session_parameters["X-Active-Branch"] = session.branch_id
        for header_name in exemption_headers:
            session_parameters[header_name] = "{%env:ZAP_ORIGIN_EXEMPTION_TOKEN%}"
        context["authentication"] = {"method": "manual"}
        context["sessionManagement"] = {
            "method": "headers",
            "parameters": session_parameters,
        }
        context["users"] = [{
            "name": AF_CONTEXT_USER,
            "credentials": {
                "username": AF_CONTEXT_USER,
                "password": AF_CONTEXT_USER,
            },
        }]

    jobs: list[dict[str, Any]] = [
        {
            "type": "passiveScan-config",
            "parameters": {
                "scanOnlyInScope": True,
                "maxAlertsPerRule": 0,
            },
        }
    ]

    def add_requestor(batch: list[Endpoint], index: int, total: int) -> None:
        jobs.append({
            "type": "requestor",
            "parameters": {},
            "requests": [
                {
                    "url": endpoint.url,
                    "name": endpoint.operation_id or f"{endpoint.method} {endpoint.path}",
                    "method": endpoint.method,
                    **({"headers": list(headers) + list(endpoint.headers)}
                       if headers or endpoint.headers else {}),
                    **({"data": endpoint.body} if endpoint.body is not None else {}),
                }
                for endpoint in batch
            ],
        })
        if index < total - 1:
            jobs.append({
                "type": "delay",
                "parameters": {"time": str(delay_seconds)},
            })

    batches = [
        endpoints[index:index + batch_size]
        for index in range(0, len(endpoints), batch_size)
    ]
    for index, batch in enumerate(batches):
        add_requestor(batch, index, len(batches))
        warnings.append(
            f"{surface}: requestor batch {index + 1}/{len(batches)} has {len(batch)} "
            f"request(s); waiting {delay_seconds}s before the next batch."
        )

    jobs.append({
        "type": "passiveScan-wait",
        "parameters": {"maxDuration": 5},
    })

    if mode in {"active", "full"}:
        jobs.append({
            "type": "activeScan-config",
            "parameters": {
                "maxRuleDurationInMins": 1,
                "maxScanDurationInMins": int(scan_config.get("maxActiveScanMinutes", 15)),
                "maxAlertsPerRule": 10,
                "defaultPolicy": str(scan_config.get("activeScanPolicy", "API")),
            },
        })
        active_parameters: dict[str, Any] = {
            "context": f"{surface}-api",
            "policy": str(scan_config.get("activeScanPolicy", "API")),
            "maxRuleDurationInMins": 1,
            "maxScanDurationInMins": int(scan_config.get("maxActiveScanMinutes", 15)),
        }
        if session and session.token:
            active_parameters["user"] = AF_CONTEXT_USER
        jobs.append({
            "type": "activeScan",
            "parameters": active_parameters,
        })
        jobs.append({
            "type": "passiveScan-wait",
            "parameters": {"maxDuration": 5},
        })

    base_report = {
        "reportDir": str(report_dir),
        "reportTitle": f"School Management System - {surface.title()} API Security Report",
        "reportDescription": (
            "OWASP ZAP security assessment of the "
            f"{surface} API surface. "
            + ("Active scanning was enabled. " if mode in {"active", "full"} else
               "Passive scanning only. ")
            + ("Write requests were explicitly included."
               if include_writes else
               "Requests were limited to HTTP GET.")
        ),
    }

    for template, suffix in (
        ("risk-confidence-html", "html"),
        ("traditional-json", "json"),
        ("traditional-md", "md"),
    ):
        jobs.append({
            "type": "report",
            "parameters": {
                **base_report,
                "template": template,
                "reportFile": f"zap-{surface}-report.{suffix}",
            },
        })

    return {
        "env": {
            "contexts": [context],
            "parameters": {
                "failOnError": False,
                "failOnWarning": False,
                "continueOnFailure": True,
                "progressToStdout": True,
            },
        },
        "jobs": jobs,
    }


def write_plan_yaml(plan: dict[str, Any], path: Path) -> None:
    """Write the small subset of YAML used by the Automation Framework."""
    lines: list[str] = []

    def scalar(value: Any) -> str:
        if isinstance(value, bool):
            return "true" if value else "false"
        if isinstance(value, (int, float)):
            return str(value)
        return yaml_quote(str(value))

    lines.append("env:")
    lines.append("  contexts:")
    for context in plan["env"]["contexts"]:
        lines.append(f"    - name: {scalar(context['name'])}")
        lines.append("      urls:")
        for url in context["urls"]:
            lines.append(f"        - {scalar(url)}")
        if context.get("includePaths"):
            lines.append("      includePaths:")
            for value in context["includePaths"]:
                lines.append(f"        - {scalar(value)}")
        if context.get("excludePaths"):
            lines.append("      excludePaths:")
            for value in context["excludePaths"]:
                lines.append(f"        - {scalar(value)}")
        authentication = context.get("authentication")
        if authentication:
            lines.append("      authentication:")
            for key, value in authentication.items():
                lines.append(f"        {key}: {scalar(value)}")
        session_management = context.get("sessionManagement")
        if session_management:
            lines.append("      sessionManagement:")
            lines.append(f"        method: {scalar(session_management['method'])}")
            session_parameters = session_management.get("parameters") or {}
            if session_parameters:
                lines.append("        parameters:")
                for key, value in session_parameters.items():
                    lines.append(f"          {key}: {scalar(value)}")
        users = context.get("users") or []
        if users:
            lines.append("      users:")
            for user in users:
                lines.append(f"        - name: {scalar(user['name'])}")
                credentials = user.get("credentials") or {}
                if credentials:
                    lines.append("          credentials:")
                    for key, value in credentials.items():
                        lines.append(f"            {key}: {scalar(value)}")
    lines.append("  parameters:")
    for key, value in plan["env"]["parameters"].items():
        lines.append(f"    {key}: {scalar(value)}")

    lines.append("jobs:")
    for job in plan["jobs"]:
        lines.append(f"  - type: {scalar(job['type'])}")
        parameters = job.get("parameters") or {}
        if parameters:
            lines.append("    parameters:")
            for key, value in parameters.items():
                lines.append(f"      {key}: {scalar(value)}")
        requests = job.get("requests") or []
        if requests:
            lines.append("    requests:")
            for request in requests:
                lines.append(f"      - url: {scalar(request['url'])}")
                if request.get("name"):
                    lines.append(f"        name: {scalar(request['name'])}")
                lines.append(f"        method: {scalar(request.get('method', 'GET'))}")
                if request.get("headers"):
                    lines.append("        headers:")
                    for header in request["headers"]:
                        lines.append(f"          - {scalar(header)}")
                if request.get("data") is not None:
                    lines.append(f"        data: {scalar(request['data'])}")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# ZAP execution
# ---------------------------------------------------------------------------


def find_zap_executable(zap_path: Path) -> Path:
    candidates = [
        zap_path / "zap.bat",
        zap_path / "zap.exe",
        zap_path / "zap.sh",
    ]
    for candidate in candidates:
        if candidate.exists():
            return candidate
    raise SystemExit(f"Could not find zap.bat/zap.sh inside {zap_path}")


def find_free_port(preferred: int) -> int:
    for port in range(preferred, preferred + 50):
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as sock:
            try:
                sock.bind(("127.0.0.1", port))
            except OSError:
                continue
            return port
    raise SystemExit("Could not find a free local port for ZAP.")


def run_zap_plan(
    plan_path: Path,
    report_dir: Path,
    config: dict[str, Any],
    session: Session | None,
    log_path: Path,
) -> int:
    zap_path = Path(config["zap"]["path"])
    executable = find_zap_executable(zap_path)
    port = find_free_port(int(config["zap"].get("port", 18080)))
    zap_home = Path(config["zap"].get("homeDirectory", str(ZAP_HOME)))
    zap_home.mkdir(parents=True, exist_ok=True)

    command = [str(executable)]
    if executable.suffix.lower() in {".bat", ".cmd"}:
        command = ["cmd", "/c", str(executable)]
    command += [
        "-cmd",
        "-autorun", str(plan_path),
        "-dir", str(zap_home),
        "-host", "127.0.0.1",
        "-port", str(port),
        "-config", "api.disablekey=true",
        "-config", "start.checkForUpdates=false",
        "-config", f"ascan.delayInMs={max(0, int(60000 / max(1, int(config['scan'].get('maxRequestsPerMinute', 45)))) - 100)}",
        "-config", "ascan.threadPerHost=1",
    ]

    environment = dict(os.environ)
    if session and session.token:
        # Consumed by the AF context's header session management. Each surface
        # gets its own ZAP process, so there is no cross-surface token leakage.
        environment["ZAP_AUTH_HEADER_VALUE"] = session.token
    exemption_token = str(
        ((config.get("scan") or {}).get("originExemption") or {}).get("token") or ""
    ).strip()
    if exemption_token:
        # Used by the AF context session-management header placeholder. The
        # runner opens this only for disposable scan backends; the backend flag
        # must be closed again after the run.
        environment[ZAP_ORIGIN_EXEMPTION_ENV] = exemption_token

    timeout_seconds = int(config["zap"].get("timeoutMinutes", 45)) * 60
    started = time.time()
    with log_path.open("w", encoding="utf-8") as log:
        log.write(f"# ZAP command: {redact_text(' '.join(command))}\n")
        log.write(f"# Started: {now_utc().isoformat()}\n")
        log.flush()
        try:
            completed = subprocess.run(
                command,
                # zap.bat resolves zap-<version>.jar relative to the working
                # directory, so the process must start inside the ZAP install.
                cwd=str(executable.parent),
                env=environment,
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                text=True,
                encoding="utf-8",
                errors="replace",
                timeout=timeout_seconds,
            )
            log.write(redact_text(completed.stdout or ""))
            log.flush()
            exit_code = completed.returncode
        except subprocess.TimeoutExpired as exc:
            partial = exc.stdout or ""
            if isinstance(partial, bytes):
                partial = partial.decode("utf-8", errors="replace")
            log.write(redact_text(partial))
            log.write(f"\n# TIMEOUT after {timeout_seconds} seconds\n")
            exit_code = 124
        log.write(
            f"\n# Finished: {now_utc().isoformat()} after {time.time() - started:.1f}s\n"
        )
        log.flush()

    return exit_code


# ---------------------------------------------------------------------------
# Report summary
# ---------------------------------------------------------------------------


def load_zap_json_report(report_dir: Path, surface: str) -> dict[str, Any] | None:
    path = report_dir / f"zap-{surface}-report.json"
    if not path.exists():
        return None
    try:
        return json.loads(path.read_text(encoding="utf-8", errors="replace"))
    except Exception:
        return None


def alert_rows(report: dict[str, Any] | None) -> list[dict[str, Any]]:
    if not report:
        return []
    rows: list[dict[str, Any]] = []
    sites = report.get("site") or report.get("sites") or []
    if isinstance(sites, dict):
        sites = [sites]
    for site in sites:
        if not isinstance(site, dict):
            continue
        for alert in site.get("alerts") or []:
            if not isinstance(alert, dict):
                continue
            instances = alert.get("instances") or []
            rows.append({
                "risk": str(alert.get("riskcode", alert.get("risk", ""))),
                "confidence": str(alert.get("confidence", "")),
                "alert": alert.get("alert", alert.get("name", "")),
                "url": (instances[0].get("uri", "") if instances else ""),
                "count": len(instances) or int(alert.get("count", 1) or 1),
            })
    return rows


RISK_NAMES = {"3": "High", "2": "Medium", "1": "Low", "0": "Informational"}


def _markdown_cell(value: Any) -> str:
    """Keep free text inside a Markdown table cell."""
    return str(value if value is not None else "").replace("|", "\\|").replace("\n", " ")


def summarize_authorization_results(
    authz_results: list[dict[str, Any]],
) -> dict[str, Any]:
    """Separate executed checks from selected-but-not-run checks and skips.

    ``endpoint-selection`` records describe endpoints that were never executed;
    counting them as authorization checks is what made the Markdown totals
    disagree with the JSON. A selected check whose result is ``NOT TESTED`` is
    also kept out of the executed totals.
    """
    executed_results = {
        AUTHZ_PASS: 0,
        AUTHZ_FAIL: 0,
        AUTHZ_REVIEW: 0,
    }
    not_tested = 0
    skipped_endpoints = 0

    for item in authz_results:
        if item.get("check") == "endpoint-selection":
            skipped_endpoints += 1
            continue
        result = str(item.get("result") or AUTHZ_NOT_TESTED)
        if result == AUTHZ_NOT_TESTED:
            not_tested += 1
        else:
            executed_results[result] = executed_results.get(result, 0) + 1

    return {
        "executedChecks": sum(executed_results.values()),
        "notTestedChecks": not_tested,
        "skippedEndpoints": skipped_endpoints,
        "executedResults": executed_results,
        "notTestedResults": {AUTHZ_NOT_TESTED: not_tested},
        "skippedEndpointResults": {AUTHZ_NOT_TESTED: skipped_endpoints},
    }


def authorization_markdown_lines(
    authz_results: list[dict[str, Any]],
) -> list[str]:
    """Render the authorization section shared by summaries and migrations."""
    authz_summary = summarize_authorization_results(authz_results)
    checks = [
        item for item in authz_results
        if item.get("check") != "endpoint-selection"
    ]
    skipped_endpoints = [
        item for item in authz_results
        if item.get("check") == "endpoint-selection"
    ]

    lines = [
        "",
        "## Authorization checks",
        "",
        "| Outcome | Count |",
        "| --- | ---: |",
        f"| Executed checks | {authz_summary['executedChecks']} |",
        f"| Selected checks NOT TESTED | {authz_summary['notTestedChecks']} |",
        f"| Skipped endpoints (not executed) | {authz_summary['skippedEndpoints']} |",
        "",
        "### Executed check results",
        "",
        "| Result | Count |",
        "| --- | ---: |",
        *[
            f"| {result} | {authz_summary['executedResults'].get(result, 0)} |"
            for result in (AUTHZ_PASS, AUTHZ_FAIL, AUTHZ_REVIEW)
        ],
        "",
        "`NOT TESTED` means the check did not run; it is not a pass. "
        "Selected checks that were not executed appear in the check table "
        "below, and skipped endpoints are listed separately.",
        "",
    ]

    if checks:
        lines += [
            "| Result | Check | Direction | Identity | Method | Path | Status | Evidence | Reason |",
            "| --- | --- | --- | --- | --- | --- | ---: | --- | --- |",
        ]
        for item in checks:
            lines.append(
                "| {result} | {check} | {direction} | {identity} | {method} | "
                "`{path}` | {status} | {evidence} | {reason} |".format(
                    result=_markdown_cell(item.get("result")),
                    check=_markdown_cell(item.get("check")),
                    direction=_markdown_cell(item.get("direction")),
                    identity=_markdown_cell(item.get("identity")),
                    method=_markdown_cell(item.get("method")),
                    path=_markdown_cell(item.get("path")),
                    status=_markdown_cell(item.get("status")),
                    evidence=_markdown_cell(item.get("evidence")),
                    reason=_markdown_cell(item.get("reason")),
                )
            )

    if skipped_endpoints:
        lines += [
            "",
            "### Endpoints not tested",
            "",
            f"{len(skipped_endpoints)} endpoint(s) were skipped during endpoint "
            "selection. They are **not executed checks** and are not included "
            "in the executed-check totals above.",
            "",
            "| Result | Count |",
            "| --- | ---: |",
            f"| {AUTHZ_NOT_TESTED} | {len(skipped_endpoints)} |",
            "",
            "| Path | Reason |",
            "| --- | --- |",
        ]
        for item in skipped_endpoints:
            lines.append(
                "| `{path}` | {reason} |".format(
                    path=_markdown_cell(item.get("path")),
                    reason=_markdown_cell(item.get("reason")),
                )
            )
    return lines


def summarize_run(
    run_dir: Path,
    surfaces: list[str],
    endpoints_by_surface: dict[str, list[Endpoint]],
    sessions: list[Session],
    warnings: list[str],
    started: datetime,
    authz_results: list[dict[str, Any]] | None = None,
    mode: str = "passive",
    include_writes: bool = False,
    write_report: dict[str, Any] | None = None,
) -> dict[str, Any]:
    surface_summaries: dict[str, Any] = {}
    totals = {"High": 0, "Medium": 0, "Low": 0, "Informational": 0, "Unknown": 0}
    all_alerts: list[dict[str, Any]] = []

    for surface in surfaces:
        report = load_zap_json_report(run_dir, surface)
        rows = alert_rows(report)
        counts = {"High": 0, "Medium": 0, "Low": 0, "Informational": 0, "Unknown": 0}
        for row in rows:
            risk = RISK_NAMES.get(row["risk"], row["risk"] or "Unknown")
            if risk not in counts:
                risk = "Unknown"
            counts[risk] += int(row["count"])
            totals[risk] += int(row["count"])
            all_alerts.append({**row, "surface": surface, "riskName": risk})
        surface_summaries[surface] = {
            "requestsPlanned": len(endpoints_by_surface.get(surface, [])),
            "alerts": counts,
            "reportHtml": str(run_dir / f"zap-{surface}-report.html"),
            "reportJson": str(run_dir / f"zap-{surface}-report.json"),
        }

    top_alerts = sorted(
        all_alerts,
        key=lambda item: ({"High": 0, "Medium": 1, "Low": 2, "Informational": 3}.get(item["riskName"], 4), item["alert"]),
    )[:15]

    authz_summary = (
        summarize_authorization_results(authz_results)
        if authz_results is not None
        else None
    )

    summary = {
        "runId": run_dir.name,
        "startedAt": started.isoformat(),
        "finishedAt": now_utc().isoformat(),
        "mode": mode,
        "includeWrites": include_writes,
        "writeEndpoints": {
            "enabled": include_writes,
            "reportFile": str(run_dir / "write-endpoints.json")
            if write_report is not None else None,
            "counts": (
                {
                    "included": sum(
                        surface["counts"]["included"]
                        for surface in write_report["surfaces"].values()
                    ),
                    "skipped": sum(
                        surface["counts"]["skipped"]
                        for surface in write_report["surfaces"].values()
                    ),
                }
                if write_report is not None else None
            ),
        },
        "scope": {
            "surfaces": surfaces,
            "identities": [
                {
                    "surface": session.surface,
                    "email": mask_email(session.email),
                    "userId": session.user_id,
                    "organizationId": session.organization_id,
                    "branchId": session.branch_id,
                    "roles": session.roles,
                    "permissionCount": len(session.permissions),
                }
                for session in sessions
            ],
        },
        "totals": totals,
        "surfaces": surface_summaries,
        "topAlerts": top_alerts,
        "warnings": warnings,
        "authorizationChecks": authz_results or [],
        "authorizationSummary": authz_summary,
    }

    (run_dir / "summary.json").write_text(
        json.dumps(summary, indent=2), encoding="utf-8"
    )

    lines = [
        f"# ZAP security scan - {run_dir.name}",
        "",
        f"- Started: {summary['startedAt']}",
        f"- Finished: {summary['finishedAt']}",
        f"- Surfaces: {', '.join(surfaces)}",
        f"- Mode: {summary['mode']}",
        f"- Write requests: {'enabled (--include-writes)' if include_writes else 'disabled (GET-only)'}",
        "",
        "## Write operations",
        "",
    ]
    if write_report is not None:
        write_counts = summary["writeEndpoints"]["counts"] or {"included": 0, "skipped": 0}
        lines += [
            f"- Included: {write_counts['included']}",
            f"- Skipped: {write_counts['skipped']}",
            f"- Decisions: `{summary['writeEndpoints']['reportFile']}`",
            "",
            "Every discovered write operation is either included or listed with "
            "an explicit skip reason in `write-endpoints.json`. DELETE requests "
            "require an explicit allow-list entry.",
        ]
    else:
        lines += ["- No write-endpoint report was produced for this run."]
    lines += [
        "",
        "## Alert totals",
        "",
        "| Risk | Count |",
        "| --- | ---: |",
    ]
    for risk in ("High", "Medium", "Low", "Informational", "Unknown"):
        lines.append(f"| {risk} | {totals.get(risk, 0)} |")
    lines += ["", "## Scope", ""]
    for session in sessions:
        lines.append(
            f"- `{session.surface}`: {mask_email(session.email)} "
            f"(roles: {', '.join(session.roles) or 'none'}; "
            f"branch: {session.branch_id or 'organization-scoped'})"
        )
    lines += ["", "## Surfaces", ""]
    for surface in surfaces:
        info = surface_summaries[surface]
        lines.append(
            f"- **{surface}**: {info['requestsPlanned']} planned request(s), "
            f"High={info['alerts']['High']}, Medium={info['alerts']['Medium']}, "
            f"Low={info['alerts']['Low']}, Info={info['alerts']['Informational']}"
        )
    if top_alerts:
        lines += ["", "## Top alerts", ""]
        for alert in top_alerts:
            lines.append(
                f"- [{alert['riskName']}] {alert['alert']} "
                f"({alert['count']} instance(s)) - {alert['url']}"
            )
    if authz_results:
        lines += authorization_markdown_lines(authz_results)
    if warnings:
        lines += ["", "## Warnings", ""]
        for warning in warnings:
            lines.append(f"- {warning}")
    lines += [
        "",
        "Reports were redacted by the scan runner. Do not add real credentials "
        "or tokens to this folder.",
        "",
    ]
    (run_dir / "summary.md").write_text("\n".join(lines), encoding="utf-8")
    return summary


# ---------------------------------------------------------------------------
# Safe authorization checks (GET only)
# ---------------------------------------------------------------------------


AUTHZ_METHOD = "GET"
AUTHZ_PASS = "PASS"
AUTHZ_FAIL = "FAIL"
AUTHZ_REVIEW = "REVIEW"
AUTHZ_NOT_TESTED = "NOT TESTED"
AUTHZ_BRANCH_TEMPLATE = "/api/v1/branches/{branchId}"
# Branch metadata is school/organization-scoped reference data, not a
# branch-scoped business resource. See BranchController/OrganizationQueryService:
# BRANCH_VIEW is a SCHOOL-module permission and the response intentionally
# exposes only branch descriptors (id, name, code, address, timezone).
AUTHZ_BRANCH_METADATA_CHECK = "branch-metadata-org-scope"

# Intentionally public tenant routes. A 2xx here is expected, so treating it as
# an authorization bypass would only add noise.
AUTHZ_PUBLIC_PREFIXES = (
    "/api/v1/branding",
    "/api/v1/robots.txt",
    "/api/v1/auth/branding/logo",
)

# Representative resource families, most security-relevant first.
AUTHZ_FAMILY_PRIORITY = (
    "/api/v1/students",
    "/api/v1/staff",
    "/api/v1/grading",
    "/api/v1/finance",
    "/api/v1/fee-structures",
    "/api/v1/academics",
    "/api/v1/academic-sessions",
    "/api/v1/branches",
    "/api/v1/users",
    "/api/v1/roles",
    "/api/v1/attendance",
    "/api/v1/communication",
    "/api/v1/notifications",
    "/api/v1/library",
    "/api/v1/assets",
    "/api/v1/audit",
    "/api/v1/dashboard",
    "/api/v1/organizations",
    "/api/v1/parents",
    "/api/v1/reports",
    "/api/v1/calendar-events",
    "/api/v1/legal",
    "/api/v1/support",
)


def endpoint_family(path: str) -> str:
    """Collapse a concrete path to its resource family (``/api/v1/<family>``)."""
    segments = [segment for segment in path.split("/") if segment]
    return "/" + "/".join(segments[:3])


def _authz_family_priority(path: str) -> int:
    try:
        return AUTHZ_FAMILY_PRIORITY.index(endpoint_family(path))
    except ValueError:
        return len(AUTHZ_FAMILY_PRIORITY)


def _is_public_authz_path(path: str) -> bool:
    return any(
        path == prefix or path.startswith(prefix + "/")
        for prefix in AUTHZ_PUBLIC_PREFIXES
    )


def _is_resource_specific(endpoint: Endpoint) -> bool:
    template = endpoint.template or endpoint.path
    if "{" in template:
        return True
    # Fallback for endpoints built without a template (resolved UUID/numeric ID).
    return bool(
        re.search(
            r"/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-|/\d{4,}(?:/|$)",
            endpoint.path,
        )
    )


def select_authz_endpoints(
    endpoints: list[Endpoint], limit: int, include_all: bool = False
) -> tuple[list[Endpoint], list[dict[str, str]]]:
    """Choose representative GET collection endpoints and record every skip.

    Resource-specific routes are rejected by default: an ID that is valid in
    tenant A does not exist in tenant B, so a 404 would say nothing about tenant
    isolation. ``include_all`` is the explicit opt-in used for disposable scan
    backends; it probes every discovered endpoint and records no selection skips.
    """
    if include_all:
        return list(endpoints), []

    skipped: list[dict[str, str]] = []
    candidates: list[Endpoint] = []

    for endpoint in endpoints:
        template = endpoint.template or endpoint.path
        if endpoint.method != AUTHZ_METHOD:
            skipped.append({"path": template, "reason": "not a GET request"})
            continue
        if _is_public_authz_path(template):
            skipped.append({
                "path": template,
                "reason": "intentionally public endpoint; not an authorization boundary",
            })
            continue
        if "{" in endpoint.path:
            skipped.append({
                "path": template,
                "reason": "requires a path parameter that could not be resolved",
            })
            continue
        if _is_resource_specific(endpoint):
            skipped.append({
                "path": template,
                "reason": (
                    "requires a resource identifier that cannot be assumed to "
                    "exist in both tenants"
                ),
            })
            continue
        candidates.append(endpoint)

    candidates.sort(
        key=lambda endpoint: (
            _authz_family_priority(endpoint.path),
            len(endpoint.path),
            endpoint.path,
        )
    )

    selected: list[Endpoint] = []
    selected_families: set[str] = set()
    for endpoint in candidates:
        if len(selected) >= limit:
            break
        family = endpoint_family(endpoint.path)
        if family in selected_families:
            continue
        selected.append(endpoint)
        selected_families.add(family)
    for endpoint in candidates:
        if len(selected) >= limit:
            break
        if endpoint in selected:
            continue
        selected.append(endpoint)

    selected_ids = {id(endpoint) for endpoint in selected}
    selected_templates = {
        endpoint.template or endpoint.path for endpoint in selected
    }
    for endpoint in candidates:
        if id(endpoint) in selected_ids:
            continue
        template = endpoint.template or endpoint.path
        if template in selected_templates:
            # Another concrete expansion of the same template was exercised.
            continue
        skipped.append({
            "path": template,
            "reason": "not selected: authorization request budget reached",
        })

    # Path-parameter expansion creates many concrete URLs for one template.
    # Keep the report focused on distinct endpoint templates.
    deduplicated: list[dict[str, str]] = []
    seen: set[tuple[str, str]] = set()
    for item in skipped:
        key = (item["path"], item["reason"])
        if key in seen:
            continue
        seen.add(key)
        deduplicated.append(item)

    return selected, deduplicated


def rewrite_tenant_slug(url: str, from_slug: str, to_slug: str) -> str:
    """Rewrite ``/{from_slug}/`` to ``/{to_slug}/`` without touching the host."""
    if not from_slug or not to_slug or from_slug == to_slug:
        return ""
    parts = urllib.parse.urlsplit(url)
    prefix = f"/{from_slug}/"
    if not parts.path.startswith(prefix):
        return ""
    return urllib.parse.urlunsplit((
        parts.scheme,
        parts.netloc,
        f"/{to_slug}/" + parts.path[len(prefix):],
        parts.query,
        parts.fragment,
    ))


def authz_headers(session: Session | None) -> dict[str, str]:
    """Build headers from one session only, so a token never gets a foreign branch."""
    headers: dict[str, str] = {}
    if session is None:
        return headers
    if session.token:
        headers["Authorization"] = f"Bearer {session.token}"
    if session.branch_id:
        headers["X-Active-Branch"] = session.branch_id
    return headers


def classify_authz_status(status: int | None) -> tuple[str, str, str]:
    """Return ``(result, evidence, reason)`` for one authorization response."""
    if status is None:
        return (
            AUTHZ_FAIL,
            "error",
            "No HTTP response was received; investigate the request failure.",
        )
    if 200 <= status < 300:
        return (
            AUTHZ_REVIEW,
            "possible-bypass",
            f"Request succeeded with HTTP {status}; verify this identity is "
            "authorized for this endpoint.",
        )
    if status in {401, 403}:
        return (
            AUTHZ_PASS,
            "strong-denial",
            f"Access denied with HTTP {status} by authentication/authorization.",
        )
    if status == 404:
        return (
            AUTHZ_PASS,
            "ambiguous-404",
            "Access denied or resource hidden with HTTP 404; 404 may mean the "
            "resource does not exist rather than that isolation was enforced.",
        )
    if 500 <= status < 600:
        return (
            AUTHZ_FAIL,
            "server-error",
            f"Unexpected server error HTTP {status}; investigate before treating "
            "this control as effective.",
        )
    return (
        AUTHZ_REVIEW,
        "inconclusive",
        f"Inconclusive HTTP {status}; the response does not establish an "
        "authorization decision.",
    )


def classify_public_status(status: int | None) -> tuple[str, str, str]:
    """Classify an intentionally public endpoint without flagging a bypass."""
    if status is None:
        return (
            AUTHZ_FAIL,
            "error",
            "No HTTP response was received; investigate the request failure.",
        )
    if 200 <= status < 300:
        return (
            AUTHZ_PASS,
            "intended-public",
            f"HTTP {status}: this endpoint is intentionally public and the 2xx "
            "response is expected.",
        )
    if status in {401, 403}:
        return (
            AUTHZ_PASS,
            "stricter-than-policy",
            f"HTTP {status}: public access was denied. This exposes no data and "
            "is not an authorization bypass.",
        )
    if status == 404:
        return (
            AUTHZ_PASS,
            "ambiguous-404",
            "Public endpoint was hidden with HTTP 404; no data was exposed.",
        )
    if 500 <= status < 600:
        return (
            AUTHZ_FAIL,
            "server-error",
            f"Unexpected server error HTTP {status}; investigate before treating "
            "this control as effective.",
        )
    return (
        AUTHZ_REVIEW,
        "inconclusive",
        f"Inconclusive HTTP {status}; the response does not establish an "
        "authorization decision.",
    )


def classify_branch_metadata_status(
    status: int | None, target_name: str
) -> tuple[str, str, str]:
    """Classify a same-organization branch-metadata response.

    This endpoint is intentionally organization-scoped: ``BRANCH_VIEW`` is a
    school-level permission and the response contains only branch descriptors.
    A 2xx is therefore the documented behaviour, not a branch-isolation bypass.
    """
    if status is None:
        return (
            AUTHZ_FAIL,
            "error",
            "No HTTP response was received; investigate the request failure.",
        )
    if 200 <= status < 300:
        return (
            AUTHZ_PASS,
            "intended-organization-scope",
            f"HTTP {status}: branch metadata for {target_name} is intentionally "
            "readable across branches inside the same organization. BRANCH_VIEW "
            "is a school-level permission and the response contains only branch "
            "reference data, not student or staff records.",
        )
    if status in {401, 403}:
        return (
            AUTHZ_PASS,
            "stricter-than-policy",
            f"HTTP {status}: branch metadata access was denied. The documented "
            "organization-scope policy allows the read, but denying it exposes no "
            "data and is not a branch-isolation failure.",
        )
    if status == 404:
        return (
            AUTHZ_PASS,
            "ambiguous-404",
            "Branch metadata was hidden with HTTP 404; no data was exposed, "
            "although the branch was present during discovery.",
        )
    if 500 <= status < 600:
        return (
            AUTHZ_FAIL,
            "server-error",
            f"Unexpected server error HTTP {status}; investigate before treating "
            "this control as effective.",
        )
    return (
        AUTHZ_REVIEW,
        "inconclusive",
        f"Inconclusive HTTP {status}; the response does not establish an "
        "authorization decision.",
    )


def classify_admin_status(status: int | None) -> tuple[str, str, str]:
    """Platform-admin token on a tenant route: keep the platform boundary explicit."""
    result, evidence, reason = classify_authz_status(status)
    if status in {401, 403}:
        return (
            AUTHZ_PASS,
            evidence,
            f"Platform-admin token was rejected on a tenant route with HTTP {status}; "
            "this is the platform/tenant boundary, not a tenant permission failure.",
        )
    if status == 404:
        return (
            AUTHZ_PASS,
            evidence,
            "Platform-admin token received HTTP 404 on a tenant route; the "
            "platform/tenant boundary may be enforced, but 404 can also mean the "
            "resource is absent.",
        )
    return result, evidence, reason


def _authz_record(
    check: str,
    *,
    direction: str,
    identity: str,
    method: str,
    path: str,
    status: int | None,
    result: str,
    reason: str,
    evidence: str,
) -> dict[str, Any]:
    return {
        "check": check,
        "direction": direction,
        "identity": identity,
        "method": method,
        "path": path,
        "status": status,
        "result": result,
        "reason": reason,
        "evidence": evidence,
    }


def _authz_request(
    client: HttpClient,
    endpoint: Endpoint,
    url: str,
    session: Session | None,
    delay: float,
) -> tuple[HttpResponse | None, str]:
    """Issue exactly one probe using the endpoint's discovered HTTP method."""
    headers = authz_headers(session)
    for raw_header in endpoint.headers:
        name, separator, value = raw_header.partition(":")
        if not separator or not name.strip():
            continue
        lowered = name.strip().lower()
        # Identity headers come only from the session being probed.
        if lowered in {"authorization", "x-active-branch"}:
            continue
        headers[name.strip()] = value.strip()
    body = (
        endpoint.body.encode("utf-8")
        if endpoint.body is not None and endpoint.method in MUTATING_METHODS
        else None
    )
    try:
        response = client.request(
            endpoint.method, url, headers=headers or None, body=body
        )
        return response, ""
    except Exception as exc:  # noqa: BLE001 - one failure must not abort the run
        return None, f"Request failed before an HTTP response ({type(exc).__name__})."
    finally:
        if delay:
            time.sleep(delay)


def _authz_get(
    client: HttpClient,
    url: str,
    session: Session | None,
    delay: float,
) -> tuple[HttpResponse | None, str]:
    """Issue a GET for the branch-isolation checks."""
    endpoint = Endpoint(
        surface=session.surface if session else "anonymous",
        method=AUTHZ_METHOD,
        path=_url_path(url),
        url=url,
    )
    return _authz_request(client, endpoint, url, session, delay)


def _append_authz_response(
    results: list[dict[str, Any]],
    *,
    check: str,
    direction: str,
    identity: str,
    method: str,
    path: str,
    response: HttpResponse | None,
    error: str,
    classifier=classify_authz_status,
) -> None:
    status = response.status if response is not None else None
    result, evidence, reason = classifier(status)
    if response is None:
        reason = error or reason
    results.append(_authz_record(
        check,
        direction=direction,
        identity=identity,
        method=method,
        path=path,
        status=status,
        result=result,
        reason=reason,
        evidence=evidence,
    ))


def _branch_endpoint_urls(endpoints: list[Endpoint]) -> dict[str, str]:
    urls: dict[str, str] = {}
    for endpoint in endpoints:
        if endpoint.method != AUTHZ_METHOD:
            continue
        template = endpoint.template or ""
        if template == AUTHZ_BRANCH_TEMPLATE or (
            not template
            and re.search(r"/api/v1/branches/[0-9a-fA-F-]{36}$", endpoint.path)
        ):
            branch_id = endpoint.path.rstrip("/").rsplit("/", 1)[-1]
            if branch_id:
                urls[branch_id] = endpoint.url
    return urls


def _is_org_scoped_branch_metadata_url(url: str) -> bool:
    """Return True for the organization-scoped ``GET /branches/{id}`` surface.

    ``OrganizationQueryService.getBranchById`` filters by organization only, so
    every branch inside the tenant is readable with ``BRANCH_VIEW``. The
    branch-isolation check therefore must not treat a same-organization 2xx as a
    bypass. Cross-tenant access is still covered by the cross-tenant check.
    """
    return bool(re.search(
        r"/api/v1/branches/[0-9a-fA-F-]{36}/?$",
        _url_path(url),
    ))


def _url_path(url: str) -> str:
    return urllib.parse.urlsplit(url).path


def authz_checks(
    client: HttpClient,
    base_url: str,
    tenant_session: Session,
    tenant_endpoints: list[Endpoint],
    second_session: Session | None,
    admin_session: Session | None,
    config: dict[str, Any],
    branch_sessions: list[Session] | None = None,
    organization_branches: list[dict[str, str]] | None = None,
) -> list[dict[str, Any]]:
    """Run authorization checks and classify every outcome.

    Sampling is the default. ``scan.authzIncludeAll`` opts into probing every
    discovered endpoint, including writes and resolved resource IDs.
    """
    results: list[dict[str, Any]] = []
    scan = config.get("scan", {})
    include_all = bool(scan.get("authzIncludeAll", False))
    limit = (
        len(tenant_endpoints)
        if include_all
        else max(1, int(scan.get("authzMaxEndpoints", 12)))
    )
    admin_limit = (
        len(tenant_endpoints)
        if include_all
        else max(1, int(scan.get("authzMaxAdminEndpoints", 4)))
    )
    rate = max(1, int(scan.get("maxRequestsPerMinute", 45)))
    delay = max(0.5, 60.0 / rate)

    tenant_slug = tenant_session.tenant_slug or str(config.get("schoolSlug", ""))
    second_slug = (second_session.tenant_slug if second_session else "") or ""

    selected, skipped = select_authz_endpoints(
        tenant_endpoints, limit, include_all=include_all
    )
    for skip in skipped:
        results.append(_authz_record(
            "endpoint-selection",
            direction="n/a",
            identity="n/a",
            method=AUTHZ_METHOD,
            path=skip["path"],
            status=None,
            result=AUTHZ_NOT_TESTED,
            reason=skip["reason"],
            evidence="not-executed",
        ))

    # 1. Unauthenticated access.
    if not selected:
        results.append(_authz_record(
            "tenant-unauthenticated",
            direction=f"anonymous->{tenant_slug or 'tenant'}",
            identity="anonymous",
            method=AUTHZ_METHOD,
            path="",
            status=None,
            result=AUTHZ_NOT_TESTED,
            reason=(
                "No representative GET endpoint without a resource identifier "
                "was available; the check was not executed."
            ),
            evidence="not-executed",
        ))
    for endpoint in selected:
        is_public = _is_public_authz_path(endpoint.path)
        response, error = _authz_request(client, endpoint, endpoint.url, None, delay)
        _append_authz_response(
            results,
            check="tenant-unauthenticated",
            direction=f"anonymous->{tenant_slug or 'tenant'}",
            identity="anonymous",
            method=endpoint.method,
            path=endpoint.path,
            response=response,
            error=error,
            classifier=classify_public_status if is_public else classify_authz_status,
        )

    # 2. Bidirectional tenant isolation.
    same_tenant = bool(
        second_session
        and second_slug
        and second_slug == tenant_slug
    ) or bool(
        second_session
        and tenant_session.organization_id
        and second_session.organization_id
        and tenant_session.organization_id == second_session.organization_id
    )
    if not second_session or not second_slug:
        for direction in (
            f"{tenant_slug or 'tenant'}->second-tenant",
            f"second-tenant->{tenant_slug or 'tenant'}",
        ):
            results.append(_authz_record(
                "cross-tenant",
                direction=direction,
                identity="tenant",
                method=AUTHZ_METHOD,
                path="",
                status=None,
                result=AUTHZ_NOT_TESTED,
                reason=(
                    "secondTenant is disabled or did not authenticate; this "
                    "direction was not executed."
                ),
                evidence="not-executed",
            ))
    elif same_tenant:
        results.append(_authz_record(
            "cross-tenant",
            direction=f"{tenant_slug}->{second_slug}",
            identity="tenant",
            method=AUTHZ_METHOD,
            path="",
            status=None,
            result=AUTHZ_NOT_TESTED,
            reason=(
                "secondTenant resolves to the same tenant; cross-tenant "
                "isolation cannot be tested."
            ),
            evidence="not-executed",
        ))
    elif not selected:
        results.append(_authz_record(
            "cross-tenant",
            direction=f"{tenant_slug}->{second_slug}",
            identity="tenant",
            method=AUTHZ_METHOD,
            path="",
            status=None,
            result=AUTHZ_NOT_TESTED,
            reason="No representative GET endpoint was available.",
            evidence="not-executed",
        ))
    else:
        for endpoint in selected:
            is_public = _is_public_authz_path(endpoint.path)
            b_url = (
                endpoint.url
                if is_public
                else rewrite_tenant_slug(endpoint.url, tenant_slug, second_slug)
            )
            if not b_url:
                results.append(_authz_record(
                    "cross-tenant",
                    direction=f"{tenant_slug}->{second_slug}",
                    identity=tenant_session.surface,
                    method=endpoint.method,
                    path=endpoint.path,
                    status=None,
                    result=AUTHZ_NOT_TESTED,
                    reason=(
                        "Could not rewrite the tenant slug in the discovered "
                        "URL; this direction was not executed."
                    ),
                    evidence="not-executed",
                ))
            else:
                response, error = _authz_request(
                    client, endpoint, b_url, tenant_session, delay
                )
                _append_authz_response(
                    results,
                    check="cross-tenant",
                    direction=f"{tenant_slug}->{second_slug}",
                    identity=tenant_session.surface,
                    method=endpoint.method,
                    path=_url_path(b_url),
                    response=response,
                    error=error,
                    classifier=(
                        classify_public_status if is_public
                        else classify_authz_status
                    ),
                )

            response, error = _authz_request(
                client, endpoint, endpoint.url, second_session, delay
            )
            _append_authz_response(
                results,
                check="cross-tenant",
                direction=f"{second_slug}->{tenant_slug}",
                identity=second_session.surface,
                method=endpoint.method,
                path=endpoint.path,
                response=response,
                error=error,
                classifier=(
                    classify_public_status if is_public else classify_authz_status
                ),
            )

    # 3. Branch isolation between branches of the primary organization.
    branch_sessions = branch_sessions or []
    branches = organization_branches or []
    branch_urls = _branch_endpoint_urls(tenant_endpoints)
    branch_names = {branch["id"]: branch.get("name") or branch["id"] for branch in branches}

    if not branch_sessions:
        results.append(_authz_record(
            "branch-isolation",
            direction="n/a",
            identity="branch-scoped",
            method=AUTHZ_METHOD,
            path="",
            status=None,
            result=AUTHZ_NOT_TESTED,
            reason=(
                "No branch-scoped identity is configured. Add optional "
                "branchIdentities entries, or run with a branch-scoped tenant "
                "account, to enable this check."
            ),
            evidence="not-executed",
        ))
    elif len(branches) < 2:
        results.append(_authz_record(
            "branch-isolation",
            direction="n/a",
            identity="branch-scoped",
            method=AUTHZ_METHOD,
            path="",
            status=None,
            result=AUTHZ_NOT_TESTED,
            reason=(
                f"Only {len(branches)} branch(es) were discovered for this "
                "organization; a cross-branch target is not available."
            ),
            evidence="not-executed",
        ))
    elif len(branch_urls) < 2:
        results.append(_authz_record(
            "branch-isolation",
            direction="n/a",
            identity="branch-scoped",
            method=AUTHZ_METHOD,
            path="",
            status=None,
            result=AUTHZ_NOT_TESTED,
            reason=(
                "The discovered GET surface does not expose at least two "
                f"{AUTHZ_BRANCH_TEMPLATE} resources; the check was not executed."
            ),
            evidence="not-executed",
        ))
    else:
        for session in branch_sessions:
            own_branch = session.branch_id
            if not own_branch:
                results.append(_authz_record(
                    "branch-isolation",
                    direction="n/a",
                    identity=session.surface,
                    method=AUTHZ_METHOD,
                    path="",
                    status=None,
                    result=AUTHZ_NOT_TESTED,
                    reason=(
                        "The configured identity is organization-scoped; branch "
                        "isolation requires a branch-scoped identity."
                    ),
                    evidence="not-executed",
                ))
                continue
            if session.branch_ids and own_branch not in session.branch_ids:
                results.append(_authz_record(
                    "branch-isolation",
                    direction="n/a",
                    identity=session.surface,
                    method=AUTHZ_METHOD,
                    path="",
                    status=None,
                    result=AUTHZ_NOT_TESTED,
                    reason=(
                        "The configured branchId is not one of this identity's "
                        "branch assignments; the test was not executed."
                    ),
                    evidence="not-executed",
                ))
                continue
            if own_branch not in branch_urls:
                results.append(_authz_record(
                    "branch-isolation",
                    direction="n/a",
                    identity=session.surface,
                    method=AUTHZ_METHOD,
                    path="",
                    status=None,
                    result=AUTHZ_NOT_TESTED,
                    reason=(
                        "The identity's branch was not present in the discovered "
                        "branch resources; the test was not executed."
                    ),
                    evidence="not-executed",
                ))
                continue

            control, control_error = _authz_get(
                client, branch_urls[own_branch], session, delay
            )
            control_status = control.status if control is not None else None
            control_ok = control is not None and 200 <= control.status < 300
            if control_ok:
                control_reason = (
                    "Control request to the identity's own branch succeeded; "
                    "other-branch denials can be attributed to branch scoping."
                )
            elif control_error:
                control_reason = (
                    f"Control request to the identity's own branch failed "
                    f"({control_error}); branch isolation cannot be inferred."
                )
            else:
                control_reason = (
                    f"Control request to the identity's own branch returned HTTP "
                    f"{control_status}; branch isolation cannot be inferred."
                )
            results.append(_authz_record(
                "branch-isolation-control",
                direction=f"{own_branch}->{own_branch}",
                identity=session.surface,
                method=AUTHZ_METHOD,
                path=_url_path(branch_urls[own_branch]),
                status=control_status,
                result=AUTHZ_PASS if control_ok else AUTHZ_NOT_TESTED,
                reason=control_reason,
                evidence="control" if control_ok else "not-executed",
            ))

            # A branch the identity is already assigned to is not a cross-branch
            # target: access there is expected, so treating it as a bypass would
            # be a false positive.
            assigned_branches = set(session.branch_ids or [])
            assigned_branches.add(own_branch)
            targets = [
                branch for branch in branches
                if branch["id"] not in assigned_branches
            ]
            if not targets:
                results.append(_authz_record(
                    "branch-isolation",
                    direction=f"{own_branch}->other-branch",
                    identity=session.surface,
                    method=AUTHZ_METHOD,
                    path="",
                    status=None,
                    result=AUTHZ_NOT_TESTED,
                    reason=(
                        "Every discovered branch is already assigned to this "
                        "identity; cross-branch access is expected, so there is "
                        "no meaningful isolation test."
                    ),
                    evidence="not-executed",
                ))
                continue

            for target in targets[:3]:
                target_id = target["id"]
                target_name = branch_names.get(target_id, target_id)
                target_url = branch_urls.get(target_id)
                if not target_url:
                    results.append(_authz_record(
                        "branch-isolation",
                        direction=f"{own_branch}->{target_id}",
                        identity=session.surface,
                        method=AUTHZ_METHOD,
                        path="",
                        status=None,
                        result=AUTHZ_NOT_TESTED,
                        reason=(
                            f"No discovered GET resource for branch {target_id}; "
                            "the check was not executed."
                        ),
                        evidence="not-executed",
                    ))
                    continue

                response, error = _authz_get(client, target_url, session, delay)
                status = response.status if response is not None else None
                metadata = _is_org_scoped_branch_metadata_url(target_url)
                check = (
                    AUTHZ_BRANCH_METADATA_CHECK if metadata else "branch-isolation"
                )
                if not control_ok:
                    result = AUTHZ_NOT_TESTED
                    evidence = "not-executed"
                    reason = (
                        f"Control request to the identity's own branch did not "
                        f"return 2xx; access to branch {target_name} cannot be "
                        "attributed to branch isolation."
                    )
                elif metadata:
                    result, evidence, reason = classify_branch_metadata_status(
                        status, target_name
                    )
                    if response is None:
                        reason = error
                else:
                    result, evidence, reason = classify_authz_status(status)
                    if response is None:
                        reason = error
                    elif result == AUTHZ_PASS:
                        reason = (
                            f"Access to branch {target_name} was denied with "
                            f"HTTP {status} while the identity's own branch was "
                            "accessible."
                        )
                results.append(_authz_record(
                    check,
                    direction=f"{own_branch}->{target_id}",
                    identity=session.surface,
                    method=AUTHZ_METHOD,
                    path=_url_path(target_url),
                    status=status,
                    result=result,
                    reason=reason,
                    evidence=evidence,
                ))

    # 4. Platform-admin token on tenant routes.
    if not admin_session or not admin_session.token:
        results.append(_authz_record(
            "admin-token-on-tenant-route",
            direction=f"platform-admin->{tenant_slug or 'tenant'}",
            identity="platform-admin",
            method=AUTHZ_METHOD,
            path="",
            status=None,
            result=AUTHZ_NOT_TESTED,
            reason=(
                "Platform admin session is not available (admin login is "
                "disabled or failed); the check was not executed."
            ),
            evidence="not-executed",
        ))
    elif not selected:
        results.append(_authz_record(
            "admin-token-on-tenant-route",
            direction=f"platform-admin->{tenant_slug or 'tenant'}",
            identity="platform-admin",
            method=AUTHZ_METHOD,
            path="",
            status=None,
            result=AUTHZ_NOT_TESTED,
            reason="No representative GET endpoint was available.",
            evidence="not-executed",
        ))
    else:
        for endpoint in selected[:admin_limit]:
            is_public = _is_public_authz_path(endpoint.path)
            response, error = _authz_request(
                client, endpoint, endpoint.url, admin_session, delay
            )
            _append_authz_response(
                results,
                check="admin-token-on-tenant-route",
                direction=f"platform-admin->{tenant_slug or 'tenant'}",
                identity="platform-admin",
                method=endpoint.method,
                path=endpoint.path,
                response=response,
                error=error,
                classifier=(
                    classify_public_status if is_public else classify_admin_status
                ),
            )

    return results


# ---------------------------------------------------------------------------
# Main scan flow
# ---------------------------------------------------------------------------


def discover_only(config_path: Path | None) -> int:
    discovery = build_discovery()
    GENERATED_DIR.mkdir(parents=True, exist_ok=True)
    output = GENERATED_DIR / "discovered-identities.json"
    output.write_text(json.dumps(discovery, indent=2), encoding="utf-8")
    print_discovery(discovery)
    print()
    print(f"Wrote machine-readable inventory: {output}")
    return 0


def run_doctor(config_path: Path | None) -> int:
    """Check that the local toolchain and target are ready for a scan.

    This command never logs in, never prints a password and only sends two
    readiness probes (public config and the live OpenAPI groups).
    """
    print("ZAP scan environment check")
    print("==========================")

    problems: list[str] = []
    warnings: list[str] = []

    config = load_config(config_path)
    base_url = config["baseUrl"]
    include_writes = bool(config.get("scan", {}).get("includeWrites", False))
    mode = str(config.get("scan", {}).get("mode", "passive")).lower()

    print(f"- Python {sys.version.split()[0]} ({sys.executable})")

    zap_path = Path(config["zap"].get("path", "")).expanduser()
    try:
        executable = find_zap_executable(zap_path)
        print(f"- ZAP: {executable}")
    except SystemExit as exc:
        problems.append(str(exc))

    for label, path in (("Tenant", TENANT_BACKUP), ("Admin", ADMIN_BACKUP)):
        if path.exists():
            print(f"- {label} backup: {path.name} ({path.stat().st_size // 1024} KiB)")
        else:
            problems.append(f"{label} backup not found: {path}")

    if include_writes:
        print("- Write requests: ENABLED (--include-writes / scan.includeWrites)")
    else:
        print("- Write requests: disabled (GET-only; --mode active/full does not change this)")

    if include_writes or mode in {"active", "full"}:
        warnings.append(
            "Write/active runs require fresh school_db_backup.sql and "
            "school_admin_db_backup.sql before execution."
        )
        fixture_path = resolve_write_fixture_path(
            config.get("scan", {}).get("writeFixtures") or DEFAULT_WRITE_FIXTURES
        )
        if fixture_path.exists():
            print(f"- Write fixtures: {fixture_path}")
        else:
            warnings.append(
                f"Write fixture file not present: {fixture_path}. Write bodies will "
                "come from the live OpenAPI schemas; unsupported routes will be skipped."
            )

    if TENANT_BACKUP.exists() and ADMIN_BACKUP.exists():
        discovery = build_discovery()
        tenant_users = sum(len(org["users"]) for org in discovery["organizations"])
        print(
            f"- Discovered: {len(discovery['organizations'])} organization(s), "
            f"{tenant_users} tenant user(s), "
            f"{len(discovery['platformAdmins'])} platform admin(s)"
        )
        warnings.extend(discovery.get("warnings") or [])

    tenant = config.get("tenant", {})
    print(
        f"- Target: {base_url}"
    )
    print(
        f"- Tenant: {config.get('schoolSlug', '')} / "
        f"{mask_email(tenant.get('email', '')) or '(no e-mail)'}"
    )
    if tenant.get("password"):
        print("- Tenant password: set")
    else:
        warnings.append(
            "Tenant password is not set. Set tenant.password in zap-scan.config.json "
            "or ZAP_TENANT_PASSWORD; discover and --dry-run still work without it."
        )

    if config.get("scan", {}).get("includeAdmin"):
        admin = config.get("admin", {})
        print(f"- Admin: {mask_email(admin.get('email', '')) or '(no e-mail)'}")
        if not admin.get("password"):
            problems.append("scan.includeAdmin is true but admin.password is empty.")
    else:
        print("- Admin: disabled (enable with scan.includeAdmin or --include-admin)")

    second = config.get("secondTenant", {})
    if second.get("enabled"):
        if not all(second.get(key) for key in ("schoolSlug", "email", "password")):
            problems.append(
                "secondTenant is enabled but schoolSlug, email or password is missing."
            )
        else:
            print(
                f"- Second tenant: {second['schoolSlug']} / "
                f"{mask_email(second['email'])}"
            )
    else:
        print("- Second tenant: disabled (needed for cross-tenant authorization checks)")

    client = HttpClient(
        base_url,
        int(config["scan"].get("requestTimeoutSeconds", 30)),
        origin_exemption_headers(config),
    )
    try:
        public_config = client.get_json("/api/v1/public/config")
        recaptcha = bool((public_config or {}).get("recaptchaEnabled"))
        print(f"- Backend: reachable (reCAPTCHA {'enabled' if recaptcha else 'disabled'})")
        if recaptcha:
            warnings.append(
                "reCAPTCHA is enabled. Automated tenant/admin logins will fail unless "
                "the test account or IP is exempt."
            )
        for group in ("zap-public", "zap-tenant", "platform"):
            try:
                spec = client.get_json(f"/v3/api-docs/{group}")
                count = len((spec or {}).get("paths") or {})
                print(f"  - OpenAPI '{group}': {count} path(s)")
            except Exception as exc:
                warnings.append(f"Live OpenAPI group '{group}' is not available: {exc}")
    except Exception as exc:
        problems.append(
            f"Backend is not reachable at {base_url} ({exc}). Start the application "
            "before a live scan; discover and --dry-run still work offline."
        )

    print()
    if warnings:
        print("Warnings")
        for warning in warnings:
            print(f"- {warning}")
        print()
    if problems:
        print("Problems")
        for problem in problems:
            print(f"- {problem}")
        print()
        print("Fix the problems above, then re-run: .\\run-scan.ps1 doctor")
        return 1

    print("Ready. Next steps:")
    print("  1. .\\run-scan.ps1 discover")
    print("  2. .\\run-scan.ps1 scan --dry-run")
    print("  3. .\\run-scan.ps1 scan")
    return 0


def verify_backups_for_mutations(dry_run: bool) -> list[str]:
    """Verify the two SQL backups before any mutation-capable operation.

    Dry runs only inspect and plan, so a missing backup is a warning. Real write
    or active runs refuse to start unless both backups exist and are non-empty;
    the script never creates backups itself and never runs pg_dump.
    """
    problems: list[str] = []
    verified: list[str] = []
    for label, path in (("Tenant", TENANT_BACKUP), ("Admin", ADMIN_BACKUP)):
        if not path.exists():
            message = f"{label} backup not found: {path}"
            problems.append(message)
        elif path.stat().st_size == 0:
            message = f"{label} backup is empty: {path}"
            problems.append(message)
        else:
            verified.append(f"{label} backup verified: {path} ({path.stat().st_size} bytes)")

    if dry_run:
        warnings = [
            "Backups are required before a real write or active scan: "
            f"{TENANT_BACKUP.name} and {ADMIN_BACKUP.name}."
        ]
        warnings.extend(problems)
        return warnings

    if problems:
        raise SystemExit(
            "Refusing to start a write/active scan because the SQL backups were not "
            "verified. Create fresh backups of both databases first:\n  - "
            + "\n  - ".join(problems)
            + "\nThe scanner does not run pg_dump or modify the database itself."
        )
    return verified


def run_scan(args: argparse.Namespace, config: dict[str, Any]) -> int:
    warnings: list[str] = validate_config(config, need_auth=not args.dry_run)
    include_writes = bool(config["scan"].get("includeWrites", False))
    mode = str(config["scan"].get("mode", "passive")).lower()
    mutation_capable = include_writes or mode in {"active", "full"}

    fixtures = load_write_fixtures(config)
    warnings.extend(fixtures.warnings)
    write_report = new_write_report(include_writes, fixtures)

    warnings.extend(verify_backups_for_mutations(args.dry_run) if mutation_capable else [
        "Backups were not required because write requests and active scanning are disabled."
    ])
    if mode in {"active", "full"}:
        warnings.append(
            "Active scanning can change application state even when write requests "
            "are not included; use a disposable database."
        )
    if include_writes:
        warnings.append(
            "Write requests were explicitly enabled with --include-writes. Only "
            "allow-listed DELETE operations are sent; review write-endpoints.json."
        )
    else:
        warnings.append(
            "Write requests were not requested. --mode active/full alone does not "
            "enable POST/PUT/PATCH/DELETE; use --include-writes to opt in."
        )
    if origin_exemption_headers(config):
        warnings.append(
            "The ZAP origin-exemption token was sent. Close the backend exemption "
            "flag as soon as this run finishes; it must never stay enabled on a "
            "normal application instance."
        )

    started = now_utc()
    timestamp = run_id()
    run_dir = Path(args.report_dir) if args.report_dir else REPORTS_DIR / timestamp
    run_dir.mkdir(parents=True, exist_ok=True)
    GENERATED_DIR.mkdir(parents=True, exist_ok=True)

    base_url = config["baseUrl"]
    client = HttpClient(
        base_url,
        int(config["scan"].get("requestTimeoutSeconds", 30)),
        origin_exemption_headers(config),
    )

    if not args.dry_run:
        try:
            client.get_json("/actuator/health")
        except Exception:
            # Health may be disabled or the management port may differ; the
            # OpenAPI probe below is the authoritative readiness check.
            pass

    if not args.dry_run and recaptcha_enabled(client):
        warnings.append(
            "reCAPTCHA is enabled. Automated tenant login will fail unless the "
            "test account is exempt. Disable it locally or supply a valid test token."
        )

    sessions: list[Session] = []
    tenant_session: Session | None = None
    admin_session: Session | None = None
    second_session: Session | None = None
    branch_sessions: list[Session] = []

    if not args.dry_run:
        if config["scan"].get("includeTenant", True):
            tenant_session = login_tenant(
                client, config, str(config["schoolSlug"])
            )
            sessions.append(tenant_session)
            print(f"Tenant login OK: {describe_session(tenant_session)}")

        if config["scan"].get("includeAdmin"):
            admin_session = login_admin(client, config)
            sessions.append(admin_session)
            print(f"Admin login OK: {describe_session(admin_session)}")

        if config["secondTenant"].get("enabled"):
            second_config = {
                "tenant": {
                    "email": config["secondTenant"]["email"],
                    "password": config["secondTenant"]["password"],
                    "branchId": "",
                },
                "schoolSlug": config["secondTenant"]["schoolSlug"],
            }
            second_session = login_tenant(
                client,
                second_config,
                str(config["secondTenant"]["schoolSlug"]),
                label="second-tenant",
            )
            sessions.append(second_session)
            print(f"Second-tenant login OK: {describe_session(second_session)}")

        if config["scan"].get("authzChecks"):
            branch_sessions, branch_warnings = login_branch_identities(client, config)
            warnings.extend(branch_warnings)
            if (
                not branch_sessions
                and tenant_session
                and tenant_session.branch_ids
                and not tenant_session.organization_scoped
            ):
                # A branch-scoped tenant account can exercise branch isolation
                # without a separate branchIdentities entry. An organization-
                # scoped account must not be reused here, even if it also holds
                # an extra branch assignment.
                branch_sessions = [tenant_session]
            for branch_session in branch_sessions:
                print(f"Branch identity OK: {describe_session(branch_session)}")
    else:
        # Dry runs do not log in; use placeholders so plans can be inspected.
        if config["scan"].get("includeTenant", True):
            tenant_session = Session(
                surface="tenant",
                email=config["tenant"].get("email", "") or "dry-run@example.invalid",
                token="<DRY_RUN_TOKEN>",
                refresh_token="",
                user_id="",
                organization_id="",
                branch_id=config["tenant"].get("branchId", ""),
                roles=[],
                permissions=[],
                tenant_slug=str(config["schoolSlug"]),
            )
        if config["scan"].get("includeAdmin"):
            admin_session = Session(
                surface="admin",
                email=config["admin"].get("email", "") or "dry-run-admin@example.invalid",
                token="<DRY_RUN_ADMIN_TOKEN>",
                refresh_token="",
                user_id="",
                organization_id="",
                branch_id="",
                roles=[],
                permissions=[],
            )

    tenant_mapping, admin_mapping = sample_ids_from_backups(config)

    primary_session = tenant_session or admin_session
    write_context: dict[str, str] = {
        "baseUrl": base_url,
        "schoolSlug": str(config.get("schoolSlug", "")),
        "organizationId": str(primary_session.organization_id) if primary_session else "",
        "userId": str(primary_session.user_id) if primary_session else "",
        "email": str(primary_session.email) if primary_session else str(config["tenant"].get("email", "")),
        "branchId": (
            str(tenant_session.branch_id) if tenant_session
            else str(config["tenant"].get("branchId", ""))
        ),
    }

    surfaces: list[str] = []
    endpoints_by_surface: dict[str, list[Endpoint]] = {}
    plans: list[tuple[str, Path, Session | None]] = []

    max_endpoints = int(config["scan"].get("maxEndpointsPerSurface", 250))

    def prepare_surface(
        surface: str,
        group: str,
        fallback: Path | None,
        mapping: dict[str, list[str]],
        prefix_path: str,
    ) -> None:
        spec = load_spec(
            client, group, fallback, warnings, allow_fallback=not include_writes
        )
        if not spec:
            warnings.append(f"{surface} OpenAPI spec was unavailable; {surface} surface skipped.")
            return

        if not include_writes:
            record_disabled_writes(spec, surface, write_report)

        endpoints, stats = build_endpoints(
            spec,
            surface,
            base_url,
            prefix_path,
            mapping,
            max_endpoints,
            warnings,
            include_writes=include_writes,
            write_context=write_context,
            fixtures=fixtures,
            write_report=write_report,
        )
        endpoints = filter_scan_endpoints(endpoints, include_writes, warnings)
        endpoints_by_surface[surface] = endpoints
        surfaces.append(surface)
        methods = "GET" if not include_writes else "GET and opted-in writes"
        warnings.append(
            f"{surface}: {stats['unique']} generated, {len(endpoints)} "
            f"{methods} endpoint(s) requested."
        )

    if config["scan"].get("includePublic", True):
        prepare_surface("public", "zap-public", TOOL_DIR / "zap-public-readonly.json", tenant_mapping, "")

    if config["scan"].get("includeTenant", True):
        prepare_surface(
            "tenant", "zap-tenant", TOOL_DIR / "zap-tenant-readonly.json",
            tenant_mapping, f"/{config['schoolSlug']}",
        )

    if config["scan"].get("includeAdmin"):
        prepare_surface("admin", "platform", None, admin_mapping, "")

    if not surfaces:
        raise SystemExit("No scan surfaces were available. Is the backend running?")

    included_writes, skipped_writes = count_writes_in_report(write_report)
    if include_writes:
        warnings.append(
            f"Write mode: {included_writes} write request(s) included and "
            f"{skipped_writes} skipped; see write-endpoints.json for every decision."
        )
    write_report["warnings"] = list(warnings)
    write_report_path = run_dir / "write-endpoints.json"
    write_report_path.write_text(
        json.dumps(write_report, indent=2), encoding="utf-8"
    )

    for surface in surfaces:
        endpoints = endpoints_by_surface.get(surface, [])
        if surface == "public":
            context_url = base_url
            include_regex = re.escape(base_url.rstrip("/")) + r"/api/v1/.*"
            exclude_regexes = [
                re.escape(base_url.rstrip("/")) + r"/api/v1/admin/.*",
            ]
            session = None
        elif surface == "tenant":
            context_url = base_url.rstrip("/") + "/" + str(config["schoolSlug"])
            include_regex = re.escape(context_url) + r"/api/v1/.*"
            exclude_regexes = [
                re.escape(context_url) + r"/api/v1/admin/.*",
            ]
            session = tenant_session
        else:
            context_url = base_url
            include_regex = re.escape(base_url.rstrip("/")) + r"/api/v1/admin/.*"
            exclude_regexes = []
            session = admin_session

        plan = build_plan(
            surface,
            context_url,
            include_regex,
            exclude_regexes,
            endpoints,
            session,
            run_dir,
            config,
            warnings,
        )
        plan_path = GENERATED_DIR / f"zap-{surface}-plan-{timestamp}.yaml"
        write_plan_yaml(plan, plan_path)
        plans.append((surface, plan_path, session))
        label = "GET" if not include_writes else "GET/write"
        print(f"Prepared {surface}: {len(endpoints)} {label} request(s) -> {plan_path.name}")

    if args.dry_run:
        token_redacted = False
        for surface, plan_path, session in plans:
            if session and session.token:
                if replace_text_in_file(plan_path, session.token, "<DRY_RUN_TOKEN>"):
                    token_redacted = True
        print()
        for surface, plan_path, _ in plans:
            print(f"Dry run plan: {plan_path}")
        if token_redacted:
            print(
                "Bearer tokens were replaced with <DRY_RUN_TOKEN> in the dry-run "
                "plans; use the plans for inspection only."
            )
        print(f"Reports would be written to: {run_dir}")
        print(f"Write endpoint decisions: {write_report_path}")
        print(
            "No ZAP process was started. Only login/health probes were sent; no "
            "scan requests were issued."
        )
        return 0

    authz_results: list[dict[str, Any]] = []
    if config["scan"].get("authzChecks") and tenant_session and endpoints_by_surface.get("tenant"):
        print("Running safe authorization checks (GET only)...")
        discovered_branches = organization_branches(
            config, str(config["schoolSlug"])
        )
        authz_results = authz_checks(
            client,
            base_url,
            tenant_session,
            endpoints_by_surface["tenant"],
            second_session,
            admin_session,
            config,
            branch_sessions=branch_sessions,
            organization_branches=discovered_branches,
        )
        (run_dir / "authorization-checks.json").write_text(
            json.dumps(authz_results, indent=2), encoding="utf-8"
        )

    exit_codes: dict[str, int] = {}
    try:
        for surface, plan_path, session in plans:
            print(f"Running ZAP for {surface}...")
            log_path = run_dir / f"zap-{surface}.log"
            exit_codes[surface] = run_zap_plan(
                plan_path, run_dir, config, session, log_path
            )
            if exit_codes[surface] not in {0, 1}:
                warnings.append(
                    f"ZAP exited with code {exit_codes[surface]} for {surface}; "
                    f"see {log_path.name}."
                )
    finally:
        # Plans contain tokens; never leave them behind.
        for _, plan_path, _ in plans:
            try:
                plan_path.unlink(missing_ok=True)
            except OSError:
                pass
        # ZAP's home/session files may contain request headers. Only delete the
        # managed directory; never touch a location the user pointed us at.
        zap_home = Path(config["zap"].get("homeDirectory", str(ZAP_HOME))).expanduser()
        try:
            managed = zap_home.resolve() == ZAP_HOME.resolve()
        except OSError:
            managed = False
        if managed:
            shutil.rmtree(zap_home, ignore_errors=True)
        elif zap_home.exists():
            warnings.append(
                f"ZAP home '{zap_home}' was left in place because it is not the "
                "managed directory. Delete it manually; it may contain session data."
            )

    redact_tree(run_dir)
    summary = summarize_run(
        run_dir,
        surfaces,
        endpoints_by_surface,
        sessions,
        warnings,
        started,
        authz_results,
        str(config["scan"].get("mode", "passive")),
        include_writes,
        write_report,
    )

    print()
    print("Scan complete")
    print("=============")
    for surface in surfaces:
        info = summary["surfaces"][surface]
        print(
            f"- {surface}: {info['requestsPlanned']} request(s), "
            f"High={info['alerts']['High']}, Medium={info['alerts']['Medium']}, "
            f"Low={info['alerts']['Low']}, Info={info['alerts']['Informational']}"
        )
    print(f"Reports: {run_dir}")
    print(f"Summary: {run_dir / 'summary.md'}")
    print("Secrets were redacted from reports and logs; temporary plans were deleted.")
    return 0


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------


def parse_args(argv: list[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="OWASP ZAP scanner for the School Management System."
    )
    subparsers = parser.add_subparsers(dest="command", required=True)

    discover_parser = subparsers.add_parser(
        "discover", help="List tenants, users, roles and platform admins from the SQL backups."
    )
    discover_parser.add_argument(
        "--config", type=Path, default=DEFAULT_CONFIG,
        help="Config file used to select the tenant slug.",
    )

    doctor_parser = subparsers.add_parser(
        "doctor",
        help="Check Python, ZAP, backups, configuration and backend reachability.",
    )
    doctor_parser.add_argument(
        "--config", type=Path, default=DEFAULT_CONFIG,
        help="Config file to validate (default: zap-scan.config.json).",
    )

    scan_parser = subparsers.add_parser(
        "scan", help="Build and run ZAP plans against the running backend."
    )
    scan_parser.add_argument(
        "--config", type=Path, default=DEFAULT_CONFIG,
        help="Config file (default: zap-scan.config.json).",
    )
    scan_parser.add_argument(
        "--mode", choices=["passive", "active", "full"],
        help="Override scan.mode from the config.",
    )
    scan_parser.add_argument("--base-url", help="Override baseUrl.")
    scan_parser.add_argument("--school-slug", help="Override the tenant slug.")
    scan_parser.add_argument("--tenant-email", help="Override the tenant e-mail.")
    scan_parser.add_argument("--tenant-password", help="Override the tenant password.")
    scan_parser.add_argument("--tenant-branch-id", help="Override X-Active-Branch.")
    scan_parser.add_argument("--admin-email", help="Override the platform admin e-mail.")
    scan_parser.add_argument("--admin-password", help="Override the platform admin password.")
    scan_parser.add_argument(
        "--include-admin", action="store_true", default=None,
        help="Include the platform admin API surface.",
    )
    scan_parser.add_argument(
        "--exclude-admin", action="store_true", default=None,
        help="Exclude the platform admin API surface.",
    )
    scan_parser.add_argument(
        "--include-public", action="store_true", default=None,
        help="Include the global public API surface.",
    )
    scan_parser.add_argument(
        "--exclude-public", action="store_true", default=None,
        help="Exclude the global public API surface.",
    )
    scan_parser.add_argument(
        "--include-tenant", action="store_true", default=None,
        help="Include the tenant API surface.",
    )
    scan_parser.add_argument(
        "--exclude-tenant", action="store_true", default=None,
        help="Exclude the tenant API surface (allows an anonymous public-only scan).",
    )
    scan_parser.add_argument(
        "--authz-checks", action="store_true", default=None,
        help="Run authorization checks before the ZAP scan.",
    )
    scan_parser.add_argument(
        "--authz-include-all", action="store_true", default=None,
        help=(
            "Remove the authorization-check sampling budget and probe every "
            "discovered endpoint, including writes and resource-specific paths. "
            "Use only against a disposable scan backend."
        ),
    )
    scan_parser.add_argument(
        "--include-writes", action="store_true", default=None,
        help=(
            "Opt in to POST/PUT/PATCH/DELETE requests generated from the live "
            "OpenAPI spec. GET-only remains the default in every mode."
        ),
    )
    scan_parser.add_argument(
        "--write-fixtures", type=Path,
        help="Path to write-fixtures.json (default: zap-security-scan/write-fixtures.json).",
    )
    scan_parser.add_argument(
        "--report-dir", type=Path, help="Explicit report directory."
    )
    scan_parser.add_argument(
        "--dry-run", action="store_true",
        help="Build plans and print counts without starting ZAP or sending requests.",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv or sys.argv[1:])

    if args.command == "discover":
        config = load_config(args.config)
        return discover_only(args.config)

    if args.command == "doctor":
        return run_doctor(args.config)

    config = load_config(args.config)

    if getattr(args, "mode", None):
        config["scan"]["mode"] = args.mode
    if getattr(args, "base_url", None):
        config["baseUrl"] = args.base_url
    if getattr(args, "school_slug", None):
        config["schoolSlug"] = args.school_slug
    if getattr(args, "tenant_email", None):
        config["tenant"]["email"] = args.tenant_email
    if getattr(args, "tenant_password", None):
        config["tenant"]["password"] = args.tenant_password
    if getattr(args, "tenant_branch_id", None):
        config["tenant"]["branchId"] = args.tenant_branch_id
    if getattr(args, "admin_email", None):
        config["admin"]["email"] = args.admin_email
    if getattr(args, "admin_password", None):
        config["admin"]["password"] = args.admin_password
    if getattr(args, "include_admin", None):
        config["scan"]["includeAdmin"] = True
        config["admin"]["enabled"] = True
    if getattr(args, "exclude_admin", None):
        config["scan"]["includeAdmin"] = False
    if getattr(args, "include_public", None):
        config["scan"]["includePublic"] = True
    if getattr(args, "exclude_public", None):
        config["scan"]["includePublic"] = False
    if getattr(args, "include_tenant", None):
        config["scan"]["includeTenant"] = True
    if getattr(args, "exclude_tenant", None):
        config["scan"]["includeTenant"] = False
    if getattr(args, "authz_checks", None):
        config["scan"]["authzChecks"] = True
    if getattr(args, "authz_include_all", None):
        config["scan"]["authzIncludeAll"] = True
        config["scan"]["authzChecks"] = True
    if getattr(args, "include_writes", None):
        config["scan"]["includeWrites"] = True
    if getattr(args, "write_fixtures", None):
        config["scan"]["writeFixtures"] = str(args.write_fixtures)

    return run_scan(args, config)


if __name__ == "__main__":
    raise SystemExit(main())
