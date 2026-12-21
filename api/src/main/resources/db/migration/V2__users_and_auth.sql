-- M1: accounts, login codes and refresh-token sessions.
-- Emails are normalised to lower case by the application before they are stored.

CREATE TABLE users (
    id             UUID         PRIMARY KEY,
    email          VARCHAR(320) NOT NULL,
    display_name   VARCHAR(100),
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    last_login_at  TIMESTAMPTZ,
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_email_lowercase CHECK (email = lower(email))
);

-- One row per "send me a code" request. Only an HMAC of the code is stored.
CREATE TABLE login_challenges (
    id              UUID         PRIMARY KEY,
    email           VARCHAR(320) NOT NULL,
    code_hash       VARCHAR(64)  NOT NULL,
    attempts        INTEGER      NOT NULL DEFAULT 0,
    expires_at      TIMESTAMPTZ  NOT NULL,
    consumed_at     TIMESTAMPTZ,
    invalidated_at  TIMESTAMPTZ,
    requested_ip    VARCHAR(45),
    created_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_login_challenges_attempts CHECK (attempts >= 0)
);

CREATE INDEX ix_login_challenges_email_created ON login_challenges (email, created_at DESC);

-- One row per issued refresh token. Rotation links each token to the one that replaced it;
-- all tokens from one login share a family_id so a reused token can revoke the whole chain.
CREATE TABLE refresh_tokens (
    id           UUID         PRIMARY KEY,
    user_id      UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id    UUID         NOT NULL,
    token_hash   VARCHAR(64)  NOT NULL,
    expires_at   TIMESTAMPTZ  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    replaced_at  TIMESTAMPTZ,
    replaced_by  UUID         REFERENCES refresh_tokens (id),
    revoked_at   TIMESTAMPTZ,
    user_agent   VARCHAR(255),
    ip           VARCHAR(45),
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX ix_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);
