-- One watchlist snapshot per user. Items are stored as an ordered JSON array
-- containing {quoteId, followedAt}; version is the optimistic concurrency token.
CREATE TABLE IF NOT EXISTS user_watchlists (
    user_id UUID PRIMARY KEY,
    version BIGINT NOT NULL DEFAULT 0,
    items TEXT NOT NULL DEFAULT '[]',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_watchlists_user_id__id
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);
