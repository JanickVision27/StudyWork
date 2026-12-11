import { Route, Routes } from 'react-router-dom'
import AppShell from '@/components/layout/AppShell'
import Home from '@/pages/shared/Home'
import Login from '@/pages/auth/Login'
import Register from '@/pages/auth/Register'
import NotFound from '@/pages/shared/NotFound'
import StudentDashboard from '@/pages/student/StudentDashboard'
import TeacherDashboard from '@/pages/teacher/TeacherDashboard'
import ProtectedRoute from './ProtectedRoute'
import RoleBasedRoute from './RoleBasedRoute'

/**
 * Route table.
 *
 * Layers
 * ------
 * PUBLIC   `/`, `/login`, `/register` — no auth needed.
 * PROTECTED everything below is wrapped in `ProtectedRoute` (redirects to
 *            `/login` when there is no valid session).
 * ROLE     each branch is additionally wrapped in `RoleBasedRoute` so a
 *            student cannot open `/teacher/*` and a teacher cannot open
 *            `/student/*` (they are sent to their own dashboard instead).
 * LAYOUT   both branches render inside `AppShell` (brand + role nav + logout).
 * 404      `*` → `NotFound`.
 *
 * Post-login redirect target is `roleHomePath(role)` (`/student` or `/teacher`).
 * Later steps add pages as children of the two `RoleBasedRoute` branches and
 * register the matching entry in `NAV_ITEMS` (`components/layout/AppShell.tsx`).
 */
export default function AppRoutes() {
  return (
    <Routes>
      {/* ---------- Public ---------- */}
      <Route path="/" element={<Home />} />
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />

      {/* ---------- Protected ---------- */}
      <Route element={<ProtectedRoute />}>
        {/* Student area — /student/* */}
        <Route
          element={
            <RoleBasedRoute role="STUDENT">
              <AppShell />
            </RoleBasedRoute>
          }
        >
          <Route path="/student" element={<StudentDashboard />} />
        </Route>

        {/* Teacher area — /teacher/* */}
        <Route
          element={
            <RoleBasedRoute role="TEACHER">
              <AppShell />
            </RoleBasedRoute>
          }
        >
          <Route path="/teacher" element={<TeacherDashboard />} />
        </Route>
      </Route>

      {/* ---------- 404 ---------- */}
      <Route path="*" element={<NotFound />} />
    </Routes>
  )
}
