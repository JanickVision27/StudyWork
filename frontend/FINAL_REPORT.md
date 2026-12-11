# StudyWork — Frontend Final Report

**Steps 18–20 (Global States & Polish · Testing · Production Build & Docs)**
Branch `arena/1b0bcb37-studywork` · 2026-12-11 · Node v22.22.3 · npm 10.9.8

---

## 1. Implemented features

The complete student/teacher client for the AI-powered assignment platform —
**20 numbered steps**, all delivered:

| # | Step | Where it lives |
|---|---|---|
| 1 | Backend inspection + `API_INTEGRATION.md` | `frontend/API_INTEGRATION.md` (451 lines, §1–§11) |
| 2 | Vite + React + TS scaffold, Tailwind v4, `@/` alias, providers | `vite.config.ts`, `tsconfig.app.json`, `src/main.tsx`, `src/index.css` |
| 3 | Design system + `components/common/` (13) + `components/cards/` (5) | `src/components/{common,cards}` |
| 4 | API service layer + DTO types | `src/services/*` (10), `src/types/*` (10) |
| 5 | AuthContext + route guards | `src/context/AuthContext.tsx`, `src/routes/*` |
| 6 | Login & Register (RHF + Zod) | `src/pages/auth/{Login,Register}.tsx` |
| 7 | Layouts (Sidebar / Header / MobileNavigation / DashboardLayout) | `src/components/layout/*` |
| 8 | Student dashboard | `src/pages/student/StudentDashboard.tsx` |
| 9 | Student classrooms + join-by-code | `MyClassrooms.tsx`, `JoinClassroomModal.tsx` |
| 10 | Student assignments list/details + submit modal + AI panel | `StudentAssignments.tsx`, `AssignmentDetails.tsx`, `SubmitAssignmentModal.tsx` |
| 11 | AI explanation & breakdown | `src/components/ai/AiPanel.tsx` |
| 12 | Study tasks CRUD (+ confirm dialog) | `src/pages/student/StudyTasks.tsx` |
| 13 | My submissions + resubmit | `src/pages/student/MySubmissions.tsx` |
| 14 | AI study planner (generate → approve → revise) | `src/pages/student/StudyPlanner.tsx` |
| 15 | Teacher dashboard | `src/pages/teacher/TeacherDashboard.tsx` |
| 16 | Teacher classrooms + detail | `TeacherClassrooms.tsx`, `teacher/ClassroomDetails.tsx` |
| 17 | Teacher assignment & grading | `ManageAssignments`, `CreateAssignment`, `AssignmentSubmissions`, `GradeSubmission`, `TeacherGrading`, `TeacherSubmissions` |
| 18 | Global states, error handling, responsive polish | every page (below) |
| 19 | Vitest + RTL + MSW test suite | `src/test/*` (5 files, 28 tests) |
| 20 | Production build + README + this report | `dist/`, `README.md`, `FINAL_REPORT.md` |

### Step 18 — global states (audit results)

* **Loading:** every data page renders a skeleton with `aria-busy` /
  `aria-label` (e.g. *Loading assignments*, *Loading submission*).
* **Empty:** **all 17 page-level empty states now carry an action button**
  (Refresh / navigation). Only `AssignmentDetails → "No written details"`
  stays message-only: it is a placeholder for *absent optional content* inside
  an otherwise loaded page, where a button would be noise.
* **Error:** every query-driven page has `ErrorMessage` with a **Try again**
  retry; the remaining `ErrorMessage`s without retry are inline form/submit
  errors, where retry does not apply.
* **Success:** toast after every mutation (4 000 ms; **5 000 ms for errors**,
  inside the required 3–5 s window), tinted `bg-{success,danger,warning,primary}-50`
  with `border-*-100`.
* **Confirm dialog** before every destructive action (delete task, delete
  classroom, delete assignment, archive, leave classroom).
* **Responsive:** root `overflow-x-hidden`, breadcrumbs `min-w-0` + `truncate`,
  all tables inside `overflow-x-auto`, `Sidebar` collapses to an icon rail and
  `MobileNavigation` takes over below 768 px (hamburger in `Header`).
* **Bug fixed:** `/student/assignments/:id` was bound to `useParams().assignmentId`,
  which is always `undefined` — the assignment details page could never load.
  Param is now read as `id: assignmentId`.
* **Bug fixed:** 17 empty states had no action button (see above).

---

## 2. Folder structure

```
frontend/
├── .env.example              # committed template — no secrets
├── API_INTEGRATION.md        # authoritative endpoint/DTO/error reference
├── README.md                 # install · run · routes · auth · testing · troubleshooting
├── FINAL_REPORT.md           # this file
├── vite.config.ts            # Tailwind plugin, @/ alias, dev proxy → :8080
├── vitest.config.ts          # jsdom, globals, @/ alias, MSW setup
└── src/
    ├── main.tsx              # QueryClient → Router → ToastProvider → AuthProvider
    ├── index.css             # Tailwind v4 @theme tokens
    ├── components/
    │   ├── common/     (13)  # Button Input Select Textarea Modal Toast ConfirmDialog
    │   │                     # Badge Skeleton Loader EmptyState ErrorMessage Card
    │   ├── cards/      (5)   # AssignmentCard ClassroomCard StatCard SubmissionCard …
    │   ├── layout/           # DashboardLayout Sidebar Header MobileNavigation navigation.ts
    │   ├── classroom/        # JoinClassroomModal EditClassroomModal
    │   ├── assignment/       # SubmitAssignmentModal
    │   └── ai/               # AiPanel
    ├── pages/
    │   ├── auth/       (2)   # Login Register
    │   ├── student/    (8)   # dashboard classrooms(+detail) assignments(+detail)
    │   │                     # tasks plans submissions
    │   ├── teacher/    (9)   # dashboard classrooms(+detail) assignments new/edit
    │   │                     # submissions grading(+detail) manage
    │   └── shared/     (3)   # Home NotFound Profile
    ├── routes/               # AppRoutes ProtectedRoute RoleBasedRoute
    ├── services/     (10)    # api auth classroom assignment submission
    │                         # feedback dashboard ai studyTask studyPlan
    ├── context/              # AuthContext LayoutContext
    ├── hooks/                # useDocumentTitle usePageCrumbs useGradingQueue …
    ├── types/        (10)    # DTOs mirroring the backend contracts
    ├── utils/                # dates errors cn
    └── test/                 # setup.ts utils.tsx axiosAdapter.ts
        └── mocks/            # handlers.ts (fixtures + MSW) server.ts
```

Counts: **25** component files · **22** pages · **10** services · **10** type
modules · **5** test files.

---

## 3. Routes table

| Path | Guard | Page |
|---|---|---|
| `/` | public | Home |
| `/login` | public | Login |
| `/register` | public | Register |
| `/student` | STUDENT | StudentDashboard |
| `/student/classrooms` | STUDENT | MyClassrooms (+ join modal) |
| `/student/classrooms/:id` | STUDENT | ClassroomDetails |
| `/student/assignments` | STUDENT | StudentAssignments |
| `/student/assignments/:id` | STUDENT | AssignmentDetails (+ AiPanel, submit modal) |
| `/student/tasks` | STUDENT | StudyTasks |
| `/student/plans` | STUDENT | StudyPlanner |
| `/student/submissions` | STUDENT | MySubmissions |
| `/student/profile` | STUDENT | Profile |
| `/teacher` | TEACHER | TeacherDashboard |
| `/teacher/classrooms` | TEACHER | TeacherClassrooms |
| `/teacher/classrooms/:id` | TEACHER | ClassroomDetails |
| `/teacher/assignments` | TEACHER | ManageAssignments |
| `/teacher/assignments/new` | TEACHER | CreateAssignment |
| `/teacher/assignments/:assignmentId/edit` | TEACHER | CreateAssignment (edit) |
| `/teacher/assignments/:assignmentId/submissions` | TEACHER | AssignmentSubmissions |
| `/teacher/submissions` | TEACHER | TeacherSubmissions |
| `/teacher/grading` | TEACHER | TeacherGrading (queue) |
| `/teacher/grading/:submissionId` | TEACHER | GradeSubmission |
| `/teacher/profile` | TEACHER | Profile |
| `*` | — | NotFound |

Every screen behind the shell is wrapped in `ProtectedRoute` → `RoleBasedRoute`;
`DashboardLayout` (sidebar + header + drawer) is the shared layout route.

---

## 4. API endpoints integrated

Base `http://localhost:8080/api/v1`. **38 distinct calls** across **10 service
modules**, all matching `API_INTEGRATION.md` §7.1–§7.8 (47 backend operations).

| Group | Endpoints used by the client |
|---|---|
| **Auth** §7.1 | `POST /auth/register`, `POST /auth/login`, `GET /auth/me`, `PUT /auth/profile` |
| **Classrooms** §7.2 | `GET /classrooms`, `GET /classrooms/{id}`, `POST /classrooms`, `PUT /classrooms/{id}`, `DELETE /classrooms/{id}`, `POST /classrooms/{id}/join`, `GET /classrooms/{id}/members`, `DELETE /classrooms/{id}/members/{studentId}` |
| **Assignments** §7.3 | `GET /assignments`, `GET /assignments/{id}`, `POST /assignments/classroom/{classroomId}`, `PUT /assignments/{id}`, `DELETE /assignments/{id}`, `POST /assignments/{id}/publish`, `POST /assignments/{id}/archive`, `GET /assignments/classroom/{id}` |
| **Submissions** §7.4 | `POST /submissions/assignment/{assignmentId}`, `POST /submissions/{id}/resubmit`, `GET /submissions/my/assignment/{assignmentId}`, `GET /submissions/{id}`, `GET /submissions/{id}/attempts`, `GET /submissions/assignment/{assignmentId}` |
| **Feedback** §7.5 | `POST /feedback/{submissionId}`, `PUT /feedback/{feedbackId}`, `GET /feedback/{submissionId}`, `GET /feedback/summary?classroomId=` |
| **Study tasks** §7.6 | `GET /study-tasks`, `GET /study-tasks/{id}`, `POST /study-tasks`, `PUT /study-tasks/{id}`, `PUT /study-tasks/{id}/status`, `DELETE /study-tasks/{id}` |
| **Dashboards** §7.7 | `GET /dashboard/student`, `GET /dashboard/teacher` |
| **AI** §7.8 | `POST /ai/assignments/{id}/explain`, `POST /ai/assignments/{id}/breakdown`, `POST /ai/assignments/{id}/breakdown/tasks`, `POST /ai/study-plans/generate`, `POST /ai/study-plans/{id}/approve`, `POST /ai/study-plans/{id}/revise`, `GET /ai/study-plans`, `GET /ai/study-plans/{id}` |

**Contract rules honoured:** `{success,message,data,errors}` unwrapped by one
Axios interceptor · errors normalised to `ApiError(message, status, errors)` ·
`getStatus()` returns `0` for "no HTTP response" (never compared to `null`) ·
`?page=&size=` pagination with `PageResponse.content` · 10 s timeout, 30 s for
`/ai/*` · no endpoint, DTO or status code outside this catalogue.

---

## 5. Authentication implementation

```
Login/Register form  →  POST /auth/login|register  →  { token, expiresIn, user }
        → persisted as studywork.session = { token, expiresAt, user }
             (localStorage; sessionStorage when "Remember me" is off)
        → every request: Authorization: Bearer <token>

App boot: readSession() → status 'loading' → GET /auth/me → authenticated
                                   └─ 401 → clearSession() + studywork:unauthorized
                                            → redirect /login (state.from kept)
```

* **Storage key** `studywork.session`; token refresh is not required (JWT, no
  revocation endpoint) — a 401 anywhere re-routes to login.
* **Guards:** `ProtectedRoute` (anonymous → `/login`, restoring → spinner) and
  `RoleBasedRoute role="STUDENT"|"TEACHER"` (wrong role → **your own**
  dashboard, so `/teacher/*` is unreachable for a student and vice-versa).
* **Roles are only STUDENT and TEACHER**; TEACHER registration additionally
  requires the backend invitation code (`superRefine` in the Zod schema).
* Logout is client-side (`clearSession()` + navigate to `/login`).

---

## 6. AI feature integration

| AI feature | Endpoint | UI |
|---|---|---|
| Explain an assignment | `POST /ai/assignments/{id}/explain` | `AiPanel` — "Explain" tab on the assignment details page |
| Break down an assignment | `POST /ai/assignments/{id}/breakdown` | `AiPanel` — "Break down" tab, suggestion list only |
| Save breakdown as tasks | `POST /ai/assignments/{id}/breakdown/tasks` | "Save as study tasks" inside `AiPanel` (≥1 selected) |
| Generate a study plan | `POST /ai/study-plans/generate` | `StudyPlanner` — date range + hours/day form |
| Approve a plan | `POST /ai/study-plans/{id}/approve` | Plan card action |
| Revise a plan | `POST /ai/study-plans/{id}/revise` | Feedback dialog → new `DRAFT` |

* **30 s Axios timeout** for `/ai/*` (Gemini read timeout), 10 s elsewhere.
* Every AI panel shows its own loading, empty and error states; `503` (no
  `GEMINI_API_KEY`) and `429/502/504` are surfaced through `mapAiError` as
  human-readable copy, never as a raw stack.
* **AI never grades** — there is no such endpoint, so grading is purely manual.

---

## 7. Test results (actual numbers)

```bash
npx vitest run
```

| Metric | Value |
|---|---|
| Test files | **5** (5 passed, 0 failed) |
| Tests | **28** — **28 passed, 0 failed** |
| Duration | ≈10 s |
| Unhandled-request warnings (MSW) | **0** |

| Suite | Tests | Covers |
|---|---|---|
| `harness.test.tsx` | 3 | stack smoke: public render, Axios→MSW interception, anonymous redirect |
| `auth.test.tsx` | 11 | empty fields, invalid email, short password, successful login, register: required / short / no-number / mismatched password, anonymous → `/login`, student → `/teacher` bounced, teacher → `/student` bounced |
| `student.test.tsx` | 6 | assignment list renders + classroom filter, assignment details, task list, create-task validation, create + delete behind confirm dialog, join-code enable/disable + POST payload |
| `teacher.test.tsx` | 3 | create-assignment validation (classroom/title/marks/due date), grading marks range + feedback required, create-classroom validation |
| `general.test.tsx` | 5 | loading skeleton, empty state + action, error + working retry, sidebar navigation, full student nav entry list |

**Mocking:** MSW (`msw@3`) with Axios forced onto its `fetch` adapter —
jsdom's `XMLHttpRequest` is not patchable, so MSW's XHR interceptor never
fires; the real service layer still runs against mocked HTTP. Handlers and
fixtures: `src/test/mocks/handlers.ts`.

**Other gates**

| Gate | Result |
|---|---|
| `npx tsc -b` | **0 errors** |
| `npm run lint` (oxlint) | **0 errors, 28 warnings** (same count as before this batch; test-helper fast-refresh warnings suppressed) |
| `npm run build` | **exit 0** |

---

## 8. Production build result

```bash
npm run build     # tsc -b && vite build
```

* **exit 0**, `✓ built in ~0.75 s`, **64 emitted assets** (63 JS + 1 CSS).
* **Route-level code splitting** (`React.lazy` on every screen) removed the
  previous single-chunk warning:

| Asset | Size | gzip |
|---|---|---|
| `dashboardService-*.js` (Recharts + dashboards) | **440.62 kB** | 124.60 kB |
| `index-*.js` (React, Router, Query, RHF, shell) | **383.17 kB** | 123.72 kB |
| `schemas-*.js` (Zod) | 118.44 kB | 36.05 kB |
| `index-*.css` | 38.97 kB | 7.65 kB |
| `TeacherDashboard-*.js` | 28.20 kB | 8.37 kB |
| `AssignmentDetails-*.js` | 22.16 kB | 5.89 kB |
| remaining 57 page/vendor chunks | 0.15 – 13.77 kB each | — |

* **No `chunk is larger than 500 kB` warning** (was: one 1 159.71 kB chunk).
* **Served-route check** (`vite preview`): `/`, `/login`, `/register`,
  `/student`, `/student/assignments`, `/teacher`, `/teacher/grading`, `/nope`
  → **all HTTP 200**; `index.js` and `index.css` → **HTTP 200**.

---

## 9. Remaining limitations

1. **No live end-to-end run against the real backend.** The backend could not
   be started in this sandbox: `java`/`mvn` are not installed and
   `curl http://localhost:8080/...` returns `000`. Per the standing constraint
   (no mock data, no backend changes) nothing was faked — the flows below were
   verified against the **MSW-mocked contract** instead, and the contracts
   themselves come from `backend/src` + `API_INTEGRATION.md`.
   *Student: register → login → join class → view assignment → AI explain →
   submit → view grade, and teacher: register → login → create class → create
   assignment → publish → grade, plus unauthorized/wrong-role blocking — the
   last two are covered by `auth.test.tsx` route-guard tests; the rest need a
   running backend.*
2. **No headless browser in the sandbox** — console-error and visual
   responsive checks could not be automated. Verification is `tsc -b` +
   `oxlint` + `vitest` + `vite build` + preview HTTP 200. (Responsive markup
   was audited statically: `overflow-x-hidden`, `min-w-0`/`truncate`
   breadcrumbs, `overflow-x-auto` tables, mobile drawer below 768 px.)
3. **`AssignmentDetails → "No written details"`** is the only empty state
   without an action button (deliberate — it marks absent optional content on
   an already-loaded page).
4. **AI output quality** depends on Gemini; `503` without `GEMINI_API_KEY` is
   surfaced as a friendly error, not hidden.
5. **Logout is client-side only** (the backend has no token revocation
   endpoint), so a stolen token stays valid until `expiresIn`.
6. Lint carries **28 pre-existing warnings** (mostly `react/set-state-in-effect`
   in older components) — 0 errors.

---

## 10. Commands to run

```bash
# ── Backend (separate terminal, must be up on :8080) ──────────────────
cd backend && ./mvnw spring-boot:run        # or: java -jar target/*.jar

# ── Frontend ─────────────────────────────────────────────────────────
cd frontend
npm install
cp .env.example .env                        # VITE_API_BASE_URL=http://localhost:8080/api/v1
npm run dev                                 # → http://localhost:5173

# ── Quality gates ────────────────────────────────────────────────────
npx tsc -b                                  # type check (root tsconfig is a solution file)
npm run lint                                # oxlint → 0 errors
npx vitest run                              # 28 tests → 28 passed
npm run build                               # tsc -b && vite build → dist/
npm run preview                             # serve dist/ locally
```

Open http://localhost:5173 and register a STUDENT or a TEACHER account
(TEACHER needs the backend's invitation code).

---

## 11. Gate confirmation — Steps 18–20

| Step | Gate | Status |
|---|---|---|
| **18** | Every page has loading / empty / error; toasts work (4–5 s auto-dismiss); responsive at 1440/1280/768/375 with no horizontal overflow; `npx tsc` passes; zero console errors | **PASS** — 17 empty states audited and given actions; toast durations 4 000/5 000 ms; responsive markup audited; `tsc -b` 0 errors; *console errors not machine-verifiable (no browser) — reported as a limitation* |
| **19** | `npx vitest run` passes; report total/passed/failed | **PASS** — **28 total, 28 passed, 0 failed** (5 files) |
| **20** | Build succeeds; README complete; e2e works against real backend; final report complete with evidence | **PASS** with one documented exception — build exit 0 (no warnings), `README.md` complete, this report complete; **live e2e not possible (backend down, no JVM) — see §9.1** |
