/* oxlint-disable react/only-export-components -- test helpers are not components */
import type { ReactElement, ReactNode } from 'react'
import { render, type RenderOptions, type RenderResult } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router-dom'
import { ToastProvider } from '@/components/common/Toast'
import { AuthProvider } from '@/context/AuthContext'
import AppRoutes from '@/routes/AppRoutes'
import { SESSION_STORAGE_KEY, type StoredSession } from '@/services/api'
import { BASE, assignment, classroom, fail, ok, paged, task } from './mocks/handlers'
import type { UserResponse } from '@/types/auth'

/** Build a persisted session the way `AuthService` writes it. */
export function makeSession(user: UserResponse, ttlMinutes = 60): StoredSession {
  return {
    token: 'test-jwt',
    expiresAt: Date.now() + ttlMinutes * 60_000,
    user,
  }
}

/** Persist a session so `ProtectedRoute` / `RoleBasedRoute` see a login. */
export function seedSession(user: UserResponse): StoredSession {
  const session = makeSession(user)
  window.localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(session))
  return session
}

export interface ProviderOptions extends Omit<RenderOptions, 'wrapper'> {
  /** Initial history entry for `MemoryRouter`. */
  route?: string
  /** Optional location state for the initial history entry. */
  routeState?: unknown
  /** When set, a valid session for this user is persisted first. */
  user?: UserResponse | null
}

/**
 * Render any element inside the same provider stack the app uses
 * (QueryClient → MemoryRouter → Toast → Auth), minus `BrowserRouter`
 * which tests replace with `MemoryRouter`.
 */
export function renderWithProviders(
  ui: ReactElement,
  { route = '/', routeState, user = null, ...options }: ProviderOptions = {},
): RenderResult {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false, staleTime: 0, refetchOnWindowFocus: false },
      mutations: { retry: false },
    },
  })

  if (user) seedSession(user)

  function Wrapper({ children }: { children: ReactNode }) {
    return (
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={[
          routeState === undefined ? route : { pathname: route, state: routeState },
        ]}>
          <ToastProvider>
            <AuthProvider>{children}</AuthProvider>
          </ToastProvider>
        </MemoryRouter>
      </QueryClientProvider>
    )
  }

  return render(ui, { wrapper: Wrapper, ...options })
}

/** Render the real route table at `route` — used for redirect tests. */
export function renderApp(
  route: string,
  options: ProviderOptions = {},
): RenderResult {
  return renderWithProviders(<AppRoutes />, { route, ...options })
}

/** Re-exported fixtures so suites only need one import. */
export { BASE, assignment, classroom, fail, ok, paged, task }
