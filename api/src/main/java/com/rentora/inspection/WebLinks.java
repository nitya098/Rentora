package com.rentora.inspection;

import com.rentora.config.RentoraProperties;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Links into the web app, for emails. */
@Component
public class WebLinks {

    private final RentoraProperties properties;

    public WebLinks(RentoraProperties properties) {
        this.properties = properties;
    }

    public String inspectionUrl(UUID tenancyId) {
        return tenancyUrl(tenancyId) + "/inspection";
    }

    public String rentUrl(UUID tenancyId) {
        return tenancyUrl(tenancyId) + "/rent";
    }

    private String tenancyUrl(UUID tenancyId) {
        return properties.webUrl().replaceAll("/+$", "") + "/app/tenancies/" + tenancyId;
    }
}
