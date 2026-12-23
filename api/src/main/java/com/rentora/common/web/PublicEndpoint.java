package com.rentora.common.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an endpoint that needs no access token because it is authenticated another way, or is public by design.
 * Documentation only: access is decided in {@code SecurityConfig}. The OpenAPI description omits the bearer
 * requirement for these, and {@code EndpointSecurityIT} checks the two lists agree.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface PublicEndpoint {

    /** How the endpoint is protected instead, e.g. "the HMAC signature in the link". */
    String value();
}
