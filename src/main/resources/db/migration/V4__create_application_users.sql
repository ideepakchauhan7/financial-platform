CREATE TABLE
    app_users (
        username VARCHAR(100) PRIMARY KEY,
        password_hash VARCHAR(255) NOT NULL,
        role VARCHAR(20) NOT NULL,
        enabled BOOLEAN NOT NULL DEFAULT TRUE,
        customer_id BIGINT UNIQUE,
        created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
        CONSTRAINT fk_user_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE RESTRICT,
        CONSTRAINT chk_user_role CHECK (role IN ('CUSTOMER', 'ADMIN')),
        CONSTRAINT chk_user_customer_link CHECK (
            (
                role = 'CUSTOMER'
                AND customer_id IS NOT NULL
            )
            OR (
                role = 'ADMIN'
                AND customer_id IS NULL
            )
        )
    );