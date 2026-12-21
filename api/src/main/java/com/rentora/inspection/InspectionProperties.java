package com.rentora.inspection;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** @param reviewPeriod how long the other side has to review and sign a completed inspection */
@Validated
@ConfigurationProperties(prefix = "rentora.inspection")
public record InspectionProperties(@NotNull @DefaultValue("7d") Duration reviewPeriod) {}
