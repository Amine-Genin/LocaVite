ALTER TABLE notification_logs
    ADD COLUMN provider_message_sid VARCHAR(64);

ALTER TABLE notification_logs
    ADD COLUMN delivery_status VARCHAR(30);

CREATE UNIQUE INDEX idx_notification_logs_provider_message_sid
    ON notification_logs (provider_message_sid);

ALTER TABLE users
    ADD COLUMN preferred_language VARCHAR(2) NOT NULL DEFAULT 'FR';
