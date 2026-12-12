import type { Role } from './common'

/**
 * Authentication types — `AuthController` / `AuthService`
 * (see `docs/api-integration.md` §7.1).
 */

/** Safe user DTO (backend `UserResponse`) — never contains a password. */
export interface UserResponse {
  id: string
  name: string
  email: string
  role: Role
  profileImageUrl?: string | null
  phoneNumber?: string | null
  bio?: string | null
  dateOfBirth?: string | null
  collegeName?: string | null
  department?: string | null
  rollNumber?: string | null
  academicYear?: string | null
  semester?: string | null
  skills?: string | null
  employeeId?: string | null
  designation?: string | null
  qualification?: string | null
  specialization?: string | null
  yearsOfExperience?: number | null
  subjectsTaught?: string | null
  createdAt?: string
  updatedAt?: string
}

/**
 * Token payload (backend `AuthResponse`).
 *
 * `expiresIn` is in **SECONDS** (backend: `app.jwt.expiration / 1000`).
 * NOTE: the user object is nested under `user` with fields `id`/`name` —
 * not top-level `userId`/`fullName` as an earlier draft of the brief said.
 */
export interface AuthResponse {
  token: string
  tokenType: string
  expiresIn: number
  user: UserResponse
}

export interface RegistrationResponse {
  message: string
  email: string
  requiresVerification: boolean
}

/** POST /auth/register request (backend `RegisterRequest`). */
export interface RegisterRequest {
  name: string
  email: string
  /** 8–72 characters (backend `@Size(min = 8, max = 72)`). */
  password: string
  role: Role
  /** Required by the backend when `role === 'TEACHER'`. */
  invitationCode?: string
}

/** POST /auth/login request (backend `LoginRequest`). */
export interface LoginRequest {
  email: string
  password: string
}

/** PUT /auth/profile request (backend `UpdateProfileRequest`) — name only. */
export interface UpdateProfileRequest {
  name?: string
  phoneNumber?: string | null
  bio?: string
  dateOfBirth?: string | null
  collegeName?: string
  department?: string
  rollNumber?: string
  academicYear?: string
  semester?: string
  skills?: string
  employeeId?: string
  designation?: string
  qualification?: string
  specialization?: string
  yearsOfExperience?: number | string | null
  subjectsTaught?: string
}
