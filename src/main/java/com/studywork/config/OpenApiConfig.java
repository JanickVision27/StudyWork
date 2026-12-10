package com.studywork.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Springdoc OpenAPI / Swagger UI configuration.
 *
 * <p>Declares the API metadata and the {@code bearerAuth} (HTTP bearer / JWT) security
 * scheme so that every endpoint shows an "Authorize" button in Swagger UI — the same
 * {@code Authorization: Bearer <token>} header the frontend sends.</p>
 */
@Configuration
public class OpenApiConfig {

    /** Security scheme name used by springdoc annotations and the OpenAPI document. */
    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI studyWorkOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("StudyWork API")
                        .description("AI-Powered Student and Teacher Assignment Management Platform. "
                                + "Roles: STUDENT and TEACHER. All responses use the "
                                + "{success, message, data, errors} envelope.")
                        .version("1.0.0"))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Paste the JWT obtained from /api/auth/login")));
    }
}
