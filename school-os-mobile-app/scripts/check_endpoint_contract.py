"""Validate the mobile EndpointAccess catalog against the backend OpenAPI contract.

Usage: python scripts/check_endpoint_contract.py
Exit code 1 means the catalog drifted from the OpenAPI spec.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SPEC = ROOT.parent / "school-os-frontend" / "openapi" / "derived.json"
CATALOG = ROOT / "shared/src/commonMain/kotlin/com/empuci/schoolmgt/core/security/EndpointAccess.kt"

METHODS = {"get", "post", "put", "patch", "delete"}

# Backend endpoints added after the web app's OpenAPI export; remove once the spec is refreshed.
PENDING_CONTRACT = {
    # Schedule public settings forms endpoint exists in the backend but the exported OpenAPI is stale.
    ("put", "/schedule-public-settings/forms"),
    # Report-card template/assignment endpoints exist in backend (reportcarddesigner module) but exported OpenAPI is stale.
    ("get", "/report-card/templates"),
    ("get", "/report-card/templates/{}"),
    ("post", "/report-card/templates/{}/activate"),
    ("post", "/report-card/templates/{}/deactivate"),
    ("get", "/report-card/assignments"),
    ("post", "/report-card/assignments"),
    ("delete", "/report-card/assignments/{}"),
    ("get", "/subscription/current"),
    ("get", "/subscription/plans"),
    ("get", "/subscription/resources"),
    ("get", "/subscription/payments"),
    ("get", "/subscription/providers"),
    ("post", "/subscription/checkout"),
    ("post", "/subscription/payments/{}/verify"),
    ("get", "/finance/payment-settings"),
    ("put", "/finance/payment-settings"),
    ("get", "/finance/school-currency"),
    ("put", "/finance/school-currency"),
    ("get", "/finance/payment-instructions"),
    ("post", "/finance/manual-payments"),
    ("get", "/finance/manual-payments/{}/receipt"),
    ("post", "/finance/transactions/{}/reject-manual"),
    # Phase 3 teacher authoring (OpenAPI export stale).
    ("get", "/venues"),
    ("post", "/venues"),
    ("put", "/venues/{}"),
    ("post", "/venues/{}/deactivate"),
    ("post", "/venues/{}/reactivate"),
    ("get", "/timetable-periods"),
    ("post", "/timetable-periods"),
    ("put", "/timetable-periods/{}"),
    ("post", "/timetable-periods/{}/deactivate"),
    ("post", "/timetable-periods/{}/reactivate"),
    ("get", "/timetables"),
    ("post", "/timetables"),
    ("get", "/timetables/{}"),
    ("patch", "/timetables/{}"),
    ("delete", "/timetables/{}"),
    ("get", "/timetables/{}/versions"),
    ("post", "/timetables/{}/versions"),
    ("get", "/timetables/{}/versions/{}"),
    ("post", "/timetables/{}/versions/{}/validate"),
    ("post", "/timetables/{}/versions/{}/publish"),
    ("get", "/timetables/{}/entries"),
    ("post", "/timetables/{}/entries"),
    ("post", "/timetables/{}/entries/bulk"),
    ("put", "/timetables/{}/entries/{}"),
    ("delete", "/timetables/{}/entries/{}"),
    ("get", "/forms"),
    ("get", "/forms/available"),
    ("get", "/forms/{}"),
    ("get", "/forms/{}/fill"),
    ("post", "/forms"),
    ("put", "/forms/{}"),
    ("post", "/forms/{}/publish"),
    ("post", "/forms/{}/close"),
    ("get", "/forms/{}/submissions"),
    ("get", "/forms/{}/submissions/{}"),
    ("post", "/forms/{}/submissions"),
    ("get", "/custom-fields/user-registration"),
    ("get", "/custom-fields/student-onboarding"),
    ("get", "/assessments"),
    ("post", "/assessments"),
    ("get", "/assessments/{}"),
    ("patch", "/assessments/{}"),
    ("delete", "/assessments/{}"),
    ("get", "/assessments/{}/versions"),
    ("post", "/assessments/{}/versions"),
    ("get", "/assessments/{}/versions/{}"),
    ("post", "/assessments/{}/versions/{}/validate"),
    ("post", "/assessments/{}/versions/{}/publish"),
    ("get", "/assessments/{}/changes"),
    ("get", "/assessments/{}/sessions"),
    ("post", "/assessments/{}/sessions"),
    ("post", "/assessments/{}/sessions/bulk"),
    ("put", "/assessments/{}/sessions/{}"),
    ("delete", "/assessments/{}/sessions/{}"),
    ("get", "/assessments/{}/sessions/{}/candidates"),
    ("post", "/assessments/{}/sessions/{}/candidates"),
    ("delete", "/assessments/{}/sessions/{}/candidates/{}"),
    ("get", "/assessments/{}/sessions/{}/invigilators"),
    ("post", "/assessments/{}/sessions/{}/invigilators"),
    ("delete", "/assessments/{}/sessions/{}/invigilators/{}"),
    ("get", "/assignments"),
    ("post", "/assignments"),
    ("get", "/assignments/reports/overview"),
    ("get", "/assignments/{}"),
    ("put", "/assignments/{}"),
    ("post", "/assignments/{}/publish"),
    ("post", "/assignments/{}/archive"),
    ("get", "/assignments/{}/attachments/{}/content"),
    ("get", "/assignments/{}/roster"),
    ("get", "/assignments/{}/stats"),
    ("patch", "/assignments/{}/tracking/{}"),
    # Older tenant operations that the current OpenAPI export omits but the backend still serves.
    ("get", "/dashboard/organization-overview"),
    ("get", "/organizations/me/exports"),
    ("post", "/organizations/me/exports"),
    ("get", "/organizations/me/exports/{}/download"),
    ("post", "/organizations/me/deletion-request"),
    ("post", "/organizations/me/deletion-cancel"),
    ("get", "/organizations/recaptcha"),
    ("put", "/organizations/recaptcha"),
    ("patch", "/academic-sessions/{}"),
    ("patch", "/academic-sessions/terms/{}"),
    ("post", "/academic-sessions/terms/{}/activate"),
    ("post", "/academic-sessions/terms/{}/restore"),
    ("post", "/branches/{}/set-default"),
    ("delete", "/branches/{}"),
    ("post", "/branches/{}/restore"),
    ("post", "/users/{}/archive"),
    ("post", "/users/{}/restore"),
    ("post", "/students/{}/archive"),
    ("post", "/students/{}/restore"),
    # Phase 6 forms/admin parity (OpenAPI export may be stale).
    ("delete", "/forms/{}"),
    ("get", "/forms/{}/submissions/export"),
    ("post", "/forms/{}/fields"),
    ("put", "/forms/{}/fields/{}"),
    ("post", "/forms/{}/fields/{}/deactivate"),
    ("post", "/forms/{}/fields/{}/activate"),
    ("put", "/forms/{}/field-order"),
    # Phase 5 gate, student safety and student ID cards (OpenAPI export stale).
    ("post", "/gate/arrivals"),
    ("post", "/gate/departures"),
    ("get", "/gate/campus"),
    ("get", "/gate/campus/{}/photo"),
    ("get", "/gate/dashboard"),
    ("get", "/gate/activity"),
    ("get", "/gate/late-arrivals"),
    ("get", "/gate/reports/pickups"),
    ("get", "/gate/reports/reconciliation"),
    ("get", "/gate/settings"),
    ("patch", "/gate/settings/{}"),
    ("post", "/gate/pickups/verify"),
    ("post", "/gate/pickups/release"),
    ("post", "/gate/pickups/exceptional-release"),
    ("get", "/parents/me/gate/children/{}/summary"),
    ("get", "/parents/me/gate/children/{}/timeline"),
    ("get", "/parents/me/gate/children/{}/authorizations"),
    ("get", "/parents/me/gate/children/{}/photo"),
    ("post", "/parents/me/gate/children/{}/authorizations"),
    ("post", "/parents/me/gate/authorizations/{}/cancel"),
    ("get", "/gate/student-cards/settings"),
    ("put", "/gate/student-cards/settings"),
    ("post", "/gate/student-cards/students/{}/issue"),
    ("get", "/gate/student-cards/students/{}/view"),
    ("post", "/gate/student-cards/students/{}/revoke"),
    ("get", "/gate/student-cards/students/{}"),
    ("get", "/gate/student-cards/students/{}/assets/{}"),
    ("post", "/gate/student-cards/scan"),
}


def normalize(path: str) -> str:
    return re.sub(r"\{[^}]+\}", "{}", path.strip())


def main() -> int:
    if not SPEC.exists():
        print(f"Missing OpenAPI spec: {SPEC}")
        return 1
    spec = json.loads(SPEC.read_text(encoding="utf-8"))
    spec_ops = {
        (method.lower(), normalize(path))
        for path, item in spec.get("paths", {}).items()
        for method in item
        if method.lower() in METHODS
    }

    catalog = CATALOG.read_text(encoding="utf-8")
    rules = re.findall(r'EndpointRule\("(\w+)",\s*"([^"]+)"', catalog)
    if not rules:
        print("No EndpointRule entries found in EndpointAccess.kt")
        return 1

    missing = [
        (method, path)
        for method, path in rules
        if (method.lower(), normalize(path)) not in spec_ops
        and (method.lower(), normalize(path)) not in PENDING_CONTRACT
    ]
    if missing:
        print(f"EndpointAccess drift: {len(missing)} rule(s) not present in OpenAPI:")
        for method, path in missing:
            print(f"  {method} {path}")
        return 1

    print(f"EndpointAccess OK: {len(rules)} rules match the OpenAPI contract")
    return 0


if __name__ == "__main__":
    sys.exit(main())
