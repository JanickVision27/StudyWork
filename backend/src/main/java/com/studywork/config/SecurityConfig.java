package com.studywork.config;

import com.studywork.security.AuthAccessDeniedHandler;
import com.studywork.security.AuthEntryPoint;
import com.studywork.security.CustomUserDetailsService;
import com.studywork.security.JwtAuthenticationFilter;
import com.studywork.security.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Complete Spring Security setup (completed in STEP 8):
 *
 * <ul>
 *   <li>stateless JWT sessions, CSRF disabled, CORS enabled (CorsConfig),</li>
 *   <li>public: registration, login, OTP/password reset, Swagger/OpenAPI, health,</li>
 *   <li>portal APIs require a verified, approved STUDENT or TEACHER; admin APIs
 *       require ADMIN; shared profile/notification APIs allow all three roles,</li>
 *   <li>{@link JwtAuthenticationFilter} runs before the standard
 *       username/password filter,</li>
 *   <li>401 for unauthenticated ({@link AuthEntryPoint}) and 403 for
 *       forbidden ({@link AuthAccessDeniedHandler}), both in ApiResponse
 *       format,</li>
 *   <li>BCrypt password hashing and {@code @PreAuthorize} support via
 *       {@link EnableMethodSecurity}.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtService jwtService,
            CustomUserDetailsService userDetailsService,
            AuthEntryPoint authEntryPoint,
            AuthAccessDeniedHandler accessDeniedHandler,
            org.springframework.web.cors.CorsConfigurationSource
                    corsConfigurationSource) throws Exception {

        JwtAuthenticationFilter jwtAuthenticationFilter =
                new JwtAuthenticationFilter(jwtService, userDetailsService);

        http
                // JWT credentials in a header → CSRF protection does not apply.
                .csrf(AbstractHttpConfigurer::disable)
                // CORS rules come from the CorsConfig.corsConfigurationSource
                // bean (FRONTEND_URL origin) — also answers preflight OPTIONS
                // before authentication, which the React dev server needs.
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Public endpoints.
                        .requestMatchers(
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/admin/login",
                                "/api/v1/auth/verify-otp",
                                "/api/v1/auth/resend-otp",
                                "/api/v1/auth/forgot-password",
                                "/api/v1/auth/reset-password",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**",
                                "/actuator/health")
                        .permitAll()
                        .requestMatchers("/uploads/**")
                        .permitAll()
                        // The global administrator has a dedicated approval API,
                        // not implicit student/teacher privileges.
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        // Shared account, profile and notification endpoints.
                        .requestMatchers(
                                "/api/v1/auth/me",
                                "/api/v1/auth/profile",
                                "/api/v1/users/**",
                                "/api/v1/notifications/**")
                        .hasAnyRole("ADMIN", "STUDENT", "TEACHER")
                        // Every other portal API is for students and teachers only.
                        .anyRequest().hasAnyRole("STUDENT", "TEACHER"))
                // Register the JWT filter before the standard username/password filter.
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));

        return http.build();
    }

    /** Stateless JWT architecture — no HTTP session is created. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)
            throws Exception {
        return configuration.getAuthenticationManager();
    }
}
