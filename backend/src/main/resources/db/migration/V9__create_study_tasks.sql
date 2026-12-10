-- V9: study_tasks — personal tasks of a student, optionally linked to an assignment.
CREATE TABLE study_tasks (
    id UUID PRIMARY KEY,
    student_id UUID REFERENCES users (id),
    assignment_id UUID REFERENCES assignments (id) NULL,
    title VARCHAR(255),
    description TEXT,
    priority VARCHAR(20),
    status VARCHAR(20) DEFAULT 'TODO',
    due_date TIMESTAMP,
    estimated_hours DECIMAL(5, 2),
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);

CREATE INDEX idx_study_tasks_student_id ON study_tasks (student_id);
CREATE INDEX idx_study_tasks_assignment_id ON study_tasks (assignment_id);
CREATE INDEX idx_study_tasks_status ON study_tasks (status);
CREATE INDEX idx_study_tasks_due_date ON study_tasks (due_date);
