-- Stage 4A: Careers interview management (additive)
CREATE TABLE career_interview (
    id UUID PRIMARY KEY,
    application_id UUID NOT NULL REFERENCES career_application(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id UUID REFERENCES branches(id) ON DELETE SET NULL,
    mode VARCHAR(30) NOT NULL,
    status VARCHAR(40) NOT NULL,
    scheduled_start_at TIMESTAMPTZ NOT NULL,
    scheduled_end_at TIMESTAMPTZ NOT NULL,
    timezone VARCHAR(100) NOT NULL,
    location TEXT,
    meeting_url TEXT,
    meeting_details TEXT,
    instructions_for_candidate TEXT,
    internal_notes TEXT,
    created_by UUID,
    updated_by UUID,
    cancelled_at TIMESTAMPTZ,
    cancellation_reason_internal TEXT,
    cancellation_message_for_candidate TEXT,
    completed_at TIMESTAMPTZ,
    attendance_outcome VARCHAR(40),
    candidate_confirmed_at TIMESTAMPTZ,
    reminder_scheduled_at TIMESTAMPTZ,
    reminder_sent_at TIMESTAMPTZ,
    superseded_by_interview_id UUID REFERENCES career_interview(id) ON DELETE SET NULL,
    supersedes_interview_id UUID REFERENCES career_interview(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_career_interview_application_start ON career_interview(application_id, scheduled_start_at);
CREATE INDEX idx_career_interview_org_start ON career_interview(organization_id, scheduled_start_at);
CREATE INDEX idx_career_interview_org_branch_start ON career_interview(organization_id, branch_id, scheduled_start_at);
CREATE INDEX idx_career_interview_status ON career_interview(status);
CREATE INDEX idx_career_interview_reminder_due ON career_interview(reminder_sent_at, status, scheduled_start_at) WHERE reminder_sent_at IS NULL;

CREATE TABLE career_interview_interviewer (
    id UUID PRIMARY KEY,
    interview_id UUID NOT NULL REFERENCES career_interview(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(50),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_career_interview_interviewer UNIQUE (interview_id, user_id)
);

CREATE INDEX idx_career_interview_interviewer_user ON career_interview_interviewer(user_id);

CREATE TABLE career_interview_status_history (
    id UUID PRIMARY KEY,
    interview_id UUID NOT NULL REFERENCES career_interview(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    from_status VARCHAR(40),
    to_status VARCHAR(40) NOT NULL,
    changed_by UUID,
    note TEXT,
    changed_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_career_interview_status_history_interview ON career_interview_status_history(interview_id, changed_at DESC);

-- Permissions (additive)
INSERT INTO permissions (code, name, description, module) VALUES
('CAREER_INTERVIEW_VIEW', 'View Career Interviews', 'View interviews for applications within authorized scope', 'CAREERS'),
('CAREER_INTERVIEW_ASSIGNED_VIEW', 'View Assigned Career Interviews', 'View only interviews assigned to the user as interviewer', 'CAREERS'),
('CAREER_INTERVIEW_MANAGE', 'Manage Career Interviews', 'Schedule, edit, reschedule, cancel interviews and record outcomes', 'CAREERS')
ON CONFLICT (code) DO NOTHING;
