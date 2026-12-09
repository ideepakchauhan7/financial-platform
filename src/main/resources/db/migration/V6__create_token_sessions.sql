
CREATE TABLE auth_sessions (

    id UUID PRIMARY KEY,

    username VARCHAR(100) NOT NULL
        REFERENCES app_users(username)
        ON DELETE RESTRICT,

    created_at TIMESTAMPTZ NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    expires_at TIMESTAMPTZ NOT NULL,

    revoked_at TIMESTAMPTZ
);

CREATE INDEX idx_auth_sessions_username
ON auth_sessions(username);


CREATE TABLE refresh_tokens (

    token_hash VARCHAR(64) PRIMARY KEY,

    session_id UUID NOT NULL
        REFERENCES auth_sessions(id)
        ON DELETE CASCADE,

    created_at TIMESTAMPTZ NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    used_at TIMESTAMPTZ,

    CONSTRAINT chk_refresh_digest
        CHECK (token_hash ~ '^[0-9a-f]{64}$')
);

CREATE INDEX idx_refresh_tokens_session
ON refresh_tokens(session_id);


-- At most one unconsumed refresh token per session.
CREATE UNIQUE INDEX uq_unconsumed_refresh_token
ON refresh_tokens(session_id)
WHERE used_at IS NULL;



CREATE FUNCTION revoke_changed_user_sessions()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    UPDATE auth_sessions

    SET revoked_at = statement_timestamp()

    WHERE username = NEW.username
      AND revoked_at IS NULL;

    RETURN NEW;

END;
$$;


CREATE TRIGGER trg_revoke_changed_user_sessions

AFTER UPDATE OF
    password_hash,
    enabled,
    role,
    customer_id

ON app_users

FOR EACH ROW

WHEN (
    OLD.password_hash IS DISTINCT FROM NEW.password_hash
    OR OLD.enabled IS DISTINCT FROM NEW.enabled
    OR OLD.role IS DISTINCT FROM NEW.role
    OR OLD.customer_id IS DISTINCT FROM NEW.customer_id
)

EXECUTE FUNCTION revoke_changed_user_sessions();
