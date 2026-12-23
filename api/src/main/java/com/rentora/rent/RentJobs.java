package com.rentora.rent;

import com.rentora.monitoring.RentoraMetrics;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Background jobs. Off when {@code rentora.jobs.enabled=false} (tests call the jobs directly). Both jobs
 * are safe to run on several servers at once (see {@link RentReminders} and {@link PaymentReconciler}).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "rentora.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class RentJobs {

    private final RentReminders reminders;
    private final PaymentReconciler reconciler;

    private final RentoraMetrics metrics;

    public RentJobs(RentReminders reminders, PaymentReconciler reconciler, RentoraMetrics metrics) {
        this.metrics = metrics;
        this.reminders = reminders;
        this.reconciler = reconciler;
    }

    /** Every morning, India time: create newly due charges and send reminders. */
    @Scheduled(cron = "${rentora.jobs.rent-cron:0 0 9 * * *}", zone = "Asia/Kolkata")
    public void dailyRent() {
        metrics.job("rent-daily", reminders::run);
    }

    /** Look up orders whose webhook may have been missed. */
    @Scheduled(fixedDelayString = "${rentora.jobs.reconcile-interval:PT5M}", initialDelayString = "PT1M")
    public void reconcilePayments() {
        metrics.job("payment-reconcile", reconciler::reconcile);
    }
}
