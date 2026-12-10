# StudyWork Backend — Final Report

**Step 24: Final Verification & Build** · Branch `arena/b96827df-studywork` ·
2026-12-10 · Java 21 · Spring Boot 3.3.5

---

## 1. What has been implemented

All 24 steps of the build plan are complete: a production-shaped REST backend
for an AI-powered student/teacher assignment platform.

| Area | Delivered |
|---|---|
| Accounts | Register (STUDENT / TEACHER + invitation code), login, JWT (HS256), profile |
| Classrooms | Teacher CRUD, 7-char join codes, join/leave, member management |
| Assignments | DRAFT → PUBLISHED → ARCHIVED lifecycle, marks & due-date validation, attachments metadata, drafts hidden from students (404) |
| Submissions | Attempt history (append-only), resubmission until GRADED, late detection, strict ownership |
| Feedback & grading | Teacher-only grading `0 ≤ marks ≤ total`, status → GRADED, update, summary per classroom |
| Study tasks | Personal CRUD, filters/pagination/sort, validated status transition matrix, enrollment-checked assignment links |
| Dashboards | Student & teacher statistics from fixed-count SQL (N+1 guarded by query-count tests), no AI |
| AI (Gemini) | Assignment explain, breakdown (+ selective save), study-plan generate → approve → revise, all DB-truth validated, graceful 503 without API key |
| Security | JWT filter with only `/auth/register` + `/auth/login` public; role + ownership + enrollment checks **inside services**; documented access rules on all 47 endpoints; GlobalExceptionHandler envelope |
| API docs | springdoc OpenAPI: `/v3/api-docs`, Swagger UI with `bearerAuth` scheme, `@Tag`/`@Operation` on every endpoint |
| Tests | **229 tests, 0 failures** (unit + integration + schema + security + OpenAPI) |
| Packaging | Executable fat JAR (`java -jar`), H2 at `runtime` scope for local smoke runs |

## 2. Folder structure

```
StudyWork/
├── pom.xml                        # Spring Boot parent 3.3.5, springdoc, h2(runtime), jjwt, boot plugin
├── README.md                      # full onboarding guide (run, Swagger, auth, Neon, Postman, troubleshooting)
├── .env.example                   # every environment variable with defaults
├── postman/studywork-collection.json   # 10 folders, 49 requests, auto token/id variables
├── scripts/mock_gemini.py         # local Gemini stub for offline smoke runs
└── src/
    ├── main/java/com/studywork/
    │   ├── StudyWorkApplication.java
    │   ├── ai/            GeminiClient · AiPromptService · AiResponseParser · AiResponseValidator
    │   ├── config/        SecurityConfig · CorsConfig · OpenApiConfig · GeminiConfig
    │   ├── controller/    Auth · Classroom · Assignment · Submission · Feedback · StudyTask · Dashboard · Ai
    │   ├── dto/           request/ response/ ai/   (entities never exposed)
    │   ├── entity/        11 JPA entities, UUID PKs
    │   ├── enums/         Role · AssignmentStatus · SubmissionStatus · …
    │   ├── exception/     typed exceptions + GlobalExceptionHandler
    │   ├── repository/    Spring Data JPA (+ fixed-shape dashboard aggregates)
    │   ├── security/      JwtService · JwtAuthenticationFilter · AuthEntryPoint · CustomUserDetailsService
    │   └── service/       all business logic AND all access-control checks
    ├── main/resources/
    │   ├── application.properties          # env-driven config, ddl-auto=validate, flyway on
    │   └── db/migration/  V1__…V12__        # schema, enums-as-varchar, indexes/constraints
    └── test/java/com/studywork/
        ├── <feature>ApiTest / IntegrationTest  # MockMvc + H2 + envelope asserts
        ├── SecurityAccessTest · OpenApiTest · SchemaValidationTest · DashboardQueryCountTest
        └── service/*ServiceTest                # 8 Mockito unit suites (no external calls)
```

## 3. Database schema & migrations

Flyway `V1–V12` (auto-runs at startup), 11 tables, UUID primary keys,
enums stored as `VARCHAR`, `TEXT` for long-form content:

```
users ──< classrooms (teacher_id)
users ──< class_members >── classrooms
classrooms ──< assignments (teacher_id) ──< assignment_attachments
assignments ──< submissions (student_id→users) ──< submission_attempts
submissions ──1:1 feedback (teacher_id→users)
users ──< study_tasks ──? assignments
users ──< study_plans ──< study_plan_items >── study_tasks
```

`V12` adds the indexes/constraints. Hibernate runs with
`spring.jpa.hibernate.ddl-auto=validate`, so any entity↔migration drift fails
the build (`SchemaValidationTest` also asserts all 12 `flyway_schema_history`
rows succeeded).

## 4. Full endpoint list (47 operations, base `/api/v1`)

| Method & path | Access | Notes |
|---|---|---|
| POST `/auth/register` | public | STUDENT open; TEACHER needs `invitationCode` |
| POST `/auth/login` | public | → `{token, expiresIn, user}` |
| GET `/auth/me` · PUT `/auth/profile` | any user | |
| POST `/classrooms` | TEACHER | → joinCode |
| GET `/classrooms` | any user | own/enrolled |
| POST `/classrooms/join` | STUDENT | 404 unknown · 422 inactive · 409 duplicate |
| GET/PUT/DELETE `/classrooms/{id}` | owner/member | update/delete owner-only |
| GET `/classrooms/{id}/members` · DELETE `…/members/{studentId}` | TEACHER owner | |
| POST `/assignments/classroom/{cid}` | TEACHER owner | DRAFT, future dueDate, marks>0 |
| GET `/assignments` · GET `/assignments/classroom/{cid}` | paginated | students only see PUBLISHED |
| GET/PUT/DELETE `/assignments/{id}` · POST `…/publish` · `…/archive` | owner teacher | delete archives when submissions exist |
| POST `/submissions/assignment/{aid}` | enrolled STUDENT | attempt #1 (201) |
| POST `/submissions/{id}/resubmit` | owner student | 200, blocked after GRADED |
| GET `/submissions/my/assignment/{aid}` · GET `/submissions/{id}` · GET `…/attempts` | owner/teacher | foreign → 404 |
| GET `/submissions/assignment/{aid}` | TEACHER owner | |
| POST `/feedback/{sid}` · PUT `/feedback/{fid}` | TEACHER owner | `0 ≤ marks ≤ totalMarks` |
| GET `/feedback/{sid}` · GET `/feedback/summary?classroomId=` | owner/teacher | |
| POST/GET/PUT/DELETE `/study-tasks…` (+ `/upcoming`, `/{id}/status`) | owner STUDENT | 7 operations |
| GET `/dashboard/student` · GET `/dashboard/teacher` | role-scoped | |
| POST `/ai/assignments/{id}/explain` · `/breakdown` · `/breakdown/tasks` | enrolled STUDENT | PUBLISHED only; save = selected only |
| POST `/ai/study-plans/generate` · GET `…` , `/{id}` · POST `/{id}/approve` · `/{id}/revise` | owner STUDENT | validated ids/dates/hours |
| GET `/dashboard/student` · GET `/dashboard/teacher` | STUDENT / TEACHER | |

Plus public docs: `/v3/api-docs`, `/swagger-ui/index.html`, `/actuator/health`.

## 5. Authentication details

* **JWT HS256**, `JWT_SECRET` (≥ 32 chars) required, default TTL 24 h
  (`JWT_EXPIRATION` ms). Claims: `sub`=email, `userId`, `role`, `iat`, `exp`.
* **BCrypt** password hashing (strength 10).
* Stateless `SecurityFilterChain`: CSRF off, CORS from the
  `CorsConfig.corsConfigurationSource` bean (FRONTEND_URL origin, credentials
  allowed) — the same source answers **preflight OPTIONS** before auth.
* Public matchers: only `/api/v1/auth/register`, `/api/v1/auth/login`,
  `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**`, `/actuator/health`.
* Every other request passes `JwtAuthenticationFilter`; missing/invalid/expired
  → 401 via `AuthenticationEntryPoint`, authenticated-but-denied → 403.
* Authorization itself lives in **services** (role → ownership → enrollment),
  so rules hold for any entry path; each controller carries an
  `Access rules (STEP 20 …)` javadoc documenting them.

## 6. AI integration details & limitations

**How it works:** `GeminiClient` calls the **native** Gemini REST API
`POST {app.gemini.base-url}/{model}:generateContent` with the key in the
`x-goog-api-key` header, `systemInstruction` + `contents`, and
`generationConfig.responseMimeType=application/json` when JSON mode is on.
Timeouts 10 s connect / 30 s read.

**Pipeline:** prompt built from **database state only** (`AiPromptService`) →
`AiResponseParser` (HTTP 200 but unparseable JSON → 422) →
`AiResponseValidator` (plan items must reference the student's own pending
task ids, dates inside the window, daily hours ≤ limit; breakdown marks must
fit assignment rules) → only then persisted (`AiService`).

**Error mapping:** upstream 403 → 502, 429 → 429, 504/timeout → 504, network →
502, empty/blocked → 422. Without `GEMINI_API_KEY` every AI endpoint answers
`503 AI features are disabled` while the rest of the app runs normally
(`AiDegradationTest`).

**Limitations (by design):** single-turn (no chat history), no streaming, no
automatic retries/backoff, no token-usage metering, JSON-mode dependent
(malformed model output surfaces as 422, not a retry), plan revision archives
the old plan instead of mutating it, breakdown suggestions are never saved
unless the student POSTs them.

## 7. Tests — actual results

```
mvn clean test     →  Tests run: 229, Failures: 0, Errors: 0, Skipped: 0
mvn clean package  →  Tests run: 229, Failures: 0, Errors: 0, Skipped: 0
                     BUILD SUCCESS
                     target/studywork-backend-1.0.0-SNAPSHOT.jar
```

| Suite | Tests | | Suite | Tests |
|---|---:|---|---|---:|
| service.AuthServiceTest | 9 | | AuthApiTest | 12 |
| service.ClassroomServiceTest | 8 | | ClassroomApiTest | 16 |
| service.AssignmentServiceTest | 12 | | AssignmentApiTest | 12 |
| service.SubmissionServiceTest | 9 | | SubmissionApiTest | 14 |
| service.FeedbackServiceTest | 8 | | FeedbackApiTest | 10 |
| service.StudyTaskServiceTest | 10 | | StudyTaskApiTest | 11 |
| service.DashboardServiceTest | 6 | | DashboardApiTest | 4 |
| service.AiServiceTest | 15 | | GeminiClientTest | 11 |
| **unit subtotal** | **77** | | AiFeatureApiTest | 17 |
| | | | AiDegradationTest | 2 |
| AuthIntegrationTest | 3 | | SecurityAccessTest | 8 |
| ClassroomIntegrationTest | 3 | | OpenApiTest | 3 |
| AssignmentIntegrationTest | 4 | | SchemaValidationTest | 3 |
| SubmissionIntegrationTest | 4 | | DashboardQueryCountTest | 3 |
| GradingIntegrationTest | 3 | | StudyTaskIntegrationTest | 2 |
| DashboardIntegrationTest | 3 | | AiIntegrationTest | 4 |

No test contacts an external service: unit tests are pure Mockito, integration
tests use MockMvc + H2 (PostgreSQL mode) + `@MockBean GeminiClient`, and the
only sleeps are deliberate (late-submission latch, dashboard overdue latch).

## 8. Build status & live verification

* `mvn clean package` — **BUILD SUCCESS** (fat JAR via spring-boot-maven-plugin).
* App boot evidence (live run, H2 PostgreSQL-mode DB + local Gemini stub):
  Flyway applied **12/12 migrations**, Hibernate schema **validate** passed,
  Tomcat started in 6.9 s, `/actuator/health` → `{"status":"UP"}`.
* Swagger live: `/swagger-ui/index.html` → **200**, `/swagger-ui.html` → **302**,
  `/v3/api-docs` → **36 paths / 47 operations / `bearerAuth`** scheme.
* **Workflow A (teacher)** — register → login → create classroom → create
  assignment (DRAFT) → publish → members view → submissions view → grade 47/50
  → teacher dashboard pendingGrading=0. ✅
* **Workflow B (student)** — register → join (code) → sees 1 published
  assignment → **AI explain (all 7 fields)** → **AI breakdown (2 suggestions,
  nothing auto-saved)** → save 1 selected → study task create/update/status
  transitions → **AI plan generate (DRAFT, 1 item, validated ids)** → approve →
  submit → read grade `47` + comments → student dashboard submitted=1. ✅
* **Workflow C (security matrix, 18 checks)** — cross-student task 404
  (read/update/delete), cross-student submission 404, student→assignment
  update 403, student→grade 403, teacher B→teacher A classroom/assignment
  403 ×3, unenrolled student classroom/list/submit/AI 403 ×4, draft hidden
  from enrolled student 404, no-JWT/garbage-JWT/expired-JWT 401 ×3. ✅
* **CORS** — preflight `OPTIONS /api/v1/study-tasks` from
  `http://localhost:5173` → 200 with `Access-Control-Allow-Origin:
  http://localhost:5173`; GET echoes the header; other origins get none. ✅
* **Error envelope** — 400/401/403/404 responses all carry exactly
  `{success, message, data, errors}`. ✅
* Live spot-checks: teacher without invitation code → 400, bad login → 401,
  marks 999 → 400, no token → 401.

## 9. Remaining limitations

1. **Sandbox has no PostgreSQL/Neon egress** — the verified live run uses the
   bundled H2 in PostgreSQL mode with the real Flyway scripts and
   `ddl-auto=validate` (same path the test suite uses). Pointing `DB_URL` at
   Neon needs no code change; that is the production configuration.
2. **Gemini was stubbed** (`scripts/mock_gemini.py`, chunked-aware) for the
   offline smoke run — the real `GeminiClient`/prompt/validation code ran
   end-to-end; only the upstream HTTP hop is stubbed. Real usage needs
   `GEMINI_API_KEY` + outbound access to `generativelanguage.googleapis.com`.
3. Attachments are **metadata/links only** — no binary upload handling.
4. No password reset / email delivery, no refresh tokens (single 24 h JWT),
   no per-user rate limiting (AI honors upstream 429 only).
5. Study plans are generated from **pending tasks only** (per spec); AI output
   never mutates existing tasks/assignments.

## 10. Run commands

```bash
# environment (see .env.example)
export DB_URL='jdbc:postgresql://<neon-host>/<db>?sslmode=require'
export DB_USERNAME=<user>  export DB_PASSWORD=<pass>
export JWT_SECRET='<≥32 random chars>'
export TEACHER_INVITATION_CODE='<shared teacher code>'
export GEMINI_API_KEY='<google ai studio key>'   # optional: AI → 503 without it
export FRONTEND_URL='http://localhost:5173'

mvn -B clean package                        # 229 tests + fat JAR
java -jar target/studywork-backend-1.0.0-SNAPSHOT.jar
# Swagger:  http://localhost:8080/swagger-ui/index.html
# Spec:     http://localhost:8080/v3/api-docs
# Health:   http://localhost:8080/actuator/health
```

Offline smoke (no Postgres, no Gemini) — what this report verified:

```bash
DB_URL='jdbc:h2:mem:live;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE' DB_USERNAME=sa DB_PASSWORD= \
JWT_SECRET='smoke-secret-key-0123456789abcdef0123456789abcdef' \
TEACHER_INVITATION_CODE=TEST-TEACHER-CODE GEMINI_API_KEY=smoke \
java -jar target/studywork-backend-1.0.0-SNAPSHOT.jar \
  --app.gemini.base-url=http://127.0.0.1:9099/v1beta/models &
python3 scripts/mock_gemini.py 9099 &
```

## 11. Connecting a React frontend

1. Run the backend on `:8080` (default) and set
   `FRONTEND_URL=http://localhost:5173` — CORS already allows that exact
   origin (GET, POST, PUT, PATCH, DELETE, OPTIONS; headers
   `Authorization` + `Content-Type`; credentials allowed).
2. In the React app (Vite, port 5173) use a base client:

   ```js
   const api = axios.create({ baseURL: 'http://localhost:8080/api/v1' });
   api.interceptors.request.use(cfg => {
     const t = localStorage.getItem('token');      // from /auth/login
     if (t) cfg.headers.Authorization = `Bearer ${t}`;
     return cfg;
   });
   ```

3. Typical screens → endpoints: login/register → `/auth/*`; class list →
   `/classrooms`; join → `POST /classrooms/join`; assignments →
   `/assignments…`; submit/attempt history → `/submissions…`; grading →
   `/feedback…`; tasks → `/study-tasks…`; AI panels → `/ai…` (handle 503 =
   AI disabled); dashboards → `/dashboard/student|teacher`.
4. All responses share the envelope `{success, message, data, errors}` — one
   axios response interceptor can branch on `data.success` and surface
   `data.message`. Errors: 401 → redirect to login, 403/404 → toast, 422 →
   show `data.message` (business rule), 409 → duplicate conflict.
5. Import `postman/studywork-collection.json` for ready-made request bodies
   while building the UI.

---

**Gate summary:** Step 20 ✅ (8/8 security tests) · Step 21 ✅ (77/77 unit) ·
Step 22 ✅ (26/26 integration) · Step 23 ✅ (Swagger 47 ops + 49-request
Postman collection + README) · Step 24 ✅ (229/229 tests, BUILD SUCCESS,
app boots, workflows A/B/C + CORS verified live, this report).
