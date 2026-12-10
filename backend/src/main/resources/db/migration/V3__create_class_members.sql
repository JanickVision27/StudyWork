-- V3: class_members — a student joins a classroom exactly once.
CREATE TABLE class_members (
    id UUID PRIMARY KEY,
    classroom_id UUID REFERENCES classrooms (id),
    student_id UUID REFERENCES users (id),
    joined_at TIMESTAMP,
    status VARCHAR(20) DEFAULT 'ACTIVE',
    CONSTRAINT uq_class_members_classroom_student UNIQUE (classroom_id, student_id)
);

CREATE INDEX idx_class_members_student_id ON class_members (student_id);
CREATE INDEX idx_class_members_classroom_id ON class_members (classroom_id);
