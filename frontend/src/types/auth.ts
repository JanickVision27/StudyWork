import type { AccountStatus, Role } from './common'

/** Authentication types shared by the backend auth and admin endpoints. */

/** Safe user DTO (backend `UserResponse`) — never contains a password. */
export interface UserResponse {
  id: string
  name: string
  email: string
  role: Role
  accountStatus?: AccountStatus
  rejectionReason?: string | null
  emailVerified?: boolean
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

/** Token payload returned after login or email verification. */
export interface AuthResponse {
  /** Null while an account is pending or rejected; no session is persisted. */
  token: string | null
  tokenType: string | null
  /** Seconds until expiry. */
  expiresIn: number
  user: UserResponse
  requiresApproval?: boolean
}

export interface RegistrationResponse {
  message: string
  email: string
  requiresVerification: boolean
  requiresApproval?: boolean
}

/** POST /auth/register request (backend `RegisterRequest`). */
export interface RegisterRequest {
  name: string
  email: string
  /** 8–72 characters (backend `@Size(min = 8, max = 72)`). */
  password: string
  role: 'STUDENT' | 'TEACHER'
  /** Required by the backend when `role === 'TEACHER'`. */
  invitationCode?: string
}

/** POST /auth/login request (backend `LoginRequest`). */
export interface LoginRequest {
  email: string
  password: string
}

/** PUT /auth/profile request (backend `UpdateProfileRequest`). */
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
