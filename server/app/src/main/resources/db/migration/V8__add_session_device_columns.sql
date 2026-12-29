-- Structured device metadata reported at login. Legacy device_info continues
-- to hold the raw User-Agent for older clients and pre-existing sessions.
ALTER TABLE user_sessions ADD COLUMN IF NOT EXISTS device_platform VARCHAR(16) NULL;
ALTER TABLE user_sessions ADD COLUMN IF NOT EXISTS device_model VARCHAR(64) NULL;
ALTER TABLE user_sessions ADD COLUMN IF NOT EXISTS device_os_version VARCHAR(32) NULL;
ALTER TABLE user_sessions ADD COLUMN IF NOT EXISTS device_app_version VARCHAR(32) NULL;
ALTER TABLE user_sessions ADD COLUMN IF NOT EXISTS device_installation_id UUID NULL;
