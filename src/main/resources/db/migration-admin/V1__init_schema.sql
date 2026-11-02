-- ============================================================
-- PLATFORM / ADMIN DATABASE
-- V1__init_schema.sql
-- ============================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;


-- ============================================================
-- PLATFORM ADMINS
-- ============================================================

CREATE TABLE platform_admins (
                                 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                 email VARCHAR(255) NOT NULL,
                                 password_hash VARCHAR(255) NOT NULL,

                                 first_name VARCHAR(100) NOT NULL,
                                 last_name VARCHAR(100) NOT NULL,

                                 status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',

                                 last_login_at TIMESTAMPTZ,

                                 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                 updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                 CONSTRAINT uk_platform_admins_email
                                     UNIQUE (email),

                                 CONSTRAINT chk_platform_admin_status
                                     CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DISABLED'))
);


-- ============================================================
-- PLATFORM ROLES
-- ============================================================

CREATE TABLE platform_roles (
                                id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                name VARCHAR(100) NOT NULL,
                                code VARCHAR(100) NOT NULL,
                                description TEXT,

                                is_system_role BOOLEAN NOT NULL DEFAULT FALSE,

                                created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                CONSTRAINT uk_platform_roles_code
                                    UNIQUE (code)
);


-- ============================================================
-- PLATFORM PERMISSIONS
-- ============================================================

CREATE TABLE platform_permissions (
                                      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                      code VARCHAR(150) NOT NULL,
                                      description TEXT,

                                      created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                      CONSTRAINT uk_platform_permissions_code
                                          UNIQUE (code)
);


-- ============================================================
-- PLATFORM ROLE ↔ PERMISSION
-- ============================================================

CREATE TABLE platform_role_permissions (
                                           role_id UUID NOT NULL,
                                           permission_id UUID NOT NULL,

                                           PRIMARY KEY (role_id, permission_id),

                                           CONSTRAINT fk_platform_role_permissions_role
                                               FOREIGN KEY (role_id)
                                                   REFERENCES platform_roles(id)
                                                   ON DELETE CASCADE,

                                           CONSTRAINT fk_platform_role_permissions_permission
                                               FOREIGN KEY (permission_id)
                                                   REFERENCES platform_permissions(id)
                                                   ON DELETE CASCADE
);


-- ============================================================
-- PLATFORM ADMIN ↔ ROLE
-- ============================================================

CREATE TABLE platform_admin_roles (
                                      admin_id UUID NOT NULL,
                                      role_id UUID NOT NULL,

                                      PRIMARY KEY (admin_id, role_id),

                                      CONSTRAINT fk_platform_admin_roles_admin
                                          FOREIGN KEY (admin_id)
                                              REFERENCES platform_admins(id)
                                              ON DELETE CASCADE,

                                      CONSTRAINT fk_platform_admin_roles_role
                                          FOREIGN KEY (role_id)
                                              REFERENCES platform_roles(id)
                                              ON DELETE CASCADE
);


-- ============================================================
-- SUBSCRIPTION PLANS
-- ============================================================

CREATE TABLE plans (
                       id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                       name VARCHAR(100) NOT NULL,
                       code VARCHAR(100) NOT NULL,
                       description TEXT,

                       price NUMERIC(15, 2) NOT NULL DEFAULT 0,
                       currency VARCHAR(10) NOT NULL DEFAULT 'NGN',

                       billing_interval VARCHAR(30) NOT NULL DEFAULT 'MONTHLY',

                       max_users INTEGER,
                       max_branches INTEGER,
                       max_students INTEGER,

                       storage_limit_mb BIGINT,

                       ai_credits INTEGER,

                       is_active BOOLEAN NOT NULL DEFAULT TRUE,
                       is_public BOOLEAN NOT NULL DEFAULT TRUE,

                       created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                       updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                       CONSTRAINT uk_plans_code
                           UNIQUE (code),

                       CONSTRAINT chk_plan_price
                           CHECK (price >= 0),

                       CONSTRAINT chk_plan_billing_interval
                           CHECK (
                               billing_interval IN (
                                                    'MONTHLY',
                                                    'YEARLY',
                                                    'LIFETIME',
                                                    'CUSTOM'
                                   )
                               )
);


-- ============================================================
-- SUBSCRIPTIONS
-- ============================================================

CREATE TABLE subscriptions (
                               id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                               organization_id UUID NOT NULL,
                               plan_id UUID NOT NULL,

                               status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',

                               start_date TIMESTAMPTZ NOT NULL,
                               end_date TIMESTAMPTZ,

                               auto_renew BOOLEAN NOT NULL DEFAULT TRUE,

                               external_subscription_id VARCHAR(255),

                               created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                               CONSTRAINT fk_subscriptions_plan
                                   FOREIGN KEY (plan_id)
                                       REFERENCES plans(id),

                               CONSTRAINT chk_subscription_status
                                   CHECK (
                                       status IN (
                                                  'TRIAL',
                                                  'ACTIVE',
                                                  'PAST_DUE',
                                                  'SUSPENDED',
                                                  'CANCELLED',
                                                  'EXPIRED'
                                           )
                                       ),

                               CONSTRAINT chk_subscription_dates
                                   CHECK (
                                       end_date IS NULL
                                           OR end_date >= start_date
                                       )
);

CREATE INDEX idx_subscriptions_organization
    ON subscriptions (organization_id);

CREATE INDEX idx_subscriptions_status
    ON subscriptions (status);

CREATE INDEX idx_subscriptions_plan
    ON subscriptions (plan_id);


-- ============================================================
-- PAYMENTS
-- ============================================================

CREATE TABLE payments (
                          id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                          organization_id UUID NOT NULL,

                          subscription_id UUID,

                          amount NUMERIC(15, 2) NOT NULL,
                          currency VARCHAR(10) NOT NULL DEFAULT 'NGN',

                          status VARCHAR(30) NOT NULL DEFAULT 'PENDING',

                          provider VARCHAR(50),
                          provider_reference VARCHAR(255),

                          payment_method VARCHAR(50),

                          paid_at TIMESTAMPTZ,

                          metadata JSONB,

                          created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                          updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                          CONSTRAINT fk_payments_subscription
                              FOREIGN KEY (subscription_id)
                                  REFERENCES subscriptions(id)
                                  ON DELETE SET NULL,

                          CONSTRAINT chk_payment_amount
                              CHECK (amount >= 0),

                          CONSTRAINT chk_payment_status
                              CHECK (
                                  status IN (
                                             'PENDING',
                                             'SUCCESS',
                                             'FAILED',
                                             'CANCELLED',
                                             'REFUNDED'
                                      )
                                  )
);

CREATE INDEX idx_payments_organization
    ON payments (organization_id);

CREATE INDEX idx_payments_subscription
    ON payments (subscription_id);

CREATE INDEX idx_payments_status
    ON payments (status);

CREATE INDEX idx_payments_provider_reference
    ON payments (provider_reference);


-- ============================================================
-- FEATURE FLAGS
-- ============================================================

CREATE TABLE feature_flags (
                               id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                               feature_key VARCHAR(150) NOT NULL,
                               description TEXT,

                               enabled BOOLEAN NOT NULL DEFAULT FALSE,

                               rollout_percentage INTEGER NOT NULL DEFAULT 100,

                               created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                               CONSTRAINT uk_feature_flags_key
                                   UNIQUE (feature_key),

                               CONSTRAINT chk_feature_rollout_percentage
                                   CHECK (
                                       rollout_percentage BETWEEN 0 AND 100
                                       )
);


-- ============================================================
-- PLATFORM AUDIT LOGS
-- ============================================================

CREATE TABLE platform_audit_logs (
                                     id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                     admin_id UUID,

                                     organization_id UUID,
                                     target_user_id UUID,

                                     action VARCHAR(150) NOT NULL,

                                     resource_type VARCHAR(100),
                                     resource_id UUID,

                                     description TEXT,

                                     ip_address INET,
                                     user_agent TEXT,

                                     success BOOLEAN NOT NULL DEFAULT TRUE,

                                     metadata JSONB,

                                     created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                     CONSTRAINT fk_platform_audit_admin
                                         FOREIGN KEY (admin_id)
                                             REFERENCES platform_admins(id)
                                             ON DELETE SET NULL
);

CREATE INDEX idx_platform_audit_admin
    ON platform_audit_logs (admin_id);

CREATE INDEX idx_platform_audit_organization
    ON platform_audit_logs (organization_id);

CREATE INDEX idx_platform_audit_target_user
    ON platform_audit_logs (target_user_id);

CREATE INDEX idx_platform_audit_action
    ON platform_audit_logs (action);

CREATE INDEX idx_platform_audit_created_at
    ON platform_audit_logs (created_at);


-- ============================================================
-- PLATFORM JOBS
-- ============================================================

CREATE TABLE platform_jobs (
                               id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                               job_type VARCHAR(100) NOT NULL,

                               status VARCHAR(30) NOT NULL DEFAULT 'PENDING',

                               organization_id UUID,

                               attempts INTEGER NOT NULL DEFAULT 0,

                               max_attempts INTEGER NOT NULL DEFAULT 3,

                               payload JSONB,

                               error_message TEXT,

                               started_at TIMESTAMPTZ,
                               completed_at TIMESTAMPTZ,

                               created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                               CONSTRAINT chk_platform_job_status
                                   CHECK (
                                       status IN (
                                                  'PENDING',
                                                  'RUNNING',
                                                  'COMPLETED',
                                                  'FAILED',
                                                  'CANCELLED',
                                                  'DEAD_LETTER'
                                           )
                                       )
);

CREATE INDEX idx_platform_jobs_status
    ON platform_jobs (status);

CREATE INDEX idx_platform_jobs_organization
    ON platform_jobs (organization_id);

CREATE INDEX idx_platform_jobs_created_at
    ON platform_jobs (created_at);


-- ============================================================
-- PLATFORM SETTINGS
-- ============================================================

CREATE TABLE platform_settings (
                                   setting_key VARCHAR(150) PRIMARY KEY,

                                   setting_value TEXT,

                                   description TEXT,

                                   is_sensitive BOOLEAN NOT NULL DEFAULT FALSE,

                                   updated_by UUID,

                                   created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                   updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                   CONSTRAINT fk_platform_settings_updated_by
                                       FOREIGN KEY (updated_by)
                                           REFERENCES platform_admins(id)
                                           ON DELETE SET NULL
);


-- ============================================================
-- DEFAULT PLATFORM PERMISSIONS
-- ============================================================

INSERT INTO platform_permissions (code, description)
VALUES
    ('DASHBOARD_VIEW', 'View platform dashboard'),

    ('ORGANIZATION_VIEW', 'View organizations'),
    ('ORGANIZATION_MANAGE', 'Manage organizations'),
    ('ORGANIZATION_SUSPEND', 'Suspend organizations'),

    ('USER_VIEW', 'View school users'),
    ('USER_MANAGE', 'Manage school users'),

    ('PLAN_VIEW', 'View subscription plans'),
    ('PLAN_MANAGE', 'Manage subscription plans'),

    ('SUBSCRIPTION_VIEW', 'View subscriptions'),
    ('SUBSCRIPTION_MANAGE', 'Manage subscriptions'),

    ('PAYMENT_VIEW', 'View payments'),
    ('PAYMENT_MANAGE', 'Manage payments'),

    ('USAGE_VIEW', 'View platform usage'),

    ('JOB_VIEW', 'View platform jobs'),
    ('JOB_MANAGE', 'Manage platform jobs'),

    ('AUDIT_LOG_VIEW', 'View audit logs'),

    ('FEATURE_FLAG_VIEW', 'View feature flags'),
    ('FEATURE_FLAG_MANAGE', 'Manage feature flags'),

    ('ADMIN_VIEW', 'View platform administrators'),
    ('ADMIN_MANAGE', 'Manage platform administrators'),

    ('SYSTEM_VIEW', 'View system information'),

    ('IMPERSONATION_USE', 'Impersonate school users')
ON CONFLICT (code) DO NOTHING;


-- ============================================================
-- DEFAULT SUPER ADMIN ROLE
-- ============================================================

INSERT INTO platform_roles (
    name,
    code,
    description,
    is_system_role
)
VALUES (
           'Super Administrator',
           'SUPER_ADMIN',
           'Full platform administration access',
           TRUE
       )
ON CONFLICT (code) DO NOTHING;


-- ============================================================
-- GRANT ALL PERMISSIONS TO SUPER ADMIN
-- ============================================================

INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT
    r.id,
    p.id
FROM platform_roles r
         CROSS JOIN platform_permissions p
WHERE r.code = 'SUPER_ADMIN'
ON CONFLICT DO NOTHING;