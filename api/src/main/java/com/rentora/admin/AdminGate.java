package com.rentora.admin;

import com.rentora.common.web.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Checks for an administrator before an admin request is even parsed, so a non-administrator gets the same 404
 * for every admin URL, whatever they send. The service checks again (defence in depth).
 */
@Configuration(proxyBeanMethods = false)
public class AdminGate implements WebMvcConfigurer {

    /** Lazy, so web-layer test slices (which load WebMvcConfigurers but not services) still start. */
    private final org.springframework.beans.factory.ObjectProvider<AdminService> admin;

    public AdminGate(org.springframework.beans.factory.ObjectProvider<AdminService> admin) {
        this.admin = admin;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
                    return true; // Spring Security has already answered 401.
                }
                admin.getObject().requireAdmin(CurrentUser.id(jwt));
                return true;
            }
        }).addPathPatterns("/api/v1/admin/**");
    }
}
