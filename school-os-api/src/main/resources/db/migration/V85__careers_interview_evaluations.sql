
-- V86__careers_interview_evaluations.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from the December 12, 2026 schema export
-- and the CareerInterviewEvaluation and
-- CareerInterviewEvaluationScore entities.
-- Original Flyway checksum: -1992165271
-- Expected prerequisite: V85 evaluation templates and V81 interviews.

CREATE TABLE career_interview_evaluation (
    id UUID NOT NULL,
    interview_id UUID NOT NULL,
    application_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    branch_id UUID,
    template_id UUID NOT NULL,
    template_version_id UUID NOT NULL,
    assessor_user_id UUID NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    overall_comment TEXT,
    overall_score_computed NUMERIC(10,4),
    overall_score_method VARCHAR(30),
    submitted_at TIMESTAMP WITH TIME ZONE,
    submitted_by UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

    CONSTRAINT career_interview_evaluation_pkey
        PRIMARY KEY (id),

    CONSTRAINT uq_career_interview_eval_assessor
        UNIQUE (interview_id, assessor_user_id),

    CONSTRAINT career_interview_evaluation_interview_id_fkey
        FOREIGN KEY (interview_id)
        REFERENCES career_interview(id)
        ON DELETE CASCADE,

    CONSTRAINT career_interview_evaluation_application_id_fkey
        FOREIGN KEY (application_id)
        REFERENCES career_application(id)
        ON DELETE CASCADE,

    CONSTRAINT career_interview_evaluation_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE,

    CONSTRAINT career_interview_evaluation_branch_id_fkey
        FOREIGN KEY (branch_id)
        REFERENCES branches(id)
        ON DELETE SET NULL,

    CONSTRAINT career_interview_evaluation_template_id_fkey
        FOREIGN KEY (template_id)
        REFERENCES career_evaluation_template(id)
        ON DELETE RESTRICT,

    CONSTRAINT career_interview_evaluation_template_version_id_fkey
        FOREIGN KEY (template_version_id)
        REFERENCES career_evaluation_template_version(id)
        ON DELETE RESTRICT,

    CONSTRAINT career_interview_evaluation_assessor_user_id_fkey
        FOREIGN KEY (assessor_user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT career_interview_evaluation_submitted_by_fkey
        FOREIGN KEY (submitted_by)
        REFERENCES users(id)
        ON DELETE SET NULL
);

CREATE INDEX idx_career_interview_eval_application
    ON career_interview_evaluation(application_id);

CREATE INDEX idx_career_interview_eval_assessor
    ON career_interview_evaluation(assessor_user_id);

CREATE INDEX idx_career_interview_eval_interview
    ON career_interview_evaluation(interview_id);

CREATE INDEX idx_career_interview_eval_org_branch
    ON career_interview_evaluation(organization_id, branch_id);


CREATE TABLE career_interview_evaluation_score (
    id UUID NOT NULL,
    evaluation_id UUID NOT NULL,
    criterion_id UUID NOT NULL,
    score NUMERIC(10,4) NOT NULL,
    comment TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

    CONSTRAINT career_interview_evaluation_score_pkey
        PRIMARY KEY (id),

    CONSTRAINT uq_career_eval_score
        UNIQUE (evaluation_id, criterion_id),

    CONSTRAINT career_interview_evaluation_score_evaluation_id_fkey
        FOREIGN KEY (evaluation_id)
        REFERENCES career_interview_evaluation(id)
        ON DELETE CASCADE,

    CONSTRAINT career_interview_evaluation_score_criterion_id_fkey
        FOREIGN KEY (criterion_id)
        REFERENCES career_evaluation_criterion(id)
        ON DELETE RESTRICT
);

CREATE INDEX idx_career_eval_score_eval
    ON career_interview_evaluation_score(evaluation_id);
