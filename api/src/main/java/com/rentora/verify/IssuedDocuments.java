package com.rentora.verify;

import com.rentora.common.security.Hashing;
import com.rentora.config.RentoraProperties;
import com.rentora.report.PdfComposer.Verification;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The register of PDFs Rentora has issued. Each gets a random code (60 bits, so codes can't be guessed or
 * enumerated), printed on the PDF with a QR code; the SHA-256 of the finished file is stored, so anyone holding a
 * copy can check at {@code /verify/CODE} that it's exactly what Rentora issued (ADR 0014).
 */
@Service
public class IssuedDocuments {

    /** Crockford's base32: no I, L, O or U, so codes survive being read aloud or retyped. */
    static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    static final int LENGTH = 12;

    public enum Kind {
        MOVE_IN_REPORT("Move-in inspection report"),
        MOVE_OUT_REPORT("Move-out inspection report"),
        RENT_RECEIPT("Rent receipt"),
        SETTLEMENT_STATEMENT("Deposit settlement statement");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record Issued(String code, Kind kind, UUID tenancyId, String title, String sha256, long sizeBytes, int pages,
            Instant issuedAt, String city) {}

    private final JdbcClient jdbc;
    private final RentoraProperties app;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public IssuedDocuments(JdbcClient jdbc, RentoraProperties app, Clock clock) {
        this.jdbc = jdbc;
        this.app = app;
        this.clock = clock;
    }

    /** A fresh code and its public link, to print on the PDF before it is finished. */
    public Verification newVerification() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return new Verification(code.toString(), app.webUrl().replaceAll("/+$", "") + "/verify/" + code);
    }

    /**
     * Records the finished PDF. Its own transaction, so it's kept even when the PDF was rendered inside a read-only
     * one, and so a document handed out is always on the register.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Verification verification, Kind kind, UUID tenancyId, UUID issuedTo, String title, byte[] pdf, int pages) {
        jdbc.sql("""
                INSERT INTO issued_documents (code, kind, tenancy_id, issued_to, title, sha256, size_bytes, pages, issued_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(verification.code(), kind.name(), tenancyId, issuedTo, title.length() > 200 ? title.substring(0, 200) : title,
                        Hashing.sha256Hex(pdf), pdf.length, pages, Timestamp.from(clock.instant()))
                .update();
    }

    /** Accepts the code as people type it: any case, with dashes or spaces, O for 0 and I or L for 1. */
    public static Optional<String> normalize(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String code = input.toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "").replace('O', '0').replace('I', '1').replace('L', '1');
        return code.length() == LENGTH && code.chars().allMatch(c -> ALPHABET.indexOf(c) >= 0) ? Optional.of(code) : Optional.empty();
    }

    @Transactional(readOnly = true)
    public Optional<Issued> find(String code) {
        return jdbc.sql("""
                SELECT d.code, d.kind, d.tenancy_id, d.title, d.sha256, d.size_bytes, d.pages, d.issued_at, p.city
                FROM issued_documents d JOIN tenancies t ON t.id = d.tenancy_id JOIN properties p ON p.id = t.property_id
                WHERE d.code = ?""")
                .param(code)
                .query((rs, n) -> new Issued(rs.getString(1), Kind.valueOf(rs.getString(2)), rs.getObject(3, UUID.class), rs.getString(4),
                        rs.getString(5), rs.getLong(6), rs.getInt(7), rs.getTimestamp(8).toInstant(), rs.getString(9)))
                .optional();
    }
}
