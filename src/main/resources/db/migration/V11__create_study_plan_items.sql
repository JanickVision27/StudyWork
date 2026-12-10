-- V11: study_plan_items — tasks scheduled onto specific days of a plan.
CREATE TABLE study_plan_items (
    id UUID PRIMARY KEY,
    study_plan_id UUID REFERENCES study_plans (id),
    study_task_id UUID REFERENCES study_tasks (id),
    scheduled_date DATE,
    allocated_hours DECIMAL(4, 2),
    ai_reason TEXT,
    created_at TIMESTAMP
);

CREATE INDEX idx_study_plan_items_study_plan_id ON study_plan_items (study_plan_id);
CREATE INDEX idx_study_plan_items_study_task_id ON study_plan_items (study_task_id);
