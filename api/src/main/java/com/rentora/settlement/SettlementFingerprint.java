package com.rentora.settlement;

import com.rentora.common.security.Hashing;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * SHA-256 over a canonical text form of the agreed settlement: the totals and every claim with the tenants'
 * response. Stored at agreement and printed on the statement, so a copy can be checked against the record.
 */
final class SettlementFingerprint {

    private SettlementFingerprint() {}

    static String of(Settlement settlement, Settlement.AgreementBasis basis, Settlement.Totals totals, Instant agreedAt,
            List<SettlementClaim> claims) {
        StringBuilder out = new StringBuilder("rentora-settlement-v1\n");
        line(out, "settlement", settlement.getId(), settlement.getTenancyId(), t(settlement.getProposedAt()),
                t(settlement.getResponseDueAt()), t(agreedAt), basis);
        line(out, "totals", totals.deposit(), totals.owedBefore(), totals.deductions(), totals.net());
        for (SettlementClaim c : claims) {
            line(out, "claim", c.getId(), c.getPosition(), c.getKind(), c.getDescription(), c.getOriginalPaise(),
                    c.getAmountPaise(), c.getStatus(), c.getInspectionItemId(), c.getRepairTicketId(), c.getResponseReason(),
                    c.getCounterPaise(), c.getRespondedBy(), t(c.getRespondedAt()));
        }
        return Hashing.sha256Hex(out.toString());
    }

    private static void line(StringBuilder out, Object... fields) {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                out.append('|');
            }
            out.append(fields[i] == null ? "" : fields[i].toString().replace("\\", "\\\\").replace("|", "\\|").replace("\n", "\\n"));
        }
        out.append('\n');
    }

    private static String t(Instant instant) {
        return instant == null ? null : instant.truncatedTo(ChronoUnit.MICROS).toString();
    }
}
