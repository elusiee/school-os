-- PostgreSQL; append only, do not modify existing attendance uniqueness constraints.
ALTER TABLE attendance_records
    ADD COLUMN IF NOT EXISTS revision BIGINT NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS attendance_sync_operations (
    operation_id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    actor_user_id UUID NOT NULL REFERENCES users(id),
    class_section_id UUID NOT NULL REFERENCES class_sections(id),
    student_profile_id UUID NOT NULL REFERENCES student_profiles(id),
    attendance_date DATE NOT NULL,
    subject_id UUID REFERENCES subjects(id),
    submitted_status attendance_status_enum NOT NULL,
    payload_fingerprint CHAR(64) NOT NULL,
    attendance_record_id UUID NOT NULL REFERENCES attendance_records(id) ON DELETE RESTRICT,
    resulting_revision BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_attendance_sync_actor
    ON attendance_sync_operations(organization_id, actor_user_id, created_at);
CREATE INDEX IF NOT EXISTS ix_attendance_sync_record
    ON attendance_sync_operations(attendance_record_id, created_at);
