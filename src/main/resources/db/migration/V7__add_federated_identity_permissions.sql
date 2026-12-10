
CREATE TABLE role_permissions (

    role VARCHAR(30) NOT NULL,

    permission VARCHAR(50) NOT NULL,

    PRIMARY KEY (role, permission),

    CONSTRAINT chk_permission_role
        CHECK (
            role IN (
                'CUSTOMER',
                'ADMIN',
                'RISK_SERVICE'
            )
        )
);


INSERT INTO role_permissions (role, permission)
VALUES
    ('CUSTOMER', 'CUSTOMER_READ'),
    ('CUSTOMER', 'ACCOUNT_READ'),
    ('CUSTOMER', 'ACCOUNT_OPEN'),

    ('ADMIN', 'CUSTOMER_READ'),
    ('ADMIN', 'CUSTOMER_CREATE'),
    ('ADMIN', 'ACCOUNT_READ'),
    ('ADMIN', 'ACCOUNT_OPEN'),
    ('ADMIN', 'ACCOUNT_SEARCH'),
    ('ADMIN', 'RISK_READ'),

    ('RISK_SERVICE', 'RISK_READ');


CREATE TABLE external_identities (

    issuer TEXT NOT NULL,

    subject VARCHAR(255) NOT NULL,

    client_id VARCHAR(100) NOT NULL,

    kind VARCHAR(20) NOT NULL,

    local_username VARCHAR(100)
        REFERENCES app_users(username)
        ON DELETE RESTRICT,

    enabled BOOLEAN NOT NULL DEFAULT TRUE,

    created_at TIMESTAMPTZ NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (issuer, subject),

    UNIQUE (issuer, local_username),

    CONSTRAINT chk_external_identity_kind
        CHECK (
            (
                kind = 'HUMAN'
                AND local_username IS NOT NULL
                AND client_id = 'finance-cli'
            )
            OR
            (
                kind = 'SERVICE'
                AND local_username IS NULL
                AND client_id = 'risk-service'
            )
        )
);
