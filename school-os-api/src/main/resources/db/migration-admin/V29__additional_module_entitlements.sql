-- V29__additional_module_entitlements.sql
--
-- Adds commercial plan resource flags for remaining optional school modules
-- so platform administrators can enable or disable them per plan or via
-- per-organisation entitlement overrides from the platform admin frontend.
--
-- Defaults to 'true' on existing plans so existing active schools keep current
-- access until a platform administrator explicitly restricts a plan or org.
--
-- Additive only. Does not alter any existing plan resource or subscription row.

BEGIN;

INSERT INTO plan_resources (code, name, type, unit, description, default_value)
VALUES
    (
        'recruitment',
        'Recruitment & careers',
        'FLAG',
        NULL,
        'Publish school vacancies, review applications, schedule interviews, manage offers and handle onboarding handoffs.',
        'true'
    ),
    (
        'question_bank',
        'Question bank',
        'FLAG',
        NULL,
        'Create, review, approve, import and organize reusable assessment questions, topics and difficulty levels.',
        'true'
    ),
    (
        'curriculum',
        'Curriculum & scheme of work',
        'FLAG',
        NULL,
        'Manage published schemes of work and track teaching progress across class sections.',
        'true'
    ),
    (
        'cbt_assessments',
        'CBT & assessment devices',
        'FLAG',
        NULL,
        'Manage computer-based test devices, kiosk enrollment, exam operations, paper templates and CBT results.',
        'true'
    ),
    (
        'student_id_cards',
        'Student ID cards',
        'FLAG',
        NULL,
        'Configure, issue, print and scan QR-based student identity cards.',
        'true'
    )
ON CONFLICT (code) DO NOTHING;

INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, 'true'
FROM plans p
CROSS JOIN plan_resources r
WHERE r.code IN (
    'recruitment',
    'question_bank',
    'curriculum',
    'cbt_assessments',
    'student_id_cards'
)
ON CONFLICT (plan_id, resource_id) DO NOTHING;

COMMIT;
