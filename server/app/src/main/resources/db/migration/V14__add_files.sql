-- Metadata for stored files. Binary content stays in FileStorage (currently local disk).
-- Legacy avatars are intentionally not backfilled: users.avatar_url remains their source of truth.
CREATE TABLE IF NOT EXISTS files (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    purpose VARCHAR(32) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    mime_type VARCHAR(64) NOT NULL,
    size_bytes BIGINT NOT NULL,
    width INT NULL,
    height INT NULL,
    sha256 VARCHAR(64) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    superseded_at TIMESTAMP NULL,
    CONSTRAINT files_storage_key_unique UNIQUE (storage_key),
    CONSTRAINT fk_files_user_id__id
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);

CREATE INDEX IF NOT EXISTS files_user_id_purpose_idx ON files (user_id, purpose);
