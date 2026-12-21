-- Baseline schema before the refresh token version column (added in V2).
CREATE TABLE IF NOT EXISTS users (id uuid PRIMARY KEY, username VARCHAR(50) NOT NULL, email VARCHAR(100) NOT NULL, password_hash VARCHAR(255) NOT NULL, nickname VARCHAR(50) NULL, avatar_url VARCHAR(500) NULL, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL, updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL);
ALTER TABLE users ADD CONSTRAINT users_username_unique UNIQUE (username);
ALTER TABLE users ADD CONSTRAINT users_email_unique UNIQUE (email);
CREATE TABLE IF NOT EXISTS transactions (id uuid PRIMARY KEY, user_id uuid NOT NULL, asset_code VARCHAR(20) NOT NULL, asset_name VARCHAR(100) NULL, "type" INT NOT NULL, quantity DOUBLE PRECISION NOT NULL, price DOUBLE PRECISION NOT NULL, amount DOUBLE PRECISION NOT NULL, trade_date TIMESTAMP NOT NULL, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL, updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL, deleted_at TIMESTAMP NULL, CONSTRAINT fk_transactions_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT);
CREATE INDEX transactions_user_id ON transactions (user_id);
CREATE INDEX transactions_trade_date ON transactions (trade_date);
CREATE TABLE IF NOT EXISTS user_sessions (id uuid PRIMARY KEY, user_id uuid NOT NULL, device_info VARCHAR(500) NULL, ip_address VARCHAR(45) NULL, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL, is_revoked BOOLEAN DEFAULT FALSE NOT NULL, expires_at TIMESTAMP NULL, CONSTRAINT fk_user_sessions_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT);
CREATE INDEX user_sessions_user_id ON user_sessions (user_id);
