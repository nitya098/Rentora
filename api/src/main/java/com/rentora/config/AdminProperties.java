package com.rentora.config;

import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Platform administration and monitoring.
 *
 * @param adminEmails accounts that can open the admin panel. Configuration rather than a database flag, so no
 *     bug or SQL access can create an administrator.
 * @param metricsToken bearer token for {@code /actuator/prometheus}; when blank the endpoint is closed
 */
@ConfigurationProperties(prefix = "rentora.admin")
public record AdminProperties(@DefaultValue List<String> adminEmails, @DefaultValue("") String metricsToken) {

    public AdminProperties {
        adminEmails = adminEmails.stream().map(e -> e.trim().toLowerCase(Locale.ROOT)).filter(e -> !e.isEmpty()).toList();
        if (!metricsToken.isBlank() && metricsToken.length() < 32) {
            throw new IllegalArgumentException("RENTORA_METRICS_TOKEN must be at least 32 characters");
        }
    }

    public boolean isAdmin(String email) {
        return email != null && adminEmails.contains(email.trim().toLowerCase(Locale.ROOT));
    }
}
