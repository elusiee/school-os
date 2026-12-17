BEGIN;

CREATE TEMPORARY TABLE teacher_permission_profile (
    code VARCHAR(100) PRIMARY KEY
) ON COMMIT DROP;

INSERT INTO teacher_permission_profile (code) VALUES
    ('DASHBOARD_VIEW'),
    ('ACADEMIC_SESSION_VIEW'),
    ('TERM_VIEW'),
    ('CLASS_VIEW'),
    ('CLASS_SECTION_VIEW'),
    ('SUBJECT_VIEW'),
    ('STUDENT_VIEW'),
    ('ATTENDANCE_VIEW'),
    ('ATTENDANCE_MARK'),
    ('ATTENDANCE_UPDATE'),
    ('ASSESSMENT_VIEW'),
    ('ASSESSMENT_SCHEDULE_VIEW'),
    ('SCORE_VIEW'),
    ('SCORE_CREATE'),
    ('SCORE_UPDATE'),
    ('SCORE_SUBMIT'),
    ('ASSIGNMENT_VIEW'),
    ('ASSIGNMENT_CREATE'),
    ('ASSIGNMENT_UPDATE'),
    ('ASSIGNMENT_PUBLISH'),
    ('ASSIGNMENT_TRACK'),
    ('ASSIGNMENT_SCORE'),
    ('TIMETABLE_VIEW'),
    ('ANNOUNCEMENT_VIEW'),
    ('MESSAGE_VIEW'),
    ('MESSAGE_SEND'),
    ('NOTIFICATION_VIEW'),
    ('RESULT_VIEW'),
    ('ASSET_UPLOAD'),
    ('ASSET_VIEW');

DELETE FROM role_permissions rp
USING roles r, permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND r.is_system_role = TRUE
  AND r.name = 'TEACHER'
  AND NOT EXISTS (
      SELECT 1
      FROM teacher_permission_profile profile
      WHERE profile.code = p.code
  );

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN teacher_permission_profile profile ON TRUE
JOIN permissions p ON p.code = profile.code
WHERE r.is_system_role = TRUE
  AND r.name = 'TEACHER'
ON CONFLICT DO NOTHING;

COMMIT;
