package com.rentora.meta;

import com.rentora.common.web.PublicEndpoint;
import com.rentora.config.RentoraProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lightweight endpoint the web app uses to show which API build and environment it is talking to. */
@RestController
@PublicEndpoint("build information only")
@RequestMapping("/api/v1/meta")
public class MetaController {

    private final RentoraProperties properties;
    private final ObjectProvider<BuildProperties> buildProperties;

    public MetaController(RentoraProperties properties, ObjectProvider<BuildProperties> buildProperties) {
        this.properties = properties;
        this.buildProperties = buildProperties;
    }

    @GetMapping
    public MetaResponse meta() {
        BuildProperties build = buildProperties.getIfAvailable();
        String version = build != null ? build.getVersion() : "dev";
        return new MetaResponse("rentora-api", version, properties.environment());
    }

    public record MetaResponse(String name, String version, String environment) {}
}
