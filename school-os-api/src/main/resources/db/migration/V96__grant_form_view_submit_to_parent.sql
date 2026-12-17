-- Grant form viewing/submission permissions to the PARENT role (all organizations).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('FORM_VIEW', 'FORM_SUBMIT')
WHERE r.name = 'PARENT'
ON CONFLICT (role_id, permission_id) DO NOTHING;
