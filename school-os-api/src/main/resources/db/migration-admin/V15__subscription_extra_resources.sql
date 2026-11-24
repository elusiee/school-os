-- Additional optional restrictions for resource-heavy tenant actions.
-- Values can be changed or removed from the platform Plan Resources page.

INSERT INTO plan_resources (code, name, type, unit, description, default_value)
VALUES ('student_bulk_import', 'Bulk student import', 'FLAG', NULL,
        'Allow uploading spreadsheets to import students in bulk.', 'true'),
       ('asset_upload', 'File uploads', 'FLAG', NULL,
        'Allow uploading files to the school media library.', 'true')
ON CONFLICT (code) DO NOTHING;

INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, r.default_value
FROM plans p CROSS JOIN plan_resources r
WHERE r.code IN ('student_bulk_import', 'asset_upload')
ON CONFLICT (plan_id, resource_id) DO NOTHING;
