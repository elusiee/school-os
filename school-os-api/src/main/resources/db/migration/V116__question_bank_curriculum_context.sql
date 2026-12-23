-- Additive curriculum context for newly authored question versions.
-- Legacy topic associations and existing immutable assessment snapshots are unchanged.
ALTER TABLE question_bank_versions
    ADD COLUMN academic_session_id UUID,
    ADD COLUMN term_id UUID,
    ADD COLUMN curriculum_scheme_revision_id UUID,
    ADD COLUMN curriculum_week_id UUID,
    ADD COLUMN curriculum_item_id UUID,
    ADD CONSTRAINT chk_question_bank_version_curriculum_context
        CHECK (
            (academic_session_id IS NULL
                AND term_id IS NULL
                AND curriculum_scheme_revision_id IS NULL
                AND curriculum_week_id IS NULL
                AND curriculum_item_id IS NULL)
            OR
            (academic_session_id IS NOT NULL
                AND term_id IS NOT NULL
                AND curriculum_scheme_revision_id IS NOT NULL
                AND curriculum_week_id IS NOT NULL
                AND curriculum_item_id IS NOT NULL
                AND class_id IS NOT NULL)
        ),
    ADD CONSTRAINT fk_question_bank_version_curriculum_revision
        FOREIGN KEY (
            organization_id, curriculum_scheme_revision_id, academic_session_id,
            term_id, class_id, subject_id
        )
        REFERENCES curriculum_scheme_revisions (
            organization_id, id, academic_session_id, term_id, class_id, subject_id
        )
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_question_bank_version_curriculum_week
        FOREIGN KEY (organization_id, curriculum_scheme_revision_id, curriculum_week_id)
        REFERENCES curriculum_scheme_weeks (organization_id, revision_id, id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_question_bank_version_curriculum_item
        FOREIGN KEY (
            organization_id, curriculum_scheme_revision_id, curriculum_week_id, curriculum_item_id
        )
        REFERENCES curriculum_scheme_items (organization_id, revision_id, week_id, id)
        ON DELETE RESTRICT;

CREATE INDEX idx_question_bank_versions_curriculum_context
    ON question_bank_versions
        (organization_id, academic_session_id, term_id, class_id, subject_id, curriculum_item_id)
    WHERE curriculum_scheme_revision_id IS NOT NULL;
