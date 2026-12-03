-- Gate & Student Safety is a plan-controlled feature, independent of RBAC.
INSERT INTO plan_resources (code, name, type, unit, description, default_value)
VALUES (
    'gate',
    'Gate and student safety',
    'FLAG',
    NULL,
    'Manage student gate movements and child pickup safety.',
    'true'
)
ON CONFLICT (code) DO NOTHING;

-- Match V18: new feature flags are enabled for existing plans and remain editable
-- in the platform plan-resource administration UI.
INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, COALESCE(r.default_value, 'true')
FROM plans p
CROSS JOIN plan_resources r
WHERE r.code = 'gate'
ON CONFLICT (plan_id, resource_id) DO NOTHING;
