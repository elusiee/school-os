
ALTER TABLE internal_notifications
    ADD COLUMN target_permission VARCHAR(100);

COMMENT ON COLUMN internal_notifications.target_permission IS
    'Permission code required to receive this notification.';
