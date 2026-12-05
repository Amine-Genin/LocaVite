CREATE TABLE admin_export_jobs (
    id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    report_type VARCHAR(30) NOT NULL,
    export_format VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    filters_json TEXT NOT NULL,
    filename VARCHAR(255),
    object_path VARCHAR(512),
    error_message VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_admin_export_jobs_owner ON admin_export_jobs(admin_id, created_at DESC);
CREATE INDEX idx_admin_export_jobs_expiration ON admin_export_jobs(status, expires_at);
