-- Add normalized username/email columns used for case-insensitive matching and uniqueness.
-- The username column keeps its display value. These columns are intentionally nullable
-- here: V5 backfills them with the shared Kotlin normalization rules, and V6 enforces
-- NOT NULL plus the unique indexes after the backfill. Keeping schema and data steps
-- separate avoids relying on database-specific LOWER/TRIM semantics for existing users.
-- Wider than the source columns to accommodate lowercase expansion of legacy values.
ALTER TABLE users ADD COLUMN IF NOT EXISTS username_normalized VARCHAR(200);
ALTER TABLE users ADD COLUMN IF NOT EXISTS email_normalized VARCHAR(400);
ALTER TABLE users ALTER COLUMN email TYPE VARCHAR(400);
