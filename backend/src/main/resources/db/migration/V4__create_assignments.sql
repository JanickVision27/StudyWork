-- V4: assignments — created by a teacher for a classroom.
CREATE TABLE assignments (
    id UUID PRIMARY KEY,
    classroom_id UUID REFERENCES classrooms (id),
    teacher_id UUID REFERENCES users (id),
    title VARCHAR(255),
    description TEXT,
    instructions TEXT,
    total_marks DECIMAL(10, 2),
    due_date TIMESTAMP,
    status VARCHAR(20) DEFAULT 'DRAFT',
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);

CREATE INDEX idx_assignments_classroom_id ON assignments (classroom_id);
CREATE INDEX idx_assignments_teacher_id ON assignments (teacher_id);
CREATE INDEX idx_assignments_status ON assignments (status);
