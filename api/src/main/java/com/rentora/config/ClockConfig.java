package com.rentora.config;

import java.time.Clock;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * A single injectable clock, so expiry logic can be tested without waiting for real time to pass.
 *
 * <p>It ticks in whole microseconds, the precision PostgreSQL stores. Otherwise a timestamp could round
 * differently in the database than in memory, and a fingerprint computed before saving wouldn't match
 * one computed after reloading.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }
}
