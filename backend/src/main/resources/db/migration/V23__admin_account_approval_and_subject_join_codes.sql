-- Existing accounts keep their current access. New registrations default to PENDING.
ALTER TABLE users ADD COLUMN account_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED';
ALTER TABLE users ALTER COLUMN account_status SET DEFAULT 'PENDING';

-- Subject prefixes plus a dash and a six-character random suffix can exceed
-- the original ten-character join-code column. Existing codes remain valid.
ALTER TABLE classrooms ALTER COLUMN join_code TYPE VARCHAR(40);
