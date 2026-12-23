package com.rentora.agreement;

import com.rentora.agreement.AgreementStore.Document;
import com.rentora.agreement.AgreementStore.StoredAnalysis;
import com.rentora.agreement.AgreementStore.StoredQuestion;
import com.rentora.agreement.AgreementViews.Actions;
import com.rentora.agreement.AgreementViews.AgreementView;
import com.rentora.agreement.AgreementViews.AiInfo;
import com.rentora.agreement.AgreementViews.AnalysisView;
import com.rentora.agreement.AgreementViews.ClauseView;
import com.rentora.agreement.AgreementViews.Comparison;
import com.rentora.agreement.AgreementViews.DocumentView;
import com.rentora.agreement.AgreementViews.QuestionView;
import com.rentora.agreement.AgreementViews.TermView;
import com.rentora.agreement.Analysis.Point;
import com.rentora.agreement.Analysis.Term;
import com.rentora.agreement.Analysis.WatchOut;
import com.rentora.ai.AiProperties;
import com.rentora.audit.AuditLog;
import com.rentora.common.ratelimit.RateLimiter;
import com.rentora.common.security.Hashing;
import com.rentora.common.web.ApiException;
import com.rentora.demo.Sandboxes;
import com.rentora.storage.PhotoStorage;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyStatus;
import com.rentora.tenancy.TenancyTerms;
import com.rentora.user.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

/**
 * The tenancy's agreement: upload (PDF or pasted text), explanation, questions. Either party can do all of
 * it. AI calls run outside any database transaction, since they can take tens of seconds.
 */
@Service
public class AgreementService {

    static final int QUESTION_HISTORY = 20;

    private final TenancyAccess access;
    private final AgreementStore store;
    private final AgreementExplainer explainer;
    private final PhotoStorage storage;
    private final RateLimiter rateLimiter;
    private final AiProperties ai;
    private final AuditLog audit;
    private final UserRepository users;
    private final JsonMapper json;
    private final TransactionTemplate tx;
    private final Clock clock;

    private final Sandboxes sandboxes;


    public AgreementService(TenancyAccess access, AgreementStore store, AgreementExplainer explainer, PhotoStorage storage,
            RateLimiter rateLimiter, AiProperties ai, AuditLog audit, UserRepository users, JsonMapper json, TransactionTemplate tx,
            Clock clock, Sandboxes sandboxes) {

        this.sandboxes = sandboxes;
        this.access = access;
        this.store = store;
        this.explainer = explainer;
        this.storage = storage;
        this.rateLimiter = rateLimiter;
        this.ai = ai;
        this.audit = audit;
        this.users = users;
        this.json = json;
        this.tx = tx;
        this.clock = clock;
    }

    public AgreementView view(UUID tenancyId, UUID userId) {
        TenancyInfo tenancy = member(tenancyId, userId);
        return tx.execute(s -> render(tenancy, userId, store.document(tenancyId)));
    }

    public AgreementView uploadPdf(UUID tenancyId, UUID userId, MultipartFile file) {
        TenancyInfo tenancy = requireOpen(tenancyId, userId);
        if (file == null || file.isEmpty()) {
            throw PdfText.invalid("Choose a PDF to upload.");
        }
        if (file.getSize() > PdfText.MAX_BYTES) {
            throw PdfText.invalid("The PDF must be under 10 MB.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw PdfText.invalid("The upload didn't arrive in one piece. Try again.");
        }
        List<String> pages = PdfText.pages(bytes);
        String name = fileName(file.getOriginalFilename(), "Agreement.pdf");
        String key = "agreements/" + tenancyId + "/" + UUID.randomUUID() + ".pdf";
        storage.put(key, bytes, "application/pdf");
        try {
            return save(tenancy, userId, "PDF", name, key, bytes.length, pages);
        } catch (RuntimeException e) {
            storage.delete(key);
            throw e;
        }
    }

    public AgreementView uploadText(UUID tenancyId, UUID userId, AgreementViews.TextRequest request) {
        TenancyInfo tenancy = requireOpen(tenancyId, userId);
        String text = request.text().replace("\r\n", "\n").replace('\u00A0', ' ');
        String title = request.title() == null || request.title().isBlank() ? "Pasted agreement" : request.title().strip();
        return save(tenancy, userId, "TEXT", title, null, text.getBytes(StandardCharsets.UTF_8).length, List.of(text));
    }

    public AgreementView delete(UUID tenancyId, UUID userId) {
        TenancyInfo tenancy = requireOpen(tenancyId, userId);
        return tx.execute(s -> {
            store.lock(tenancyId);
            Document doc = store.document(tenancyId).orElseThrow(AgreementService::noAgreement);
            if (!doc.uploadedBy().equals(userId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Not yours", "Only the person who uploaded the agreement can remove it.");
            }
            store.delete(doc.id());
            deleteFileAfterCommit(doc.storageKey());
            audit.record(tenancyId, userId, "AGREEMENT_REMOVED", name(userId) + " removed the rental agreement (" + doc.fileName() + ")");
            return render(tenancy, userId, Optional.empty());
        });
    }

    public AgreementView analyze(UUID tenancyId, UUID userId) {
        TenancyInfo tenancy = member(tenancyId, userId);
        Document doc = store.document(tenancyId).orElseThrow(AgreementService::noAgreement);
        rateLimiter.check("agreement-analysis:" + tenancyId, explainer.aiEnabled() && !sandboxes.isSandboxTenancy(tenancyId) ? ai.analysesPerDay() : 50, Duration.ofDays(1));
        List<Clause> clauses = store.clauses(doc.id());
        // Demo sandboxes never send text to the AI provider: it costs money and the demo must stay self-contained.
        AgreementExplainer.Explanation explanation = explainer.explain(clauses, !sandboxes.isSandboxTenancy(tenancyId));
        String result = json.writeValueAsString(explanation.analysis());
        Instant now = clock.instant();
        return tx.execute(s -> {
            // The agreement may have been replaced while the AI was thinking; don't attach a stale reading.
            Document current = store.document(tenancyId).orElseThrow(AgreementService::noAgreement);
            if (!current.id().equals(doc.id())) {
                throw new ApiException(HttpStatus.CONFLICT, "Agreement replaced", "The agreement was replaced while it was being read. Try again.");
            }
            store.insertAnalysis(UUID.randomUUID(), doc.id(), userId, explanation, result, now);
            audit.record(tenancyId, userId, "AGREEMENT_EXPLAINED", name(userId) + " had the rental agreement explained"
                    + (explanation.analysis().model() == null ? "" : " by " + explanation.analysis().model()));
            return render(tenancy, userId, Optional.of(current));
        });
    }

    public QuestionView ask(UUID tenancyId, UUID userId, String question) {
        member(tenancyId, userId);
        Document doc = store.document(tenancyId).orElseThrow(AgreementService::noAgreement);
        rateLimiter.check("agreement-question:" + userId, ai.questionsPerDay(), Duration.ofDays(1));
        String q = question.strip().replaceAll("\\s+", " ");
        QuestionAnswerer.Answer answer = explainer.answer(store.clauses(doc.id()), q, !sandboxes.isSandboxTenancy(tenancyId));
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        tx.executeWithoutResult(s -> store.insertQuestion(id, doc.id(), userId, q, json.writeValueAsString(answer), now));
        return questionView(new StoredQuestion(id, q, json.writeValueAsString(answer), now));
    }

    public record File(byte[] bytes, String fileName) {}

    public File file(UUID tenancyId, UUID userId) {
        member(tenancyId, userId);
        Document doc = store.document(tenancyId).orElseThrow(AgreementService::noAgreement);
        if (doc.storageKey() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No file", "This agreement was pasted as text, so there's no file to download.");
        }
        try (InputStream in = storage.open(doc.storageKey())) {
            return new File(in.readAllBytes(), doc.fileName());
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't read the stored agreement", e);
        }
    }

    // ---- Writing ----

    private AgreementView save(TenancyInfo tenancy, UUID userId, String source, String fileName, String key, long size, List<String> pages) {
        List<Clause> clauses = ClauseSplitter.split(pages);
        String text = String.join("\n", pages);
        int chars = clauses.stream().mapToInt(c -> c.text().length()).sum();
        if (clauses.isEmpty() || chars < 200) {
            throw PdfText.invalid("There's too little text to be a rental agreement.");
        }
        Instant now = clock.instant();
        Document doc = new Document(UUID.randomUUID(), tenancy.id(), userId, source, fileName, key, size, pages.size(), chars,
                Hashing.sha256Hex(text), now);
        try {
            return tx.execute(s -> {
                store.lock(tenancy.id());
                Optional<Document> previous = store.document(tenancy.id());
                previous.ifPresent(p -> {
                    store.delete(p.id());
                    deleteFileAfterCommit(p.storageKey());
                });
                store.insert(doc, clauses);
                audit.record(tenancy.id(), userId, previous.isPresent() ? "AGREEMENT_REPLACED" : "AGREEMENT_UPLOADED",
                        name(userId) + (previous.isPresent() ? " replaced" : " added") + " the rental agreement (" + fileName + ", "
                                + pages.size() + (pages.size() == 1 ? " page" : " pages") + ")");
                return render(tenancy, userId, Optional.of(doc));
            });
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "Agreement changed", "Someone else just uploaded an agreement. Reload and try again.");
        }
    }

    private void deleteFileAfterCommit(String key) {
        if (key == null) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.delete(key);
            }
        });
    }

    /** What this service needs from the tenancy, read in its own short transaction (members load lazily). */
    record TenancyInfo(UUID id, TenancyStatus status, TenancyTerms terms) {
        boolean open() {
            return status != TenancyStatus.ENDED && status != TenancyStatus.CANCELLED;
        }
    }

    private TenancyInfo member(UUID tenancyId, UUID userId) {
        return tx.execute(s -> {
            Tenancy t = access.requireMember(tenancyId, userId);
            return new TenancyInfo(t.getId(), t.getStatus(), t.terms());
        });
    }

    private TenancyInfo requireOpen(UUID tenancyId, UUID userId) {
        TenancyInfo tenancy = member(tenancyId, userId);
        if (!tenancy.open()) {
            throw new ApiException(HttpStatus.CONFLICT, "Tenancy closed", "This tenancy is closed, so its agreement can't be changed.");
        }
        return tenancy;
    }

    // ---- Reading ----

    private AgreementView render(TenancyInfo tenancy, UUID userId, Optional<Document> maybeDoc) {
        boolean open = tenancy.open();
        boolean useAi = explainer.aiEnabled() && !sandboxes.isSandboxTenancy(tenancy.id());
        AiInfo aiInfo = new AiInfo(useAi, useAi ? explainer.providerName() : null);
        if (maybeDoc.isEmpty()) {
            return new AgreementView(null, List.of(), null, List.of(), List.of(), aiInfo, new Actions(open, false, false, false));
        }
        Document doc = maybeDoc.get();
        List<Clause> clauses = store.clauses(doc.id());
        DocumentView document = new DocumentView(doc.id(), doc.source(), doc.fileName(), doc.pageCount(), name(doc.uploadedBy()),
                doc.uploadedBy().equals(userId), doc.createdAt(), doc.storageKey() != null);
        Optional<StoredAnalysis> stored = store.latestAnalysis(doc.id());
        AnalysisView analysis = stored.map(this::analysisView).orElse(null);
        List<Comparison> comparison = analysis == null ? List.of() : compare(analysis.terms(), tenancy.terms());
        List<QuestionView> questions = store.questions(doc.id(), userId, QUESTION_HISTORY).stream().map(this::questionView).toList();
        return new AgreementView(document,
                clauses.stream().map(c -> new ClauseView(c.ordinal(), c.label(), c.page(), c.text())).toList(),
                analysis, comparison, questions, aiInfo,
                new Actions(open, open && doc.uploadedBy().equals(userId), true, true));
    }

    private AnalysisView analysisView(StoredAnalysis s) {
        Analysis a = json.readValue(s.result(), Analysis.class);
        List<TermView> terms = a.terms().stream()
                .map(t -> new TermView(t.key(), t.key().label(), t.key().unit(), t.amount(), t.date(), TermFormat.value(t), t.summary(),
                        t.evidence(), t.citations(), t.verified()))
                .toList();
        int verified = (int) (a.summary().stream().filter(Point::verified).count() + a.terms().stream().filter(Term::verified).count()
                + a.watchOuts().stream().filter(WatchOut::verified).count());
        int items = a.summary().size() + a.terms().size() + a.watchOuts().size();
        return new AnalysisView(s.id(), a.engine(), a.model(), s.createdAt(), name(s.requestedBy()), a.summary(), terms, a.watchOuts(),
                a.notes(), verified, items);
    }

    /** Compares the agreement's terms with what both parties confirmed in Rentora. */
    static List<Comparison> compare(List<TermView> terms, TenancyTerms recorded) {
        List<Comparison> out = new ArrayList<>();
        for (TermView t : terms) {
            String rentora;
            boolean same;
            switch (t.key()) {
                case MONTHLY_RENT -> {
                    rentora = TextFacts.rupees(recorded.monthlyRentPaise());
                    same = t.amount() != null && t.amount() == recorded.monthlyRentPaise();
                }
                case SECURITY_DEPOSIT -> {
                    rentora = TextFacts.rupees(recorded.securityDepositPaise());
                    same = t.amount() != null && t.amount() == recorded.securityDepositPaise();
                }
                case RENT_DUE_DAY -> {
                    rentora = RuleReader.ordinal(recorded.rentDueDay()) + " of the month";
                    same = t.amount() != null && t.amount() == recorded.rentDueDay();
                }
                case START_DATE -> {
                    rentora = TextFacts.date(recorded.startDate());
                    same = recorded.startDate().equals(t.date());
                }
                case NOTICE_PERIOD -> {
                    rentora = recorded.noticePeriodDays() + " days";
                    same = t.amount() != null && t.amount() == recorded.noticePeriodDays();
                }
                case DURATION -> {
                    if (recorded.endDate() == null) {
                        out.add(new Comparison(t.key(), t.label(), t.value(), "No end date", "NOT_IN_RENTORA", t.citations(), t.verified()));
                        continue;
                    }
                    long months = ChronoUnit.MONTHS.between(recorded.startDate(), recorded.endDate().plusDays(1));
                    rentora = RuleReader.months(months) + " (to " + TextFacts.date(recorded.endDate()) + ")";
                    same = t.amount() != null && t.amount() == months;
                }
                default -> {
                    continue;
                }
            }
            out.add(new Comparison(t.key(), t.label(), t.value(), rentora, same ? "MATCH" : "DIFFERS", t.citations(), t.verified()));
        }
        return out;
    }

    private QuestionView questionView(StoredQuestion q) {
        QuestionAnswerer.Answer a = json.readValue(q.result(), QuestionAnswerer.Answer.class);
        return new QuestionView(q.id(), q.question(), q.createdAt(), a.answered(), a.answer(), a.evidence(), a.citations(), a.verified(),
                a.relevant(), a.engine());
    }

    private String name(UUID userId) {
        return TenancyMapper.displayName(users.findById(userId).orElse(null));
    }

    private static ApiException noAgreement() {
        return new ApiException(HttpStatus.NOT_FOUND, "No agreement", "No rental agreement has been added to this tenancy yet.");
    }

    static String fileName(String original, String fallback) {
        if (original == null) {
            return fallback;
        }
        String base = original.replaceAll(".*[/\\\\]", "").replaceAll("[\\p{Cntrl}\"<>|:*?]", "").strip();
        if (base.isEmpty()) {
            return fallback;
        }
        return base.length() > 120 ? base.substring(0, 120) : base;
    }
}
