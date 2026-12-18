import { api, clearSession, readSession, writeSession } from './api'
import type {
  AuthResponse,
  RegistrationResponse,
  LoginRequest,
  RegisterRequest,
  UpdateProfileRequest,
  UserResponse,
} from '@/types/auth'

/**
 * Auth service — `AuthController` (see `docs/api-integration.md` §7.1).
 *
 * `login` and OTP verification persist the session (token + absolute expiry + user)
 * so the app can restore itself on reload; `logout` is purely client-side
 * because the backend's stateless-JWT design has no logout endpoint; account
 * approval is still checked by the backend on every protected request.
 *
 * `remember` (login only) picks the storage bucket:
 *   true  → localStorage  (survives restarts)
 *   false → sessionStorage (cleared when the tab closes)
 */
export interface AuthOptions {
  remember?: boolean
  /** Select the backend endpoint that also requires the stored ADMIN role. */
  adminOnly?: boolean
}

export const authService = {
  /** POST /auth/register → starts verification; it does not create a session. */
  async register(
    payload: RegisterRequest,
  ): Promise<RegistrationResponse> {
    const { data } = await api.post<RegistrationResponse>('/auth/register', payload)
    return data
  },

  async verifyOtp(email: string, otp: string): Promise<AuthResponse> {
    const { data } = await api.post<AuthResponse>('/auth/verify-otp', { email, otp })
    persist(data, true)
    return data
  },

  async resendOtp(email: string): Promise<void> {
    await api.post('/auth/resend-otp', { email })
  },

  /**
   * POST /auth/forgot-password — emails a 6-digit reset code.
   * The backend answers 404 ("No account found with this email") for an
   * unknown address; a known one returns `{ message }`.
   */
  async forgotPassword(email: string): Promise<{ message: string }> {
    const { data } = await api.post<{ message: string }>(
      '/auth/forgot-password',
      { email },
    )
    return data
  },

  /** POST /auth/reset-password — OTP + new password → success message. */
  async resetPassword(payload: {
    email: string
    otp: string
    newPassword: string
  }): Promise<{ message: string }> {
    const { data } = await api.post<{ message: string }>(
      '/auth/reset-password',
      payload,
    )
    return data
  },

  /** POST /auth/login (or the role-checked admin variant) → stores the session. */
  async login(
    payload: LoginRequest,
    options: AuthOptions = {},
  ): Promise<AuthResponse> {
    const endpoint = options.adminOnly ? '/auth/admin/login' : '/auth/login'
    const { data } = await api.post<AuthResponse>(endpoint, payload)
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
    const { data } = await api.put<UserResponse>('/users/profile', payload)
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
  // A tokenless verification/approval response must not leave an older user's
  // session attached to the browser while the pending-account page is shown.
  if (!auth.token || auth.requiresApproval) {
    clearSession()
    return
  }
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
