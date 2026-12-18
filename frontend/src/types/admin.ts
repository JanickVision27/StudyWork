import type { AccountStatus, Role } from './common'

/**
 * Minimal registration row returned by the administrator-only endpoint.
 * Deliberately separate from UserResponse: profile and credential-related
 * fields are not part of the review API contract.
 */
export interface AdminUser {
  id: string
  name: string
  email: string
  role: Exclude<Role, 'ADMIN'>
  emailVerified: boolean
  accountStatus: AccountStatus
  createdAt?: string | null
  rejectionReason?: string | null
}

export type AdminDecision = Exclude<AccountStatus, 'PENDING'>

export interface ReviewAccountRequest {
  status: AdminDecision
  reason?: string
}
