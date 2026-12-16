-- The bell's reminder_sent flag is independent of Brevo acceptance.
ALTER TABLE study_tasks ADD COLUMN reminder_email_sent BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE study_tasks ADD COLUMN reminder_email_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE study_tasks ADD COLUMN reminder_email_retry_at TIMESTAMP;
ALTER TABLE study_tasks ADD COLUMN reminder_email_key UUID;
