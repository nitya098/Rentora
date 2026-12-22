-- M10: reliable email (transactional outbox), in-app notifications, email preferences, verifiable documents.

-- Emails are written here in the same transaction as the change they report, then sent by a dispatcher with
-- retries. A rolled-back change sends nothing; a mail outage loses nothing.
CREATE TABLE outbox_emails (
    id               UUID          PRIMARY KEY,
    recipient        VARCHAR(320)  NOT NULL,
    subject          VARCHAR(300)  NOT NULL,
    -- Cleared once sent (or given up on) when it carries a secret such as a login code or invite link.
    body             TEXT          NOT NULL,
    category         VARCHAR(20)   NOT NULL,
    sensitive        BOOLEAN       NOT NULL DEFAULT FALSE,
    status           VARCHAR(10)   NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SENT', 'DEAD')),
    attempts         INT           NOT NULL DEFAULT 0,
    next_attempt_at  TIMESTAMPTZ   NOT NULL,
    -- A dispatcher that has taken the row; another instance skips it until this passes.
    claimed_until    TIMESTAMPTZ,
    last_error       VARCHAR(500),
    created_at       TIMESTAMPTZ   NOT NULL,
    sent_at          TIMESTAMPTZ
);
CREATE INDEX outbox_emails_due ON outbox_emails (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX outbox_emails_created ON outbox_emails (created_at);

CREATE TABLE notifications (
    id          UUID          PRIMARY KEY,
    user_id     UUID          NOT NULL REFERENCES users (id),
    tenancy_id  UUID          REFERENCES tenancies (id),
    category    VARCHAR(20)   NOT NULL,
    title       VARCHAR(300)  NOT NULL,
    body        VARCHAR(600)  NOT NULL,
    -- A path inside the web app, e.g. /app/tenancies/…/rent
    link        VARCHAR(500),
    created_at  TIMESTAMPTZ   NOT NULL,
    read_at     TIMESTAMPTZ
);
CREATE INDEX notifications_by_user ON notifications (user_id, created_at DESC);
CREATE INDEX notifications_unread ON notifications (user_id) WHERE read_at IS NULL;

-- Absent row = email on. Account emails (login codes, invites) can't be turned off.
CREATE TABLE notification_preferences (
    user_id        UUID         NOT NULL REFERENCES users (id),
    category       VARCHAR(20)  NOT NULL,
    email_enabled  BOOLEAN      NOT NULL,
    PRIMARY KEY (user_id, category)
);

-- Every PDF Rentora issues: anyone holding a copy can check it at /verify/{code}.
CREATE TABLE issued_documents (
    code        CHAR(12)      PRIMARY KEY,
    kind        VARCHAR(30)   NOT NULL,
    tenancy_id  UUID          NOT NULL REFERENCES tenancies (id),
    issued_to   UUID          NOT NULL REFERENCES users (id),
    title       VARCHAR(200)  NOT NULL,
    sha256      CHAR(64)      NOT NULL,
    size_bytes  BIGINT        NOT NULL,
    pages       INT           NOT NULL,
    issued_at   TIMESTAMPTZ   NOT NULL
);
CREATE INDEX issued_documents_by_hash ON issued_documents (sha256);

CREATE FUNCTION forbid_issued_document_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'issued_documents is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER issued_documents_append_only
    BEFORE UPDATE OR DELETE ON issued_documents
    FOR EACH ROW EXECUTE FUNCTION forbid_issued_document_change();
