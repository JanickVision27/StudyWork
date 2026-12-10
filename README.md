# StudyWork

AI-powered student/teacher assignment platform — backend API.

## Stack

- **Java 21**, **Spring Boot 3.3.5**, **Maven**
- **PostgreSQL** (Neon in production, H2 in PostgreSQL mode for tests)
- **Flyway** migrations (V1–V12), **Jakarta Validation**, **springdoc** OpenAPI
- **JWT** (jjwt 0.12, HS256) + **BCrypt** password hashing
- **Gemini API** integration — native v1beta `generateContent` (documented format),
  graceful degradation when `GEMINI_API_KEY` is missing (AI → 503, core app unaffected)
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
| POST | `/classrooms` | TEACHER | Create classroom (server-generated 6–8 char join code) |
| GET | `/classrooms` | Bearer | TEACHER: own · STUDENT: joined classrooms |
| POST | `/classrooms/join` | STUDENT | Join by code (unknown → 404, inactive → 422, duplicate → 409) |
| GET/PUT/DELETE | `/classrooms/{id}` | owner/member | Detail (owner or enrolled), update/delete (owner; delete with assignments → deactivate) |
| GET | `/classrooms/{id}/members` | TEACHER owner | Member list |
| DELETE | `/classrooms/{id}/members/{studentId}` | TEACHER owner | Remove a member |
| POST | `/assignments/classroom/{classroomId}` | TEACHER owner | Create (starts DRAFT; marks > 0, future due) |
| GET | `/assignments` | Bearer | Paginated; TEACHER: own · STUDENT: published of enrolled only |
| GET | `/assignments/classroom/{classroomId}` | member | Paginated; drafts hidden from students |
| GET/PUT/DELETE | `/assignments/{id}` | owner/member | Detail/update (owner); delete → archives if submissions exist |
| POST | `/assignments/{id}/publish` · `/archive` | TEACHER owner | DRAFT → PUBLISHED · → ARCHIVED |
| POST | `/submissions/assignment/{assignmentId}` | STUDENT enrolled | First submission → attempt #1 (SUBMITTED/LATE) |
| POST | `/submissions/{id}/resubmit` | owner student | Appends attempt #N+1 (never overwrites; blocked after GRADED) |
| GET | `/submissions/my/assignment/{assignmentId}` | owner student | Own submission + latest attempt |
| GET | `/submissions/{id}` · `/{id}/attempts` | owner/teacher | Detail and full attempt history (others → 404) |
| GET | `/submissions/assignment/{assignmentId}` | TEACHER owner | All submissions for an assignment |
| POST | `/feedback/{submissionId}` | TEACHER owner | Grade (0 ≤ marks ≤ total; status → GRADED) |
| PUT | `/feedback/{feedbackId}` | original teacher | Update marks/comments (re-validated) |
| GET | `/feedback/{submissionId}` | owner/teacher | Read feedback |
| GET | `/feedback/summary?classroomId=` | TEACHER owner | Grading summary (total/graded/pending/average) |
| POST | `/study-tasks` | STUDENT | Create personal task (optional assignment link, hours > 0) |
| GET | `/study-tasks` | STUDENT | Own tasks + filters (`status`, `priority`, `dueFrom`, `dueTo`), pagination, whitelisted `sort` |
| GET | `/study-tasks/upcoming` | STUDENT | Future due, not completed/cancelled, dueDate asc |
| GET/PUT/DELETE | `/study-tasks/{id}` · `/{id}/status` | owner student | Read/update/delete + validated status transitions (others → 404) |
| GET | `/dashboard/student` | STUDENT | Classrooms/assignments/overdue/tasks stats (DB-computed, ≤6 queries) |
| GET | `/dashboard/teacher` | TEACHER | Classrooms/students/assignments/submissions/progress stats |
| POST | `/ai/assignments/{id}/explain` | enrolled STUDENT | Structured AI explanation (PUBLISHED only) |
| POST | `/ai/assignments/{id}/breakdown` | enrolled STUDENT | Task suggestions — never auto-saved |
| POST | `/ai/assignments/{id}/breakdown/tasks` | enrolled STUDENT | Save SELECTED suggestions as linked tasks (dupes skipped) |
| POST | `/ai/study-plans/generate` | STUDENT | AI plan from real pending tasks → DRAFT (validated ids/dates/hours) |
| POST | `/ai/study-plans/{id}/approve` · `/revise` | owner student | DRAFT → APPROVED; revise makes a new DRAFT (old → ARCHIVED) |
| GET | `/ai/study-plans` · `/ai/study-plans/{id}` | owner student | List/view own plans (others → 404) |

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
mvn test        # 115 tests: schema (3), auth (12), classrooms (16), assignments (12),
                # submissions (14), feedback (10), study tasks (11), dashboards (4+3),
                # Gemini client (11), AI features (17), AI degradation (2)
mvn package     # full build with tests
```

## Project layout

```
src/main/java/com/studywork/
├── config/       # CORS, OpenAPI, Gemini, Security (JWT filter chain)
├── controller/   # REST controllers (Auth, Classroom, Assignment, Submission, Feedback,
│                 #   StudyTask, Dashboard, Ai)
├── dto/          # request/response DTOs — entities are never exposed
├── entity/       # JPA entities (11), mapped 1:1 to the Flyway schema
├── enums/        # Role, AssignmentStatus, SubmissionStatus, …
├── exception/    # typed exceptions + GlobalExceptionHandler
├── repository/   # Spring Data JPA repositories (10)
├── service/      # business logic (Auth, Classroom, Assignment, Submission, Feedback,
│                 #   StudyTask, Dashboard, Ai)
└── security/     # JwtService, JwtAuthenticationFilter, entry point, …
src/main/resources/db/migration/   # V1–V12
src/test/java/com/studywork/       # schema + per-feature API gate tests
```
