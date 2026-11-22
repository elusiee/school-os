-- Plan-owned, runtime-editable subscription restrictions.
-- A restriction is a catalog row plus an optional per-plan value; removing the
-- assignment restores the catalog default. No plan schema change is needed to
-- add or remove a restriction later.

CREATE TABLE IF NOT EXISTS plan_resources (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(80) NOT NULL,
    name VARCHAR(150) NOT NULL,
    type VARCHAR(20) NOT NULL,
    unit VARCHAR(30),
    description TEXT,
    default_value VARCHAR(80),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_plan_resources_code UNIQUE (code),
    CONSTRAINT chk_plan_resources_type CHECK (type IN ('LIMIT', 'FLAG'))
);

CREATE TABLE IF NOT EXISTS plan_resource_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_id UUID NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
    resource_id UUID NOT NULL REFERENCES plan_resources(id) ON DELETE CASCADE,
    value VARCHAR(80) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_plan_resource_assignment UNIQUE (plan_id, resource_id)
);

CREATE INDEX IF NOT EXISTS idx_plan_resource_assignments_plan
    ON plan_resource_assignments (plan_id);

CREATE TABLE IF NOT EXISTS subscription_payment_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider VARCHAR(40) NOT NULL,
    provider_reference VARCHAR(200) NOT NULL,
    status VARCHAR(40) NOT NULL,
    payload JSONB,
    processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_subscription_payment_event_reference UNIQUE (provider, provider_reference)
);

CREATE INDEX IF NOT EXISTS idx_subscription_payment_events_created
    ON subscription_payment_events (created_at DESC);

-- Known enforcement points. Additional rows can be added at runtime via the
-- platform plan-resources API; enforcement code is only needed for new call sites.
INSERT INTO plan_resources (code, name, type, unit, description, default_value)
VALUES ('max_users', 'Maximum users', 'LIMIT', 'users',
        'Total school user accounts allowed for a subscribed school.', NULL),
       ('max_students', 'Maximum students', 'LIMIT', 'students',
        'Total student profiles allowed for a subscribed school.', NULL),
       ('max_branches', 'Maximum branches', 'LIMIT', 'branches',
        'Total branches allowed for a subscribed school.', NULL),
       ('storage_limit_mb', 'Storage limit', 'LIMIT', 'MB',
        'Asset storage allowance in megabytes for a subscribed school.', NULL),
       ('report_card_generation', 'Report card generation', 'FLAG', NULL,
        'Allow generation and publishing of report cards.', 'true'),
       ('report_generation', 'Report generation', 'FLAG', NULL,
        'Allow creation of report jobs.', 'true')
ON CONFLICT (code) DO NOTHING;

-- Carry existing plan quota columns forward so current plans keep their meaning.
INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, p.max_users::text
FROM plans p JOIN plan_resources r ON r.code = 'max_users'
WHERE p.max_users IS NOT NULL
ON CONFLICT (plan_id, resource_id) DO NOTHING;

INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, p.max_students::text
FROM plans p JOIN plan_resources r ON r.code = 'max_students'
WHERE p.max_students IS NOT NULL
ON CONFLICT (plan_id, resource_id) DO NOTHING;

INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, p.max_branches::text
FROM plans p JOIN plan_resources r ON r.code = 'max_branches'
WHERE p.max_branches IS NOT NULL
ON CONFLICT (plan_id, resource_id) DO NOTHING;

INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, p.storage_limit_mb::text
FROM plans p JOIN plan_resources r ON r.code = 'storage_limit_mb'
WHERE p.storage_limit_mb IS NOT NULL
ON CONFLICT (plan_id, resource_id) DO NOTHING;

INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, r.default_value
FROM plans p CROSS JOIN plan_resources r
WHERE r.code IN ('report_card_generation', 'report_generation')
ON CONFLICT (plan_id, resource_id) DO NOTHING;
