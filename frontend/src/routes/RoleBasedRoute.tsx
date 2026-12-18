import type { ReactNode } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router-dom'
import Loader from '@/components/common/Loader'
import { useAuth } from '@/context/AuthContext'
import type { Role } from '@/types/common'

/**
 * RoleBasedRoute — keeps each role inside its own area of the app.
 *
 * Rules
 * -----
 * - still restoring the session → spinner
 * - not authenticated            → `/login`, or `/admin/login` for ADMIN
 *   (remembering the attempted URL)
 * - wrong role                   → the caller's **own** dashboard
 *     student hitting `/teacher/*` → `/student`
 *     teacher hitting `/student/*` → `/teacher`
 *   (the backend would answer 403 for these calls anyway — this is the
 *   client-side counterpart that keeps the UI out of dead ends)
 *
 * Usage: `<Route element={<RoleBasedRoute role="TEACHER" />}>…`
 */
export interface RoleBasedRouteProps {
  /** Role required to view this branch of the route tree. */
  role: Role
  children?: ReactNode
}

/** Canonical dashboard path for a role (post-login redirect target). */
export function roleHomePath(role: Role | null | undefined): string {
  if (role === 'ADMIN') return '/admin'
  return role === 'TEACHER' ? '/teacher' : '/student'
}

export default function RoleBasedRoute({ role, children }: RoleBasedRouteProps) {
  const { isAuthenticated, role: currentRole, status } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return <Loader full label="Checking your session" />
  }

  if (!isAuthenticated) {
    const loginPath = role === 'ADMIN' ? '/admin/login' : '/login'
    return <Navigate to={loginPath} replace state={{ from: location }} />
  }

  if (currentRole !== role) {
    return <Navigate to={roleHomePath(currentRole)} replace />
  }

  return <>{children ?? <Outlet />}</>
}
