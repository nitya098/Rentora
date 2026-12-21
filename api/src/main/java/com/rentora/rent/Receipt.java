package com.rentora.rent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Proof of a settled payment. Issued once, never changed (append-only in the database). What the payment
 * was applied to is frozen here, so the receipt reads the same later even if other payments are voided.
 */
@Entity
@Immutable
@Table(name = "receipts")
public class Receipt {

    @Id
    private UUID id;

    @Column(name = "payment_id", nullable = false)
    private UUID paymentId;

    @Column(name = "tenancy_id", nullable = false)
    private UUID tenancyId;

    @Column(nullable = false, length = 30)
    private String number;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(name = "applied_to", nullable = false)
    private String appliedTo;

    @Column(name = "advance_paise", nullable = false)
    private long advancePaise;

    protected Receipt() {
        // for JPA
    }

    Receipt(Payment payment, String number, Instant issuedAt, List<Allocation.Applied> applied) {
        this.id = UUID.randomUUID();
        this.paymentId = payment.getId();
        this.tenancyId = payment.getTenancyId();
        this.number = number;
        this.issuedAt = issuedAt;
        this.amountPaise = payment.getAmountPaise();
        StringBuilder lines = new StringBuilder();
        long total = 0;
        for (Allocation.Applied a : applied) {
            lines.append(a.label().replace('|', '/').replace('\n', ' ')).append('|').append(a.paise()).append('\n');
            total += a.paise();
        }
        this.appliedTo = lines.toString();
        this.advancePaise = amountPaise - total;
    }

    public record Line(String label, long paise) {}

    public List<Line> appliedLines() {
        List<Line> lines = new ArrayList<>();
        for (String line : appliedTo.split("\n")) {
            int bar = line.lastIndexOf('|');
            if (bar > 0) {
                lines.add(new Line(line.substring(0, bar), Long.parseLong(line.substring(bar + 1))));
            }
        }
        return lines;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public UUID getTenancyId() {
        return tenancyId;
    }

    public String getNumber() {
        return number;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public long getAdvancePaise() {
        return advancePaise;
    }
}
