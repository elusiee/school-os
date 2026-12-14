-- V72__form_public_access.sql
--
-- Public access for standalone forms (org-scoped forms, per-branch public toggle).
-- Adds a per-branch visibility flag and a dedicated permission for managing it.

ALTER TABLE schedule_public_settings
    ADD COLUMN public_forms_enabled BOOLEAN NOT NULL DEFAULT FALSE;

INSERT INTO permissions (code, name, description, module)
VALUES
    ('FORM_MANAGE_PUBLIC_ACCESS', 'Manage Public Form Access', 'Turn public form visibility on or off for the active branch.', 'FORM')
ON CONFLICT (code) DO NOTHING;

-- Same leadership roles that manage timetable/assessment public access.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p ON p.code = 'FORM_MANAGE_PUBLIC_ACCESS'
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL', 'VICE_PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;
