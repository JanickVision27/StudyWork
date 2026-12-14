-- V19: per-subtask AI execution guide generated with the study plan
-- (draft "guideSteps" persisted when the plan is approved). Newline-
-- separated numbered steps; exposed as a JSON array in StudyTaskResponse.
ALTER TABLE study_tasks ADD COLUMN guide_steps TEXT;
