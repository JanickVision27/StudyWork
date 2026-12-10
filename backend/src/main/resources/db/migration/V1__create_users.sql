-- V1: users — students and teachers (the only two roles of the platform).
CREATE TABLE users (
    id UUID PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);

-- Index on email (explicit, in addition to the UNIQUE constraint).
CREATE INDEX idx_users_email ON users (email);
