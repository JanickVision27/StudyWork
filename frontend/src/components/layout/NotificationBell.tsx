import { useNotificationChime } from './useNotificationChime'
import { useEffect, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bell, CheckCheck, Inbox } from 'lucide-react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '@/context/AuthContext'
import { notificationService } from '@/services/notificationService'
import type { Notification } from '@/types/notification'
import { formatRelative } from '@/utils/dates'
import { cn } from '@/utils/cn'

/**
 * NotificationBell — header bell with a red unread badge and a modern
 * dropdown popover of recent notifications.
 *
 * - the unread count polls every 30 s (paused while the tab is hidden),
 * - opening the popover loads the full list (`GET /notifications`),
 * - clicking a notification marks it read (`PATCH …/{id}/read`) and
 *   navigates to the notification's target — the backend stores
 *   `/classrooms/{classroomId}/assignments/{assignmentId}`, which is
 *   translated to the role-appropriate route (teacher → submissions tab,
 *   student → assignment details); registration links pass through unchanged,
 * - "Mark all as read" clears the badge (`PATCH …/read-all`).
 */
export default function NotificationBell() {
  const { role, user } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()

  const [open, setOpen] = useState(false)
  const containerRef = useRef<HTMLDivElement>(null)

  const unreadQuery = useQuery({
    queryKey: ['notifications', user?.id, role, 'unread-count'],
    queryFn: () => notificationService.getUnreadCount(),
    refetchInterval: 30_000,
    refetchIntervalInBackground: false,
  })

  useNotificationChime(user?.id, unreadQuery.data?.unreadCount)

  const listQuery = useQuery({
    queryKey: ['notifications', user?.id, role],
    queryFn: () => notificationService.getAll(),
    enabled: open,
    staleTime: 0,
    refetchInterval: 30_000,
  })

  // Close the popover whenever the route changes.
  useEffect(() => setOpen(false), [location.pathname])

  // Close on outside click.
  useEffect(() => {
    if (!open) return
    const onPointerDown = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', onPointerDown)
    return () => document.removeEventListener('mousedown', onPointerDown)
  }, [open])

  // Close on Escape.
  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false)
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [open])

  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: ['notifications', user?.id, role] })
  }

  const markAllMutation = useMutation({
    mutationFn: () => notificationService.markAllRead(),
    onSuccess: invalidate,
  })

  const unread = unreadQuery.data?.unreadCount ?? 0
  const notifications = listQuery.data ?? []

  const openNotification = async (notification: Notification) => {
    if (!notification.isRead) {
      try {
        await notificationService.markRead(notification.id)
        await invalidate()
      } catch {
        // Navigation must never be blocked by a failed read-marking.
      }
    }
    if (notification.type === 'GRADE') {
      void queryClient.invalidateQueries({ queryKey: ['feedback'] })
      void queryClient.invalidateQueries({ queryKey: ['submissions'] })
    }
    setOpen(false)
    const target = resolveNotificationLink(notification.linkUrl, role)
    if (target) navigate(target)
  }

  return (
    <div className="relative" ref={containerRef}>
      <button
        type="button"
        onClick={() => setOpen((value) => !value)}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={
          unread > 0
            ? `Notifications, ${unread} unread`
            : 'Notifications'
        }
        className={cn(
          'relative rounded-full p-2 text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-700',
          open && 'bg-slate-100 text-slate-700',
        )}
      >
        <Bell className="h-5 w-5" aria-hidden="true" />
        {unread > 0 ? (
          <span
            className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-danger-600 px-1 text-[10px] font-bold leading-none text-white ring-2 ring-white"
            aria-hidden="true"
          >
            {unread > 9 ? '9+' : unread}
          </span>
        ) : null}
      </button>

      {open ? (
        <div
          role="menu"
          aria-label="Notifications"
          className="absolute right-0 z-30 mt-2 max-h-[70vh] w-[22rem] overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl animate-swipe-in"
        >
          <div className="flex items-center justify-between gap-2 border-b border-slate-100 px-4 py-3">
            <p className="text-sm font-semibold text-slate-900">Notifications</p>
            {unread > 0 ? (
              <button
                type="button"
                onClick={() => markAllMutation.mutate()}
                disabled={markAllMutation.isPending}
                className="inline-flex items-center gap-1 text-xs font-medium text-primary-600 hover:text-primary-700 disabled:opacity-50"
              >
                <CheckCheck className="h-3.5 w-3.5" aria-hidden="true" />
                Mark all as read
              </button>
            ) : null}
          </div>

          <div className="max-h-[55vh] overflow-y-auto">
            {listQuery.isLoading ? (
              <div className="space-y-3 p-4" aria-busy="true">
                {[0, 1, 2].map((index) => (
                  <div key={index} className="animate-pulse space-y-2">
                    <div className="h-3.5 w-2/3 rounded bg-slate-200" />
                    <div className="h-3 w-full rounded bg-slate-100" />
                  </div>
                ))}
              </div>
            ) : listQuery.isError ? (
              <p className="px-4 py-6 text-center text-sm text-slate-500">
                Could not load notifications. Try again shortly.
              </p>
            ) : notifications.length === 0 ? (
              <div className="flex flex-col items-center gap-2 px-4 py-8 text-center">
                <span className="flex h-10 w-10 items-center justify-center rounded-full bg-slate-100 text-slate-400">
                  <Inbox className="h-5 w-5" aria-hidden="true" />
                </span>
                <p className="text-sm font-medium text-slate-600">You&apos;re all caught up</p>
                <p className="text-xs text-slate-400">
                  New alerts will appear here.
                </p>
              </div>
            ) : (
              <ul className="divide-y divide-slate-100">
                {notifications.slice(0, 20).map((notification) => (
                  <li key={notification.id}>
                    <button
                      type="button"
                      role="menuitem"
                      onClick={() => void openNotification(notification)}
                      className={cn(
                        'flex w-full items-start gap-3 px-4 py-3 text-left transition-colors hover:bg-slate-50',
                        !notification.isRead && 'bg-primary-50/60 hover:bg-primary-50',
                      )}
                    >
                      {!notification.isRead ? (
                        <span
                          className="mt-1.5 h-2 w-2 shrink-0 rounded-full bg-primary-600"
                          aria-label="Unread"
                        />
                      ) : (
                        <span className="mt-1.5 h-2 w-2 shrink-0" aria-hidden="true" />
                      )}
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-sm font-semibold text-slate-800">
                          {notification.title}
                        </span>
                        {notification.message ? (
                          <span className="mt-0.5 block text-xs leading-5 text-slate-500">
                            {notification.message}
                          </span>
                        ) : null}
                        <span className="mt-1 block text-[11px] text-slate-400">
                          {formatRelative(notification.createdAt)}
                        </span>
                      </span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      ) : null}
    </div>
  )
}

/**
 * Backend linkUrl → in-app route. The backend stores
 * `/classrooms/{classroomId}/assignments/{assignmentId}`; teachers land on
 * the assignment's submissions tab, students on the assignment details.
 * Already-role-scoped links pass through unchanged.
 */
export function resolveNotificationLink(
  linkUrl: string | null | undefined,
  role: string | null | undefined,
): string | null {
  if (!linkUrl || !linkUrl.startsWith('/')) return null
  const match = /^\/classrooms\/([^/]+)\/assignments\/([^/]+)$/.exec(linkUrl)
  if (match) {
    const assignmentId = match[2]
    return role === 'TEACHER'
      ? `/teacher/assignments/${assignmentId}/submissions`
      : `/student/assignments/${assignmentId}`
  }
  return linkUrl
}
