import type { AccountStatus } from './common'
import type { UserResponse } from './auth'

/** Account row returned by the administrator-only list endpoint. */
export type AdminUser = UserResponse & {
  accountStatus: AccountStatus
  emailVerified: boolean
}

export type AdminDecision = Exclude<AccountStatus, 'PENDING'>
