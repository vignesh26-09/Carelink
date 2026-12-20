ALTER TABLE refresh_tokens ADD COLUMN password_revision integer NOT NULL DEFAULT 0;
ALTER TABLE refresh_tokens ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();
CREATE TABLE mfa_credentials (
 account_id bigint PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
 encrypted_secret text NOT NULL, last_step bigint NOT NULL DEFAULT -1
);
CREATE TABLE mfa_challenges (
 proof_hash char(64) PRIMARY KEY, account_id bigint NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
 password_revision integer NOT NULL, encrypted_setup_secret text, expires_at timestamptz NOT NULL,
 attempts integer NOT NULL DEFAULT 0
);
CREATE INDEX mfa_challenges_expiry_idx ON mfa_challenges(expires_at);
CREATE TABLE mfa_recovery_codes (
 account_id bigint NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
 code_hash char(64) NOT NULL, PRIMARY KEY(account_id,code_hash)
);
CREATE TABLE auth_rate_limits (
 key_hash char(64) PRIMARY KEY, attempts integer NOT NULL, expires_at timestamptz NOT NULL
);
CREATE INDEX auth_rate_limits_expiry_idx ON auth_rate_limits(expires_at);
