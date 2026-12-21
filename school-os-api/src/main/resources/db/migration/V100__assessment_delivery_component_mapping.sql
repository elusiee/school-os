ALTER TABLE assessment_configs
    ADD COLUMN delivery_mode VARCHAR(20) NOT NULL DEFAULT 'PAPER',
    ADD COLUMN aggregation_policy VARCHAR(20) NOT NULL DEFAULT 'SINGLE',
    ADD CONSTRAINT chk_assessment_configs_delivery_mode
        CHECK (delivery_mode IN ('PAPER', 'CBT')),
    ADD CONSTRAINT chk_assessment_configs_aggregation_policy
        CHECK (aggregation_policy IN ('SINGLE'));

ALTER TABLE assessment_session_classes
    ADD COLUMN assessment_config_id UUID
        REFERENCES assessment_configs(id) ON DELETE RESTRICT,
    ADD COLUMN delivery_mode_snapshot VARCHAR(20) NOT NULL DEFAULT 'PAPER',
    ADD COLUMN aggregation_policy_snapshot VARCHAR(20) NOT NULL DEFAULT 'SINGLE',
    ADD CONSTRAINT chk_assessment_session_classes_delivery_snapshot
        CHECK (delivery_mode_snapshot IN ('PAPER', 'CBT')),
    ADD CONSTRAINT chk_assessment_session_classes_aggregation_snapshot
        CHECK (aggregation_policy_snapshot IN ('SINGLE')),
    ADD CONSTRAINT chk_assessment_session_classes_delivery_component
        CHECK (assessment_config_id IS NOT NULL OR delivery_mode_snapshot = 'PAPER');

CREATE INDEX idx_assessment_session_classes_assessment_config
    ON assessment_session_classes (assessment_config_id);
