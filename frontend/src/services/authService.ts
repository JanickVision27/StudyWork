import { api, clearSession, readSession, writeSession } from './api'
import type {
  AuthResponse,
  LoginRequest,
  RegisterRequest,
  UpdateProfileRequest,
  UserResponse,
} from '@/types/auth'

/**
 * Auth service — `AuthController` (see `docs/api-integration.md` §7.1).
 *
 * `login` / `register` persist the session (token + absolute expiry + user)
 * so the app can restore itself on reload; `logout` is purely client-side
 * because the backend's stateless-JWT design has no revocation endpoint.
 *
 * `remember` (login only) picks the storage bucket:
 *   true  → localStorage  (survives restarts)
 *   false → sessionStorage (cleared when the tab closes)
 */
export interface AuthOptions {
  remember?: boolean
}

export const authService = {
  /** POST /auth/register → 201, stores the session. */
  async register(
    payload: RegisterRequest,
    options: AuthOptions = {},
  ): Promise<AuthResponse> {
    const { data } = await api.post<AuthResponse>('/auth/register', payload)
    persist(data, options.remember ?? true)
    return data
  },

  /** POST /auth/login → stores the session. */
  async login(
    payload: LoginRequest,
    options: AuthOptions = {},
  ): Promise<AuthResponse> {
    const { data } = await api.post<AuthResponse>('/auth/login', payload)
    persist(data, options.remember ?? true)
    return data
  },

  /** GET /auth/me — current user from the JWT principal. */
  async getCurrentUser(): Promise<UserResponse> {
    const { data } = await api.get<UserResponse>('/auth/me')
    // Keep the cached copy in sync (name changes, role, …).
    const session = readSession()
    if (session) writeSession({ ...session, user: data }, isPersistent())
    return data
  },

  /** PUT /auth/profile — backend allows changing the name only. */
  async updateProfile(payload: UpdateProfileRequest): Promise<UserResponse> {
    const { data } = await api.put<UserResponse>('/auth/profile', payload)
    const session = readSession()
    if (session) writeSession({ ...session, user: data }, isPersistent())
    return data
  },

  /** Client-side logout (no backend endpoint exists for this). */
  logout(): void {
    clearSession()
  },
}

/** Persist an auth payload using the backend's `expiresIn` (seconds). */
function persist(auth: AuthResponse, remember: boolean): void {
  writeSession(
    {
      token: auth.token,
      // `expiresIn` is in SECONDS (backend: app.jwt.expiration / 1000).
      expiresAt: Date.now() + (auth.expiresIn ?? 0) * 1000,
      user: auth.user,
    },
    remember,
  )
}

/** True when the live session lives in localStorage (i.e. "remember me"). */
function isPersistent(): boolean {
  return (
    typeof localStorage !== 'undefined' &&
    localStorage.getItem('studywork.session') !== null
  )
}
