ALTER TABLE study_plans ADD COLUMN assignment_id UUID REFERENCES assignments(id);
ALTER TABLE study_tasks ADD COLUMN completed_at TIMESTAMP;
