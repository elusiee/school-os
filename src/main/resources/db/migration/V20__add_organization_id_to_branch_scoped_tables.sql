-- V21: make every branch-scoped table carry its own organization_id (school).
-- Safe for an existing single-school database: adds the column, backfills it
-- from the row's branch, then locks it down. If any row cannot be backfilled
-- (or its branch belongs to a different org), this migration fails loudly
-- instead of leaving bad data behind.

-- A branch's (id, organization_id) pair must be unique so child tables can
-- reference both together. This guarantees row.organization_id always equals
-- the organization of row.branch_id.
ALTER TABLE branches
    ADD CONSTRAINT uq_branches_id_org UNIQUE (id, organization_id);

-- student_profiles
ALTER TABLE student_profiles ADD COLUMN organization_id UUID;

UPDATE student_profiles x
   SET organization_id = b.organization_id
  FROM branches b
 WHERE b.id = x.branch_id;

ALTER TABLE student_profiles ALTER COLUMN organization_id SET NOT NULL;

ALTER TABLE student_profiles
    ADD CONSTRAINT fk_student_profiles_branch_org
    FOREIGN KEY (branch_id, organization_id)
    REFERENCES branches (id, organization_id);

CREATE INDEX idx_student_profiles_org ON student_profiles (organization_id);

-- class_sections
ALTER TABLE class_sections ADD COLUMN organization_id UUID;

UPDATE class_sections x
   SET organization_id = b.organization_id
  FROM branches b
 WHERE b.id = x.branch_id;

ALTER TABLE class_sections ALTER COLUMN organization_id SET NOT NULL;

ALTER TABLE class_sections
    ADD CONSTRAINT fk_class_sections_branch_org
    FOREIGN KEY (branch_id, organization_id)
    REFERENCES branches (id, organization_id);

CREATE INDEX idx_class_sections_org ON class_sections (organization_id);

-- assessment_configs
ALTER TABLE assessment_configs ADD COLUMN organization_id UUID;

UPDATE assessment_configs x
   SET organization_id = b.organization_id
  FROM branches b
 WHERE b.id = x.branch_id;

ALTER TABLE assessment_configs ALTER COLUMN organization_id SET NOT NULL;

ALTER TABLE assessment_configs
    ADD CONSTRAINT fk_assessment_configs_branch_org
    FOREIGN KEY (branch_id, organization_id)
    REFERENCES branches (id, organization_id);

CREATE INDEX idx_assessment_configs_org ON assessment_configs (organization_id);

-- transactions
ALTER TABLE transactions ADD COLUMN organization_id UUID;

UPDATE transactions x
   SET organization_id = b.organization_id
  FROM branches b
 WHERE b.id = x.branch_id;

ALTER TABLE transactions ALTER COLUMN organization_id SET NOT NULL;

ALTER TABLE transactions
    ADD CONSTRAINT fk_transactions_branch_org
    FOREIGN KEY (branch_id, organization_id)
    REFERENCES branches (id, organization_id);

CREATE INDEX idx_transactions_org ON transactions (organization_id);

-- user_branch_roles
ALTER TABLE user_branch_roles ADD COLUMN organization_id UUID;

UPDATE user_branch_roles x
   SET organization_id = b.organization_id
  FROM branches b
 WHERE b.id = x.branch_id;

ALTER TABLE user_branch_roles ALTER COLUMN organization_id SET NOT NULL;

ALTER TABLE user_branch_roles
    ADD CONSTRAINT fk_user_branch_roles_branch_org
    FOREIGN KEY (branch_id, organization_id)
    REFERENCES branches (id, organization_id);

CREATE INDEX idx_user_branch_roles_org ON user_branch_roles (organization_id);

-- fee_structures already has organization_id (V11), but it defaulted every new
-- row to the seed school. Remove the default and tie it to the branch's org.
ALTER TABLE fee_structures ALTER COLUMN organization_id DROP DEFAULT;

ALTER TABLE fee_structures
    ADD CONSTRAINT fk_fee_structures_branch_org
    FOREIGN KEY (branch_id, organization_id)
    REFERENCES branches (id, organization_id);
