-- V58: make the parent portal relationship-scoped instead of a branch-scoped staff role.
--
-- PARENT_VIEW means "a staff user may administer parent records". It is not the entitlement
-- for a parent to see their own children. This migration introduces a dedicated portal
-- permission, removes broad school-wide permissions from the PARENT role, and promotes
-- parent portal assignments to organization scope so a parent's children can attend
-- different branches of the same school.

INSERT INTO permissions (code, name, description, module)
VALUES (
    'PARENT_PORTAL_VIEW',
    'View Parent Portal',
    'Access the parent portal and only the children linked to this account.',
    'PARENTS'
)
ON CONFLICT (code) DO NOTHING;

-- Every seeded PARENT role receives the portal entitlement. Custom roles that deliberately
-- include the permission are also valid parent portal identities.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'PARENT_PORTAL_VIEW'
WHERE r.name = 'PARENT'
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- Academic sessions and terms are reference data. Parents need the session catalogue so
-- their term pickers can default to the current session and active term; it exposes no
-- student records and is still evaluated through the parent's organization-wide assignment.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'ACADEMIC_SESSION_VIEW'
WHERE r.name = 'PARENT'
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- These are staff/reporting capabilities. A parent may still view their child's results,
-- attendance, bills and receipts through relationship-scoped endpoints.
DELETE FROM role_permissions rp
USING roles r, permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND r.name = 'PARENT'
  AND p.code IN ('DASHBOARD_VIEW', 'STUDENT_VIEW', 'PARENT_VIEW', 'RESULT_EXPORT');

-- Drop redundant branch assignments when the same relationship role is already assigned
-- at organization level.
DELETE FROM user_role_assignments branch_assignment
USING user_role_assignments org_assignment
WHERE branch_assignment.scope_type = 'BRANCH'
  AND org_assignment.scope_type = 'ORGANIZATION'
  AND branch_assignment.user_id = org_assignment.user_id
  AND branch_assignment.role_id = org_assignment.role_id
  AND branch_assignment.organization_id = org_assignment.organization_id
  AND EXISTS (
      SELECT 1
      FROM role_permissions rp
      JOIN permissions p ON p.id = rp.permission_id
      WHERE rp.role_id = branch_assignment.role_id
        AND p.code = 'PARENT_PORTAL_VIEW'
  );

-- A parent can be linked to children in several branches, so retain only one assignment
-- per user/role before promoting it to organization scope.
WITH ranked_assignments AS (
    SELECT ura.id,
           ROW_NUMBER() OVER (
               PARTITION BY ura.user_id, ura.role_id, ura.organization_id
               ORDER BY ura.created_at, ura.id
           ) AS row_number
    FROM user_role_assignments ura
    WHERE ura.scope_type = 'BRANCH'
      AND EXISTS (
          SELECT 1
          FROM role_permissions rp
          JOIN permissions p ON p.id = rp.permission_id
          WHERE rp.role_id = ura.role_id
            AND p.code = 'PARENT_PORTAL_VIEW'
      )
)
DELETE FROM user_role_assignments ura
USING ranked_assignments ranked
WHERE ura.id = ranked.id
  AND ranked.row_number > 1;

UPDATE user_role_assignments ura
SET scope_type = 'ORGANIZATION',
    branch_id = NULL
WHERE ura.scope_type = 'BRANCH'
  AND EXISTS (
      SELECT 1
      FROM role_permissions rp
      JOIN permissions p ON p.id = rp.permission_id
      WHERE rp.role_id = ura.role_id
        AND p.code = 'PARENT_PORTAL_VIEW'
  );
