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

    public String inspectionUrl(UUID tenancyId, InspectionType type) {
        return tenancyUrl(tenancyId) + (type == InspectionType.MOVE_IN ? "/inspection" : "/move-out");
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

    private String tenancyUrl(UUID tenancyId) {
        return properties.webUrl().replaceAll("/+$", "") + "/app/tenancies/" + tenancyId;
    }
}
