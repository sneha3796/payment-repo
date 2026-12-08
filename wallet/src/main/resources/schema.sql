CREATE SEQUENCE IF NOT EXISTS wallet_public_account_number
    START WITH 100000000000 MAXVALUE 999999999999;

CREATE TABLE IF NOT EXISTS wallet_accounts (
    id UUID PRIMARY KEY,
    account_holder_name VARCHAR(100) NOT NULL,
    email VARCHAR(254),
    phone_number VARCHAR(16),
    balance BIGINT NOT NULL
);

ALTER TABLE wallet_accounts ADD COLUMN IF NOT EXISTS account_id VARCHAR(12);
UPDATE wallet_accounts
    SET account_id = CAST(NEXT VALUE FOR wallet_public_account_number AS VARCHAR(12))
    WHERE account_id IS NULL;
ALTER TABLE wallet_accounts ALTER COLUMN id SET DATA TYPE UUID USING
    CASE WHEN CHAR_LENGTH(CAST(id AS VARCHAR)) <= 12
        THEN CAST('00000000-0000-4000-8000-' || LPAD(CAST(id AS VARCHAR), 12, '0') AS UUID)
        ELSE CAST(id AS UUID)
    END;
ALTER TABLE wallet_accounts ALTER COLUMN account_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_wallet_public_account_id ON wallet_accounts (account_id);
ALTER TABLE wallet_accounts ADD CONSTRAINT IF NOT EXISTS ck_wallet_public_account_id
    CHECK (REGEXP_LIKE(account_id, '^[1-9][0-9]{11}$'));

CREATE TABLE IF NOT EXISTS wallet_idempotency_lock (id INT PRIMARY KEY);
MERGE INTO wallet_idempotency_lock (id) KEY (id) VALUES (1);
CREATE TABLE IF NOT EXISTS wallet_idempotency (
    request_key VARCHAR(128) PRIMARY KEY,
    request_data VARCHAR(128) NOT NULL,
    response_body CLOB NOT NULL
);