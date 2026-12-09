ALTER TABLE app_users

ADD COLUMN failed_attempts INTEGER
    NOT NULL DEFAULT 0,

ADD COLUMN locked_until TIMESTAMPTZ,

ADD COLUMN password_changed_at TIMESTAMPTZ
    NOT NULL DEFAULT CURRENT_TIMESTAMP,

ADD CONSTRAINT chk_failed_attempts
    CHECK (failed_attempts BETWEEN 0 AND 5);