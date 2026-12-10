-- V2: classrooms — each classroom belongs to exactly one teacher.
CREATE TABLE classrooms (
    id UUID PRIMARY KEY,
    teacher_id UUID REFERENCES users (id),
    class_name VARCHAR(255) NOT NULL,
    description TEXT,
    join_code VARCHAR(10) UNIQUE NOT NULL,
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);

CREATE INDEX idx_classrooms_teacher_id ON classrooms (teacher_id);
CREATE INDEX idx_classrooms_join_code ON classrooms (join_code);
