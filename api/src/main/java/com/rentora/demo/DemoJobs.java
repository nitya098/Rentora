package com.rentora.demo;

import com.rentora.monitoring.RentoraMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes expired demo sandboxes every few minutes. Safe on several instances: each purge is one transaction. */
@Component
@ConditionalOnProperty(name = "rentora.jobs.enabled", havingValue = "true", matchIfMissing = true)
class DemoJobs {

    private static final Logger log = LoggerFactory.getLogger(DemoJobs.class);

    private final DemoService demo;
    private final RentoraMetrics metrics;

    DemoJobs(DemoService demo, RentoraMetrics metrics) {
        this.demo = demo;
        this.metrics = metrics;
    }

    @Scheduled(fixedDelayString = "${rentora.demo.purge-every:5m}", initialDelayString = "1m")
    void purgeExpired() {
        metrics.job("demo-purge", () -> {
            int purged = demo.purgeExpired();
            if (purged > 0) {
                log.info("Deleted {} expired demo sandbox(es)", purged);
            }
        });
    }
}
