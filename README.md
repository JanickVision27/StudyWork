# StudyWork

AI-powered student/teacher assignment platform — backend API.

## Stack

- **Java 21**, **Spring Boot 3.3.5**, **Maven**
- **PostgreSQL** (Neon in production, H2 in PostgreSQL mode for tests)
- **Flyway** migrations (V1–V12), **Jakarta Validation**, **springdoc** OpenAPI
- **JWT** (jjwt 0.12, HS256) + **BCrypt** password hashing
- **Gemini API** integration (planned for AI features)
- **JUnit 5 / Mockito / AssertJ** tests

## Run

```bash
# Configure environment (see .env.example for the full list)
export DB_URL=jdbc:postgresql://<host>/<db>?sslmode=require
export DB_USERNAME=<user>
export DB_PASSWORD=<password>
export JWT_SECRET=<at least 32 random bytes>
export GEMINI_API_KEY=<key>
export TEACHER_INVITATION_CODE=<code for teacher registration>
export FRONTEND_URL=http://localhost:5173

mvn spring-boot:run
```

Swagger UI: `http://localhost:8080/swagger-ui.html` · Health: `/actuator/health`

## API (base path `/api/v1`)

All responses use the envelope `{ success, message, data, errors }`.
Protected endpoints require `Authorization: Bearer <token>`.

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/auth/register` | public | Create account (`role`: `STUDENT`/`TEACHER`; teachers need `invitationCode`) → `201` with token |
| POST | `/auth/login` | public | Obtain JWT → `{ token, tokenType: "Bearer", expiresIn (seconds), user }` |
| GET | `/auth/me` | Bearer | Current user from the token |
| PUT | `/auth/profile` | Bearer | Update name → user DTO |

Error contract: `400` validation/invitation/role, `401` bad credentials or
missing/invalid token, `403` forbidden, `404` not found, `409` duplicate email,
`422` business rule, `500` unexpected.

## Schema (Flyway V1–V12)

`users`, `classrooms`, `class_members`, `assignments`, `assignment_attachments`,
`submissions`, `submission_attempts`, `feedback`, `study_tasks`, `study_plans`,
`study_plan_items` — UUID primary keys, enum columns as `VARCHAR`, `TEXT` for
long-form content.

Validation is enforced by tests: the context starts with
`spring.jpa.hibernate.ddl-auto=validate` against the migrated schema (H2,
PostgreSQL mode), so any entity/migration mismatch fails the build. The test
suite also asserts every row in `flyway_schema_history` is `success=true` and
that all 11 tables exist in `information_schema.tables`.

## Tests

```bash
mvn test        # 15 tests: schema validation (3) + auth API end-to-end (12)
mvn package     # full build with tests
```

## Project layout

```
src/main/java/com/studywork/
├── config/       # CORS, OpenAPI, Gemini, Security (JWT filter chain)
├── controller/   # REST controllers (AuthController, …)
├── dto/          # request/response DTOs — entities are never exposed
├── entity/       # JPA entities (11), mapped 1:1 to the Flyway schema
├── enums/        # Role, AssignmentStatus, SubmissionStatus, …
├── exception/    # typed exceptions + GlobalExceptionHandler
├── repository/   # Spring Data JPA repositories (10)
├── service/      # business logic (AuthService, …)
└── security/     # JwtService, JwtAuthenticationFilter, entry point, …
src/main/resources/db/migration/   # V1–V12
src/test/java/com/studywork/       # SchemaValidationTest, AuthApiTest
```
