package com.rentora.agreement;

import com.rentora.agreement.Analysis.Point;
import com.rentora.agreement.Analysis.WatchOut;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class AgreementViews {

    private AgreementViews() {}

    public record AgreementView(
            @Nullable DocumentView document,
            List<ClauseView> clauses,
            @Nullable AnalysisView analysis,
            List<Comparison> comparison,
            List<QuestionView> questions,
            AiInfo ai,
            Actions actions) {}

    public record DocumentView(UUID id, @Schema(allowableValues = {"PDF", "TEXT"}) String source, String fileName, int pageCount, String uploadedBy, boolean uploadedByMe,
            Instant uploadedAt, boolean hasFile) {}

    public record ClauseView(int number, String label, int page, String text) {}

    public record AnalysisView(UUID id, @Schema(allowableValues = {"rules", "ai"}) String engine, @Nullable String model, Instant createdAt, String requestedBy, List<Point> summary,
            List<TermView> terms, List<WatchOut> watchOuts, List<String> notes, int verifiedCount, int itemCount) {}

    public record TermView(TermKey key, String label, TermKey.Unit unit, @Nullable Long amount, @Nullable LocalDate date, @Nullable String value, String summary,
            @Nullable String evidence, List<Integer> citations, boolean verified) {}

    /**
     * How a term in the agreement compares with what both parties recorded in Rentora.
     *
     * @param status {@code MATCH}, {@code DIFFERS}, or {@code NOT_IN_RENTORA}
     */
    public record Comparison(TermKey key, String label, @Nullable String agreement, String rentora,
            @Schema(allowableValues = {"MATCH", "DIFFERS", "NOT_IN_RENTORA"}) String status, List<Integer> citations,
            boolean verified) {}

    public record QuestionView(UUID id, String question, Instant askedAt, boolean answered, String answer, @Nullable String evidence,
            List<Integer> citations, boolean verified, List<Integer> relevant,
            @Schema(allowableValues = {"rules", "ai"}) String engine) {}

    /** @param providerName who the text goes to when explained, or null when only the built-in reader is used */
    public record AiInfo(boolean enabled, @Nullable String providerName) {}

    public record Actions(boolean upload, boolean delete, boolean analyze, boolean ask) {}

    public record TextRequest(
            @Size(max = 200) @Nullable String title,
            @NotBlank @Size(min = 200, max = PdfText.MAX_CHARS, message = "Paste between 200 and 150,000 characters") String text) {}

    public record QuestionRequest(@NotBlank @Size(min = 3, max = 500) String question) {}
}
