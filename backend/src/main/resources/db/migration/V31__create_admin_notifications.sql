CREATE TABLE admin_notifications (
    id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(60) NOT NULL,
    titre VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    link VARCHAR(512),
    lu BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_admin_notifications_admin_created
    ON admin_notifications(admin_id, created_at DESC);
CREATE INDEX idx_admin_notifications_unread
    ON admin_notifications(admin_id, lu);

CREATE TABLE admin_notification_settings (
    id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    email_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    sms_enabled BOOLEAN NOT NULL DEFAULT TRUE
);
