-- Remove FORM_VIEW from PARENT role (keep FORM_SUBMIT only).
DELETE FROM role_permissions rp
USING roles r, permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND r.name = 'PARENT'
  AND p.code = 'FORM_VIEW';
