CREATE TABLE transfers(
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    source_account_id BIGINT NOT NULL,
    destination_account_id BIGINT NOT NULL,

    amount NUMERIC(19,2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT fk_transfer_source FOREIGN KEY (source_account_id) REFERENCES accounts(id) ON DELETE RESTRICT,
    CONSTRAINT fk_transfer_destination FOREIGN KEY (destination_account_id) REFERENCES accounts(id) ON DELETE RESTRICT,
    CONSTRAINT chk_distinct_accounts CHECK (source_account_id <> destination_account_id),
    CONSTRAINT chk_transfer_amount CHECK (amount > 0 AND amount <> 'NaN'::numeric),
    CONSTRAINT chk_transfer_currency CHECK (currency = 'INR')
);

CREATE INDEX idx_transfer_source_id ON transfers(source_account_id,id DESC);
CREATE INDEX idx_transfer_destination_id ON transfers(destination_account_id,id DESC);
CREATE INDEX idx_transfer_source_time ON transfers(source_account_id,occurred_at);