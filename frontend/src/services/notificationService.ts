import { api } from './api'
import type { Notification, UnreadCount } from '@/types/notification'

/**
 * Notification service — `NotificationController` (bell dropdown).
 *
 * All calls are scoped to the authenticated user on the backend; the unread
 * count drives the red badge and the list is refreshed when the popover
 * opens.
 */
export const notificationService = {
  /** GET /notifications — newest first. */
  async getAll(): Promise<Notification[]> {
    const { data } = await api.get<Notification[]>('/notifications')
    return data
  },

  /** GET /notifications/unread-count — badge number. */
  async getUnreadCount(): Promise<UnreadCount> {
    const { data } = await api.get<UnreadCount>('/notifications/unread-count')
    return data
  },

  /** PATCH /notifications/{id}/read — one row. */
  async markRead(id: string): Promise<void> {
    await api.patch(`/notifications/${id}/read`)
  },

  /** PATCH /notifications/read-all — clears the badge. */
  async markAllRead(): Promise<void> {
    await api.patch('/notifications/read-all')
  },
}
