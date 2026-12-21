-- M2: properties with rooms and items, tenancies with two-party confirmation, invites, and an
-- append-only audit log. Money is stored in paise (BIGINT) to avoid floating-point rounding.

CREATE TABLE properties (
    id              UUID         PRIMARY KEY,
    nickname        VARCHAR(80)  NOT NULL,
    address_line1   VARCHAR(200) NOT NULL,
    address_line2   VARCHAR(200),
    locality        VARCHAR(100),
    city            VARCHAR(100) NOT NULL,
    state           VARCHAR(100) NOT NULL,
    pincode         VARCHAR(6)   NOT NULL,
    property_type   VARCHAR(30)  NOT NULL,
    created_by      UUID         NOT NULL REFERENCES users (id),
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_properties_pincode CHECK (pincode ~ '^[1-9][0-9]{5}$')
);

CREATE TABLE rooms (
    id           UUID         PRIMARY KEY,
    property_id  UUID         NOT NULL REFERENCES properties (id) ON DELETE CASCADE,
    name         VARCHAR(60)  NOT NULL,
    room_type    VARCHAR(30)  NOT NULL,
    position     INTEGER      NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL
);

CREATE INDEX ix_rooms_property ON rooms (property_id, position);

CREATE TABLE room_items (
    id          UUID         PRIMARY KEY,
    room_id     UUID         NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    name        VARCHAR(80)  NOT NULL,
    category    VARCHAR(30)  NOT NULL,
    quantity    INTEGER      NOT NULL DEFAULT 1,
    position    INTEGER      NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_room_items_quantity CHECK (quantity BETWEEN 1 AND 99)
);

CREATE INDEX ix_room_items_room ON room_items (room_id, position);

CREATE TABLE tenancies (
    id                    UUID         PRIMARY KEY,
    property_id           UUID         NOT NULL REFERENCES properties (id),
    status                VARCHAR(30)  NOT NULL,
    monthly_rent_paise    BIGINT       NOT NULL,
    security_deposit_paise BIGINT      NOT NULL,
    rent_due_day          INTEGER      NOT NULL,
    start_date            DATE         NOT NULL,
    end_date              DATE,
    notice_period_days    INTEGER      NOT NULL,
    -- Bumped whenever property details or terms change; every member must confirm the current value.
    terms_version         INTEGER      NOT NULL DEFAULT 1,
    activated_at          TIMESTAMPTZ,
    cancelled_at          TIMESTAMPTZ,
    created_by            UUID         NOT NULL REFERENCES users (id),
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    -- Optimistic locking: concurrent edits and confirmations can't silently overwrite each other.
    lock_version          BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_tenancies_rent CHECK (monthly_rent_paise > 0),
    CONSTRAINT ck_tenancies_deposit CHECK (security_deposit_paise >= 0),
    CONSTRAINT ck_tenancies_due_day CHECK (rent_due_day BETWEEN 1 AND 28),
    CONSTRAINT ck_tenancies_notice CHECK (notice_period_days BETWEEN 0 AND 365),
    CONSTRAINT ck_tenancies_dates CHECK (end_date IS NULL OR end_date > start_date)
);

CREATE INDEX ix_tenancies_property ON tenancies (property_id);

CREATE TABLE tenancy_members (
    id                  UUID         PRIMARY KEY,
    tenancy_id          UUID         NOT NULL REFERENCES tenancies (id) ON DELETE CASCADE,
    user_id             UUID         NOT NULL REFERENCES users (id),
    role                VARCHAR(20)  NOT NULL,
    joined_at           TIMESTAMPTZ  NOT NULL,
    confirmed_version   INTEGER,
    confirmed_at        TIMESTAMPTZ,
    CONSTRAINT uq_tenancy_members_user UNIQUE (tenancy_id, user_id)
);

-- At most one landlord per tenancy; several tenants (flatmates) are allowed.
CREATE UNIQUE INDEX uq_tenancy_members_one_landlord ON tenancy_members (tenancy_id) WHERE role = 'LANDLORD';
CREATE INDEX ix_tenancy_members_user ON tenancy_members (user_id);

CREATE TABLE tenancy_invites (
    id           UUID         PRIMARY KEY,
    tenancy_id   UUID         NOT NULL REFERENCES tenancies (id) ON DELETE CASCADE,
    role         VARCHAR(20)  NOT NULL,
    email        VARCHAR(320),
    token_hash   VARCHAR(64)  NOT NULL,
    created_by   UUID         NOT NULL REFERENCES users (id),
    created_at   TIMESTAMPTZ  NOT NULL,
    expires_at   TIMESTAMPTZ  NOT NULL,
    accepted_by  UUID         REFERENCES users (id),
    accepted_at  TIMESTAMPTZ,
    revoked_at   TIMESTAMPTZ,
    CONSTRAINT uq_tenancy_invites_token UNIQUE (token_hash),
    CONSTRAINT ck_tenancy_invites_email_lowercase CHECK (email IS NULL OR email = lower(email))
);

CREATE INDEX ix_tenancy_invites_tenancy ON tenancy_invites (tenancy_id);

-- Who did what, when. Rows can be added but never changed or removed (enforced below).
CREATE TABLE audit_events (
    id            UUID          PRIMARY KEY,
    tenancy_id    UUID          REFERENCES tenancies (id),
    actor_id      UUID          REFERENCES users (id),
    action        VARCHAR(60)   NOT NULL,
    summary       VARCHAR(500)  NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL
);

CREATE INDEX ix_audit_events_tenancy ON audit_events (tenancy_id, created_at DESC);

CREATE FUNCTION forbid_audit_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_events is append-only';
END;
$$;

CREATE TRIGGER audit_events_append_only
    BEFORE UPDATE OR DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION forbid_audit_change();
