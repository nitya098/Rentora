-- M11: consent to terms, account deletion (anonymisation), retention.

-- Which version of the terms and privacy notice the user accepted, and when (DPDP Act 2023: consent must be
-- recorded and attributable to a specific notice).
ALTER TABLE users
    ADD COLUMN terms_version     VARCHAR(20),
    ADD COLUMN terms_accepted_at TIMESTAMPTZ,
    -- Set when the user deleted their account. The row stays (shared records point at it) but holds no
    -- personal data: email and name are replaced by placeholders in the same transaction.
    ADD COLUMN deleted_at        TIMESTAMPTZ,
    ADD CONSTRAINT users_terms_pair CHECK ((terms_version IS NULL) = (terms_accepted_at IS NULL));

-- Deleted accounts are refused like suspended ones by the per-request token check.
CREATE INDEX users_deleted ON users (id) WHERE deleted_at IS NOT NULL;

-- Retention job lookups.
CREATE INDEX ix_login_challenges_created ON login_challenges (created_at);
CREATE INDEX ix_refresh_tokens_expires ON refresh_tokens (expires_at);
CREATE INDEX notifications_created ON notifications (created_at);
