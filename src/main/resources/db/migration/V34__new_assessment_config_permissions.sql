-- 1. Permissions
INSERT INTO permissions (code, name, description, module)
VALUES
    ('ASSESSMENT_CONFIG_UPDATE',
     'Update Assessment Configuration',
     'Edit an assessment configuration (name, weight, max score, sequence) while it is not locked.',
     'GRADING'),
    ('ASSESSMENT_CONFIG_LOCK',
     'Lock Assessment Configuration',
     'Confirm an assessment configuration so its definition is finalized and it becomes eligible for score entry.',
     'GRADING'),
    ('ASSESSMENT_CONFIG_UNLOCK',
     'Unlock Assessment Configuration',
     'Reopen a locked assessment configuration for editing. Sensitive: grant to a narrow set of roles only.',
     'GRADING')
    ON CONFLICT (code) DO NOTHING;

-- 2. Update + Lock: owner, administrator, principal (system roles, every organization)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p ON p.code IN ('ASSESSMENT_CONFIG_UPDATE', 'ASSESSMENT_CONFIG_LOCK')
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
    ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 3. Unlock: owner only
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p ON p.code = 'ASSESSMENT_CONFIG_UNLOCK'
WHERE r.is_system_role = TRUE
  AND r.name = 'SCHOOL_OWNER'
    ON CONFLICT (role_id, permission_id) DO NOTHING;