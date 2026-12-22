-- M6: notice to vacate, rent adjustments when the tenancy ends early, the move-out inspection compared
-- against move-in, and repair tickets.

-- ---------------------------------------------------------------------------------------------------
-- Notice to vacate. The latest notice that hasn't been withdrawn sets the move-out date.
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE tenancy_notices (
    id              UUID          PRIMARY KEY,
    tenancy_id      UUID          NOT NULL REFERENCES tenancies (id),
    given_by        UUID          NOT NULL REFERENCES users (id),
    given_at        TIMESTAMPTZ   NOT NULL,
    move_out_date   DATE          NOT NULL,
    note            VARCHAR(500),
    withdrawn_by    UUID          REFERENCES users (id),
    withdrawn_at    TIMESTAMPTZ,
    lock_version    BIGINT        NOT NULL DEFAULT 0
);

-- At most one notice in force per tenancy.
CREATE UNIQUE INDEX uq_tenancy_notices_active ON tenancy_notices (tenancy_id) WHERE withdrawn_at IS NULL;

-- ---------------------------------------------------------------------------------------------------
-- Rent adjustments. A month already charged in full can end up shorter (notice brings the move-out date
-- forward). The original charge is never changed; a signed adjustment for that month is added instead.
-- ---------------------------------------------------------------------------------------------------

DROP INDEX uq_rent_charges_period;
CREATE UNIQUE INDEX uq_rent_charges_period ON rent_charges (tenancy_id, kind, coalesce(period, '-'))
    WHERE kind IN ('RENT', 'DEPOSIT');

ALTER TABLE rent_charges DROP CONSTRAINT ck_rent_charges_amount;
ALTER TABLE rent_charges ADD CONSTRAINT ck_rent_charges_amount CHECK (
    (kind = 'RENT_ADJUSTMENT' AND amount_paise <> 0) OR (kind <> 'RENT_ADJUSTMENT' AND amount_paise > 0));

ALTER TABLE rent_charges DROP CONSTRAINT ck_rent_charges_period;
ALTER TABLE rent_charges ADD CONSTRAINT ck_rent_charges_period CHECK (
    (kind IN ('RENT', 'RENT_ADJUSTMENT') AND period ~ '^[0-9]{4}-[0-9]{2}$') OR (kind = 'DEPOSIT' AND period IS NULL));

-- ---------------------------------------------------------------------------------------------------
-- Move-out inspection: each item points at the same item in the locked move-in record.
-- ---------------------------------------------------------------------------------------------------

ALTER TABLE inspection_items ADD COLUMN baseline_item_id UUID REFERENCES inspection_items (id);

-- ---------------------------------------------------------------------------------------------------
-- Repairs.
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE repair_tickets (
    id                   UUID          PRIMARY KEY,
    tenancy_id           UUID          NOT NULL REFERENCES tenancies (id),
    -- #1, #2, ... within the tenancy, for people to refer to.
    number               INTEGER       NOT NULL,
    title                VARCHAR(120)  NOT NULL,
    description          VARCHAR(2000) NOT NULL,
    category             VARCHAR(20)   NOT NULL,
    urgency              VARCHAR(10)   NOT NULL,
    room_name            VARCHAR(60),
    status               VARCHAR(20)   NOT NULL,
    raised_by            UUID          NOT NULL REFERENCES users (id),
    raised_at            TIMESTAMPTZ   NOT NULL,
    response_due_at      TIMESTAMPTZ   NOT NULL,
    acknowledged_at      TIMESTAMPTZ,
    resolved_at          TIMESTAMPTZ,
    closed_at            TIMESTAMPTZ,
    cost_paise           BIGINT,
    cost_borne_by        VARCHAR(10),
    updated_at           TIMESTAMPTZ   NOT NULL,
    overdue_notified_at  TIMESTAMPTZ,
    lock_version         BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_repair_tickets_number UNIQUE (tenancy_id, number),
    CONSTRAINT ck_repair_tickets_cost CHECK (cost_paise IS NULL OR cost_paise >= 0)
);

CREATE INDEX ix_repair_tickets_open ON repair_tickets (status, response_due_at);

-- The ticket's history: every comment and status change. Append-only.
CREATE TABLE repair_events (
    id          UUID           PRIMARY KEY,
    ticket_id   UUID           NOT NULL REFERENCES repair_tickets (id),
    actor_id    UUID           REFERENCES users (id),
    kind        VARCHAR(20)    NOT NULL,
    message     VARCHAR(2000),
    created_at  TIMESTAMPTZ    NOT NULL
);

CREATE INDEX ix_repair_events_ticket ON repair_events (ticket_id, created_at);

CREATE TRIGGER repair_events_append_only
    BEFORE UPDATE OR DELETE ON repair_events
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();

-- Photos on a ticket, fingerprinted like inspection photos. Kept as evidence (never deleted).
CREATE TABLE repair_photos (
    id              UUID          PRIMARY KEY,
    ticket_id       UUID          NOT NULL REFERENCES repair_tickets (id),
    event_id        UUID          REFERENCES repair_events (id),
    uploaded_by     UUID          NOT NULL REFERENCES users (id),
    storage_key     VARCHAR(200)  NOT NULL,
    content_type    VARCHAR(50)   NOT NULL,
    size_bytes      BIGINT        NOT NULL,
    sha256          VARCHAR(64)   NOT NULL,
    width           INTEGER,
    height          INTEGER,
    received_at     TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_repair_photos_key UNIQUE (storage_key)
);

CREATE INDEX ix_repair_photos_ticket ON repair_photos (ticket_id, received_at);

CREATE TRIGGER repair_photos_append_only
    BEFORE UPDATE OR DELETE ON repair_photos
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();
