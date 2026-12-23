package com.rentora.monitoring;

import com.rentora.rent.PaymentSettledEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Business metrics, alongside the built-in HTTP, JVM, database-pool and cache metrics. Scraped in Prometheus
 * format from {@code /actuator/prometheus} (ADR 0013). Tags are low-cardinality on purpose: never user, tenancy
 * or payment IDs.
 */
@Component
public class RentoraMetrics {

    private final MeterRegistry registry;
    private final JdbcClient jdbc;
    /** Held here because gauges only keep a weak reference to the value they read. */
    private final Map<String, AtomicLong> lastSuccess = new ConcurrentHashMap<>();

    public RentoraMetrics(MeterRegistry registry, JdbcClient jdbc) {
        this.registry = registry;
        this.jdbc = jdbc;
    }

    /** {@code result}: success, wrong_code, suspended. */
    public void login(String result) {
        Counter.builder("rentora.logins").description("Login code verifications").tag("result", result).register(registry).increment();
    }

    /** {@code outcome}: invalid_signature, duplicate, applied, ignored. */
    public void webhook(String outcome) {
        Counter.builder("rentora.payment.webhooks").description("Payment gateway webhooks received").tag("outcome", outcome)
                .register(registry).increment();
    }

    /** {@code kind}: explain, question; {@code engine}: ai, rules; {@code outcome}: ok, fallback. */
    public void ai(String kind, String engine, String outcome, Duration took) {
        Timer.builder("rentora.agreement.requests").description("Agreement explanations and questions")
                .tags("kind", kind, "engine", engine, "outcome", outcome).register(registry).record(took);
    }

    public void aiTokens(int prompt, int completion) {
        Counter.builder("rentora.ai.tokens").tag("type", "prompt").register(registry).increment(prompt);
        Counter.builder("rentora.ai.tokens").tag("type", "completion").register(registry).increment(completion);
    }

    /** Times a background job; failures are counted and rethrown so the scheduler still logs them. */
    public void job(String name, Runnable job) {
        Timer.Sample sample = Timer.start(registry);
        String outcome = "ok";
        try {
            job.run();
        } catch (RuntimeException e) {
            outcome = "failed";
            throw e;
        } finally {
            sample.stop(Timer.builder("rentora.jobs").description("Background jobs").tags("job", name, "outcome", outcome)
                    .register(registry));
            if (outcome.equals("ok")) {
                lastSuccess.computeIfAbsent(name, n -> {
                    AtomicLong value = new AtomicLong();
                    Gauge.builder("rentora.jobs.last.success.seconds", value, AtomicLong::get)
                            .description("When the job last succeeded (Unix time)").tag("job", n).register(registry);
                    return value;
                }).set(System.currentTimeMillis() / 1000);
            }
        }
    }

    public <T> T time(String name, Supplier<T> work) {
        return Timer.builder(name).register(registry).record(work);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void paymentSettled(PaymentSettledEvent event) {
        jdbc.sql("SELECT method, amount_paise FROM payments WHERE id = ?").param(event.paymentId())
                .query((rs, n) -> {
                    String method = rs.getString(1).toLowerCase(Locale.ROOT);
                    Counter.builder("rentora.payments.settled").description("Rent payments settled").tag("method", method)
                            .register(registry).increment();
                    Counter.builder("rentora.payments.settled.rupees").description("Rupees settled").tag("method", method)
                            .register(registry).increment(rs.getLong(2) / 100.0);
                    return null;
                })
                .list();
    }
}
