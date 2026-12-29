-- Track the last time a session was used. Refresh rotation updates this
-- timestamp without changing the sign-in time stored in created_at.
ALTER TABLE user_sessions ADD COLUMN IF NOT EXISTS last_active_at TIMESTAMP NULL;
UPDATE user_sessions SET last_active_at = created_at WHERE last_active_at IS NULL;
ALTER TABLE user_sessions ALTER COLUMN last_active_at SET DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE user_sessions ALTER COLUMN last_active_at SET NOT NULL;
