CREATE TABLE customers(
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(250) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_customer_name CHECK(length(trim(name))>0)
);
CREATE TABLE accounts(
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    currency VARCHAR(3) NOT NULL,
    balance NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT fk_account_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE RESTRICT,
    CONSTRAINT chk_account_balance CHECK( balance >= 0 AND balance <> 'NaN'::numeric),
    CONSTRAINT chk_account_currency CHECK(currency = 'INR'),
    CONSTRAINT chk_account_status CHECK(status IN('ACTIVE','FROZEN'))
);

CREATE INDEX idx_account_customer_id ON accounts(customer_id,id);