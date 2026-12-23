package com.rentora.demo;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The one-click demo (ADR 0018).
 *
 * @param enabled whether visitors can start a demo sandbox; off unless set
 * @param lifetime how long a sandbox lives before it and everything in it is deleted
 * @param maxActive at most this many sandboxes at once; more are refused until some expire
 * @param perIpPerHour sandboxes one IP address may start in an hour
 */
@ConfigurationProperties(prefix = "rentora.demo")
public record DemoProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("2h") Duration lifetime,
        @DefaultValue("200") int maxActive,
        @DefaultValue("5") int perIpPerHour) {

    public DemoProperties {
        if (lifetime.compareTo(Duration.ofMinutes(5)) < 0 || lifetime.compareTo(Duration.ofDays(1)) > 0) {
            throw new IllegalArgumentException("RENTORA_DEMO_LIFETIME must be between 5 minutes and 1 day");
        }
        if (maxActive < 1 || perIpPerHour < 1) {
            throw new IllegalArgumentException("Demo limits must be positive");
        }
    }
}
