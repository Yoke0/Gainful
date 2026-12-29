-- Existing environments may already have this column from the additive startup migration.
ALTER TABLE user_sessions ADD COLUMN IF NOT EXISTS refresh_token_version INT DEFAULT 1 NOT NULL;
