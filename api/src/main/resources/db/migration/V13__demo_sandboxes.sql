-- M13: the one-click demo (ADR 0018). Each visitor gets a sandbox: two fictional accounts and a seeded tenancy.
-- Sandboxes are isolated from real data by the database itself, and are deleted when they expire.

CREATE TABLE demo_sandboxes (
    id               UUID         PRIMARY KEY,
    tenant_user_id   UUID,
    landlord_user_id UUID,
    created_at       TIMESTAMPTZ  NOT NULL,
    expires_at       TIMESTAMPTZ  NOT NULL
);

CREATE INDEX ix_demo_sandboxes_expires ON demo_sandboxes (expires_at);

-- Null for every real account and tenancy.
ALTER TABLE users ADD COLUMN sandbox_id UUID REFERENCES demo_sandboxes (id);
ALTER TABLE tenancies ADD COLUMN sandbox_id UUID REFERENCES demo_sandboxes (id);
CREATE INDEX ix_users_sandbox ON users (sandbox_id) WHERE sandbox_id IS NOT NULL;
CREATE INDEX ix_tenancies_sandbox ON tenancies (sandbox_id) WHERE sandbox_id IS NOT NULL;

-- Sandbox accounts use the reserved .invalid domain (RFC 2606): no mail can ever be delivered to them, and no
-- real person can sign in as one.
ALTER TABLE users ADD CONSTRAINT users_sandbox_email
    CHECK ((sandbox_id IS NULL) = (email NOT LIKE '%@demo.rentora.invalid'));

ALTER TABLE demo_sandboxes
    ADD CONSTRAINT demo_sandboxes_tenant FOREIGN KEY (tenant_user_id) REFERENCES users (id) DEFERRABLE INITIALLY DEFERRED,
    ADD CONSTRAINT demo_sandboxes_landlord FOREIGN KEY (landlord_user_id) REFERENCES users (id) DEFERRABLE INITIALLY DEFERRED;

-- A tenancy belongs to its creator's world: a sandbox account's tenancies are sandbox tenancies. Set here, not by
-- the application, so no code path can create a tenancy on the wrong side.
CREATE FUNCTION set_tenancy_sandbox() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.sandbox_id := (SELECT sandbox_id FROM users WHERE id = NEW.created_by);
    RETURN NEW;
END;
$$;

CREATE TRIGGER tenancies_sandbox BEFORE INSERT OR UPDATE OF created_by, sandbox_id ON tenancies
    FOR EACH ROW EXECUTE FUNCTION set_tenancy_sandbox();

-- Nobody joins a tenancy from the other side: a demo account can't become a member of a real tenancy, and a real
-- account can't join a demo one. Everything a member can see hangs off membership, so this is the isolation.
CREATE FUNCTION check_member_sandbox() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF (SELECT sandbox_id FROM users WHERE id = NEW.user_id)
            IS DISTINCT FROM (SELECT sandbox_id FROM tenancies WHERE id = NEW.tenancy_id) THEN
        RAISE EXCEPTION 'tenancy % and user % are in different sandboxes', NEW.tenancy_id, NEW.user_id;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER tenancy_members_sandbox BEFORE INSERT OR UPDATE ON tenancy_members
    FOR EACH ROW EXECUTE FUNCTION check_member_sandbox();

-- ---- Deleting an expired sandbox ----
--
-- Evidence tables are append-only and locked inspections can't change: that must stay true for real data.
-- The purge sets rentora.sandbox_purge for its own transaction, and then, and only then, a row may be deleted if
-- it belongs to a sandbox tenancy. Real rows stay undeletable even by the purge.

CREATE FUNCTION sandbox_tenancy_of(tbl TEXT, r JSONB) RETURNS UUID
LANGUAGE plpgsql STABLE AS $$
DECLARE
    t UUID;
BEGIN
    IF r ? 'tenancy_id' THEN
        t := (r ->> 'tenancy_id')::uuid;
    ELSIF tbl IN ('inspection_items', 'inspection_signoffs', 'inspection_amendments') THEN
        SELECT tenancy_id INTO t FROM inspections WHERE id = (r ->> 'inspection_id')::uuid;
    ELSIF tbl = 'inspection_photos' THEN
        SELECT i.tenancy_id INTO t FROM inspection_items it JOIN inspections i ON i.id = it.inspection_id
         WHERE it.id = (r ->> 'inspection_item_id')::uuid;
    ELSIF tbl = 'inspection_item_reviews' THEN
        SELECT i.tenancy_id INTO t FROM inspection_items it JOIN inspections i ON i.id = it.inspection_id
         WHERE it.id = (r ->> 'item_id')::uuid;
    ELSIF tbl = 'journal_lines' THEN
        SELECT tenancy_id INTO t FROM journal_entries WHERE id = (r ->> 'entry_id')::uuid;
    ELSIF tbl IN ('repair_events', 'repair_photos') THEN
        SELECT tenancy_id INTO t FROM repair_tickets WHERE id = (r ->> 'ticket_id')::uuid;
    ELSIF tbl IN ('settlement_events', 'settlement_claims') THEN
        SELECT tenancy_id INTO t FROM settlements WHERE id = (r ->> 'settlement_id')::uuid;
    END IF;
    RETURN t;
END;
$$;

CREATE FUNCTION is_sandbox_purge(tbl TEXT, r JSONB) RETURNS BOOLEAN
LANGUAGE plpgsql STABLE AS $$
BEGIN
    RETURN coalesce(current_setting('rentora.sandbox_purge', true), '') = 'on'
        AND EXISTS (SELECT 1 FROM tenancies WHERE id = sandbox_tenancy_of(tbl, r) AND sandbox_id IS NOT NULL);
END;
$$;

CREATE OR REPLACE FUNCTION forbid_append_only_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' AND is_sandbox_purge(TG_TABLE_NAME, to_jsonb(OLD)) THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION '% is append-only', TG_TABLE_NAME;
END;
$$;

CREATE OR REPLACE FUNCTION forbid_audit_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' AND is_sandbox_purge(TG_TABLE_NAME, to_jsonb(OLD)) THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'audit_events is append-only';
END;
$$;

CREATE OR REPLACE FUNCTION forbid_issued_document_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' AND is_sandbox_purge(TG_TABLE_NAME, to_jsonb(OLD)) THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'issued_documents is append-only';
END;
$$;

CREATE OR REPLACE FUNCTION forbid_locked_inspection_change() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    target UUID;
BEGIN
    IF TG_OP = 'DELETE' AND is_sandbox_purge(TG_TABLE_NAME, to_jsonb(OLD)) THEN
        RETURN OLD;
    END IF;
    IF TG_TABLE_NAME = 'inspections' THEN
        IF OLD.locked_at IS NOT NULL THEN
            RAISE EXCEPTION 'inspection % is locked', OLD.id;
        END IF;
        RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
    ELSIF TG_TABLE_NAME = 'inspection_items' THEN
        target := OLD.inspection_id;
    ELSIF TG_TABLE_NAME = 'inspection_signoffs' THEN
        target := OLD.inspection_id;
    ELSIF TG_TABLE_NAME = 'inspection_photos' THEN
        SELECT i.inspection_id INTO target FROM inspection_items i WHERE i.id = OLD.inspection_item_id;
    ELSIF TG_TABLE_NAME = 'inspection_item_reviews' THEN
        SELECT i.inspection_id INTO target FROM inspection_items i WHERE i.id = OLD.item_id;
    END IF;
    IF EXISTS (SELECT 1 FROM inspections WHERE id = target AND locked_at IS NOT NULL) THEN
        RAISE EXCEPTION 'inspection % is locked', target;
    END IF;
    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$;

CREATE OR REPLACE FUNCTION forbid_agreed_claim_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' AND is_sandbox_purge(TG_TABLE_NAME, to_jsonb(OLD)) THEN
        RETURN OLD;
    END IF;
    IF EXISTS (SELECT 1 FROM settlements s WHERE s.id = OLD.settlement_id AND s.agreed_at IS NOT NULL) THEN
        RAISE EXCEPTION 'settlement % is agreed; its claims can no longer change', OLD.settlement_id;
    END IF;
    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$;
