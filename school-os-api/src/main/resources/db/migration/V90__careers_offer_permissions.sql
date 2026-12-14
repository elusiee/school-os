-- Stage 4C: Career offer permissions (additive)
INSERT INTO permissions (code, name, description, module) VALUES
('CAREER_OFFER_VIEW', 'View Career Offers', 'View employment offers within authorized recruitment scope', 'CAREERS'),
('CAREER_OFFER_MANAGE', 'Manage Career Offers', 'Create, edit drafts, send, and revoke employment offers', 'CAREERS')
ON CONFLICT (code) DO NOTHING;
