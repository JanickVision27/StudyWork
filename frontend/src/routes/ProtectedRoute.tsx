import type { ReactNode } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router-dom'
import Loader from '@/components/common/Loader'
import { useAuth } from '@/context/AuthContext'
import { approvalNavigationState } from '@/utils/approval'
import { loginPathFor } from '@/utils/authNavigation'

/**
 * ProtectedRoute — gate for every authenticated screen.
 *
 * Behaviour
 * ---------
 * - `status === 'loading'` (restoring a persisted token) → full-page spinner,
 *   so the app never flashes the login screen for a valid session
 * - not authenticated → the portal or dedicated admin login, preserving the
 *   attempted URL in `location.state.from` so login can send the user back
 * - authenticated → `children` (or `<Outlet>` when used as a layout route)
 *
 * Role checks are NOT done here — see `RoleBasedRoute`.
 */
export interface ProtectedRouteProps {
  children?: ReactNode
}

export default function ProtectedRoute({ children }: ProtectedRouteProps) {
  const { isAuthenticated, status, user } = useAuth()
  const location = useLocation()
  const approval = user ? approvalNavigationState(user) : null

  // Defense in depth for cached or unexpectedly returned unapproved DTOs.
  // AuthProvider clears the session during bootstrap; this guard ensures the
  // protected outlet is never rendered even for one render.
  if (approval) {
    return <Navigate to="/approval-pending" replace state={approval} />
  }

  if (status === 'loading') {
    return <Loader full label="Checking your session" />
  }

  if (!isAuthenticated) {
    return <Navigate to={loginPathFor(location.pathname)} replace state={{ from: location }} />
  }

  return <>{children ?? <Outlet />}</>
}
