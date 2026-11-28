-- School OS has no student portal, and class transfers remain under
-- student_records. Remove catalogue entries that have no implementation.
-- Fresh databases apply V18 then this migration; existing databases simply
-- lose rows that were never enforced.

DELETE FROM plan_resource_assignments
WHERE resource_id IN (
    SELECT id FROM plan_resources
    WHERE code IN ('student_enrollment', 'student_portal')
);

DELETE FROM plan_resources
WHERE code IN ('student_enrollment', 'student_portal');
