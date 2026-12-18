# StudyWork — Frontend API Integration Reference

> **Source of truth:** this document was produced by reading the backend source
> code in `StudyWork/backend/src/main/java/com/studywork/` (controllers, DTOs,
> services, security config, exception handler). **Every endpoint listed here
> exists in the backend.** Nothing is invented. Where the backend is silent, an
> assumption is marked *(assumption)*.

---

## 1. Base URL

| Item | Value |
|---|---|
| Backend origin | `http://localhost:8080` |
| API base path | `http://localhost:8080/api/v1` |
| Frontend origin (CORS-allowed) | `http://localhost:5173` |
| Swagger UI | `http://localhost:8080/swagger-ui/index.html` |
| OpenAPI JSON | `http://localhost:8080/v3/api-docs` (public, no token) |
| Health | `http://localhost:8080/actuator/health` (public) |

Vite dev server may proxy `/api` → `http://localhost:8080` **or** the app may
call the origin directly. Both work: `CorsConfig` explicitly allows
`FRONTEND_URL` (default `http://localhost:5173`) with
`Authorization` + `Content-Type` headers and `allowCredentials=true`.
*(assumption)* — the frontend uses `VITE_API_BASE_URL` (absolute) and does not
require the proxy; the proxy is configured anyway as a fallback.

---

## 2. Authentication

### 2.1 Header format

```
Authorization: Bearer <token>
Content-Type: application/json
```

* Token is an **HS256 JWT** (`jjwt 0.12`, `JwtService`).
* Header name is literally `Authorization`, scheme `Bearer`.
* Missing / malformed / expired token → **401** envelope
  (`AuthEntryPoint`), never HTML.

### 2.2 Public vs protected

From `SecurityConfig`:

| Public (no token) | Everything else |
|---|---|
| `POST /api/v1/auth/register` | requires valid JWT |
| `POST /api/v1/auth/login` | |
| `POST /api/v1/auth/admin/login` | |
| `POST /api/v1/auth/verify-otp` | |
| `POST /api/v1/auth/resend-otp` | |
| `POST /api/v1/auth/forgot-password` | |
| `POST /api/v1/auth/reset-password` | |
| `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**` | |
| `/actuator/health` | |

Sessions are **stateless** — there is **no logout endpoint**; logging out is a
client-side operation (delete token). *(assumption documented in code)*

### 2.3 Registration and token response structures

Registration is tokenless and returns `200` with `RegistrationResponse`:

```jsonc
{
  "success": true,
  "message": "Registration initiated. Verify your email, then wait for administrator approval.",
  "data": {
    "message": "Registration initiated. Verify your email, then wait for administrator approval.",
    "email": "ada@example.com",
    "requiresVerification": true,
    "requiresApproval": true
  },
  "errors": null
}
```

`AuthResponse` is returned by **portal login**, **admin login**, and
**verify-otp**. Approved, verified users receive a token; a verified user awaiting an administrator decision gets
`token: null`, `tokenType: null`, `expiresIn: 0`, and `requiresApproval: true`.

```jsonc
{
  "success": true,
  "message": "Login successful",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "tokenType": "Bearer",
    "expiresIn": 86400,             // SECONDS until expiry (default 24h = 86400 s)
    "requiresApproval": false,
    "user": {
      "id": "3f9c...-uuid",
      "name": "Ada Lovelace",
      "email": "ada@example.com",
      "role": "STUDENT",            // "STUDENT" | "TEACHER" | "ADMIN"
      "accountStatus": "APPROVED", // "PENDING" | "APPROVED" | "REJECTED"
      "rejectionReason": null,       // populated on a rejected user's own safe DTO
      "emailVerified": true,
      "createdAt": "2026-12-11T04:00:00",   // UTC, ISO-8601, no offset
      "updatedAt": "2026-12-11T04:00:00"
    }
  },
  "errors": null
}
```

> ⚠️ **Correction vs. the brief:** the brief said the login response carries
> top-level `userId` / `fullName` / `email` / `role`. The **actual** backend
> nests them under `data.user` with field names **`id`** and **`name`**
> (`AuthResponse.java` → `UserResponse`). The frontend types match the backend.

* `expiresIn` is computed as `app.jwt.expiration / 1000`
  (`AuthService#buildAuthResponse`), i.e. **seconds**, not milliseconds.
* `app.jwt.expiration` defaults to `86400000` ms = 24 h.
* The JWT `sub` claim is the **email** (not the user id) —
  `CustomUserDetailsService` resolves the principal by email.

### 2.4 Storing the token (frontend strategy)

*(assumption, documented)* — store `{ token, expiresAt, user }` in
`localStorage` under `studywork.session` (or `sessionStorage` when “remember me”
is off). `expiresAt = Date.now() + expiresIn*1000`. On app boot, if
`expiresAt <= now`, treat as expired and clear. On a protected endpoint's
**401**, clear storage and redirect to `/login` (or `/admin/login` from an admin
area) with a “Session expired, please log in again” notice. Public
credential-form failures are not treated as expired sessions and do not attach
a bearer token to the public request. The auth context clears a cached identity
for approval/verification gates and admin-only attempts. During startup, an
explicitly PENDING/REJECTED cached user DTO is also cleared and
redirected to `/approval-pending`; it is never trusted to render a role dashboard.

---

## 3. Response envelope (ALL endpoints)

`ApiResponse<T>` — success **and** failure:

```jsonc
{
  "success": true,          // boolean
  "message": "…",           // human-readable summary
  "data": { … },            // payload, or null on failure
  "errors": null            // string[] on failure, null/empty on success
}
```

Failure example:

```jsonc
{
  "success": false,
  "message": "Validation failed",
  "data": null,
  "errors": ["Email must be valid", "Password: must be 8 to 72 characters"]
}
```

Validation errors are formatted **`"field: message"`** and sorted
(`GlobalExceptionHandler#handleValidation`).

---

## 4. Error response format & status codes

`GlobalExceptionHandler` maps every exception to the same envelope:

| HTTP | Meaning | Typical `message` |
|---|---|---|
| **400** | Bad request / bean-validation failure / malformed JSON / invalid query enum | `Validation failed`, `Malformed request body`, `Invalid value for status` |
| **401** | Missing/invalid/expired/unapproved JWT **or** bad login credentials | `Invalid email or password`, `Invalid or expired token`, `Authentication failed` |
| **403** | Wrong role / not owner / not enrolled, or an unverified/pending/rejected **login** | `Only students can submit assignments`, `Email not verified`, `Account approval required` |
| **404** | Not found **or deliberately hidden** (existence must not leak) | `Assignment not found: <uuid>`, `Invalid join code: no classroom matches 'X'` |
| **409** | Duplicate resource / unique constraint / conflicting registration decision | `A user with this email already exists`, `Registration has already been reviewed` |
| **422** | Business-rule violation | `Only draft assignments can be published (current status: PUBLISHED)` |
| **429** | Gemini rate-limited upstream | (AI) |
| **502 / 504** | Gemini upstream failure / timeout | (AI) |
| **503** | **AI disabled** — `GEMINI_API_KEY` not configured | `AI service is disabled…` |
| **500** | Unhandled (no stack trace exposed) | `Internal server error` |

Unverified login returns **403** with `requiresVerification: true` and `email`.
Pending/rejected login returns **403** with `requiresApproval: true`,
`accountStatus`, and `email`; a rejected response also has `rejectionReason`.
Bad credentials remain **401** and never disclose that reason. These flags are
at the top level of the error body so the frontend can route to the appropriate
verification or approval page. By contrast, an existing JWT whose account later
becomes unverified, pending, or rejected is not authenticated; its next protected
request returns **401**.

**Frontend rule:** always read `errors[0] ?? message` from the body; if the body
is not JSON (network down), show `Unable to connect to server`.

---

## 5. Pagination format

Paginated endpoints return `PageResponse<T>` as `data`:

```jsonc
{
  "content": [ … ],        // the items
  "page": 0,               // 0-based page index
  "size": 20,
  "totalElements": 57,
  "totalPages": 3
}
```

Query params: `?page=0&size=20` (defaults `0` / `20`; **size capped at 100**).
Assignments are sorted `createdAt,desc` server-side; study tasks accept a
whitelisted `sort` param (see §9.6).

---

## 6. Roles

| Role value | Meaning |
|---|---|
| `STUDENT` | joins classrooms, submits work, personal tasks/plans, AI features |
| `TEACHER` | owns classrooms/assignments, grades, teacher dashboard |
| `ADMIN` | environment-provisioned global administrator; reviews account approval only |

Role comes from `data.user.role` / `GET /auth/me`. The backend enforces roles
server-side (`@PreAuthorize`-style checks in services and `SecurityConfig`);
the frontend only uses role to pick routes/UI. Wrong role → **403**, never 404.
Public registration accepts only STUDENT or TEACHER; ADMIN is never a
client-selectable registration role.

---

## 7. Endpoint catalogue

> Method · path · required role · request · response `data` type.
> All paths are relative to `/api/v1`. All responses are wrapped in the envelope.

### 7.1 Authentication — `AuthController`

| # | Method | Path | Role | Request body | `data` |
|---|---|---|---|---|---|
| 1 | POST | `/auth/register` | **public** | `RegisterRequest` → `name` (req, ≤255), `email` (req, valid), `password` (req, 8–72 chars), `role` (`"STUDENT"`\|`"TEACHER"`, req), `invitationCode` (string, **required for TEACHER**) | `RegistrationResponse` (200), no token |
| 2 | POST | `/auth/verify-otp` | **public** | `VerifyOtpRequest` → `email`, `otp` | `AuthResponse`; token only when approved |
| 3 | POST | `/auth/resend-otp` | **public** | `EmailRequest` → `email` | confirmation message |
| 4 | POST | `/auth/forgot-password` | **public** | `ForgotPasswordRequest` → `email` | reset-code confirmation |
| 5 | POST | `/auth/reset-password` | **public** | `ResetPasswordRequest` → `email`, `otp`, `newPassword` | reset confirmation |
| 6 | POST | `/auth/login` | **public** | `LoginRequest` → `email` (req), `password` (req) | `AuthResponse`; approved users only receive a token |
| 7 | POST | `/auth/admin/login` | **public credentials; stored ADMIN role required** | same `LoginRequest` | `AuthResponse` only for a verified, approved ADMIN; a stored STUDENT/TEACHER role receives 403 and no token |
| 8 | GET | `/auth/me` | any authenticated | — | `UserResponse` |
| 9 | PUT | `/auth/profile` | any authenticated | `UpdateProfileRequest` → profile fields | `UserResponse` |
| 10 | PUT | `/users/profile` | any authenticated | same profile payload | `UserResponse` |

New accounts start **PENDING**. Registration sends an email OTP; verification
marks the email verified but does not approve the account. An administrator
must approve the verified account before login/JWT access is granted. Existing
accounts grandfathered by V23 retain their approved status.

Register errors: `409 A user with this email already exists` ·
`400 A valid teacher invitation code is required for teacher registration` ·
`400 Role is required (STUDENT or TEACHER)` · `400 Invalid role: must be STUDENT or TEACHER`.
Login errors: `401 Invalid email or password`; unverified email → `403` with
`requiresVerification: true`; pending/rejected approval → `403` with
`requiresApproval: true` and `accountStatus`. Rejected OTP responses include
`user.rejectionReason`; rejected login errors include top-level
`rejectionReason`. Neither flow issues a token. The admin-login variant uses
the same stored-account credential authentication, then rejects a persisted
STUDENT/TEACHER role with `403 Administrator access required` before issuing a
JWT; it never compares against `app.admin.password`.
Email is lower-cased/trimmed server-side.

### 7.1a Administration — `AdminController`

| Method | Path | Role | Request | `data` |
|---|---|---|---|---|
| GET | `/admin/users` | **ADMIN** | Optional query `status`: `PENDING`, `APPROVED`, or `REJECTED` | `AdminRegistrationResponse[]` for STUDENT/TEACHER accounts |
| PATCH | `/admin/users/{userId}/approval` | **ADMIN** | `ReviewAccountRequest` → `status`: `APPROVED` or `REJECTED`; `reason`: required nonblank ≤1000 for rejection | updated `AdminRegistrationResponse` |

`AdminRegistrationResponse` is deliberately minimal: `id`, `name`, `email`,
`role`, `emailVerified`, `accountStatus`, `createdAt`, and `rejectionReason`.
It does not expose profile fields, a password hash, or OTP values. An invalid
status filter returns **400**.

Approval requires a verified email (**422** otherwise). Rejection trims and
persists its required reason and blocks subsequent JWT authentication. A
pessimistic row lock serializes concurrent decisions. Repeating the exact same
decision returns the current DTO without sending another email; changing an
already-reviewed decision or its rejection reason returns **409**. Thus the
review endpoint does not change APPROVED → REJECTED or REJECTED → APPROVED.
The decision email is sent after commit; a notification-provider failure does
not roll back the database decision.

The initial ADMIN is created/promoted only from `ADMIN_EMAIL` and
`ADMIN_PASSWORD` (with optional `ADMIN_NAME`); promotion clears any old
rejection reason. There is no default admin password or public
admin-registration endpoint.

### 7.2 Classrooms — `ClassroomController`

| # | Method | Path | Role | Request body / params | `data` |
|---|---|---|---|---|---|
| 5 | POST | `/classrooms` | **TEACHER** | `CreateClassroomRequest` → `className` (req, ≤255), `subject` (req, ≤150), `description` (opt) | `ClassroomResponse` (201) — server generates a unique subject-prefixed `joinCode` |
| 6 | GET | `/classrooms` | STUDENT or TEACHER | — | `ClassroomResponse[]` (student: enrolled; teacher: owned) |
| 7 | POST | `/classrooms/join` | **STUDENT** | `JoinClassroomRequest` → `joinCode` (req, 6–40 chars) | `ClassroomResponse` |
| 8 | GET | `/classrooms/{id}` | owner teacher **or** enrolled student | — | `ClassroomResponse` |
| 9 | PUT | `/classrooms/{id}` | **owner TEACHER** | `UpdateClassroomRequest` → `className?`, `subject?`, `description?`, `isActive?` (bool) | `ClassroomResponse` |
| 10 | DELETE | `/classrooms/{id}` | **owner TEACHER** | — | `ClassroomResponse` (deactivates instead when it has assignments) |
| 11 | GET | `/classrooms/{id}/members` | **owner TEACHER** | — | `ClassMemberResponse[]` |
| 12 | DELETE | `/classrooms/{id}/members/{studentId}` | **owner TEACHER** | — | `null` |

New join codes have the form `SUBJECT-XXXXXX`: the normalized subject prefix
is uppercase alphanumeric (maximum 24 characters), followed by a dash and six
characters from `ABCDEFGHJKMNPQRSTUVWXYZ23456789`. The database column allows
40 characters and enforces uniqueness. Legacy alphanumeric codes remain valid;
changing a classroom subject does not regenerate its existing code.

Join errors: `404 Invalid join code: no classroom matches 'X'` ·
`409 You are already a member of this classroom` ·
`422 This classroom is not accepting new members (inactive)` ·
`403 Only students can join classrooms`.

### 7.3 Assignments — `AssignmentController`

| # | Method | Path | Role | Request body / params | `data` |
|---|---|---|---|---|---|
| 13 | POST | `/assignments/classroom/{classroomId}` | **owner TEACHER** | `CreateAssignmentRequest` → `title` (req, ≤255), `description?`, `instructions?`, `totalMarks` (req, **> 0**), `dueDate` (req, ISO local date-time, **future**) | `AssignmentResponse` (201) — starts `DRAFT` |
| 14 | GET | `/assignments?page&size` | authenticated | `page` (def 0), `size` (def 20, max 100) | `PageResponse<AssignmentSummaryResponse>` (student: PUBLISHED in enrolled classes only) |
| 15 | GET | `/assignments/classroom/{classroomId}?page&size` | owner or enrolled student | | `PageResponse<AssignmentSummaryResponse>` (drafts hidden from students) |
| 16 | GET | `/assignments/{id}` | owner teacher, or enrolled student **only if PUBLISHED** | — | `AssignmentResponse` (draft for student → 404) |
| 17 | PUT | `/assignments/{id}` | **owner TEACHER** | `UpdateAssignmentRequest` — all optional: `title?`, `description?`, `instructions?`, `totalMarks?`, `dueDate?` | `AssignmentResponse` |
| 18 | POST | `/assignments/{id}/publish` | **owner TEACHER** | — (no body) | `AssignmentResponse` — `DRAFT → PUBLISHED` |
| 19 | POST | `/assignments/{id}/archive` | **owner TEACHER** | — | `AssignmentResponse` |
| 20 | DELETE | `/assignments/{id}` | **owner TEACHER** | — | `AssignmentResponse` — **archives instead of deleting when submissions exist** (`status: "ARCHIVED"`) |

Errors: `400 Total marks must be greater than 0` · `400 Due date must be in the future` ·
`422 Only draft assignments can be published (current status: …)` ·
`422 Assignment is already archived` · `403 Only the classroom teacher can …`.

### 7.4 Submissions — `SubmissionController`

| # | Method | Path | Role | Request body | `data` |
|---|---|---|---|---|---|
| 21 | POST | `/submissions/assignment/{assignmentId}` | **enrolled STUDENT** | `CreateSubmissionRequest` → `textResponse?`, `fileUrl?` (≤1000), `externalLink?` (≤1000) — **at least one required** | `SubmissionResponse` (201) — attempt #1; `SUBMITTED` or `LATE` (auto by due date) |
| 22 | POST | `/submissions/{id}/resubmit` | **owner STUDENT** | `ResubmitRequest` (same 3 fields, ≥1 required) | `SubmissionResponse` — appends attempt N+1; blocked when `GRADED` or assignment `ARCHIVED` |
| 23 | GET | `/submissions/my/assignment/{assignmentId}` | **owner STUDENT** | — | `SubmissionResponse` (**404 when none**) |
| 24 | GET | `/submissions/{id}` | owner student **or** classroom teacher | — | `SubmissionResponse` |
| 25 | GET | `/submissions/{id}/attempts` | owner student **or** classroom teacher | — | `SubmissionAttemptResponse[]` |
| 26 | GET | `/submissions/assignment/{assignmentId}` | **owner TEACHER** | — | `SubmissionResponse[]` |

Errors: `409 You have already submitted this assignment; use resubmit instead` ·
`400 Provide at least one of textResponse, fileUrl or externalLink` ·
`422 This submission has been graded and cannot be resubmitted` ·
`422 This assignment is archived and no longer accepts submissions` ·
`422 This assignment is not published yet`.

> **No file-upload endpoint exists** — submissions carry a URL string only.
> *(see §10, missing functionality)*

### 7.5 Feedback & grading — `FeedbackController`

| # | Method | Path | Role | Request body / params | `data` |
|---|---|---|---|---|---|
| 27 | POST | `/feedback/{submissionId}` | **owner TEACHER** | `CreateFeedbackRequest` → `marksAwarded` (req, `0 ≤ m ≤ assignment.totalMarks`), `comments?` | `FeedbackResponse` (201) — submission → `GRADED` |
| 28 | PUT | `/feedback/{feedbackId}` | **creating TEACHER only** | `UpdateFeedbackRequest` → `marksAwarded` (req), `comments?` | `FeedbackResponse` |
| 29 | GET | `/feedback/{submissionId}` | owner student **or** classroom teacher | — | `FeedbackResponse` (**404 when none**) |
| 30 | GET | `/feedback/summary?classroomId=` | **owner TEACHER** | `classroomId` (UUID, query, req) | `GradingSummaryResponse` |

Errors: `409 This submission has already been graded; use update instead` ·
`400 Marks awarded must be 0 or greater` ·
`400 Marks awarded must not exceed the assignment's total marks` (exact format via `String.format`).
**AI never grades** — there is no AI grading path.

### 7.6 Study tasks — `StudyTaskController` (STUDENT only)

| # | Method | Path | Role | Request body / params | `data` |
|---|---|---|---|---|---|
| 31 | POST | `/study-tasks` | **STUDENT** | `CreateStudyTaskRequest` → `title` (req, ≤255), `description?`, `priority?` (`LOW`\|`MEDIUM`\|`HIGH`\|`URGENT`, def `MEDIUM`), `dueDate?`, `estimatedHours` (req, > 0), `assignmentId?` (UUID, must be enrolled) | `StudyTaskResponse` (201) |
| 32 | GET | `/study-tasks?status&priority&dueFrom&dueTo&sort&page&size` | **STUDENT** | filters optional; `dueFrom`/`dueTo` ISO date-time; `sort` = `field,asc\|desc` | `PageResponse<StudyTaskResponse>` |
| 33 | GET | `/study-tasks/upcoming?page&size` | **STUDENT** | | `PageResponse<StudyTaskResponse>` (future due, not COMPLETED/CANCELLED, dueDate asc) |
| 34 | GET | `/study-tasks/{id}` | **owner STUDENT** | — | `StudyTaskResponse` |
| 35 | PUT | `/study-tasks/{id}` | **owner STUDENT** | `UpdateStudyTaskRequest` → `title?`, `description?`, `priority?`, `dueDate?`, `estimatedHours?` (all optional) | `StudyTaskResponse` |
| 36 | PUT | `/study-tasks/{id}/status` | **owner STUDENT** | `UpdateStudyTaskStatusRequest` → `status` (req, enum) | `StudyTaskResponse` |
| 37 | DELETE | `/study-tasks/{id}` | **owner STUDENT** | — | `null` |

**Status transition matrix** (`StudyTaskService.ALLOWED_TRANSITIONS`, violation → **422**):

| From | Allowed to |
|---|---|
| `TODO` | `IN_PROGRESS`, `COMPLETED`, `CANCELLED` |
| `IN_PROGRESS` | `TODO`, `COMPLETED`, `CANCELLED` |
| `COMPLETED` | `IN_PROGRESS` (reopen) |
| `CANCELLED` | `TODO` (restore) |

Self-transition → 422. **Sortable fields (whitelist):** `dueDate`, `createdAt`,
`updatedAt`, `title`, `priority` — anything else → `400 Cannot sort by 'x' (allowed: …)`.

### 7.7 Dashboards — `DashboardController`

| # | Method | Path | Role | `data` |
|---|---|---|---|---|
| 38 | GET | `/dashboard/student` | **STUDENT** | `StudentDashboardResponse` |
| 39 | GET | `/dashboard/teacher` | **TEACHER** | `TeacherDashboardResponse` |

Wrong role → **403**; anonymous → **401**. No query params.

### 7.8 AI features — `AiController` (JWT required)

| # | Method | Path | Role | Request body | `data` |
|---|---|---|---|---|---|
| 40 | POST | `/ai/assignments/{id}/explain` | **enrolled STUDENT**, assignment `PUBLISHED` | — (no body) | `AssignmentExplanationResponse` |
| 41 | POST | `/ai/assignments/{id}/breakdown` | **enrolled STUDENT**, `PUBLISHED` | — | `AssignmentBreakdownResponse` (**suggestions only — nothing saved**) |
| 42 | POST | `/ai/assignments/{id}/breakdown/tasks` | **enrolled STUDENT** | `SaveBreakdownTasksRequest` → `suggestions[]` (**≥1**, each `{title, description?, suggestedPriority?, estimatedHours?, suggestedOrder?}`) | `StudyTaskResponse[]` (201) |
| 43 | POST | `/ai/study-plans/generate` | **STUDENT** with ≥1 pending task | `GenerateStudyPlanRequest` → `startDate` (req), `endDate` (req), `availableHoursPerDay` (req, > 0) — all `LocalDate`/`BigDecimal` | `StudyPlanResponse` (201, `DRAFT`) |
| 44 | POST | `/ai/study-plans/{id}/approve` | **owning STUDENT**, plan `DRAFT` | — | `StudyPlanResponse` → `APPROVED` |
| 45 | POST | `/ai/study-plans/{id}/revise` | **owning STUDENT**, plan `DRAFT` | `ReviseStudyPlanRequest` → `feedback` (req, non-blank) | `StudyPlanResponse` (new `DRAFT`; old → `ARCHIVED`) |
| 46 | GET | `/ai/study-plans/{id}` | **owning STUDENT** | — | `StudyPlanResponse` |
| 47 | GET | `/ai/study-plans` | **owning STUDENT** | — | `StudyPlanResponse[]` (caller's own only) |

AI errors: `422 No pending study tasks (TODO/IN_PROGRESS) to schedule` ·
`400 startDate must be before endDate` · `400 availableHoursPerDay must be greater than 0` ·
`403 AI study features require a student account` ·
`503` when `GEMINI_API_KEY` is unset · `429/502/504` upstream.

**AI calls are slow** (Gemini read timeout 30 s) → the frontend uses a **30 s
axios timeout** for `/ai/*` and 10 s for everything else.

---

## 8. Type reference (backend DTO → TypeScript)

### Response DTOs

| DTO | Fields |
|---|---|
| `UserResponse` | `id: uuid`, `name`, `email`, `role`, `createdAt`, `updatedAt` |
| `AuthResponse` | `token`, `tokenType`, `expiresIn: number (sec)`, `user: UserResponse` |
| `ClassroomResponse` | `id`, `teacherName`, `className`, `description?`, `joinCode`, `isActive: boolean`, `memberCount: number`, `createdAt` |
| `ClassMemberResponse` | `studentId`, `fullName`, `email`, `joinedAt`, `status: ACTIVE\|INACTIVE\|REMOVED` |
| `AssignmentResponse` | `id`, `classroomId`, `teacherName`, `title`, `description?`, `instructions?`, `totalMarks: number`, `dueDate`, `status`, `attachments: AttachmentResponse[]`, `createdAt`, `updatedAt` |
| `AssignmentSummaryResponse` | `id`, `classroomId`, `title`, `totalMarks`, `dueDate`, `status`, `createdAt` |
| `AttachmentResponse` | `id`, `fileName`, `fileUrl`, `contentType?`, `createdAt` |
| `SubmissionResponse` | `id`, `assignmentId`, `studentId`, `studentName`, `status`, `submittedAt`, `latestAttempt: SubmissionAttemptResponse \| null`, `attempts: number` |
| `SubmissionAttemptResponse` | `id`, `attemptNumber: number`, `textResponse?`, `fileUrl?`, `externalLink?`, `submittedAt` |
| `FeedbackResponse` | `id`, `submissionId`, `teacherName`, `marksAwarded: number`, `comments?`, `createdAt`, `updatedAt` |
| `GradingSummaryResponse` | `classroomId`, `totalSubmissions`, `graded`, `pending`, `averageMarks: number \| null` |
| `StudyTaskResponse` | `id`, `title`, `description?`, `priority`, `status`, `dueDate?`, `estimatedHours: number`, `assignmentTitle?`, `createdAt`, `updatedAt` |
| `StudyPlanResponse` | `id`, `startDate`, `endDate`, `availableHoursPerDay: number`, `status`, `items: StudyPlanItemResponse[]` |
| `StudyPlanItemResponse` | `taskId`, `taskTitle`, `scheduledDate`, `allocatedHours: number`, `aiReason?` |
| `StudentDashboardResponse` | `enrolledClassrooms`, `availablePublishedAssignments`, `submittedAssignments`, `pendingAssignments`, `overdueAssignments`, `upcomingDeadlines[]`, `recentGrades[]`, `recentFeedback[]`, `totalStudyTasks`, `completedTasks`, `pendingTasks`, `taskCompletionPercentage` |
| `TeacherDashboardResponse` | `totalClassrooms`, `totalEnrolledStudents`, `publishedAssignments`, `draftAssignments`, `totalSubmissions`, `pendingSubmissions`, `pendingGrading`, `recentAssignments[]`, `upcomingDeadlines[]`, `classroomProgress[]` |
| `AssignmentExplanationResponse` | `simpleExplanation`, `mainObjective`, `importantRequirements[]`, `expectedDeliverables[]`, `importantConstraints[]`, `suggestedApproach`, `potentiallyConfusingParts[]` |
| `AssignmentBreakdownResponse` | `suggestions: BreakdownTaskSuggestion[]` |
| `BreakdownTaskSuggestion` | `title`, `description?`, `suggestedPriority?`, `estimatedHours?`, `suggestedOrder?` |

Dashboard sub-DTOs:

| DTO | Fields |
|---|---|
| `DashboardDeadlineResponse` | `assignmentTitle`, `dueDate` |
| `DashboardGradeResponse` | `assignmentTitle`, `marksAwarded: number` |
| `DashboardFeedbackResponse` | `assignmentTitle`, `comments?` |
| `DashboardAssignmentInfo` | `id`, `title`, `status`, `dueDate`, `classroomName?` |
| `ClassroomProgressResponse` | `classroomId`, `className`, `enrolledStudents`, `totalSubmissions`, `gradedSubmissions` |

> **Note on numeric types:** the backend serialises `BigDecimal` marks/hours as
> JSON **numbers** (Jackson default), so `number` is the correct TS type.
> Timestamps are **local ISO-8601 without offset** (`2026-12-11T04:00:00`) and
> the server runs in **UTC**; dates in plans are `LocalDate` (`2026-12-11`).

### Enumerations

| Enum | Values |
|---|---|
| `Role` | `STUDENT`, `TEACHER` |
| `AssignmentStatus` | `DRAFT`, `PUBLISHED`, `ARCHIVED` |
| `SubmissionStatus` | `SUBMITTED`, `LATE`, `RESUBMISSION_REQUESTED`, `GRADED` |
| `StudyTaskStatus` | `TODO`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED` |
| `StudyTaskPriority` | `LOW`, `MEDIUM`, `HIGH`, `URGENT` |
| `StudyPlanStatus` | `DRAFT`, `APPROVED`, `ARCHIVED` |
| `ClassMemberStatus` | `ACTIVE`, `INACTIVE`, `REMOVED` |

---

## 9. Endpoint count / inventory check

| Area | Endpoints |
|---|---|
| Auth | 4 |
| Classrooms | 8 |
| Assignments | 8 |
| Submissions | 6 |
| Feedback | 4 |
| Study tasks | 7 |
| Dashboards | 2 |
| AI | 8 |
| **Total** | **47** |

---

## 10. Missing backend functionality (report)

Identified by reading the backend source — **not** implemented, so the frontend
must not depend on them:

1. **No attachment upload/management API.** `AssignmentResponse.attachments` and
   `AttachmentResponse` exist and are read from the DB, but there is **no**
   `POST/DELETE /assignments/{id}/attachments`. Attachments can never be created
   through the API. → Frontend renders the (always empty in practice) list only.
2. **No file upload.** Submissions and assignments take **URL strings**
   (`fileUrl`, `externalLink`) only; no multipart endpoint exists.
3. **No logout / token revocation.** JWTs are stateless; there is no
   `POST /auth/logout`, no blocklist, no refresh token. Expiry is purely
   time-based (`app.jwt.expiration`, default 24 h).
4. **No password change / reset / email verification.** `PUT /auth/profile`
   changes **name only** (explicitly documented in `UpdateProfileRequest`).
5. **No account deletion / role change.**
6. **`RESUBMISSION_REQUESTED` status is unreachable via API.** The enum value and
   a code path in `SubmissionService` exist, but **no endpoint** lets a teacher
   request a resubmission → the frontend should still colour it, but it will not
   occur in practice.
7. **No assignment-attachment or rich-text content**; `instructions`/`description`
   are plain text.
8. **No pagination on `GET /classrooms`, `GET /classrooms/{id}/members`,
   `GET /submissions/assignment/{id}`, `GET /ai/study-plans`** — these return
   plain arrays.
9. **No server-side search** for assignments/tasks (only status/priority/date
   filters on study tasks).
10. **No endpoint to list all students of a classroom without being the owner**,
    and **no per-student submission history across assignments**.
11. **No AI streaming** — explain/breakdown/generate are single blocking calls.
12. **No `GET /feedback` list for a student across submissions** (one at a time).
13. **Study plans cannot be deleted** (only `DRAFT → APPROVED/ARCHIVED`).
14. **No rate limiting / idempotency keys** on the client side.

---

## 11. Environment

| Var | Value | Purpose |
|---|---|---|
| `VITE_API_BASE_URL` | `http://localhost:8080/api/v1` | Axios base URL |

CORS: the backend only allows origin `FRONTEND_URL`
(default `http://localhost:5173`). If the frontend is served from another
origin, the backend must be restarted with `FRONTEND_URL` set to that origin —
otherwise preflight fails with 403.
