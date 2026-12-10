package com.studywork.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security configuration.
 *
 * <p>Skeleton as of STEP 3 — completed in STEP 5 together with JWT authentication
 * (JWT filter, authentication manager, role-based authorization rules for
 * {@code STUDENT} and {@code TEACHER}).</p>
 *
 * <p>Planned shape (documented here so later steps stay consistent):</p>
 * <ul>
 *   <li>stateless session policy (JWT in the {@code Authorization} header),</li>
 *   <li>BCrypt password hashing,</li>
 *   <li>public endpoints: {@code /api/auth/**}, Swagger/OpenAPI, actuator health,</li>
 *   <li>everything else requires an authenticated token with the proper role.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // JWT is a stateless credential — CSRF protection does not apply.
                .csrf(csrf -> csrf.disable())
                // Reuse the CORS rules from CorsConfig (FRONTEND_URL origin).
                .cors(cors -> {
                })
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Public endpoints (refined in STEP 5).
                        .requestMatchers(
                                "/actuator/health",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html")
                        .permitAll()
                        // STEP 5 replaces this with per-role authorization rules.
                        .anyRequest().permitAll());

        return http.build();
    }
}
