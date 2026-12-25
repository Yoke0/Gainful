-- Account verification and recovery. Existing accounts keep email_verified_at NULL:
-- they can still sign in and are prompted to verify from account security.
ALTER TABLE users ADD COLUMN IF NOT EXISTS email_verified_at TIMESTAMP NULL;
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_updated_at TIMESTAMP NULL;
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_strength VARCHAR(16) NULL;

-- The last known password change for legacy accounts is their creation time.
UPDATE users SET password_updated_at = created_at WHERE password_updated_at IS NULL;

CREATE TABLE IF NOT EXISTS registration_intents (
    id UUID PRIMARY KEY,
    username VARCHAR(50) NOT NULL,
    username_normalized VARCHAR(200) NOT NULL,
    email_normalized VARCHAR(400) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    password_strength VARCHAR(16) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    consumed_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    request_ip VARCHAR(45) NULL,
    device_info VARCHAR(500) NULL,
    device_platform VARCHAR(16) NULL,
    device_model VARCHAR(64) NULL,
    device_os_version VARCHAR(32) NULL,
    device_app_version VARCHAR(32) NULL,
    device_installation_id UUID NULL
);

CREATE INDEX IF NOT EXISTS registration_intents_email_normalized_idx
    ON registration_intents (email_normalized);
CREATE INDEX IF NOT EXISTS registration_intents_username_normalized_idx
    ON registration_intents (username_normalized);
CREATE INDEX IF NOT EXISTS registration_intents_expires_at_idx
    ON registration_intents (expires_at);

CREATE TABLE IF NOT EXISTS email_verification_challenges (
    id UUID PRIMARY KEY,
    purpose VARCHAR(32) NOT NULL,
    user_id UUID NULL REFERENCES users (id) ON DELETE CASCADE,
    registration_intent_id UUID NULL REFERENCES registration_intents (id) ON DELETE CASCADE,
    target_email_normalized VARCHAR(400) NOT NULL,
    new_email_normalized VARCHAR(400) NULL,
    session_id UUID NULL,
    code_hash VARCHAR(128) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    consumed_at TIMESTAMP NULL,
    invalidated_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_sent_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    request_ip VARCHAR(45) NULL
);

CREATE INDEX IF NOT EXISTS email_verification_challenges_user_idx
    ON email_verification_challenges (user_id);
CREATE INDEX IF NOT EXISTS email_verification_challenges_intent_idx
    ON email_verification_challenges (registration_intent_id);
CREATE INDEX IF NOT EXISTS email_verification_challenges_target_idx
    ON email_verification_challenges (target_email_normalized);
CREATE INDEX IF NOT EXISTS email_verification_challenges_purpose_idx
    ON email_verification_challenges (purpose);

CREATE TABLE IF NOT EXISTS password_reset_tickets (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    challenge_id UUID NOT NULL REFERENCES email_verification_challenges (id) ON DELETE CASCADE,
    expires_at TIMESTAMP NOT NULL,
    consumed_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS password_reset_tickets_user_idx
    ON password_reset_tickets (user_id);
CREATE INDEX IF NOT EXISTS password_reset_tickets_challenge_idx
    ON password_reset_tickets (challenge_id);

CREATE TABLE IF NOT EXISTS email_outbox (
    id UUID PRIMARY KEY,
    to_email VARCHAR(400) NOT NULL,
    template VARCHAR(64) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sent_at TIMESTAMP NULL,
    last_error VARCHAR(500) NULL
);

CREATE INDEX IF NOT EXISTS email_outbox_due_idx
    ON email_outbox (status, next_attempt_at);
CREATE INDEX IF NOT EXISTS email_outbox_to_idx
    ON email_outbox (to_email);
