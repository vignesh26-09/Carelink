CREATE TABLE idempotency_requests (
    account_id bigint NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    operation varchar(32) NOT NULL,
    request_key varchar(128) NOT NULL,
    request_hash char(64) NOT NULL,
    response jsonb,
    expires_at timestamptz NOT NULL,
    PRIMARY KEY(account_id,operation,request_key)
);
CREATE INDEX idempotency_expiry_idx ON idempotency_requests(expires_at);
