package com.studywork.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Cross-origin configuration for the React frontend.
 *
 * <p>Assumption (documented): a single frontend origin is allowed, supplied by the
 * {@code FRONTEND_URL} environment variable (see .env.example). It defaults to the
 * Vite dev-server origin {@code http://localhost:5173}.</p>
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    /**
     * Same rules as {@link #addCorsMappings}, exposed as a bean so Spring
     * Security can answer CORS preflights (OPTIONS) before authentication —
     * required for the React dev server ({@code FRONTEND_URL}) to POST with
     * JSON + Authorization headers.
     */
    @Bean
    public org.springframework.web.cors.CorsConfigurationSource
            corsConfigurationSource() {
        org.springframework.web.cors.CorsConfiguration config =
                new org.springframework.web.cors.CorsConfiguration();
        config.setAllowedOrigins(java.util.List.of(frontendUrl));
        config.setAllowedMethods(java.util.List.of(
                "GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(java.util.List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        org.springframework.web.cors.UrlBasedCorsConfigurationSource source =
                new org.springframework.web.cors.UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /** Allowed frontend origin; {@code FRONTEND_URL} env var (default localhost:5173). */
    @Value("${app.frontend.url:http://localhost:5173}")
    private String frontendUrl;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(frontendUrl)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
