-- Stage 3 hardening: explicit school-wide recruitment permission (no automatic role grants)
INSERT INTO permissions (code, name, description, module) VALUES
('CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES', 'Manage School-wide Careers Recruitment', 'Manage whole-school (no-branch) vacancies and applications across branches; required in addition to base recruitment permissions for school-wide recruitment actions', 'CAREERS')
ON CONFLICT (code) DO NOTHING;
