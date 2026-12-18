import { api } from './api'
import type { AccountStatus } from '@/types/common'
import type {
  AdminDecision,
  AdminUser,
  ReviewAccountRequest,
} from '@/types/admin'

/** Administrator-only portal registration review API. */
export const adminService = {
  async getUsers(status?: AccountStatus): Promise<AdminUser[]> {
    const { data } = await api.get<AdminUser[]>('/admin/users', {
      params: status ? { status } : undefined,
    })
    return data
  },

  async reviewUser(
    id: string,
    status: AdminDecision,
    reason?: string,
  ): Promise<AdminUser> {
    const payload: ReviewAccountRequest = {
      status,
      ...(reason !== undefined ? { reason } : {}),
    }
    const { data } = await api.patch<AdminUser>(
      `/admin/users/${id}/approval`,
      payload,
    )
    return data
  },
}
