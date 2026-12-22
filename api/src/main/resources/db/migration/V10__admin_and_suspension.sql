-- M9: platform administration.

-- A suspended account can't log in, refresh or use an access token (checked within 30 seconds).
ALTER TABLE users
    ADD COLUMN suspended_at     TIMESTAMPTZ,
    ADD COLUMN suspended_reason VARCHAR(300),
    ADD CONSTRAINT users_suspension_reason CHECK ((suspended_at IS NULL) = (suspended_reason IS NULL));

CREATE INDEX users_suspended ON users (id) WHERE suspended_at IS NOT NULL;

-- Every administrator action, append-only.
CREATE TABLE admin_actions (
    id              UUID          PRIMARY KEY,
    admin_id        UUID          NOT NULL REFERENCES users (id),
    action          VARCHAR(40)   NOT NULL,
    target_user_id  UUID          REFERENCES users (id),
    detail          VARCHAR(500)  NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL
);
CREATE INDEX admin_actions_recent ON admin_actions (created_at DESC);

CREATE FUNCTION forbid_admin_action_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'admin_actions is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER admin_actions_append_only
    BEFORE UPDATE OR DELETE ON admin_actions
    FOR EACH ROW EXECUTE FUNCTION forbid_admin_action_change();
