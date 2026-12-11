import { Compass, Home } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import Button from '@/components/common/Button'
import { roleHomePath } from '@/routes/RoleBasedRoute'
import { useAuth } from '@/context/AuthContext'
import useDocumentTitle from '@/hooks/useDocumentTitle'

/**
 * 404 — route not found (see `routes/AppRoutes.tsx`).
 * Offers a way back to the app root or, when signed in, to the caller's
 * own dashboard.
 */
export default function NotFound() {
  useDocumentTitle('Page not found')
  const navigate = useNavigate()
  const { isAuthenticated, role } = useAuth()

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-surface px-4 py-16 text-center">
      <span className="flex h-16 w-16 items-center justify-center rounded-2xl bg-primary-50 text-primary-600">
        <Compass className="h-8 w-8" aria-hidden="true" />
      </span>

      <p className="mt-6 text-sm font-semibold uppercase tracking-wider text-primary-600">
        Error 404
      </p>
      <h1 className="mt-2 text-3xl font-bold tracking-tight text-slate-900">
        Page not found
      </h1>
      <p className="mt-3 max-w-md text-sm leading-6 text-slate-500">
        The page you are looking for does not exist, was moved, or you do not
        have access to it.
      </p>

      <div className="mt-8 flex flex-wrap items-center justify-center gap-3">
        <Button
          variant="primary"
          leftIcon={<Home className="h-4 w-4" aria-hidden="true" />}
          onClick={() => navigate(isAuthenticated ? roleHomePath(role) : '/')}
        >
          {isAuthenticated ? 'Go to dashboard' : 'Go home'}
        </Button>
        <Link
          to="/"
          className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 shadow-sm hover:bg-slate-50"
        >
          Landing page
        </Link>
      </div>
    </div>
  )
}
