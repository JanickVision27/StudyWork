-- V10: study_plans — planning horizon of a student (AI-assisted).
CREATE TABLE study_plans (
    id UUID PRIMARY KEY,
    student_id UUID REFERENCES users (id),
    start_date DATE,
    end_date DATE,
    available_hours_per_day DECIMAL(4, 2),
    status VARCHAR(20) DEFAULT 'DRAFT',
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);

CREATE INDEX idx_study_plans_student_id ON study_plans (student_id);
