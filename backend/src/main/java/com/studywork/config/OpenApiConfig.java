package com.studywork.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger configuration (STEP 23).
 *
 * <p>Exposes the API docs at {@code /v3/api-docs} and the interactive UI at
 * {@code /swagger-ui/index.html} (also reachable via {@code /swagger-ui.html}).
 * A single HTTP-bearer security scheme ("bearerAuth", JWT) is registered so
 * every protected operation shows an <b>Authorize</b> button in the UI — paste
 * the token from {@code POST /api/v1/auth/login} (no "Bearer " prefix needed
 * in the dialog; springdoc adds it).</p>
 *
 * <p>Per-operation access rules are documented in each controller's javadoc
 * and in the {@code @Operation} summaries/descriptions.</p>
 */
@Configuration
public class OpenApiConfig {

    /** Name of the security scheme referenced by every protected operation. */
    public static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI studyworkOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("StudyWork API")
                        .version("1.0.0")
                        .description("""
                                StudyWork backend — classrooms, assignments, submissions,
                                grading, personal study tasks, AI explanations/breakdowns/
                                study plans (Gemini) and role-based dashboards.

                                Register with role STUDENT, or TEACHER with the shared
                                invitation code, verify the emailed OTP, and wait for an
                                administrator to approve the account. Then call
                                /api/v1/auth/login to obtain a JWT. Attach it as
                                `Authorization: Bearer <token>` to every protected request.
                                All responses use the envelope
                                `{success, message, data, errors}`.""")
                        .contact(new Contact().name("StudyWork")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT obtained from "
                                        + "`POST /api/v1/auth/login`")))
                .addSecurityItem(new SecurityRequirement()
                        .addList(BEARER_AUTH));
    }
}
