
-- V85__careers_evaluation_templates.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from the December 12, 2026 schema export
-- and the CareerEvaluationTemplate, CareerEvaluationTemplateVersion,
-- and CareerEvaluationCriterion entities.
-- Original Flyway checksum: -929462607
-- Expected prerequisite: V81 career_interview table.

CREATE TABLE career_evaluation_template (
                                            id UUID NOT NULL,
                                            organization_id UUID NOT NULL,
                                            branch_id UUID,
                                            name VARCHAR(255) NOT NULL,
                                            description TEXT,
                                            status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
                                            created_by UUID,
                                            updated_by UUID,
                                            created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
                                            updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

                                            CONSTRAINT career_evaluation_template_pkey
                                                PRIMARY KEY (id),

                                            CONSTRAINT career_evaluation_template_organization_id_fkey
                                                FOREIGN KEY (organization_id)
                                                    REFERENCES organizations(id)
                                                    ON DELETE CASCADE,

                                            CONSTRAINT career_evaluation_template_branch_id_fkey
                                                FOREIGN KEY (branch_id)
                                                    REFERENCES branches(id)
                                                    ON DELETE SET NULL,

                                            CONSTRAINT career_evaluation_template_created_by_fkey
                                                FOREIGN KEY (created_by)
                                                    REFERENCES users(id)
                                                    ON DELETE SET NULL,

                                            CONSTRAINT career_evaluation_template_updated_by_fkey
                                                FOREIGN KEY (updated_by)
                                                    REFERENCES users(id)
                                                    ON DELETE SET NULL
);

CREATE INDEX idx_career_eval_template_org
    ON career_evaluation_template(organization_id);

CREATE INDEX idx_career_eval_template_org_status
    ON career_evaluation_template(organization_id, status);


CREATE TABLE career_evaluation_template_version (
                                                    id UUID NOT NULL,
                                                    template_id UUID NOT NULL,
                                                    version_number INTEGER NOT NULL,
                                                    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
                                                    scoring_scale_min INTEGER NOT NULL,
                                                    scoring_scale_max INTEGER NOT NULL,
                                                    locked_at TIMESTAMP WITH TIME ZONE,
                                                    locked_by UUID,
                                                    published_at TIMESTAMP WITH TIME ZONE,
                                                    published_by UUID,
                                                    created_by UUID,
                                                    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
                                                    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

                                                    CONSTRAINT career_evaluation_template_version_pkey
                                                        PRIMARY KEY (id),

                                                    CONSTRAINT uq_career_eval_template_version
                                                        UNIQUE (template_id, version_number),

                                                    CONSTRAINT chk_career_eval_scale
                                                        CHECK (scoring_scale_min < scoring_scale_max),

                                                    CONSTRAINT career_evaluation_template_version_template_id_fkey
                                                        FOREIGN KEY (template_id)
                                                            REFERENCES career_evaluation_template(id)
                                                            ON DELETE CASCADE,

                                                    CONSTRAINT career_evaluation_template_version_created_by_fkey
                                                        FOREIGN KEY (created_by)
                                                            REFERENCES users(id)
                                                            ON DELETE SET NULL,

                                                    CONSTRAINT career_evaluation_template_version_locked_by_fkey
                                                        FOREIGN KEY (locked_by)
                                                            REFERENCES users(id)
                                                            ON DELETE SET NULL,

                                                    CONSTRAINT career_evaluation_template_version_published_by_fkey
                                                        FOREIGN KEY (published_by)
                                                            REFERENCES users(id)
                                                            ON DELETE SET NULL
);

CREATE INDEX idx_career_eval_template_version_template
    ON career_evaluation_template_version(template_id);


CREATE TABLE career_evaluation_criterion (
                                             id UUID NOT NULL,
                                             template_version_id UUID NOT NULL,
                                             label VARCHAR(500) NOT NULL,
                                             description TEXT,
                                             display_order INTEGER NOT NULL,
                                             required BOOLEAN NOT NULL DEFAULT TRUE,
                                             weight NUMERIC(7,4),
                                             created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
                                             updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

                                             CONSTRAINT career_evaluation_criterion_pkey
                                                 PRIMARY KEY (id),

                                             CONSTRAINT uq_career_eval_criterion_order
                                                 UNIQUE (template_version_id, display_order),

                                             CONSTRAINT career_evaluation_criterion_template_version_id_fkey
                                                 FOREIGN KEY (template_version_id)
                                                     REFERENCES career_evaluation_template_version(id)
                                                     ON DELETE CASCADE
);

CREATE INDEX idx_career_eval_criterion_version
    ON career_evaluation_criterion(template_version_id);


ALTER TABLE career_interview
    ADD COLUMN evaluation_template_version_id UUID;

ALTER TABLE career_interview
    ADD CONSTRAINT career_interview_evaluation_template_version_id_fkey1
        FOREIGN KEY (evaluation_template_version_id)
            REFERENCES career_evaluation_template_version(id)
            ON DELETE SET NULL;
