-- Existing accounts have already registered with the platform, so preserve
-- their ability to sign in while new accounts default to unverified.
ALTER TABLE users ADD COLUMN is_email_verified BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ALTER COLUMN is_email_verified SET DEFAULT FALSE;
ALTER TABLE users ADD COLUMN verification_otp VARCHAR(10);
ALTER TABLE users ADD COLUMN otp_expiry_time TIMESTAMP;
