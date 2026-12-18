-- H2 equivalent of the PostgreSQL V23 migration. Existing rows receive
-- APPROVED from the add-column default; subsequent inserts default to PENDING.
ALTER TABLE users ADD COLUMN account_status VARCHAR(20) DEFAULT 'APPROVED' NOT NULL;
ALTER TABLE users ALTER COLUMN account_status SET DEFAULT 'PENDING';
ALTER TABLE classrooms ALTER COLUMN join_code SET DATA TYPE VARCHAR(40);
