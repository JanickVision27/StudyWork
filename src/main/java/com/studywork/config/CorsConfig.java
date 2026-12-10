package com.studywork.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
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
