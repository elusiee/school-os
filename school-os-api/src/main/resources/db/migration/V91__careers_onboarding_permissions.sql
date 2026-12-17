-- Stage 4D: Career onboarding permissions (additive)
INSERT INTO permissions (code, name, description, module) VALUES
('CAREER_ONBOARDING_VIEW', 'View Career Onboarding', 'View onboarding handoffs and checklist progress within authorized recruitment scope', 'CAREERS'),
('CAREER_ONBOARDING_MANAGE', 'Manage Career Onboarding', 'Manage onboarding handoffs and checklist work within authorized recruitment scope', 'CAREERS'),
('CAREER_ONBOARDING_TEMPLATE_MANAGE', 'Manage Career Onboarding Templates', 'Create and manage organization onboarding templates and versions', 'CAREERS'),
('CAREER_ONBOARDING_APPROVE', 'Approve Career Onboarding', 'Waive mandatory items where permitted and perform final onboarding approval', 'CAREERS')
ON CONFLICT (code) DO NOTHING;
