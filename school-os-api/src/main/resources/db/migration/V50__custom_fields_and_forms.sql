-- =====================================================================
-- Custom fields and dynamic forms: school-defined fields on user registration and
-- student onboarding (JSONB columns), plus standalone forms and their submissions.
-- Everything is strictly per organization.
-- (The installer gives this file the next free Flyway version number.)
-- =====================================================================

-- 1. Permissions -----------------------------------------------------
INSERT INTO permissions (code, name, description, module)
VALUES
    ('FORM_VIEW',              'View Forms',
     'View form definitions, including the custom fields of user registration and student onboarding.', 'FORMS'),
    ('FORM_CREATE',            'Create Forms',
     'Create standalone forms such as surveys and event forms.', 'FORMS'),
    ('FORM_UPDATE',            'Update Forms',
     'Edit forms and manage their fields, including the custom fields of user registration and student onboarding.', 'FORMS'),
    ('FORM_DELETE',            'Archive Forms',
     'Archive standalone forms.', 'FORMS'),
    ('FORM_PUBLISH',           'Publish Forms',
     'Publish, close and reopen standalone forms.', 'FORMS'),
    ('FORM_SUBMIT',            'Submit Forms',
     'Fill in and submit published forms.', 'FORMS'),
    ('FORM_SUBMISSION_VIEW',   'View Form Submissions',
     'Read the responses submitted to forms.', 'FORMS'),
    ('FORM_SUBMISSION_EXPORT', 'Export Form Submissions',
     'Download form responses as a spreadsheet.', 'FORMS'),
    ('FORM_SENSITIVE_VIEW',    'View Sensitive Form Fields',
     'See the values of fields marked sensitive, in submissions and on user and student records.', 'FORMS')
ON CONFLICT (code) DO NOTHING;

-- Default: owner, administrator and principal system roles only (least privilege).
-- Schools can grant the rest to other roles from the role editor.
-- Schools registered later get these through SCHOOL_OWNER (it receives every permission at registration).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p
              ON p.code IN ('FORM_VIEW', 'FORM_CREATE', 'FORM_UPDATE', 'FORM_DELETE', 'FORM_PUBLISH',
                            'FORM_SUBMIT', 'FORM_SUBMISSION_VIEW', 'FORM_SUBMISSION_EXPORT',
                            'FORM_SENSITIVE_VIEW')
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 2. Forms -------------------------------------------------------------
-- purpose USER_REGISTRATION / STUDENT_ONBOARDING: the one built-in form per school that describes the
-- custom fields stored in users.custom_fields / student_profiles.custom_fields.
-- purpose STANDALONE: any number of surveys, event forms and so on.
CREATE TABLE custom_forms (
    id                         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id            UUID          NOT NULL,
    purpose                    VARCHAR(30)   NOT NULL,
    slug                       VARCHAR(100)  NOT NULL,
    title                      VARCHAR(200)  NOT NULL,
    description                VARCHAR(1000) NULL,
    status                     VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    schema_version             INTEGER       NOT NULL DEFAULT 1,
    allow_multiple_submissions BOOLEAN       NOT NULL DEFAULT TRUE,
    opens_at                   TIMESTAMPTZ   NULL,
    closes_at                  TIMESTAMPTZ   NULL,
    created_by                 UUID          NULL,
    created_at                 TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                 TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_custom_forms_org     FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    CONSTRAINT fk_custom_forms_creator FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    -- target of the composite foreign keys below: children can only point at a form of the SAME school
    CONSTRAINT uq_custom_forms_org_id   UNIQUE (organization_id, id),
    CONSTRAINT uq_custom_forms_org_slug UNIQUE (organization_id, slug),
    CONSTRAINT chk_custom_forms_purpose CHECK (purpose IN ('USER_REGISTRATION', 'STUDENT_ONBOARDING', 'STANDALONE')),
    CONSTRAINT chk_custom_forms_status  CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'ARCHIVED')),
    CONSTRAINT chk_custom_forms_title   CHECK (length(btrim(title)) > 0),
    CONSTRAINT chk_custom_forms_window  CHECK (opens_at IS NULL OR closes_at IS NULL OR closes_at > opens_at)
);

-- at most one built-in form of each kind per school
CREATE UNIQUE INDEX uq_custom_forms_built_in
    ON custom_forms (organization_id, purpose)
    WHERE purpose <> 'STANDALONE';

CREATE INDEX idx_custom_forms_org_purpose_status
    ON custom_forms (organization_id, purpose, status);

-- 3. Fields ------------------------------------------------------------
-- field_key and field_type never change after creation; fields are deactivated, never deleted,
-- so stored values and submissions always stay interpretable.
CREATE TABLE custom_form_fields (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL,
    form_id         UUID         NOT NULL,
    field_key       VARCHAR(64)  NOT NULL,
    label           VARCHAR(200) NOT NULL,
    help_text       VARCHAR(500) NULL,
    field_type      VARCHAR(20)  NOT NULL,
    is_required     BOOLEAN      NOT NULL DEFAULT FALSE,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    is_sensitive    BOOLEAN      NOT NULL DEFAULT FALSE,
    sort_order      INTEGER      NOT NULL DEFAULT 0,
    min_length      INTEGER      NULL,
    max_length      INTEGER      NULL,
    min_value       NUMERIC(24, 6) NULL,
    max_value       NUMERIC(24, 6) NULL,
    pattern         VARCHAR(200) NULL,
    options         JSONB        NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_custom_form_fields_form
        FOREIGN KEY (organization_id, form_id) REFERENCES custom_forms (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_custom_form_fields_key UNIQUE (form_id, field_key),
    CONSTRAINT chk_custom_form_fields_key  CHECK (field_key ~ '^[a-z][a-z0-9_]{0,63}$'),
    CONSTRAINT chk_custom_form_fields_type CHECK (field_type IN
        ('TEXT', 'TEXTAREA', 'NUMBER', 'DATE', 'BOOLEAN', 'SELECT', 'MULTI_SELECT', 'EMAIL', 'PHONE', 'URL')),
    CONSTRAINT chk_custom_form_fields_label CHECK (length(btrim(label)) > 0),
    CONSTRAINT chk_custom_form_fields_lengths CHECK (
        (min_length IS NULL OR min_length >= 0)
        AND (max_length IS NULL OR max_length >= 1)
        AND (min_length IS NULL OR max_length IS NULL OR min_length <= max_length)),
    CONSTRAINT chk_custom_form_fields_values CHECK (
        min_value IS NULL OR max_value IS NULL OR min_value <= max_value),
    CONSTRAINT chk_custom_form_fields_options CHECK (options IS NULL OR jsonb_typeof(options) = 'array')
);

CREATE INDEX idx_custom_form_fields_form
    ON custom_form_fields (organization_id, form_id, sort_order);

-- 4. Submissions ---------------------------------------------------------
CREATE TABLE custom_form_submissions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID        NOT NULL,
    form_id             UUID        NOT NULL,
    form_schema_version INTEGER     NOT NULL,
    branch_id           UUID        NULL,
    submitted_by        UUID        NULL,
    answers             JSONB       NOT NULL DEFAULT '{}'::jsonb,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_custom_form_submissions_form
        FOREIGN KEY (organization_id, form_id) REFERENCES custom_forms (organization_id, id) ON DELETE CASCADE,
    -- branch must belong to the same school (branch_id may be NULL: the check is then skipped)
    CONSTRAINT fk_custom_form_submissions_branch
        FOREIGN KEY (branch_id, organization_id) REFERENCES branches (id, organization_id),
    CONSTRAINT fk_custom_form_submissions_user
        FOREIGN KEY (submitted_by) REFERENCES users (id) ON DELETE SET NULL,
    -- the database itself refuses oversized or non-object answers
    CONSTRAINT chk_custom_form_submissions_answers CHECK (
        jsonb_typeof(answers) = 'object' AND octet_length(answers::text) <= 16384)
);

CREATE INDEX idx_custom_form_submissions_form
    ON custom_form_submissions (organization_id, form_id, created_at DESC);

CREATE INDEX idx_custom_form_submissions_branch
    ON custom_form_submissions (organization_id, form_id, branch_id, created_at DESC);

CREATE INDEX idx_custom_form_submissions_submitter
    ON custom_form_submissions (organization_id, form_id, submitted_by)
    WHERE submitted_by IS NOT NULL;

-- 5. Custom attributes on the records the built-in forms extend --------------
ALTER TABLE users
    ADD COLUMN custom_fields JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE users
    ADD CONSTRAINT chk_users_custom_fields CHECK (
        jsonb_typeof(custom_fields) = 'object' AND octet_length(custom_fields::text) <= 16384);

ALTER TABLE student_profiles
    ADD COLUMN custom_fields JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE student_profiles
    ADD CONSTRAINT chk_student_profiles_custom_fields CHECK (
        jsonb_typeof(custom_fields) = 'object' AND octet_length(custom_fields::text) <= 16384);
