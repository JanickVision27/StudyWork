-- V8: feedback — at most one graded feedback per submission.
CREATE TABLE feedback (
    id UUID PRIMARY KEY,
    submission_id UUID UNIQUE REFERENCES submissions (id),
    teacher_id UUID REFERENCES users (id),
    marks_awarded DECIMAL(10, 2),
    comments TEXT,
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);
