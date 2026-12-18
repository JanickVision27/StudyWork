-- V24: retain the administrator's required explanation for a rejected registration.
-- Nullable so existing users and approvals need no data rewrite.
ALTER TABLE users ADD COLUMN rejection_reason VARCHAR(1000);
