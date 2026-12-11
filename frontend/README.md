# StudyWork — Frontend

React + Vite + TypeScript client for the **StudyWork** AI-powered student/teacher
assignment platform. It talks **only** to the real backend at
`http://localhost:8080/api/v1` — there is no mock data, no invented endpoint and
no placeholder screen anywhere in this package.

| Concern | Choice |
|---|---|
| Framework | React 19 + Vite 8 |
| Language | TypeScript (strict, `noUnusedLocals`, `erasableSyntaxOnly`) |
| Styling | Tailwind CSS v4 (`@tailwindcss/vite`, CSS-first `@theme`) |
| Routing | React Router v7 (data routers, `Routes`/`Route`) |
| Server state | TanStack Query v5 |
| Forms | React Hook Form + Zod (`@hookform/resolvers`) |
| HTTP | Axios — one instance, interceptors, `{success,data}` unwrapping |
| Icons / charts | Lucide React / Recharts |
| Tests | Vitest + React Testing Library + MSW (jsdom) |
| Lint | oxlint |

---

## 1. Requirements

| Tool | Version |
|---|---|
| **Node.js** | **≥ 20.19** (Vite 8 requirement). Verified on **v22.22.3** — Node 22 LTS recommended. |
| npm | ≥ 10 (verified on 10.9.8) |
| Backend | Spring Boot app listening on `http://localhost:8080` (see `../backend`) |

```bash
node -v    # must print v20.19+ or v22+
```

---

## 2. Installation

```bash
cd frontend
npm install
cp .env.example .env      # then edit if your backend is elsewhere
```

`.env` is git-ignored; `.env.example` is the committed template and contains
**no secrets** (only the public API base URL).

---

## 3. Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `VITE_API_BASE_URL` | `http://localhost:8080/api/v1` | Axios `baseURL`. |

Two ways to point at the backend:

* **Direct mode (default)** — an absolute origin. The browser calls the backend
  directly, so the backend must allow this frontend origin via its
  `FRONTEND_URL` variable (default `http://localhost:5173`), otherwise CORS
  blocks the response.
* **Proxy mode** — set `VITE_API_BASE_URL=/api/v1` to route every request
  through the Vite dev-server proxy declared in `vite.config.ts`
  (same-origin, no CORS headers needed).

`src/services/api.ts` falls back to `http://localhost:8080/api/v1` if the
variable is missing at runtime, so the app still boots with no `.env` at all.

---

## 4. Running

```bash
npm run dev        # → http://localhost:5173
```

| Script | What it does |
|---|---|
| `npm run dev` | Vite dev server on **http://localhost:5173** |
| `npm run build` | `tsc -b && vite build` → `dist/` |
| `npm run preview` | Serve the production build locally |
| `npm run lint` | oxlint (0 errors) |
| `npx vitest run` | Run the test suite once |
| `npm test` | Vitest in watch mode |

---

## 5. Backend connection

1. Start the backend (`:8080`) — **it must be running**; the frontend never
   falls back to mock data.
2. Start the frontend (`npm run dev`).
3. Open http://localhost:5173.

Smoke check in another terminal:

```bash
curl -s http://localhost:8080/api/v1/health     # or any public endpoint
```

If the backend is down the UI does not fake anything: every list shows the
error state ("Could not load …" + **Try again**) and every mutation shows a
toast with the transport message *Unable to connect to server*.

---

## 6. Authentication workflow

```
┌────────────┐  POST /auth/login   ┌──────────────┐
│ Login form ├────────────────────►│  JWT + user  │
└────────────┘                     └──────┬───────┘
                                          │ persisted in localStorage
                                          │ (sessionStorage when "Remember me"
                                          │  is unchecked)
                                          ▼
                              GET /auth/me re-validates the token
                                          │
                    ┌─────────────────────┴─────────────────────┐
                    │ status: loading → authenticated            │
                    │         401 → clearSession() + /login      │
                    └────────────────────────────────────────────┘
```

* **Storage key:** `studywork.session` = `{ token, expiresAt, user }`.
* **Bootstrap:** on mount `AuthProvider` reads the stored session, shows a
  spinner (`status: 'loading'`) and calls `GET /auth/me`. A 401 anywhere in the
  app fires the `studywork:unauthorized` event → session cleared → redirect to
  `/login` (unless already on an auth screen), remembering the attempted URL in
  `location.state.from`.
* **Header:** every request sends `Authorization: Bearer <token>`.
* **Guards:**
  * `ProtectedRoute` — unauthenticated → `/login`; restoring a session → spinner.
  * `RoleBasedRoute role="STUDENT"|"TEACHER"` — wrong role → **your own**
    dashboard (`/student` ↔ `/teacher`), so neither role can browse the other's
    screens.
* **Roles are only `STUDENT` and `TEACHER`.** Registration for a TEACHER also
  requires the backend's teacher invitation code.
* **Logout** is client-side (the backend is stateless-JWT with no revocation
  endpoint).

---

## 7. Routes

### Public

| Path | Page | Notes |
|---|---|---|
| `/` | `Home` | Landing page, links to login/register |
| `/login` | `Login` | RHF + Zod, "Remember me" |
| `/register` | `Register` | Name / email / password / role (+ invitation code for teachers) |
| `*` | `NotFound` | Catch-all |

### Student (`RoleBasedRoute role="STUDENT"`)

| Path | Page |
|---|---|
| `/student` | Student dashboard |
| `/student/classrooms` | My classrooms (+ join-by-code modal) |
| `/student/classrooms/:id` | Classroom detail |
| `/student/assignments` | Assignment list (search / classroom / status filters) |
| `/student/assignments/:id` | Assignment detail, AI panel, submit modal |
| `/student/tasks` | Study tasks CRUD |
| `/student/plans` | AI study planner |
| `/student/submissions` | My submissions (+ resubmit) |
| `/student/profile` | Profile |

### Teacher (`RoleBasedRoute role="TEACHER"`)

| Path | Page |
|---|---|
| `/teacher` | Teacher dashboard |
| `/teacher/classrooms` | Classrooms CRUD (+ create/edit modals) |
| `/teacher/classrooms/:id` | Classroom detail (members, join code, assignments) |
| `/teacher/assignments` | Manage assignments |
| `/teacher/assignments/new` | Create assignment (draft / publish) |
| `/teacher/assignments/:assignmentId/edit` | Edit assignment |
| `/teacher/assignments/:assignmentId/submissions` | Submissions for one assignment |
| `/teacher/submissions` | All submissions |
| `/teacher/grading` | Grading queue |
| `/teacher/grading/:submissionId` | Grade a submission (0…total marks + feedback) |
| `/teacher/profile` | Profile |

### Shared

| Path | Page |
|---|---|
| `/student/profile`, `/teacher/profile` | Profile (both roles) |

---

## 8. Folder structure

```
frontend/
├── .env.example            # committed env template (no secrets)
├── API_INTEGRATION.md      # every backend endpoint, DTO, error code, role rule
├── index.html
├── vite.config.ts          # Tailwind plugin, @/ alias, dev proxy → :8080
├── vitest.config.ts        # jsdom, globals, @/ alias, MSW setup file
└── src/
    ├── main.tsx            # providers: QueryClient → Router → Toast → Auth
    ├── index.css           # Tailwind v4 @theme tokens (primary/success/danger/…)
    ├── components/
    │   ├── common/         # Button, Input, Select, Textarea, Modal, Toast,
    │   │                   # ConfirmDialog, Badge, Skeleton, Loader, EmptyState,
    │   │                   # ErrorMessage, Card …
    │   ├── cards/          # AssignmentCard, ClassroomCard, StatCard, SubmissionCard …
    │   ├── layout/         # DashboardLayout, Sidebar, Header, MobileNavigation,
    │   │                   # navigation.ts (single source of nav truth)
    │   ├── classroom/      # JoinClassroomModal, EditClassroomModal …
    │   ├── assignment/     # SubmitAssignmentModal …
    │   └── ai/             # AiPanel (explain / breakdown)
    ├── pages/
    │   ├── auth/           # Login, Register
    │   ├── student/        # dashboard, classrooms, assignments, tasks, plans, submissions
    │   ├── teacher/        # dashboard, classrooms, assignments, submissions, grading
    │   └── shared/         # Home, NotFound, Profile
    ├── routes/             # AppRoutes, ProtectedRoute, RoleBasedRoute
    ├── services/           # api.ts + auth/classroom/assignment/submission/
    │                       # feedback/dashboard/ai/studyTask/studyPlan
    ├── context/            # AuthContext, LayoutContext
    ├── hooks/              # useDocumentTitle, usePageCrumbs, useGradingQueue …
    ├── types/              # DTOs mirroring the backend contracts
    ├── utils/              # dates, errors, cn()
    └── test/               # Vitest setup, MSW handlers, suites
```

Counts: **25** components, **22** pages, **10** services, **10** type modules,
**5** test files.

---

## 9. API integration overview

* Single Axios instance in `src/services/api.ts`.
* **Response envelope:** every endpoint returns
  `{ success, message, data, errors }`. A response interceptor unwraps `data`
  so services return the payload directly.
* **Errors** become `ApiError(message, status, errors)`; `getStatus()` returns
  `0` when there was no HTTP response at all (offline) — never compare it with
  `null`.
* **Timeouts:** 10 s normally, 30 s for AI endpoints.
* **Pagination:** `?page=&size=` → `PageResponse { content, totalPages, … }`.
* **Roles:** the backend answers 403 on cross-role calls; the client mirrors
  that with `RoleBasedRoute`.
* The full, authoritative catalogue (7.1–7.8), DTOs, status codes and the list
  of backend functionality that does not exist yet is in
  **[`API_INTEGRATION.md`](./API_INTEGRATION.md)**.

---

## 10. Testing

```bash
npx vitest run        # one shot
npm test              # watch mode
```

* **Stack:** Vitest (jsdom) + `@testing-library/react` + `user-event` + MSW.
* **Harness:** `src/test/setup.ts` starts MSW before every file and installs
  browser stubs (`matchMedia`, `scrollIntoView`, `clipboard`); Axios is pointed
  at its `fetch` adapter because jsdom's `XMLHttpRequest` cannot be patched, so
  MSW's XHR interceptor never fires.
* **Helpers:** `src/test/utils.tsx` → `renderWithProviders(ui, {route, user})`
  and `renderApp(route, {user})` build the same provider stack as the app.
* **Fixtures:** `src/test/mocks/handlers.ts` holds the default handlers
  (auth, classrooms, assignments, submissions, feedback, study tasks,
  dashboards, AI) plus `ok()`/`fail()` envelope builders. Tests override
  individual routes with `server.use(...)`.
* **Suites:** `auth` (validation + route guards), `student` (assignment
  list/details, task CRUD, join code), `teacher` (create-assignment, grading,
  classroom forms), `general` (loading/empty/error states + sidebar
  navigation), `harness` (stack smoke test).

Latest run: **28 passed / 0 failed (5 files)**.

---

## 11. Troubleshooting

| Symptom | Fix |
|---|---|
| `Unable to connect to server` toast / "Could not load …" | Backend is not on `:8080`. Start it, then press **Try again**. |
| Blank page + CORS error in the console | Direct mode needs the backend's `FRONTEND_URL=http://localhost:5173`, or switch to proxy mode (`VITE_API_BASE_URL=/api/v1`). |
| Stuck on "Checking your session" | Bad/stale token — clear localStorage (`studywork.session`) and log in again. |
| Redirected to your own dashboard when opening the other role's URL | Expected: `RoleBasedRoute` keeps roles apart. |
| `Cannot find module '@/…'` | The `@/` → `src/` alias lives in `vite.config.ts`, `tsconfig.app.json` and `vitest.config.ts`; restart the dev server / re-run `tsc -b`. |
| Tests fail with "Unable to find label" right after `renderApp` | Screens are lazy chunks — use `findBy*` (async) instead of `getBy*`. |
| `npx tsc --noEmit` reports nothing | The root `tsconfig.json` is a solution file (`"files": []` + references). Use **`npx tsc -b`** (or `npm run build`) for a real type check. |
| Port 5173 already in use | `npm run dev -- --port 5174`, or free the port. |
