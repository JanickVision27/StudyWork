import type { UserResponse } from '@/types/auth'

export interface ApprovalNavigationState {
  email: string
  status: 'PENDING' | 'REJECTED'
  rejectionReason?: string | null
}

/** Build the public status-page state only for an explicitly unapproved DTO. */
export function approvalNavigationState(
  user: UserResponse,
): ApprovalNavigationState | null {
  if (user.accountStatus !== 'PENDING' && user.accountStatus !== 'REJECTED') {
    return null
  }
  return {
    email: user.email,
    status: user.accountStatus,
    rejectionReason: user.rejectionReason,
  }
}
