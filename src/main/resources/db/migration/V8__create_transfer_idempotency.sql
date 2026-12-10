CREATE TABLE transfer_idempotency (

    username VARCHAR(100) NOT NULL
        REFERENCES app_users(username)
        ON DELETE RESTRICT,

    operation VARCHAR(50) NOT NULL,

    idempotency_key UUID NOT NULL,

    request_hash VARCHAR(64) NOT NULL,

    transfer_id BIGINT UNIQUE
        REFERENCES transfers(id)
        ON DELETE RESTRICT,

    created_at TIMESTAMPTZ NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    completed_at TIMESTAMPTZ,

    PRIMARY KEY (
        username,
        operation,
        idempotency_key
    ),

    CONSTRAINT chk_request_hash
        CHECK (request_hash ~ '^[0-9a-f]{64}$'),

    CONSTRAINT chk_idempotency_completion
        CHECK (
            (transfer_id IS NULL AND completed_at IS NULL)

            OR

            (transfer_id IS NOT NULL
                AND completed_at IS NOT NULL)
        )
);


-- Permissions for the Keycloak profile.
INSERT INTO role_permissions (role, permission)
VALUES ('CUSTOMER', 'TRANSFER_CREATE');