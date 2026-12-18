# StudyWork

AI-powered student/teacher assignment platform — complete backend API and React frontend.

Students join classrooms with a code, work on published assignments, submit
(and resubmit) their work, receive teacher grades with feedback, keep personal
study tasks, and use Gemini-powered AI features (assignment explanations,
breakdowns, study plans). Teachers create classrooms and assignments, review
submissions, and grade. Both roles get dashboards whose numbers are computed
entirely in PostgreSQL. New student and teacher accounts verify their email and
wait for a global administrator's approval before receiving a JWT.

## Features

- **Auth** — JWT (HS256) + BCrypt, email OTP verification, administrator
  approval, and roles `STUDENT` / `TEACHER` / `ADMIN` (teacher registration
  additionally requires a shared invitation code)
- **Admin registration review** — environment-provisioned global admin lists a
  minimal registration DTO, approves verified users, and rejects pending users
  with a required reason of at most 1000 characters. Exact retries are
  idempotent, conflicting decisions return `409`, and decision email is sent
  after commit without giving the admin student/teacher privileges
- **Classrooms** — teacher-owned rooms, subject-prefixed join codes with legacy-code
  compatibility, and member management
- **Assignments** — draft → published → archived lifecycle, marks + due-date
  validation, attachments, drafts hidden from students (404)
- **Submissions** — append-only attempt history, late detection, resubmission
  until graded, cross-student isolation (404)
- **Feedback & grading** — teacher-only, `0 ≤ marks ≤ totalMarks`, status →
  `GRADED`, grading summary per classroom
- **Study tasks** — personal CRUD, filters/pagination/sorting, validated status
  transitions, optional enrollment-checked assignment links
- **Dashboards** — student & teacher statistics from fixed-count SQL queries
  (no N+1), no AI involvement
- **AI (Gemini)** — explain / breakdown / selective task saving / study-plan
  generate→approve→revise with strict DB-truth validation; graceful 503 when
  `GEMINI_API_KEY` is missing
- **Security** — protected endpoints enforce authentication, role, ownership and
  enrollment; violations answer `401/403/404` without leaking existence. The six
  credential/OTP/password-reset routes are intentionally public.

## Technology stack

| Layer | Choice |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.3.5 (Web, Data JPA, Security, Validation, Actuator) |
| Build | Maven (`mvn -B clean package`) |
| Database | PostgreSQL (Neon in production), H2 in PostgreSQL mode for tests |
| Migrations | Flyway (`V1`–`V24`, `backend/src/main/resources/db/migration`) |
| Auth | jjwt 0.12 (HS256 JWT) + BCrypt password hashing |
| AI | Gemini native REST `v1beta:generateContent` via `RestClient` |
| API docs | springdoc-openapi 2.6 (`/v3/api-docs`, `/swagger-ui/index.html`) |
| Tests | JUnit 5, Mockito, AssertJ, MockMvc, H2 |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS v4, React Router, TanStack Query |

## Frontend

The React client lives in `frontend/`. It includes public portal and dedicated
administrator login pages, registration, OTP verification, password-reset and
approval-pending pages, role-protected
student/teacher dashboards plus an ADMIN approval console, classroom and assignment
flows, submissions and grading, study tasks, AI study planning, shared
components, and typed API services. Its API contract is documented in
[`docs/api-integration.md`](docs/api-integration.md).

Run the backend and frontend in separate terminals:

```powershell
# Terminal 1: from the project root
cd backend
mvn spring-boot:run

# Terminal 2: from the project root
cd frontend
npm.cmd ci
npm.cmd run dev
```

Open `http://localhost:5173`. For local development, `frontend/.env` uses the
same-origin API path `/api/v1`; Vite proxies `/api` requests to the backend at
`http://localhost:8080`. This avoids browser CORS and localhost/127.0.0.1
hostname mismatches.

### Frontend routes

| Area | Routes |
|---|---|
| Public | `/`, `/login`, `/register`, `/verify-otp`, `/forgot-password`, `/approval-pending` |
| Admin | `/admin/login` (public), `/admin`, `/admin/profile` |
| Student | `/student`, `/student/classrooms`, `/student/classrooms/:id`, `/student/assignments`, `/student/assignments/:id`, `/student/tasks`, `/student/plans`, `/student/calendar`, `/student/submissions`, `/student/profile` |
| Teacher | `/teacher`, `/teacher/classrooms`, `/teacher/classrooms/:id`, `/teacher/assignments`, `/teacher/classrooms/:classroomId/assignments/new`, `/teacher/classrooms/:classroomId/assignments/:assignmentId/edit`, `/teacher/assignments/:assignmentId/submissions`, `/teacher/submissions`, `/teacher/grading`, `/teacher/grading/:submissionId`, `/teacher/profile` |

Frontend quality commands (run from `frontend/`):

```powershell
npm.cmd run test:run
npx.cmd tsc --noEmit -p tsconfig.app.json
npm.cmd run build
```

The default Playwright audit in `e2e/full-audit.spec.js` is mocked. A separate
real-API administrator review suite is in `e2e/admin-review.real-api.spec.js`;
it is skipped unless explicitly enabled. See [Real-API administrator E2E](#real-api-administrator-e2e)
for its disposable-account requirements.

### Real-API administrator E2E

Use only a disposable environment and fresh test accounts. Register two users
through the real UI and verify both OTPs from their emails, leaving both
accounts **verified and PENDING**. The suite deliberately does not read OTPs
from a database or email provider. Each account is consumed by one decision and
must be replaced before the next run. Decision notifications may send real
email to these disposable addresses.

Start the real backend and frontend and ensure the frontend's
`VITE_API_BASE_URL` targets that backend. Inject `E2E_APPROVE_EMAIL`,
`E2E_APPROVE_PASSWORD`, `E2E_REJECT_EMAIL`, and `E2E_REJECT_PASSWORD` as masked
CI secrets or otherwise export them without writing them to disk. With those
variables and `ADMIN_EMAIL`/`ADMIN_PASSWORD` already in the environment, run
from `frontend/`:

```bash
E2E_REAL_API=1 \
E2E_ADMIN_EMAIL="$ADMIN_EMAIL" \
E2E_ADMIN_PASSWORD="$ADMIN_PASSWORD" \
npm run test:e2e:real
```

`E2E_BASE_URL` can select an already-running frontend. Without `E2E_REAL_API=1`
these two tests are skipped, so the mocked audit remains independent. Never
commit credential files or paste real credentials into shell history.

## Architecture overview

```
Client (React :5173 / Postman / Swagger UI)
   │  Authorization: Bearer <JWT>
   ▼
JwtAuthenticationFilter ──► SecurityConfig (stateless, CORS from FRONTEND_URL)
   ▼
Controller  (@RestController, validation, envelope {success,message,data,errors})
   ▼
Service     (@Transactional, ALL access rules: role → ownership → enrollment,
   │         business validation, typed exceptions)
   ▼
Repository  (Spring Data JPA / JPQL aggregates — dashboards use fixed query counts)
   ▼
PostgreSQL  (Flyway-managed schema; UUID PKs, enums as VARCHAR)
```

* **DTOs only** — entities never leave the service layer; responses are
  `dto/response` classes, requests are `dto/request` classes validated with
  Jakarta annotations (`@NotNull`, `@Email`, `@Size`, …).
* **Exceptions** — `ResourceNotFoundException(404)`,
  `ForbiddenException(403)`, `UnauthorizedException(401)`,
  `DuplicateResourceException(409)`, `BadRequestException(400)`,
  `BusinessRuleException(422)`, `AiServiceException(429/504/502)` — all mapped
  by `GlobalExceptionHandler` to the JSON envelope.
* **AI layer** — `GeminiClient` (timeouts 10 s connect / 30 s read, status-code
  mapping, never logs keys or full prompts) → `AiResponseParser` (422 on
  unparseable) → `AiResponseValidator` (task ids/dates/hours/marks must match
  the database) → `AiService` (writes only after validation).

## Database overview (Flyway V1–V24)

| Table | Purpose | Key relationships |
|---|---|---|
| `users` | accounts (name, email unique, bcrypt password, role, approval/verification) | — |
| `classrooms` | teacher-owned rooms + unique `join_code` | `teacher_id → users` |
| `class_members` | student enrolments (`ACTIVE/REMOVED/…`) | `classroom_id → classrooms`, `student_id → users` |
| `assignments` | tasks given to a class (`DRAFT/PUBLISHED/ARCHIVED`) | `classroom_id → classrooms`, `teacher_id → users` |
| `assignment_attachments` | attachment links per assignment | `assignment_id → assignments` |
| `submissions` | one row per (assignment, student) with status | `assignment_id`, `student_id` |
| `submission_attempts` | append-only attempts (`attempt_number`, content) | `submission_id → submissions` |
| `feedback` | teacher grade + comments (1:1 with submission) | `submission_id`, `teacher_id` |
| `study_tasks` | personal tasks (priority/status/hours, optional link) | `student_id → users`, `assignment_id → assignments` |
| `study_plans` | AI plans (`DRAFT/APPROVED/ARCHIVED`, window, hours/day) | `student_id → users` |
| `study_plan_items` | scheduled task per plan (date, hours, ai reason) | `study_plan_id`, `study_task_id` |

Conventions: UUID primary keys, enum columns as `VARCHAR`, `TEXT` for
long-form content, `NUMERIC` for marks/hours, UTC timestamps.

**Migrations** live in `backend/src/main/resources/db/migration` (`V1__…` …
`V24__…`). Flyway runs automatically at application startup
(`spring.flyway.enabled=true`). To add a migration, create the next
`V25__description.sql`; never edit an applied migration. Maven's test resources
copy the production migrations into the H2 location, substituting only the
H2-specific V20 and V23 scripts. The schema tests (`SchemaValidationTest` and
`ApprovalMigrationTest`) assert the Hibernate mapping, migration history,
grandfathered statuses, and nullable 1000-character rejection reason.

## Environment setup

Use the root `.env.example` as the single reference. Put database and backend settings in your terminal environment; `frontend/.env` contains the Vite API URL. Never commit real credentials.

| Variable | Required | Default | Purpose |
|---|---|---|---|
| `DB_URL` | ✅ | — | JDBC URL, e.g. `jdbc:postgresql://<host>/<db>?sslmode=require` |
| `DB_USERNAME` | ✅ | — | Database user |
| `DB_PASSWORD` | ✅ | — | Database password |
| `JWT_SECRET` | ✅ | — | HMAC-SHA256 secret, **≥ 32 chars** |
| `JWT_EXPIRATION` | — | `86400000` | Token lifetime in ms (24 h) |
| `GEMINI_API_KEY` | — | *(empty)* | Google AI Studio key; empty ⇒ AI endpoints answer 503, everything else works |
| `GEMINI_MODEL` | — | `gemini-3.5-flash` | Gemini model identifier |
| `TEACHER_INVITATION_CODE` | ✅ | — | Shared code teachers must present at registration |
| `ADMIN_EMAIL` | ✅ | — | Email for the initial global administrator |
| `ADMIN_PASSWORD` | ✅ | — | Initial admin password; set both admin values together, never commit them |
| `ADMIN_NAME` | — | `Platform Administrator` | Display name for the bootstrap administrator |
| `FRONTEND_URL` | — | `http://localhost:5173` | Allowed CORS origin (React dev server) |
| `VITE_API_BASE_URL` | — | `/api/v1` | Frontend API URL in `frontend/.env` (Vite proxies it locally) |

### Private `admin-local` Spring profile

To supply administrator bootstrap settings without putting them in tracked
resources, create `backend/config/application-admin-local.properties`. The root
`.gitignore` excludes this exact file. Add only your local values for:

```properties
app.admin.email=
app.admin.password=
app.admin.name=
```

Fill in all three locally before activating the profile. Spring Boot loads this
external file from its default `./config/` location when commands are run from
`backend/`; it is not copied into tracked `src/main/resources`. Existing
datasource, JWT, and other environment requirements still apply.

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=admin-local
```

**Bootstrap is create-or-update, not create-only.** When email and password are
configured, startup creates a missing account or updates the existing account
with that email: it promotes it to `ADMIN`, approves and verifies it, clears
rejection/OTP/reset state, keeps an existing nonblank name, and replaces the
password hash when the configured password differs. Use a dedicated
administrator email and protect this file. Normal admin login does not compare
against these properties; it authenticates the stored account and requires its
persisted `ADMIN` role.

The dedicated admin login page is `http://localhost:5173/admin/login` when the
Vite development server is running.

### Neon PostgreSQL setup

1. Create a free project at [neon.tech](https://neon.tech) → copy the
   connection string components into `DB_URL` / `DB_USERNAME` / `DB_PASSWORD`
   (Neon requires `sslmode=require`):
   `jdbc:postgresql://ep-xxx.aws.neon.tech:5432/neondb?sslmode=require`
2. Keep the pooled connection string (Neon's `-pooler` endpoint) if you use
   one; port 5432 for direct, 5432 for pooled over TCP.
3. First application start runs all Flyway migrations and creates the schema —
   no manual SQL needed. Later migrations just drop in as new `V*__*.sql`
   files.

### How to run

```bash
# Run these commands from the backend directory
cd backend

# 1. environment
set -a; source .env; set +a        # or export the variables manually

# 2. build
mvn -B clean package                # runs the whole test suite

# 3. run (Flyway migrates on startup)
mvn spring-boot:run
# …or the packaged jar:
java -jar target/studywork-backend-1.0.0-SNAPSHOT.jar
```

The API listens on `http://localhost:8080` (override with `SERVER_PORT`).

### Swagger / OpenAPI

* Swagger UI: <http://localhost:8080/swagger-ui/index.html>
  (also `/swagger-ui.html` → redirects)
* Raw spec: <http://localhost:8080/v3/api-docs>
* Every operation is documented (`@Tag` + `@Operation` summary/description,
  per-endpoint access rules in each controller javadoc) with request/response
  schemas and **example request bodies**.
* Click **Authorize** → paste the JWT from `/api/v1/auth/login`
  (scheme `bearerAuth`, HTTP bearer, format JWT).

### Authentication guide

1. `POST /api/v1/auth/register` — body
   `{"name","email","password","role":"STUDENT"}`; teachers add
   `"invitationCode":"<TEACHER_INVITATION_CODE>"`. Password min 8 chars.
   → `200 {message, email, requiresVerification, requiresApproval}`; no JWT is
   issued at registration (duplicate email → `409`).
2. `POST /api/v1/auth/verify-otp` — `{"email","otp"}`. A verified and approved
   account receives `{token, tokenType, expiresIn, user}`. An account still
   awaiting a decision receives its safe user DTO with `requiresApproval=true`
   and no token; a rejected DTO also carries `user.rejectionReason`.
3. An administrator signs in at `/admin/login`, which uses
   `POST /api/v1/auth/admin/login`. This authenticates the stored account and
   issues a JWT only when its persisted role is `ADMIN`; other roles receive
   `403`. The administrator reviews accounts through `GET /api/v1/admin/users`
   (optional `?status=PENDING|APPROVED|REJECTED`) and
   `PATCH /api/v1/admin/users/{id}/approval`. Only verified accounts can be
   approved. Rejection requires a trimmed, nonblank `reason` of at most 1000
   characters. The list/review DTO contains only `id`, `name`, `email`, `role`,
   `emailVerified`, `accountStatus`, `createdAt`, and `rejectionReason`.
   A row lock serializes concurrent reviews. Repeating the exact same decision
   returns the existing row without another email; a different decision or
   rejection reason returns `409`. Decision email is dispatched after commit,
   and a provider failure does not roll back the saved decision.
4. `POST /api/v1/auth/login` — `{"email","password"}` → JWT for an approved,
   verified account. Bad credentials → `401`; an unverified email → `403` with
   `requiresVerification=true`; pending or rejected approval → `403` with
   `requiresApproval=true` and `accountStatus`. A rejected response also
   includes `rejectionReason` only after the credentials have been validated.
5. Call protected endpoints with `Authorization: Bearer <token>`.
   Missing/invalid/expired tokens → `401` envelope; wrong role → `403`;
   foreign/hidden resources → `404`. An unverified, pending, or rejected account's
   existing token also receives `401` on protected routes. The review API does
   not replace an already-recorded decision: conflicting requests return `409`
   rather than revoking an approved account through a second decision.

### Gemini configuration (AI features)

* **Format used:** Google's **native** `v1beta` REST
  `POST {baseUrl}/{model}:generateContent` with the API key in the
  `x-goog-api-key` header and `systemInstruction` +
  `generationConfig.responseMimeType=application/json` (OpenAI-compatible
  format is *not* used).
* Timeouts: 10 s connect, 30 s read (configurable). Upstream errors map to
  safe client responses: `403 → 502`, `429 → 429`, `504/timeout → 504`,
  network/malformed → `502`, blocked/empty → `422`; the API key and full
  prompts are never logged.
* **Missing key ⇒ graceful degradation:** AI endpoints return `503
  (AI disabled)` and the rest of the app is fully functional.
* AI never writes unvalidated data: plan items must reference the student's
  own pending tasks, dates must sit inside the requested window, daily hours
  must fit `availableHoursPerDay`; breakdown suggestions are returned as
  proposals and only the ones explicitly POSTed are saved.

## API overview (base path `/api/v1`)

All responses use the envelope `{ success, message, data, errors }`.
Protected endpoints require `Authorization: Bearer <token>`.

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/auth/register` | public | Create account (`role`: `STUDENT`/`TEACHER`; teachers need `invitationCode`) → `200`, email OTP, no token |
| POST | `/auth/verify-otp` · `/auth/resend-otp` | public | Verify email / resend OTP; token only after approval |
| POST | `/auth/login` | public | Obtain JWT for verified + approved account → `{ token, tokenType: "Bearer", expiresIn (seconds), user }` |
| POST | `/auth/admin/login` | public credentials; stored ADMIN role required | Authenticate stored account; issue JWT only for verified + approved ADMIN, otherwise 403 for a non-admin role |
| GET | `/auth/me` | Bearer | Current user from the token (all roles) |
| PUT | `/auth/profile` | Bearer | Update name → user DTO (all roles) |
| GET | `/admin/users?status=PENDING` | ADMIN | List minimal registration DTOs; status filter is optional |
| PATCH | `/admin/users/{id}/approval` | ADMIN | Approve a verified account or reject with `reason` (required, ≤1000); exact retry idempotent, conflict → 409 |
| POST | `/classrooms` | TEACHER | Create classroom (required subject; server-generated subject-prefixed join code) |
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
| GET | `/dashboard/student` | STUDENT | Classrooms/assignments/overdue/tasks stats (DB-computed, fixed query count) |
| GET | `/dashboard/teacher` | TEACHER | Classrooms/students/assignments/submissions/progress stats |
| POST | `/ai/assignments/{id}/explain` | enrolled STUDENT | Structured AI explanation (PUBLISHED only) |
| POST | `/ai/assignments/{id}/breakdown` | enrolled STUDENT | Task suggestions — never auto-saved |
| POST | `/ai/assignments/{id}/breakdown/tasks` | enrolled STUDENT | Save SELECTED suggestions as linked tasks (dupes skipped) |
| POST | `/ai/study-plans/generate` | STUDENT | AI plan from real pending tasks → DRAFT (validated ids/dates/hours) |
| POST | `/ai/study-plans/{id}/approve` · `/revise` | owner student | DRAFT → APPROVED; revise makes a new DRAFT (old → ARCHIVED) |
| GET | `/ai/study-plans` · `/ai/study-plans/{id}` | owner student | List/view own plans (others → 404) |

Error contract: `400` validation/invitation/role, `401` bad credentials or
missing/invalid/expired/unapproved token, `403` forbidden role or an
unverified/pending/rejected login, `404` not found/hidden,
`409` duplicate email or grading, `422` business rule, `429` upstream rate
limit, `502/504` upstream problems, `503` AI disabled (no key), `500`
unexpected.

## Tests

```bash
cd backend
mvn test          # full backend suite
mvn clean test    # clean run
mvn package       # build + all tests (JAR: target/studywork-backend-1.0.0-SNAPSHOT.jar)
```

* **No external services:** unit tests are pure Mockito; integration tests use
  MockMvc + in-memory H2 (PostgreSQL mode) + a mocked `GeminiClient`.
* Groups: schema validation, auth/classrooms/assignments/submissions/feedback
  API gates, study tasks, dashboards (including a **query-count N+1 guard**),
  Gemini client error mapping, AI feature gates, AI degradation without a key,
  **service unit tests** (8 classes), **integration suites** (8 classes,
  Step 22), **security matrix** (`SecurityAccessTest`), **OpenAPI**
  (`OpenApiTest`).
* Run one class: `mvn test -Dtest=DashboardQueryCountTest`

## Postman collection

`backend/postman/studywork-collection.json` — 10 folders (Authentication, Users,
Classrooms, Assignments, Submissions, Feedback and Grading, Study Tasks,
Study Plans, AI Features, Dashboards), 55 requests with example bodies and
test scripts that store tokens/ids automatically.

Import: Postman → **Import** → *File* → select
`backend/postman/studywork-collection.json`. Set `baseUrl`,
`teacherInvitationCode` (to the backend's `TEACHER_INVITATION_CODE`),
`adminEmail`/`adminPassword`, and the `studentOtp`/`teacherOtp` values from the
verification emails. Run the **Authentication** folder first and in order:
register → verify OTP → admin login/list/approve → user login. The final login
requests store `studentToken` and `teacherToken`; then run the remaining folders
in order.

## Project layout

```text
StudyWork/
|-- backend/                         # Spring Boot REST API
|   |-- pom.xml
|   |-- src/main/java/com/studywork/ # controllers, services, repositories, DTOs, security
|   |-- src/main/resources/          # config and Flyway migrations
|   |-- src/test/java/com/studywork/ # backend unit and integration tests
|   |-- postman/                     # API collection
|   `-- scripts/                     # local Gemini mock helper
|-- frontend/                        # React + TypeScript + Vite client
|   |-- package.json                 # dependencies and npm scripts
|   |-- vite.config.ts               # plugins, alias, proxy, port
|   |-- tsconfig*.json               # TypeScript settings
|   |-- public/                      # static assets
|   `-- src/
|       |-- main.tsx, App.tsx         # app entry and routing root
|       |-- components/               # common UI, cards, layouts, feature components
|       |-- pages/                    # auth, student, teacher, shared screens
|       |-- services/                 # typed calls to backend endpoints
|       |-- types/                    # API request/response types
|       |-- context/                  # authentication and layout state
|       |-- routes/                   # route and role guards
|       |-- hooks/, utils/            # reusable hooks and helpers
|       `-- test/                     # Vitest, Testing Library, MSW
|-- docs/                             # API contract and project reports
|   |-- api-integration.md
|   |-- FINAL_REPORT.md
|   |-- frontend-final-report.md
|   `-- IMPLEMENTATION_ASSESSMENT.md
|-- .env.example                      # shared environment-variable reference
|-- .gitignore
`-- README.md
```

## Troubleshooting

| Symptom | Fix |
|---|---|
| `Failed to configure a DataSource` / `DB_URL` error | Export `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (see root `.env.example`) |
| `JWT_SECRET` / `SignatureException` errors | Set `JWT_SECRET` to ≥ 32 random chars; rotate tokens after changing it |
| AI endpoints return `503 … disabled` | Expected without `GEMINI_API_KEY` — core features still work; set the key to enable AI |
| AI endpoints return `429/502/504` | Gemini rate limit / upstream error / timeout — retry later; check `GEMINI_MODEL` |
| Teacher registration `400 invitation code` | `TEACHER_INVITATION_CODE` must match what the client sends |
| Port already in use | From `backend/`, run `SERVER_PORT=8081 mvn spring-boot:run` |
| `FlywayValidateException` / pending migration | A new `V*.sql` was added but an old checksum differs — never edit applied migrations; add a new version |
| `Schema-validation: missing table` | Migrations didn't run — check DB credentials and that `spring.flyway.enabled=true` |
| CORS blocked from React | `FRONTEND_URL=http://localhost:5173` must match the origin exactly |
| Tests fail with DB errors | Use the test profile (`@ActiveProfiles("test")` is wired in); `mvn clean test` re-seeds H2 automatically |
| Swagger UI 404 | Use `/swagger-ui/index.html`; docs are public, no token needed for `/v3/api-docs` |
