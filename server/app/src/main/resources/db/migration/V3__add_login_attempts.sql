-- Login failure counters (additive schema). The account scope key contains the
-- normalized username hash; the IP scope key contains the client IP address.
CREATE TABLE IF NOT EXISTS login_attempts (scope VARCHAR(32), "key" VARCHAR(255), window_started_at TIMESTAMP NOT NULL, failure_count INT NOT NULL, locked_until TIMESTAMP NULL, CONSTRAINT pk_login_attempts PRIMARY KEY (scope, "key"));
