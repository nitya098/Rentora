-- M3: move-in inspection. When an inspection starts, the property's rooms and items are copied into it,
-- so later edits to the room list can't change what was recorded.

CREATE TABLE inspections (
    id             UUID         PRIMARY KEY,
    tenancy_id     UUID         NOT NULL REFERENCES tenancies (id),
    type           VARCHAR(20)  NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    started_by     UUID         NOT NULL REFERENCES users (id),
    started_at     TIMESTAMPTZ  NOT NULL,
    completed_by   UUID         REFERENCES users (id),
    completed_at   TIMESTAMPTZ,
    updated_at     TIMESTAMPTZ  NOT NULL,
    lock_version   BIGINT       NOT NULL DEFAULT 0
);

-- One inspection of each type per tenancy (one move-in now, one move-out in M6).
CREATE UNIQUE INDEX uq_inspections_tenancy_type ON inspections (tenancy_id, type);

CREATE TABLE inspection_items (
    id              UUID          PRIMARY KEY,
    inspection_id   UUID          NOT NULL REFERENCES inspections (id) ON DELETE CASCADE,
    room_name       VARCHAR(60)   NOT NULL,
    room_type       VARCHAR(30)   NOT NULL,
    room_position   INTEGER       NOT NULL,
    name            VARCHAR(80)   NOT NULL,
    category        VARCHAR(30)   NOT NULL,
    quantity        INTEGER       NOT NULL,
    position        INTEGER       NOT NULL,
    condition       VARCHAR(20)   NOT NULL,
    note            VARCHAR(1000),
    updated_by      UUID          REFERENCES users (id),
    updated_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ   NOT NULL
);

CREATE INDEX ix_inspection_items_inspection ON inspection_items (inspection_id, room_position, position);

-- Photos are evidence: the server computes the SHA-256 of the exact bytes stored and records when it
-- received them. Rows are only deleted while the inspection is still in progress.
CREATE TABLE inspection_photos (
    id                  UUID          PRIMARY KEY,
    inspection_item_id  UUID          NOT NULL REFERENCES inspection_items (id) ON DELETE CASCADE,
    uploaded_by         UUID          NOT NULL REFERENCES users (id),
    storage_key         VARCHAR(300)  NOT NULL,
    content_type        VARCHAR(50)   NOT NULL,
    size_bytes          BIGINT        NOT NULL,
    sha256              VARCHAR(64)   NOT NULL,
    width               INTEGER,
    height              INTEGER,
    received_at         TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_inspection_photos_key UNIQUE (storage_key),
    CONSTRAINT ck_inspection_photos_size CHECK (size_bytes > 0)
);

CREATE INDEX ix_inspection_photos_item ON inspection_photos (inspection_item_id, received_at);
