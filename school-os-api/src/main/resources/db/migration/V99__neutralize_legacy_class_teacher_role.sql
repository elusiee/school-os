BEGIN;

DELETE FROM role_permissions rp
USING roles r
WHERE rp.role_id = r.id
  AND r.is_system_role = TRUE
  AND r.name = 'CLASS_TEACHER';

COMMIT;
