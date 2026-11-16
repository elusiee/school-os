-- 1. Permissions
INSERT INTO permissions (code, name, description, module)
VALUES
    ('GRADE_SCALE_VIEW',
     'View Grade Scales',
     'View the organization grade scales used to map scores to grade labels.',
     'GRADING'),
    ('GRADE_SCALE_MANAGE',
     'Manage Grade Scales',
     'Create, update, and delete grade scales for the organization.',
     'GRADING')
    ON CONFLICT (code) DO NOTHING;


-- 2. View + Manage: owner, administrator, principal
-- (system roles, every organization)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p
              ON p.code IN ('GRADE_SCALE_VIEW', 'GRADE_SCALE_MANAGE')
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
    ON CONFLICT (role_id, permission_id) DO NOTHING;