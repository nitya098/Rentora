package com.rentora.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Application settings bound from the {@code rentora.*} namespace.
 *
 * <p>Startup fails fast if a required value is missing, instead of failing later on a request.
 *
 * @param environment name shown by the meta endpoint, e.g. {@code local}, {@code staging}, {@code prod}
 * @param cors browser origins allowed to call the API
 * @param webUrl public base URL of the web app, used to build links in emails (e.g. invite links)
 */
@Validated
@ConfigurationProperties(prefix = "rentora")
public record RentoraProperties(
        @NotBlank String environment,
        @Valid @NotNull Cors cors,
        @DefaultValue("http://localhost:3000") String webUrl) {

    public record Cors(@NotEmpty List<String> allowedOrigins) {}
}
