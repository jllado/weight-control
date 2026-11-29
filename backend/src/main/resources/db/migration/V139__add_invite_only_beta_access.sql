ALTER TABLE users
    ADD COLUMN access_role VARCHAR(10) NULL,
    ADD COLUMN access_revoked BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN language VARCHAR(2) NOT NULL DEFAULT 'en',
    ADD COLUMN onboarding_complete BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE users SET access_role = 'OWNER', onboarding_complete = TRUE, updated_at = updated_at
WHERE email = 'jllado@gmail.com';
