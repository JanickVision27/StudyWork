-- V7: submission_attempts — every (re-)submission attempt of a submission.
CREATE TABLE submission_attempts (
    id UUID PRIMARY KEY,
    submission_id UUID REFERENCES submissions (id),
    attempt_number INT NOT NULL,
    text_response TEXT,
    file_url TEXT,
    external_link TEXT,
    submitted_at TIMESTAMP,
    CONSTRAINT uq_submission_attempts_submission_attempt UNIQUE (submission_id, attempt_number)
);

CREATE INDEX idx_submission_attempts_submission_id ON submission_attempts (submission_id);
