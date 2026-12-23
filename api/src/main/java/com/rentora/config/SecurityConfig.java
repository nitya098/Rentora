package com.rentora.config;

import com.rentora.common.security.Hashing;
import com.rentora.common.web.RequestIdFilter;
import com.rentora.rent.RentController;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless API security: every request is authenticated by a Bearer access token, except the public
 * endpoints listed below. There is no server-side session.
 *
 * <p>CSRF protection is off because bearer tokens are not sent automatically by browsers. The only
 * cookie-based endpoints (refresh and logout) are protected by a required custom header instead (ADR 0004).
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    /**
     * Prometheus scrape endpoint: only with the configured bearer token, compared in constant time. With no token
     * configured, it's closed to everyone.
     */
    /** Paths of the OpenAPI description and the API reference page (springdoc, ADR 0016). */
    static final String[] API_DOCS = {"/api/openapi.json", "/api/openapi.json/**", "/api/docs", "/api/swagger-ui/**"};

    /**
     * The API reference is public, read-only and holds no data, only the shape of the API. It is the one place the
     * API serves a page, so it gets a policy that lets that page run its own scripts and nothing else's. It can't
     * call the API ("try it out" is off) and can't be framed.
     */
    @Bean
    @Order(0)
    SecurityFilterChain apiDocsSecurity(HttpSecurity http) throws Exception {
        http.securityMatcher(API_DOCS)
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(String.join("; ",
                                "default-src 'none'",
                                "script-src 'self'",
                                "style-src 'self' 'unsafe-inline'",
                                "img-src 'self' data:",
                                "font-src 'self' data:",
                                "connect-src 'self'",
                                "base-uri 'none'",
                                "form-action 'none'",
                                "frame-ancestors 'none'")))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000)))
                .authorizeHttpRequests(auth -> auth.requestMatchers(HttpMethod.GET, API_DOCS).permitAll().anyRequest().denyAll());
        return http.build();
    }

    @Bean
    @Order(1)
    SecurityFilterChain metricsSecurity(HttpSecurity http, AdminProperties admin) throws Exception {
        http.securityMatcher("/actuator/prometheus")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().access((authentication, context) -> {
                    String header = context.getRequest().getHeader("Authorization");
                    boolean ok = !admin.metricsToken().isBlank() && header != null
                            && Hashing.constantTimeEquals(header, "Bearer " + admin.metricsToken());
                    return new AuthorizationDecision(ok);
                }))
                .exceptionHandling(e -> e.authenticationEntryPoint((request, response, ex) -> response.sendError(401))
                        .accessDeniedHandler((request, response, ex) -> response.sendError(401)));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                // The API serves JSON, PDFs and images, never pages: nothing it returns may run scripts or be framed.
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'; sandbox"))
                        .referrerPolicy(referrer -> referrer.policy(
                                ReferrerPolicy.NO_REFERRER))
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000)))
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/v1/auth/**",
                                "/api/v1/meta",
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/info",
                                "/error")
                        .permitAll()
                        // Invite preview: the 256-bit token in the URL is the credential.
                        .requestMatchers(HttpMethod.GET, "/api/v1/invites/*")
                        .permitAll()
                        // Payment gateway webhooks are authenticated by their HMAC signature (checked in code).
                        .requestMatchers(HttpMethod.POST, "/api/v1/webhooks/razorpay")
                        .permitAll()
                        // Photo links carry an expiring HMAC signature instead of a token.
                        .requestMatchers(HttpMethod.GET, "/api/v1/photos/*")
                        .permitAll()
                        // Document verification is public by design; it reveals no personal details (ADR 0014).
                        .requestMatchers(HttpMethod.GET, "/api/v1/verify/*")
                        .permitAll()
                        // The demo: whether it's on, and starting one (fictional accounts only; ADR 0018).
                        .requestMatchers(HttpMethod.GET, "/api/v1/demo")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/demo")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(Customizer.withDefaults()));
        return http.build();
    }

    /** Only the web app's origins may call the API from a browser. Picked up by {@code cors()} above. */
    @Bean
    CorsConfigurationSource corsConfigurationSource(RentoraProperties properties) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(properties.cors().allowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Rentora-Client", RequestIdFilter.HEADER));
        cors.setExposedHeaders(List.of(RequestIdFilter.HEADER, "Retry-After", "Content-Disposition", RentController.DOCUMENT_CODE));
        cors.setAllowCredentials(true);
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}
