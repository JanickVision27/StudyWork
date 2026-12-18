import { api } from './api'
import type { AdminDecision, AdminUser } from '@/types/admin'

/** Administrator-only portal account review API. */
export const adminService = {
  async getUsers(): Promise<AdminUser[]> {
    const { data } = await api.get<AdminUser[]>('/admin/users')
    return data
  },

  async reviewUser(id: string, status: AdminDecision): Promise<AdminUser> {
    const { data } = await api.patch<AdminUser>(`/admin/users/${id}/approval`, { status })
    return data
  },
}
