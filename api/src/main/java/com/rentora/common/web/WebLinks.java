package com.rentora.common.web;

import com.rentora.config.RentoraProperties;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** Links into the web app, for emails and notifications. */
@Component
public class WebLinks {

    private static final Pattern TENANCY = Pattern.compile("/app/tenancies/([0-9a-f-]{36})(?:/|$)");

    private final RentoraProperties properties;

    public WebLinks(RentoraProperties properties) {
        this.properties = properties;
    }

    /** The move-in inspection page; the move-out inspection lives on {@link #moveOutUrl}. */
    public String moveInUrl(UUID tenancyId) {
        return tenancyUrl(tenancyId) + "/inspection";
    }

    public String moveOutUrl(UUID tenancyId) {
        return tenancyUrl(tenancyId) + "/move-out";
    }

    public String settlementUrl(UUID tenancyId) {
        return tenancyUrl(tenancyId) + "/settlement";
    }

    public String repairsUrl(UUID tenancyId) {
        return tenancyUrl(tenancyId) + "/repairs";
    }

    public String rentUrl(UUID tenancyId) {
        return tenancyUrl(tenancyId) + "/rent";
    }

    /** The tenancy a link built here points into, or null for other links. */
    public static @Nullable UUID tenancyIdIn(@Nullable String link) {
        if (link == null) {
            return null;
        }
        Matcher m = TENANCY.matcher(link);
        return m.find() ? UUID.fromString(m.group(1)) : null;
    }

    private String tenancyUrl(UUID tenancyId) {
        return properties.webUrl().replaceAll("/+$", "") + "/app/tenancies/" + tenancyId;
    }
}
