ALTER TABLE users ADD COLUMN actif BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;
ALTER TABLE users ADD COLUMN last_login_at TIMESTAMP;

CREATE INDEX idx_users_active_created ON users(actif, created_at DESC);
CREATE INDEX idx_users_last_login ON users(last_login_at DESC);

CREATE TABLE user_action_logs (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    action VARCHAR(100) NOT NULL,
    admin_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    details TEXT NOT NULL DEFAULT '{}'
);

CREATE INDEX idx_user_action_logs_user_timestamp
    ON user_action_logs(user_id, timestamp DESC);
