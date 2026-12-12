-- V17: password reset via Brevo OTP (forgot / reset password flow).
-- The 6-digit code is stored hashed-in-plain like the registration OTP
-- (verification_otp) and is cleared together with its expiry on success.
ALTER TABLE users ADD COLUMN password_reset_otp VARCHAR(6);
ALTER TABLE users ADD COLUMN password_reset_expiry TIMESTAMP;
