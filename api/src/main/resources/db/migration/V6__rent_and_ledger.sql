-- M5: rent charges, payments (online through a gateway, or offline), receipts, reminders, and a
-- double-entry ledger. Amounts are whole paise (BIGINT).

-- ---------------------------------------------------------------------------------------------------
-- Ledger. Every money event is a journal entry whose lines balance (total debits = total credits).
-- Entries are never changed or removed; a mistake is corrected by posting a reversing entry.
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE journal_entries (
    id               UUID          PRIMARY KEY,
    tenancy_id       UUID          NOT NULL REFERENCES tenancies (id),
    kind             VARCHAR(30)   NOT NULL,
    -- The thing this entry is about (a charge or a payment). One entry per (kind, reference), so
    -- retried webhooks or jobs can't post the same event twice.
    reference_id     UUID          NOT NULL,
    effective_date   DATE          NOT NULL,
    description      VARCHAR(200)  NOT NULL,
    posted_at        TIMESTAMPTZ   NOT NULL,
    reverses_id      UUID          REFERENCES journal_entries (id),
    CONSTRAINT uq_journal_entries_reference UNIQUE (kind, reference_id)
);

CREATE INDEX ix_journal_entries_tenancy ON journal_entries (tenancy_id, effective_date, posted_at);

CREATE TABLE journal_lines (
    id            UUID          PRIMARY KEY,
    entry_id      UUID          NOT NULL REFERENCES journal_entries (id),
    account       VARCHAR(30)   NOT NULL,
    debit_paise   BIGINT        NOT NULL DEFAULT 0,
    credit_paise  BIGINT        NOT NULL DEFAULT 0,
    -- Exactly one side per line, and never negative.
    CONSTRAINT ck_journal_lines_one_side CHECK (
        (debit_paise > 0 AND credit_paise = 0) OR (credit_paise > 0 AND debit_paise = 0))
);

CREATE INDEX ix_journal_lines_entry ON journal_lines (entry_id);

-- Checked when the transaction commits, after all of an entry's lines exist.
CREATE FUNCTION check_journal_entry_balanced() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    entry UUID;
    debits BIGINT;
    credits BIGINT;
    line_count INTEGER;
BEGIN
    IF TG_TABLE_NAME = 'journal_entries' THEN
        entry := NEW.id;
    ELSE
        entry := NEW.entry_id;
    END IF;
    SELECT coalesce(sum(debit_paise), 0), coalesce(sum(credit_paise), 0), count(*)
      INTO debits, credits, line_count
      FROM journal_lines WHERE entry_id = entry;
    IF line_count < 2 OR debits <> credits THEN
        RAISE EXCEPTION 'journal entry % is unbalanced (debits %, credits %, lines %)', entry, debits, credits, line_count;
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER journal_entries_balanced
    AFTER INSERT ON journal_entries DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_journal_entry_balanced();

CREATE CONSTRAINT TRIGGER journal_lines_balanced
    AFTER INSERT ON journal_lines DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_journal_entry_balanced();

CREATE TRIGGER journal_entries_append_only
    BEFORE UPDATE OR DELETE ON journal_entries
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();

CREATE TRIGGER journal_lines_append_only
    BEFORE UPDATE OR DELETE ON journal_lines
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();

-- ---------------------------------------------------------------------------------------------------
-- Charges: what tenants owe (monthly rent, the security deposit). Generated from the agreed terms.
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE rent_charges (
    id            UUID          PRIMARY KEY,
    tenancy_id    UUID          NOT NULL REFERENCES tenancies (id),
    kind          VARCHAR(20)   NOT NULL,
    -- 'YYYY-MM' for rent; NULL for the deposit.
    period        VARCHAR(7),
    due_date      DATE          NOT NULL,
    amount_paise  BIGINT        NOT NULL,
    label         VARCHAR(80)   NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_rent_charges_amount CHECK (amount_paise > 0),
    CONSTRAINT ck_rent_charges_period CHECK (
        (kind = 'RENT' AND period ~ '^[0-9]{4}-[0-9]{2}$') OR (kind = 'DEPOSIT' AND period IS NULL))
);

-- One charge per month (and one deposit) per tenancy, however often generation runs.
CREATE UNIQUE INDEX uq_rent_charges_period ON rent_charges (tenancy_id, kind, coalesce(period, '-'));
CREATE INDEX ix_rent_charges_due ON rent_charges (tenancy_id, due_date);

CREATE TRIGGER rent_charges_append_only
    BEFORE UPDATE OR DELETE ON rent_charges
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();

-- ---------------------------------------------------------------------------------------------------
-- Payments: online (gateway order → captured/failed) or offline (cash, UPI, bank transfer...).
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE payments (
    id                  UUID          PRIMARY KEY,
    tenancy_id          UUID          NOT NULL REFERENCES tenancies (id),
    payer_id            UUID          NOT NULL REFERENCES users (id),
    recorded_by         UUID          NOT NULL REFERENCES users (id),
    amount_paise        BIGINT        NOT NULL,
    method              VARCHAR(20)   NOT NULL,
    status              VARCHAR(30)   NOT NULL,
    paid_on             DATE,
    reference           VARCHAR(100),
    note                VARCHAR(500),
    gateway_order_id    VARCHAR(64),
    gateway_payment_id  VARCHAR(64),
    failure_reason      VARCHAR(300),
    created_at          TIMESTAMPTZ   NOT NULL,
    settled_at          TIMESTAMPTZ,
    decided_by          UUID          REFERENCES users (id),
    decided_at          TIMESTAMPTZ,
    decision_reason     VARCHAR(300),
    lock_version        BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_payments_amount CHECK (amount_paise > 0),
    CONSTRAINT uq_payments_order UNIQUE (gateway_order_id),
    CONSTRAINT uq_payments_gateway_payment UNIQUE (gateway_payment_id)
);

CREATE INDEX ix_payments_tenancy ON payments (tenancy_id, created_at DESC);
CREATE INDEX ix_payments_open_orders ON payments (created_at) WHERE status = 'CREATED';

-- Webhook deliveries already handled, so a redelivered event is acknowledged without acting twice.
CREATE TABLE gateway_events (
    event_id      VARCHAR(100)  PRIMARY KEY,
    event_type    VARCHAR(60)   NOT NULL,
    received_at   TIMESTAMPTZ   NOT NULL,
    outcome       VARCHAR(200)  NOT NULL
);

-- ---------------------------------------------------------------------------------------------------
-- Receipts: issued once per settled payment, with the allocation frozen at that moment.
-- ---------------------------------------------------------------------------------------------------

CREATE SEQUENCE receipt_number_seq START 1001;

CREATE TABLE receipts (
    id             UUID          PRIMARY KEY,
    payment_id     UUID          NOT NULL REFERENCES payments (id),
    tenancy_id     UUID          NOT NULL REFERENCES tenancies (id),
    number         VARCHAR(30)   NOT NULL,
    issued_at      TIMESTAMPTZ   NOT NULL,
    amount_paise   BIGINT        NOT NULL,
    -- One line per charge this payment paid towards: "label|paise", newline separated.
    applied_to     TEXT          NOT NULL,
    advance_paise  BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_receipts_payment UNIQUE (payment_id),
    CONSTRAINT uq_receipts_number UNIQUE (number)
);

CREATE TRIGGER receipts_append_only
    BEFORE UPDATE OR DELETE ON receipts
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();

-- ---------------------------------------------------------------------------------------------------
-- Reminders: one row per (charge, stage) ever sent, so the daily job never emails twice.
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE rent_reminders (
    id          UUID          PRIMARY KEY,
    charge_id   UUID          NOT NULL REFERENCES rent_charges (id),
    stage       VARCHAR(20)   NOT NULL,
    sent_at     TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_rent_reminders_stage UNIQUE (charge_id, stage)
);
