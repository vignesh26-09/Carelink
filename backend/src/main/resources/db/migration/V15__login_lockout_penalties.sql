ALTER TABLE auth_rate_limits ADD COLUMN penalty_level integer NOT NULL DEFAULT 0 CHECK (penalty_level BETWEEN 0 AND 6);
