-- H2 equivalent of the immutable PostgreSQL V20. H2 requires separate statements.
ALTER TABLE study_tasks ADD COLUMN reminder_type VARCHAR(20) DEFAULT 'NONE' NOT NULL;
ALTER TABLE study_tasks ADD COLUMN reminder_sent BOOLEAN DEFAULT FALSE NOT NULL;
