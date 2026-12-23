package com.rentora.agreement;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** SQL for agreements. Plain JDBC: the rows are written once and read whole, so entities would add nothing. */
@Repository
class AgreementStore {

    record Document(UUID id, UUID tenancyId, UUID uploadedBy, String source, String fileName, String storageKey, long sizeBytes,
            int pageCount, int charCount, String textSha256, Instant createdAt) {}

    record StoredAnalysis(UUID id, UUID requestedBy, String engine, String model, String promptVersion, String result, long latencyMs,
            Instant createdAt) {}

    record StoredQuestion(UUID id, String question, String result, Instant createdAt) {}

    private final JdbcClient jdbc;

    AgreementStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Document> document(UUID tenancyId) {
        return jdbc.sql("""
                SELECT id, tenancy_id, uploaded_by, source, file_name, storage_key, size_bytes, page_count, char_count, text_sha256, created_at
                FROM agreement_documents WHERE tenancy_id = ?""")
                .param(tenancyId)
                .query((rs, n) -> new Document(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getLong(7), rs.getInt(8), rs.getInt(9), rs.getString(10),
                        rs.getTimestamp(11).toInstant()))
                .optional();
    }

    /** Locks the tenancy's agreement row (if any) for the rest of the transaction. */
    void lock(UUID tenancyId) {
        jdbc.sql("SELECT id FROM tenancies WHERE id = ? FOR UPDATE").param(tenancyId).query().singleColumn();
    }

    void insert(Document d, List<Clause> clauses) {
        jdbc.sql("""
                INSERT INTO agreement_documents (id, tenancy_id, uploaded_by, source, file_name, storage_key, size_bytes, page_count,
                  char_count, text_sha256, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(d.id(), d.tenancyId(), d.uploadedBy(), d.source(), d.fileName(), d.storageKey(), d.sizeBytes(), d.pageCount(),
                        d.charCount(), d.textSha256(), Timestamp.from(d.createdAt()))
                .update();
        for (Clause c : clauses) {
            jdbc.sql("INSERT INTO agreement_clauses (document_id, ordinal, label, page, text) VALUES (?, ?, ?, ?, ?)")
                    .params(d.id(), c.ordinal(), c.label(), c.page(), c.text())
                    .update();
        }
    }

    void delete(UUID documentId) {
        jdbc.sql("DELETE FROM agreement_documents WHERE id = ?").param(documentId).update();
    }

    List<Clause> clauses(UUID documentId) {
        return jdbc.sql("SELECT ordinal, label, page, text FROM agreement_clauses WHERE document_id = ? ORDER BY ordinal")
                .param(documentId)
                .query((rs, n) -> new Clause(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getString(4)))
                .list();
    }

    void insertAnalysis(UUID id, UUID documentId, UUID requestedBy, AgreementExplainer.Explanation e, String result, Instant now) {
        jdbc.sql("""
                INSERT INTO agreement_analyses (id, document_id, requested_by, engine, model, prompt_version, result, latency_ms,
                  prompt_tokens, completion_tokens, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(id, documentId, requestedBy, e.analysis().engine(), e.analysis().model(), e.promptVersion(), result,
                        e.latencyMillis(), e.promptTokens(), e.completionTokens(), Timestamp.from(now))
                .update();
    }

    Optional<StoredAnalysis> latestAnalysis(UUID documentId) {
        return jdbc.sql("""
                SELECT id, requested_by, engine, model, prompt_version, result, latency_ms, created_at FROM agreement_analyses
                WHERE document_id = ? ORDER BY created_at DESC, id LIMIT 1""")
                .param(documentId)
                .query((rs, n) -> new StoredAnalysis(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getLong(7), rs.getTimestamp(8).toInstant()))
                .optional();
    }

    void insertQuestion(UUID id, UUID documentId, UUID askedBy, String question, String result, Instant now) {
        jdbc.sql("INSERT INTO agreement_questions (id, document_id, asked_by, question, result, created_at) VALUES (?, ?, ?, ?, ?, ?)")
                .params(id, documentId, askedBy, question, result, Timestamp.from(now))
                .update();
    }

    List<StoredQuestion> questions(UUID documentId, UUID askedBy, int limit) {
        return jdbc.sql("""
                SELECT id, question, result, created_at FROM agreement_questions
                WHERE document_id = ? AND asked_by = ? ORDER BY created_at DESC, id LIMIT ?""")
                .params(documentId, askedBy, limit)
                .query((rs, n) -> new StoredQuestion(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3),
                        rs.getTimestamp(4).toInstant()))
                .list();
    }
}
