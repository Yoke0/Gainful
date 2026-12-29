ALTER TABLE email_verification_challenges
    ADD COLUMN IF NOT EXISTS resend_count INTEGER NOT NULL DEFAULT 0;
