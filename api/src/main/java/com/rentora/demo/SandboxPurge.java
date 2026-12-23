package com.rentora.demo;

import com.rentora.storage.PhotoStorage;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Deletes a demo sandbox and everything in it: both accounts, their tenancies and every record and photo in them.
 *
 * <p>Every statement is scoped to the sandbox's own tenancies and accounts. The database adds a second fence:
 * append-only and locked-inspection rows may only be deleted while {@code rentora.sandbox_purge} is set for this
 * transaction <em>and</em> they belong to a sandbox tenancy (V13). A mistake here fails loudly instead of touching
 * real records. Photos are removed from storage once the rows are gone.
 */
@Component
public class SandboxPurge {

    private static final Logger log = LoggerFactory.getLogger(SandboxPurge.class);

    private static final String T = "(SELECT id FROM tenancies WHERE sandbox_id = :s)";
    private static final String U = "(SELECT id FROM users WHERE sandbox_id = :s)";
    private static final String SETTLEMENTS = "(SELECT id FROM settlements WHERE tenancy_id IN " + T + ")";
    private static final String TICKETS = "(SELECT id FROM repair_tickets WHERE tenancy_id IN " + T + ")";
    private static final String INSPECTIONS = "(SELECT id FROM inspections WHERE tenancy_id IN " + T + ")";
    private static final String ITEMS = "(SELECT id FROM inspection_items WHERE inspection_id IN " + INSPECTIONS + ")";
    private static final String DOCUMENTS = "(SELECT id FROM agreement_documents WHERE tenancy_id IN " + T + ")";

    /** In dependency order: children before parents. */
    static final List<String> STATEMENTS = List.of(
            "DELETE FROM settlement_refunds WHERE settlement_id IN " + SETTLEMENTS,
            "DELETE FROM settlement_events WHERE settlement_id IN " + SETTLEMENTS,
            "DELETE FROM settlement_claims WHERE settlement_id IN " + SETTLEMENTS,
            "DELETE FROM settlements WHERE tenancy_id IN " + T,
            "DELETE FROM repair_photos WHERE ticket_id IN " + TICKETS,
            "DELETE FROM repair_events WHERE ticket_id IN " + TICKETS,
            "DELETE FROM repair_tickets WHERE tenancy_id IN " + T,
            "DELETE FROM rent_reminders WHERE charge_id IN (SELECT id FROM rent_charges WHERE tenancy_id IN " + T + ")",
            "DELETE FROM receipts WHERE tenancy_id IN " + T,
            "DELETE FROM payments WHERE tenancy_id IN " + T,
            "DELETE FROM rent_charges WHERE tenancy_id IN " + T,
            "DELETE FROM journal_lines WHERE entry_id IN (SELECT id FROM journal_entries WHERE tenancy_id IN " + T + ")",
            "DELETE FROM journal_entries WHERE tenancy_id IN " + T,
            "DELETE FROM inspection_amendments WHERE inspection_id IN " + INSPECTIONS,
            "DELETE FROM inspection_item_reviews WHERE item_id IN " + ITEMS,
            "DELETE FROM inspection_photos WHERE inspection_item_id IN " + ITEMS,
            "DELETE FROM inspection_signoffs WHERE inspection_id IN " + INSPECTIONS,
            "DELETE FROM inspection_items WHERE inspection_id IN " + INSPECTIONS,
            "DELETE FROM inspections WHERE tenancy_id IN " + T,
            "DELETE FROM agreement_questions WHERE document_id IN " + DOCUMENTS + " OR asked_by IN " + U,
            "DELETE FROM agreement_clauses WHERE document_id IN " + DOCUMENTS,
            "DELETE FROM agreement_analyses WHERE document_id IN " + DOCUMENTS,
            "DELETE FROM agreement_documents WHERE tenancy_id IN " + T,
            "DELETE FROM issued_documents WHERE tenancy_id IN " + T,
            "DELETE FROM audit_events WHERE tenancy_id IN " + T,
            "DELETE FROM notifications WHERE tenancy_id IN " + T + " OR user_id IN " + U,
            "DELETE FROM tenancy_notices WHERE tenancy_id IN " + T,
            "DELETE FROM tenancy_invites WHERE tenancy_id IN " + T,
            "DELETE FROM tenancy_members WHERE tenancy_id IN " + T,
            "DELETE FROM tenancies WHERE sandbox_id = :s",
            // Every property a sandbox tenancy used was created by a sandbox account (tenancies are created with
            // their property, and real accounts can't create tenancies in a sandbox).
            "DELETE FROM properties WHERE created_by IN " + U,
            "DELETE FROM notification_preferences WHERE user_id IN " + U,
            "DELETE FROM refresh_tokens WHERE user_id IN " + U,
            "UPDATE demo_sandboxes SET tenant_user_id = NULL, landlord_user_id = NULL WHERE id = :s",
            "DELETE FROM users WHERE sandbox_id = :s",
            "DELETE FROM demo_sandboxes WHERE id = :s");

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final PhotoStorage storage;

    public SandboxPurge(JdbcClient jdbc, TransactionTemplate tx, PhotoStorage storage) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.storage = storage;
    }

    /** Deletes the sandbox in one transaction; returns how many stored files were removed afterwards. */
    public int purge(UUID sandboxId) {
        List<String> files = tx.execute(status -> {
            jdbc.sql("SELECT set_config('rentora.sandbox_purge', 'on', true)").query(String.class).single();
            List<String> keys = new ArrayList<>(jdbc.sql("""
                    SELECT p.storage_key FROM inspection_photos p
                    JOIN inspection_items i ON i.id = p.inspection_item_id
                    JOIN inspections n ON n.id = i.inspection_id
                    JOIN tenancies t ON t.id = n.tenancy_id WHERE t.sandbox_id = :s
                    UNION ALL
                    SELECT r.storage_key FROM repair_photos r JOIN repair_tickets k ON k.id = r.ticket_id
                    JOIN tenancies t ON t.id = k.tenancy_id WHERE t.sandbox_id = :s
                    UNION ALL
                    SELECT d.storage_key FROM agreement_documents d JOIN tenancies t ON t.id = d.tenancy_id
                    WHERE t.sandbox_id = :s AND d.storage_key IS NOT NULL""")
                    .param("s", sandboxId).query(String.class).list());
            for (String statement : STATEMENTS) {
                jdbc.sql(statement).param("s", sandboxId).update();
            }
            return keys;
        });
        int removed = 0;
        for (String key : files) {
            try {
                storage.delete(key);
                removed++;
            } catch (RuntimeException e) {
                log.warn("Demo purge: could not delete stored file {}", key, e);
            }
        }
        return removed;
    }

    /** Sandboxes whose time is up. */
    public List<UUID> expired(Instant now) {
        return jdbc.sql("SELECT id FROM demo_sandboxes WHERE expires_at <= ? ORDER BY expires_at LIMIT 100")
                .param(Timestamp.from(now)).query(UUID.class).list();
    }
}
