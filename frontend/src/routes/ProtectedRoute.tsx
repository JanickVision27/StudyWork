import type { ReactNode } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router-dom'
import Loader from '@/components/common/Loader'
import { useAuth } from '@/context/AuthContext'

/**
 * ProtectedRoute — gate for every authenticated screen.
 *
 * Behaviour
 * ---------
 * - `status === 'loading'` (restoring a persisted token) → full-page spinner,
 *   so the app never flashes the login screen for a valid session
 * - not authenticated → `<Navigate to="/login">`, preserving the attempted
 *   URL in `location.state.from` so login can send the user back
 * - authenticated → `children` (or `<Outlet>` when used as a layout route)
 *
 * Role checks are NOT done here — see `RoleBasedRoute`.
 */
export interface ProtectedRouteProps {
  children?: ReactNode
}

export default function ProtectedRoute({ children }: ProtectedRouteProps) {
  const { isAuthenticated, status } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return <Loader full label="Checking your session" />
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />
  }

  return <>{children ?? <Outlet />}</>
}
