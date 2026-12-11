# StudyWork — Frontend

React + Vite + TypeScript client for the StudyWork assignment platform.
It talks **only** to the real backend at `http://localhost:8080/api/v1` —
there is no mock data anywhere in this package.

| Concern | Choice |
|---|---|
| Framework | React 19 + Vite 8 |
| Language | TypeScript (strict) |
| Styling | Tailwind CSS v4 (`@tailwindcss/vite`, CSS-first `@theme`) |
| Routing | React Router v7 |
| Server state | TanStack Query v5 |
| Forms | React Hook Form + Zod (`@hookform/resolvers`) |
| HTTP | Axios (single instance, interceptors) |
| Icons / charts | Lucide React / Recharts |

## Quick start

```bash
cd frontend
npm install
cp .env.example .env     # VITE_API_BASE_URL=http://localhost:8080/api/v1
npm run dev              # http://localhost:5173
```

The backend must already be running on `:8080`. It allows the frontend origin
via its `FRONTEND_URL` variable (default `http://localhost:5173`).

### Environment

| Variable | Default | Purpose |
|---|---|---|
| `VITE_API_BASE_URL` | `http://localhost:8080/api/v1` | Axios base URL. Set it to `/api/v1` to route through the Vite dev-server proxy defined in `vite.config.ts` (same-origin, no CORS). |

## Documentation

- **[`API_INTEGRATION.md`](./API_INTEGRATION.md) — every backend endpoint,
  DTO, error code, pagination shape, role rule and AI contract, plus the list
  of backend functionality that does not exist yet.** Produced by reading the
  backend source; nothing is invented.

## Layout

```text
src/
├── components/
│   ├── common/     Button, Input, Select, Textarea, Modal, ConfirmDialog,
│   │               Loader, Skeleton, EmptyState, ErrorMessage, Badge,
│   │               Card, Toast
│   ├── cards/      AssignmentCard, ClassroomCard, StudyTaskCard,
│   │               StatCard, SubmissionCard
│   ├── layout/     DashboardLayout, Sidebar, Header, MobileNavigation,
│   │               navigation (single source of truth for nav + crumbs)
│   ├── ai/         AiPanel (explain / breakdown tabs)
│   ├── assignment/ SubmitAssignmentModal
│   └── classroom/  JoinClassroomModal
├── context/        AuthContext (session, role, login/register/logout),
│                   LayoutContext (drawer state, page breadcrumbs)
├── hooks/          useDocumentTitle, useGradingQueue, shared React hooks
├── pages/
│   ├── auth/       Login, Register
│   ├── student/    dashboard, classrooms + detail, assignments + detail,
│   │               study tasks, AI study planner, my submissions
│   ├── teacher/    dashboard, classrooms + detail, assignment manager,
│   │               create/edit assignment, assignment submissions,
│   │               grading queue, grade submission, submissions list
│   └── shared/     Home (landing), NotFound (404), Profile (both roles)
├── routes/         AppRoutes, ProtectedRoute, RoleBasedRoute
├── services/       api.ts (Axios + interceptors) and one module per resource
├── types/          request/response DTOs mirroring the backend
└── utils/          cn, dates, errors helpers
```

## Scripts

| Command | What it does |
|---|---|
| `npm run dev` | Vite dev server on `:5173` |
| `npm run build` | `tsc -b` type-check + production bundle |
| `npm run lint` | Oxlint |
| `npm run preview` | Serve the production build |

## Auth model

- JWT stored under `studywork.session` as `{ token, expiresAt, user }`;
  `localStorage` when "Remember me" is ticked, otherwise `sessionStorage`.
- The Axios request interceptor adds `Authorization: Bearer <token>`.
- Any `401` (outside login/register) clears the session and redirects to
  `/login` with a "Session expired, please log in again" notice.
- `ProtectedRoute` gates every authenticated screen; `RoleBasedRoute` keeps
  students out of `/teacher/*` and teachers out of `/student/*`.
