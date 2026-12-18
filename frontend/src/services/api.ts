import axios from 'axios'
import type { AxiosError, AxiosInstance, InternalAxiosRequestConfig } from 'axios'
import type { AccountStatus, ApiResponse } from '@/types/common'
import type { UserResponse } from '@/types/auth'

/**
 * Central Axios layer — the ONLY place that talks to the backend.
 *
 * Configuration (see `docs/api-integration.md` §1–§4):
 *  - base URL comes from `VITE_API_BASE_URL` (default `/api/v1`, proxied by Vite)
 *  - request interceptor attaches `Authorization: Bearer <token>`
 *  - response interceptor unwraps failures into `ApiError` (status + message)
 *  - a protected endpoint's 401 clears the stored session and notifies
 *    `AuthContext` (which redirects to `/login` and shows "Session expired…");
 *    public credential-form 401s do not
 *  - timeouts: 10 s default, 180 s for AI calls including provider failover
 *
 * Storage strategy (documented): the JWT lives in `localStorage` under
 * `studywork.session` as `{ token, expiresAt, user }`. It is cleared on
 * logout, on a protected endpoint's 401, and when `expiresAt` has passed.
 */

/** Storage keys for the auth session (see `readSession` for the strategy). */
export const SESSION_STORAGE_KEY = 'studywork.session'

/** Event dispatched after a 401 so `AuthContext` can reset + redirect. */
export const UNAUTHORIZED_EVENT = 'studywork:unauthorized'

/** Base URL — relative `/api/v1` uses the Vite proxy defined in vite.config.ts. */
export const API_BASE_URL: string =
  (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(
    /\/+$/,
    '',
  ) || '/api/v1'

/** Normalised API error carrying the HTTP status and envelope errors. */
export class ApiError extends Error {
  readonly status: number
  readonly errors: string[]
  readonly code?: string
  readonly requiresVerification?: boolean
  readonly requiresApproval?: boolean
  readonly accountStatus?: AccountStatus
  readonly email?: string
  readonly rejectionReason?: string

  constructor(message: string, status: number, errors: string[] = [], code?: string,
    details: { requiresVerification?: boolean; requiresApproval?: boolean;
      accountStatus?: AccountStatus; email?: string; rejectionReason?: string } = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.errors = errors
    this.code = code
    this.requiresVerification = details.requiresVerification
    this.requiresApproval = details.requiresApproval
    this.accountStatus = details.accountStatus
    this.email = details.email
    this.rejectionReason = details.rejectionReason
  }
}

/** The persisted session shape (shared with `context/AuthContext`). */
export interface StoredSession {
  token: string
  /** Epoch ms at which the JWT expires (from `expiresIn`, seconds). */
  expiresAt: number
  user: UserResponse
}

/**
 * Read the persisted session, treating an expired one as absent.
 *
 * Two buckets, matching the "Remember me" checkbox on the login form:
 *  - `localStorage`  → session survives browser restarts (remember = true)
 *  - `sessionStorage`→ session dies with the tab (remember = false)
 * localStorage is checked first so a remembered session wins.
 */
export function readSession(): StoredSession | null {
  for (const store of [localStorage, sessionStorage]) {
    try {
      const raw = store.getItem(SESSION_STORAGE_KEY)
      if (!raw) continue
      const parsed = JSON.parse(raw) as StoredSession
      if (!parsed?.token) continue
      if (typeof parsed.expiresAt === 'number' && parsed.expiresAt <= Date.now()) {
        store.removeItem(SESSION_STORAGE_KEY)
        continue
      }
      return parsed
    } catch {
      store.removeItem(SESSION_STORAGE_KEY)
    }
  }
  return null
}

/**
 * Persist a session (token + absolute expiry + user profile).
 * `persistent` (default true) picks localStorage vs sessionStorage.
 */
export function writeSession(
  session: StoredSession,
  persistent = true,
): void {
  const store = persistent ? localStorage : sessionStorage
  // Drop the other bucket so a later read cannot resurrect a stale copy.
  ;(persistent ? sessionStorage : localStorage).removeItem(SESSION_STORAGE_KEY)
  store.setItem(SESSION_STORAGE_KEY, JSON.stringify(session))
}

/** Remove the persisted session from both buckets (logout / 401). */
export function clearSession(): void {
  localStorage.removeItem(SESSION_STORAGE_KEY)
  sessionStorage.removeItem(SESSION_STORAGE_KEY)
}

/** Attach the bearer token when a session exists. */
function attachToken(config: InternalAxiosRequestConfig): InternalAxiosRequestConfig {
  // Credential endpoints are public; do not send an old bearer token with a
  // fresh login or registration request.
  if (isCredentialRequest(config)) return config

  const session = readSession()
  if (session?.token) {
    config.headers.Authorization = `Bearer ${session.token}`
  }
  return config
}

/** Pull a human-readable message out of the backend envelope. */
function unwrapError(error: AxiosError<ApiResponse<unknown>>): ApiError {
  const status = error.response?.status ?? 0
  const body = error.response?.data
  const errors = Array.isArray(body?.errors) ? body.errors.filter(Boolean) : []

  // Envelope-driven message (backend: `errors[0] ?? message`).
  if (body && typeof body === 'object' &&
    ('requiresVerification' in body || 'requiresApproval' in body)) {
    const detail = body as {
      requiresVerification?: boolean
      requiresApproval?: boolean
      accountStatus?: AccountStatus
      email?: string
      rejectionReason?: string
      error?: string
      message?: string
    }
    const fallback = detail.requiresApproval ? 'Account approval required' : 'Email not verified'
    return new ApiError(detail.error ?? detail.message ?? fallback, status, errors, error.code, detail)
  }
  if (errors.length > 0) return new ApiError(errors[0], status, errors, error.code)
  if (body?.message) return new ApiError(body.message, status, errors, error.code)

  // Transport failures can occur even after the server received the request.
  if (error.code === 'ECONNABORTED') {
    return new ApiError('Request timed out. Please try again.', status, [], error.code)
  }
  if (!error.response) {
    return new ApiError('Unable to connect to server', status, [], error.code)
  }
  if (status >= 500) {
    return new ApiError('Internal server error. Please try again.', status, [], error.code)
  }
  return new ApiError('Something went wrong. Please try again.', status, [], error.code)
}

/**
 * Public credential endpoints. Their 401/400 responses are form errors, not
 * evidence that an existing browser session expired. Keep this list aligned
 * with SecurityConfig and JwtAuthenticationFilter's public matchers.
 */
const PUBLIC_AUTH_ENDPOINTS = [
  '/auth/login',
  '/auth/admin/login',
  '/auth/register',
  '/auth/verify-otp',
  '/auth/resend-otp',
  '/auth/forgot-password',
  '/auth/reset-password',
]

function pathName(url: string): string {
  return new URL(url, window.location.origin).pathname.replace(/\/+$/, '')
}

function isCredentialRequest(config?: { url?: string; baseURL?: string }): boolean {
  const base = config?.baseURL ?? API_BASE_URL
  const requested = config?.url ?? ''
  const basePath = pathName(base)
  // Axios combines a relative request with baseURL rather than letting a
  // leading slash replace the base path. Match that behavior, then compare the
  // complete endpoint path instead of using an unsafe substring test.
  const requestPath = /^(?:[a-z][a-z\d+.-]*:)?\/\//i.test(requested)
    ? pathName(requested)
    : pathName(`${base.replace(/\/+$/, '')}/${requested.replace(/^\/+/, '')}`)
  const relativePath = basePath && requestPath.startsWith(`${basePath}/`)
    ? requestPath.slice(basePath.length)
    : requestPath
  return PUBLIC_AUTH_ENDPOINTS.some((endpoint) => relativePath === endpoint)
}

/**
 * Success path: the backend always wraps payloads in `ApiResponse<T>`, so the
 * fulfilled interceptor unwraps `response.data` down to `data` — that keeps
 * every service call typed as the bare DTO (`api.get<X>(…)` really returns `X`)
 * while still leaving the full envelope available on failures.
 */
function unwrapEnvelope<T>(payload: T): T {
  if (
    payload !== null &&
    typeof payload === 'object' &&
    'success' in payload &&
    'data' in payload
  ) {
    return (payload as unknown as ApiResponse<unknown>).data as T
  }
  return payload
}

function createInstance(timeout: number): AxiosInstance {
  const instance = axios.create({ baseURL: API_BASE_URL, timeout })

  instance.interceptors.request.use(attachToken)

  instance.interceptors.response.use(
    (response) => {
      response.data = unwrapEnvelope(response.data)
      return response
    },
    (error: unknown) => {
      const axiosError = error as AxiosError<ApiResponse<unknown>>
      const apiError = unwrapError(axiosError)

      // Only a protected endpoint's 401 means the session is dead. Invalid
      // OTPs, reset codes, and login credentials must remain ordinary form errors.
      if (apiError.status === 401 && !isCredentialRequest(axiosError.config)) {
        clearSession()
        window.dispatchEvent(new Event(UNAUTHORIZED_EVENT))
      }

      return Promise.reject(apiError)
    },
  )

  return instance
}

/** Default instance — 10 s timeout for every non-AI call. */
export const api = createInstance(10_000)

/** Allow four provider attempts (10 s connect + 30 s read each), plus delivery time. */
export const aiApi = createInstance(180_000)

/**
 * Extract a displayable message from any thrown value.
 * Used by forms, toasts and error boundaries.
 */
export function getErrorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message
  if (axios.isAxiosError(error)) return unwrapError(error).message
  if (error instanceof Error && error.message) return error.message
  return 'Something went wrong. Please try again.'
}

/** Extract the HTTP status from any thrown value (0 = network failure). */
export function getStatus(error: unknown): number {
  if (error instanceof ApiError) return error.status
  if (axios.isAxiosError(error)) return error.response?.status ?? 0
  return 0
}

/** True when the failure is "backend unreachable / offline". */
export function isNetworkError(error: unknown): boolean {
  const status = getStatus(error)
  if (status !== 0) return false
  if (error instanceof ApiError) return error.status === 0
  return axios.isAxiosError(error) && !error.response
}

/**
 * True for HTTP 404. The backend deliberately answers 404 for
 * "not found **or hidden**" (foreign/absent resources), so read helpers such
 * as `submissionService.getMine` translate it into `null` instead of failing.
 */
export function isNotFound(error: unknown): boolean {
  return getStatus(error) === 404
}
