-- V12: additional indexes for performance + data-quality CHECK constraints.

-- Additional indexes (columns frequently filtered/sorted on).
CREATE INDEX IF NOT EXISTS idx_users_role ON users (role);
CREATE INDEX IF NOT EXISTS idx_class_members_status ON class_members (status);
CREATE INDEX IF NOT EXISTS idx_assignments_due_date ON assignments (due_date);
CREATE INDEX IF NOT EXISTS idx_submissions_status ON submissions (status);
CREATE INDEX IF NOT EXISTS idx_feedback_teacher_id ON feedback (teacher_id);
CREATE INDEX IF NOT EXISTS idx_study_tasks_priority ON study_tasks (priority);
CREATE INDEX IF NOT EXISTS idx_study_plans_status ON study_plans (status);
CREATE INDEX IF NOT EXISTS idx_study_plan_items_scheduled_date ON study_plan_items (scheduled_date);

-- CHECK constraints: marks/marks-like values must be sane.
ALTER TABLE assignments
    ADD CONSTRAINT chk_assignments_total_marks_positive CHECK (total_marks > 0);
ALTER TABLE feedback
    ADD CONSTRAINT chk_feedback_marks_awarded_non_negative CHECK (marks_awarded >= 0);
ALTER TABLE study_plans
    ADD CONSTRAINT chk_study_plans_hours_positive CHECK (available_hours_per_day > 0);
ALTER TABLE study_plan_items
    ADD CONSTRAINT chk_study_plan_items_hours_positive CHECK (allocated_hours > 0);
ALTER TABLE study_tasks
    ADD CONSTRAINT chk_study_tasks_estimated_hours_non_negative CHECK (estimated_hours >= 0);
