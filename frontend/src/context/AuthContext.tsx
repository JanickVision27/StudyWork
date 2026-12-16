import { useQueryClient } from '@tanstack/react-query'
import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  UNAUTHORIZED_EVENT,
  clearSession,
  readSession,
} from '@/services/api'
import { authService } from '@/services/authService'
import type { AuthOptions } from '@/services/authService'
import type {
  LoginRequest,
  RegisterRequest,
  RegistrationResponse,
  UpdateProfileRequest,
  UserResponse,
} from '@/types/auth'
import type { Role } from '@/types/common'

/**
 * Authentication state for the whole app.
 *
 * Storage strategy (documented)
 * -----------------------------
 * The JWT lives in `localStorage` under `studywork.session` as
 * `{ token, expiresAt, user }` (see `services/api.ts`).
 *  - `expiresAt` is derived from the backend's `expiresIn` (**seconds**) and
 *    an expired entry is treated as absent on read.
 *  - The token is cleared on logout and on **any 401** — the Axios response
 *    interceptor clears storage and dispatches `studywork:unauthorized`,
 *    which this context turns into a redirect + "Session expired" notice.
 *  - Assumption (documented): `localStorage` is acceptable for a JWT here
 *    (no refresh token, 24 h lifetime, backend has no revocation endpoint).
 *    `sessionStorage` would sign users out on every tab close.
 *
 * Bootstrap: if a token exists, `GET /auth/me` re-validates it on startup so
 * the UI never trusts a stale cached profile.
 */

export type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated'

export interface AuthContextValue {
  user: UserResponse | null
  token: string | null
  isAuthenticated: boolean
  role: Role | null
  /** `loading` while the initial `GET /auth/me` check is in flight. */
  status: AuthStatus
  /** True when the session was ended by a 401 (shows the expiry notice). */
  sessionExpired: boolean
  login: (payload: LoginRequest, options?: AuthOptions) => Promise<UserResponse>
  register: (payload: RegisterRequest) => Promise<RegistrationResponse>
  verifyOtp: (email: string, otp: string) => Promise<UserResponse>
  updateProfile: (payload: UpdateProfileRequest) => Promise<UserResponse>
  refreshUser: () => Promise<UserResponse | null>
  logout: () => void
  dismissSessionExpired: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const navigate = useNavigate()
  const cache = useQueryClient()
  const initial = readSession()

  const [user, setUser] = useState<UserResponse | null>(initial?.user ?? null)
  const [token, setToken] = useState<string | null>(initial?.token ?? null)
  const [status, setStatus] = useState<AuthStatus>(
    initial ? 'loading' : 'unauthenticated',
  )
  const [sessionExpired, setSessionExpired] = useState(false)

  /** Apply a fresh session (used by login/register). */
  const applySession = useCallback((next: UserResponse) => {
    // `authService` already persisted the token; mirror it in memory.
    const session = readSession()
    setUser(next)
    setToken(session?.token ?? null)
    setStatus('authenticated')
    setSessionExpired(false)
  }, [])

  const clearAuthState = useCallback((expired: boolean) => {
    cache.clear()
    clearSession()
    setUser(null)
    setToken(null)
    setStatus('unauthenticated')
    if (expired) setSessionExpired(true)
  }, [cache])

  /** Re-validate the persisted token against the backend. */
  const refreshUser = useCallback(async (): Promise<UserResponse | null> => {
    if (!readSession()) {
      clearAuthState(false)
      return null
    }
    try {
      const me = await authService.getCurrentUser()
      setUser(me)
      setStatus('authenticated')
      return me
    } catch {
      // 401 → the interceptor already cleared storage and fired the event;
      // any other failure (offline) keeps the cached profile but must not
      // leave the spinner hanging.
      const stillThere = readSession()
      if (stillThere) {
        setUser(stillThere.user)
        setStatus('authenticated')
      } else {
        clearAuthState(false)
      }
      return null
    }
  }, [clearAuthState])

  // --- Bootstrap: restore the session on first mount ---------------------
  useEffect(() => {
    if (readSession()) void refreshUser()
  }, [refreshUser])

  // --- React to a 401 raised anywhere in the app -------------------------
  useEffect(() => {
    const onUnauthorized = () => {
      const wasLoggedIn = status !== 'unauthenticated'
      clearAuthState(wasLoggedIn)
      // Only redirect when we are not already on an auth screen.
      const path = window.location.pathname
      if (path !== '/login' && path !== '/register') {
        navigate('/login', { replace: true })
      }
    }
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized)
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized)
  }, [clearAuthState, navigate, status])

  const login = useCallback(
    async (
      payload: LoginRequest,
      options?: AuthOptions,
    ): Promise<UserResponse> => {
      const auth = await authService.login(payload, options)
      applySession(auth.user)
      return auth.user
    },
    [applySession],
  )

  const register = useCallback(
    async (payload: RegisterRequest): Promise<RegistrationResponse> => {
      return authService.register(payload)
    },
    [],
  )

  const verifyOtp = useCallback(async (email: string, otp: string): Promise<UserResponse> => {
    const auth = await authService.verifyOtp(email, otp)
    applySession(auth.user)
    return auth.user
  }, [applySession])

  const updateProfile = useCallback(
    async (payload: UpdateProfileRequest): Promise<UserResponse> => {
      const updated = await authService.updateProfile(payload)
      setUser(updated)
      return updated
    },
    [],
  )

  const logout = useCallback(() => {
    authService.logout()
    clearAuthState(false)
    navigate('/login', { replace: true })
  }, [clearAuthState, navigate])

  const dismissSessionExpired = useCallback(() => setSessionExpired(false), [])

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      token,
      isAuthenticated: status === 'authenticated' && token !== null,
      role: user?.role ?? null,
      status,
      sessionExpired,
      login,
      register,
      verifyOtp,
      updateProfile,
      refreshUser,
      logout,
      dismissSessionExpired,
    }),
    [
      user,
      token,
      status,
      sessionExpired,
      login,
      register,
      verifyOtp,
      updateProfile,
      refreshUser,
      logout,
      dismissSessionExpired,
    ],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

/** Access auth state. Must be used inside `<AuthProvider>`. */
export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used within an <AuthProvider>')
  return context
}
