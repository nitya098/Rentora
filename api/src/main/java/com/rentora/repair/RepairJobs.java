package com.rentora.repair;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Hourly: remind landlords of tickets past their response time (once per ticket), and close tickets marked
 * fixed a week ago that nobody reopened. Off when {@code rentora.jobs.enabled=false}; scheduling itself is
 * enabled by {@code RentJobs}.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "rentora.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class RepairJobs {

    static final Duration AUTO_CLOSE_AFTER = Duration.ofDays(7);
    private static final Logger log = LoggerFactory.getLogger(RepairJobs.class);

    private final RepairService repairs;

    private final com.rentora.monitoring.RentoraMetrics metrics;

    public RepairJobs(RepairService repairs, com.rentora.monitoring.RentoraMetrics metrics) {
        this.metrics = metrics;
        this.repairs = repairs;
    }

    @Scheduled(fixedDelayString = "${rentora.jobs.repair-interval:PT1H}", initialDelayString = "PT2M")
    public void run() {
        metrics.job("repair-reminders", this::runOnce);
    }

    private void runOnce() {
        int reminded = repairs.notifyOverdue();
        int closed = repairs.autoClose(AUTO_CLOSE_AFTER);
        if (reminded + closed > 0) {
            log.info("Repair job: {} overdue reminders, {} tickets closed automatically", reminded, closed);
        }
    }
}
