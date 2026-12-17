-- Stage 4B: Evaluation permissions (additive)
INSERT INTO permissions (code, name, description, module) VALUES
('CAREER_EVALUATION_TEMPLATE_MANAGE', 'Manage Career Evaluation Templates', 'Create and manage interview scorecard templates and versions', 'CAREERS'),
('CAREER_EVALUATION_VIEW', 'View Career Evaluations', 'View submitted interview evaluations and summaries within authorized scope', 'CAREERS'),
('CAREER_EVALUATION_SUBMIT', 'Submit Career Evaluations', 'Submit interview evaluations when assigned and permitted', 'CAREERS')
ON CONFLICT (code) DO NOTHING;
