-- M8: the signed rental agreement, read into clauses, and what Rentora found in it.

-- One agreement per tenancy; uploading another replaces it (and its analyses and questions).
CREATE TABLE agreement_documents (
    id            UUID         PRIMARY KEY,
    tenancy_id    UUID         NOT NULL UNIQUE REFERENCES tenancies (id),
    uploaded_by   UUID         NOT NULL REFERENCES users (id),
    source        VARCHAR(10)  NOT NULL CHECK (source IN ('PDF', 'TEXT')),
    file_name     VARCHAR(200) NOT NULL,
    -- The original PDF, in photo storage. NULL for pasted text.
    storage_key   VARCHAR(300),
    size_bytes    BIGINT       NOT NULL CHECK (size_bytes >= 0),
    page_count    INT          NOT NULL CHECK (page_count > 0),
    char_count    INT          NOT NULL CHECK (char_count > 0),
    text_sha256   CHAR(64)     NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    CHECK ((source = 'PDF') = (storage_key IS NOT NULL))
);

CREATE TABLE agreement_clauses (
    document_id   UUID         NOT NULL REFERENCES agreement_documents (id) ON DELETE CASCADE,
    ordinal       INT          NOT NULL CHECK (ordinal > 0),
    label         VARCHAR(60)  NOT NULL,
    page          INT          NOT NULL CHECK (page > 0),
    text          TEXT         NOT NULL,
    PRIMARY KEY (document_id, ordinal)
);

-- Each explanation is kept, so a re-run never silently changes what someone saw before.
CREATE TABLE agreement_analyses (
    id                 UUID         PRIMARY KEY,
    document_id        UUID         NOT NULL REFERENCES agreement_documents (id) ON DELETE CASCADE,
    requested_by       UUID         NOT NULL REFERENCES users (id),
    engine             VARCHAR(20)  NOT NULL,
    model              VARCHAR(100),
    prompt_version     VARCHAR(30),
    result             TEXT         NOT NULL,
    latency_ms         BIGINT       NOT NULL DEFAULT 0,
    prompt_tokens      INT          NOT NULL DEFAULT 0,
    completion_tokens  INT          NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL
);
CREATE INDEX agreement_analyses_latest ON agreement_analyses (document_id, created_at DESC);

-- Questions are private to whoever asked them.
CREATE TABLE agreement_questions (
    id            UUID          PRIMARY KEY,
    document_id   UUID          NOT NULL REFERENCES agreement_documents (id) ON DELETE CASCADE,
    asked_by      UUID          NOT NULL REFERENCES users (id),
    question      VARCHAR(500)  NOT NULL,
    result        TEXT          NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL
);
CREATE INDEX agreement_questions_by_user ON agreement_questions (document_id, asked_by, created_at DESC);
