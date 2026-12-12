/**
 * In-app notification types — `NotificationController`
 * (bell dropdown in the header).
 */

/** One row of GET /api/v1/notifications. */
export interface Notification {
  id: string
  title: string
  message?: string | null
  /** Category tag, e.g. `SUBMISSION`. */
  type?: string | null
  isRead: boolean
  /** ISO-8601 local date-time. */
  createdAt: string
  /** In-app route the notification opens when clicked. */
  linkUrl?: string | null
}

/** GET /api/v1/notifications/unread-count payload. */
export interface UnreadCount {
  unreadCount: number
}
