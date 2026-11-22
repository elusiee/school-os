-- Per-administrator inbox for platform-level broadcasts.
-- School recipients are stored separately in the tenant DB internal_notifications table.

CREATE TABLE IF NOT EXISTS platform_admin_notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    target_admin_id UUID NOT NULL REFERENCES platform_admins(id) ON DELETE CASCADE,
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    audience_scope VARCHAR(50) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_platform_admin_notifications_admin_read
    ON platform_admin_notifications (target_admin_id, is_read, created_at DESC);
