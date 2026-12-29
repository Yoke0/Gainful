-- V5 has backfilled normalized values using the shared Kotlin rules and aborted if
-- normalized usernames or emails conflict. Enforce the constraints only after that.
ALTER TABLE users ALTER COLUMN username_normalized SET NOT NULL;
ALTER TABLE users ALTER COLUMN email_normalized SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS users_username_normalized_unique ON users (username_normalized);
CREATE UNIQUE INDEX IF NOT EXISTS users_email_normalized_unique ON users (email_normalized);
