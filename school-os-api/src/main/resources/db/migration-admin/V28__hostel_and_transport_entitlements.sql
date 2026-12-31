-- V28__hostel_and_transport_entitlements.sql
--
-- Adds commercial plan resource flags for Hostel Management and Transportation
-- Management. Both default to 'false' on existing plans (ADR-01 / D1): platform
-- administrators explicitly enable each module per plan or via per-organisation
-- entitlement overrides.
--
-- Additive only. Does not alter any existing plan resource or subscription row.

BEGIN;

INSERT INTO plan_resources (code, name, type, unit, description, default_value)
VALUES
    (
        'hostel',
        'Hostel management',
        'FLAG',
        NULL,
        'Manage hostel facilities, boarding allocations, residential roll calls, leave/exeat, meals, welfare and maintenance.',
        'false'
    ),
    (
        'transportation',
        'Transportation management',
        'FLAG',
        NULL,
        'Manage fleet, contracted providers, driver/attendant accounts, routes, allocations, trips, QR boarding verification and GPS tracking.',
        'false'
    )
ON CONFLICT (code) DO NOTHING;

INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, 'false'
FROM plans p
CROSS JOIN plan_resources r
WHERE r.code IN ('hostel', 'transportation')
ON CONFLICT (plan_id, resource_id) DO NOTHING;

COMMIT;
