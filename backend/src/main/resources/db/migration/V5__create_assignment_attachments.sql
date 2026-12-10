-- V5: assignment_attachments — optional files attached to an assignment.
CREATE TABLE assignment_attachments (
    id UUID PRIMARY KEY,
    assignment_id UUID REFERENCES assignments (id),
    file_name VARCHAR(255),
    file_url TEXT,
    content_type VARCHAR(100),
    created_at TIMESTAMP
);
