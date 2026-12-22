-- M7: settling the security deposit at the end of a tenancy. The landlord proposes deductions with
-- evidence, the tenants accept or dispute each one, and the agreed result is posted to the ledger.

CREATE TABLE settlements (
    id                    UUID          PRIMARY KEY,
    tenancy_id            UUID          NOT NULL REFERENCES tenancies (id),
    status                VARCHAR(20)   NOT NULL,
    created_by            UUID          NOT NULL REFERENCES users (id),
    created_at            TIMESTAMPTZ   NOT NULL,
    proposed_at           TIMESTAMPTZ,
    response_due_at       TIMESTAMPTZ,
    agreed_at             TIMESTAMPTZ,
    -- ALL_ACCEPTED (every claim accepted or withdrawn) or DEADLINE_PASSED (unanswered claims deemed accepted).
    agreement_basis       VARCHAR(20),
    -- Frozen at agreement: deposit charged, owed by tenants before deductions, deductions, and the result
    -- (positive: landlord refunds; negative: tenants still owe).
    deposit_paise         BIGINT,
    owed_before_paise     BIGINT,
    deductions_paise      BIGINT,
    net_paise             BIGINT,
    record_hash           VARCHAR(64),
    settled_at            TIMESTAMPTZ,
    updated_at            TIMESTAMPTZ   NOT NULL,
    lock_version          BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_settlements_tenancy UNIQUE (tenancy_id)
);

CREATE TABLE settlement_claims (
    id                    UUID           PRIMARY KEY,
    settlement_id         UUID           NOT NULL REFERENCES settlements (id),
    position              INTEGER        NOT NULL,
    kind                  VARCHAR(20)    NOT NULL,
    description           VARCHAR(1000)  NOT NULL,
    original_paise        BIGINT         NOT NULL,
    amount_paise          BIGINT         NOT NULL,
    inspection_item_id    UUID           REFERENCES inspection_items (id),
    repair_ticket_id      UUID           REFERENCES repair_tickets (id),
    status                VARCHAR(20)    NOT NULL,
    response_reason       VARCHAR(1000),
    counter_paise         BIGINT,
    responded_by          UUID           REFERENCES users (id),
    responded_at          TIMESTAMPTZ,
    created_at            TIMESTAMPTZ    NOT NULL,
    updated_at            TIMESTAMPTZ    NOT NULL,
    lock_version          BIGINT         NOT NULL DEFAULT 0,
    CONSTRAINT ck_settlement_claims_amount CHECK (amount_paise > 0 AND original_paise > 0 AND amount_paise <= original_paise),
    CONSTRAINT ck_settlement_claims_counter CHECK (counter_paise IS NULL OR (counter_paise >= 0 AND counter_paise < original_paise))
);

CREATE INDEX ix_settlement_claims_settlement ON settlement_claims (settlement_id, position);

-- Refunds the landlord says they sent. The tenant confirms or reports it never arrived.
CREATE TABLE settlement_refunds (
    id               UUID          PRIMARY KEY,
    settlement_id    UUID          NOT NULL REFERENCES settlements (id),
    amount_paise     BIGINT        NOT NULL,
    method           VARCHAR(20)   NOT NULL,
    paid_on          DATE          NOT NULL,
    reference        VARCHAR(100),
    recorded_by      UUID          NOT NULL REFERENCES users (id),
    recorded_at      TIMESTAMPTZ   NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    decided_by       UUID          REFERENCES users (id),
    decided_at       TIMESTAMPTZ,
    decision_reason  VARCHAR(300),
    lock_version     BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_settlement_refunds_amount CHECK (amount_paise > 0)
);

-- Everything that happened, in order. Append-only.
CREATE TABLE settlement_events (
    id             UUID           PRIMARY KEY,
    settlement_id  UUID           NOT NULL REFERENCES settlements (id),
    actor_id       UUID           REFERENCES users (id),
    kind           VARCHAR(30)    NOT NULL,
    message        VARCHAR(1000),
    created_at     TIMESTAMPTZ    NOT NULL
);

CREATE INDEX ix_settlement_events_settlement ON settlement_events (settlement_id, created_at);

CREATE TRIGGER settlement_events_append_only
    BEFORE UPDATE OR DELETE ON settlement_events
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();

-- Once agreed, the claims are part of the record and can't change.
CREATE FUNCTION forbid_agreed_claim_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM settlements s WHERE s.id = OLD.settlement_id AND s.agreed_at IS NOT NULL) THEN
        RAISE EXCEPTION 'settlement % is agreed; its claims can no longer change', OLD.settlement_id;
    END IF;
    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$;

CREATE TRIGGER settlement_claims_frozen
    BEFORE UPDATE OR DELETE ON settlement_claims
    FOR EACH ROW EXECUTE FUNCTION forbid_agreed_claim_change();

-- Agreed deductions become charges, so the rent statement and allocation include them.
ALTER TABLE rent_charges DROP CONSTRAINT ck_rent_charges_amount;
ALTER TABLE rent_charges ADD CONSTRAINT ck_rent_charges_amount CHECK (
    (kind = 'RENT_ADJUSTMENT' AND amount_paise <> 0) OR (kind <> 'RENT_ADJUSTMENT' AND amount_paise > 0));
ALTER TABLE rent_charges DROP CONSTRAINT ck_rent_charges_period;
ALTER TABLE rent_charges ADD CONSTRAINT ck_rent_charges_period CHECK (
    (kind IN ('RENT', 'RENT_ADJUSTMENT') AND period ~ '^[0-9]{4}-[0-9]{2}$')
    OR (kind IN ('DEPOSIT', 'DEDUCTION') AND period IS NULL));
