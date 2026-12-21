package com.rentora.config;

import com.rentora.common.web.RequestIdFilter;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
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

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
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
        cors.setExposedHeaders(List.of(RequestIdFilter.HEADER, "Retry-After"));
        cors.setAllowCredentials(true);
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}
