-- M4: review, sign-off and lock for inspections, plus append-only corrections after locking.

ALTER TABLE inspections
    ADD COLUMN review_deadline TIMESTAMPTZ,
    ADD COLUMN locked_at       TIMESTAMPTZ,
    ADD COLUMN record_hash     VARCHAR(64);

-- RECORD: taken during the walkthrough. DISPUTE: added by a reviewer to back up a disagreement.
ALTER TABLE inspection_photos
    ADD COLUMN purpose VARCHAR(20) NOT NULL DEFAULT 'RECORD';

-- Each reviewer's decision on each item.
CREATE TABLE inspection_item_reviews (
    id           UUID           PRIMARY KEY,
    item_id      UUID           NOT NULL REFERENCES inspection_items (id) ON DELETE CASCADE,
    reviewer_id  UUID           NOT NULL REFERENCES users (id),
    decision     VARCHAR(20)    NOT NULL,
    comment      VARCHAR(1000),
    decided_at   TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_item_reviews UNIQUE (item_id, reviewer_id),
    CONSTRAINT ck_item_reviews_dispute_comment CHECK (decision <> 'DISPUTED' OR comment IS NOT NULL)
);

CREATE TABLE inspection_signoffs (
    id             UUID          PRIMARY KEY,
    inspection_id  UUID          NOT NULL REFERENCES inspections (id) ON DELETE CASCADE,
    user_id        UUID          NOT NULL REFERENCES users (id),
    role           VARCHAR(20)   NOT NULL,
    outcome        VARCHAR(20)   NOT NULL,
    signed_at      TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_signoffs UNIQUE (inspection_id, user_id)
);

-- Notes added after locking. The original record is never edited; corrections are appended.
CREATE TABLE inspection_amendments (
    id             UUID           PRIMARY KEY,
    inspection_id  UUID           NOT NULL REFERENCES inspections (id),
    item_id        UUID           REFERENCES inspection_items (id),
    author_id      UUID           NOT NULL REFERENCES users (id),
    text           VARCHAR(2000)  NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL
);

CREATE INDEX ix_amendments_inspection ON inspection_amendments (inspection_id, created_at);

-- Generic guard for append-only tables.
CREATE FUNCTION forbid_append_only_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% is append-only', TG_TABLE_NAME;
END;
$$;

CREATE TRIGGER inspection_amendments_append_only
    BEFORE UPDATE OR DELETE ON inspection_amendments
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();

-- Once an inspection is locked, the database itself refuses any change to it or anything it contains,
-- so a bug or a compromised account can't quietly rewrite signed evidence.
CREATE FUNCTION forbid_locked_inspection_change() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    target UUID;
BEGIN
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

CREATE TRIGGER inspections_locked BEFORE UPDATE OR DELETE ON inspections
    FOR EACH ROW EXECUTE FUNCTION forbid_locked_inspection_change();
CREATE TRIGGER inspection_items_locked BEFORE UPDATE OR DELETE ON inspection_items
    FOR EACH ROW EXECUTE FUNCTION forbid_locked_inspection_change();
CREATE TRIGGER inspection_photos_locked BEFORE UPDATE OR DELETE ON inspection_photos
    FOR EACH ROW EXECUTE FUNCTION forbid_locked_inspection_change();
CREATE TRIGGER inspection_item_reviews_locked BEFORE UPDATE OR DELETE ON inspection_item_reviews
    FOR EACH ROW EXECUTE FUNCTION forbid_locked_inspection_change();
CREATE TRIGGER inspection_signoffs_locked BEFORE UPDATE OR DELETE ON inspection_signoffs
    FOR EACH ROW EXECUTE FUNCTION forbid_locked_inspection_change();
