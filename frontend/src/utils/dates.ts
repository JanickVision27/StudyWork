/**
 * Date / time formatting helpers.
 *
 * Backend convention (see `frontend/API_INTEGRATION.md` §8):
 *  - timestamps are ISO-8601 **local date-times without an offset**
 *    (`2026-12-11T04:00:00`) and the server runs in UTC;
 *  - plan dates are `LocalDate` (`2026-12-11`).
 *
 * Assumption (documented): browsers show them in the viewer's local zone.
 * The API also returns `…Z`-suffixed strings if the backend config changes,
 * so parsing falls back gracefully via `Date`.
 */

/** `2026-12-11T04:00:00` / `2026-12-11T04:00:00Z` → `11 Dec 2026, 04:00` */
export function formatDateTime(value?: string | null): string {
  const date = toDate(value)
  if (!date) return '—'
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date)
}

/** `2026-12-11T04:00:00` → `11 Dec 2026` */
export function formatDate(value?: string | null): string {
  const date = toDate(value)
  if (!date) return '—'
  return new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' }).format(date)
}

/** `2026-12-11` (LocalDate) → `11 Dec 2026` — parsed as a plain calendar date. */
export function formatLocalDate(value?: string | null): string {
  if (!value) return '—'
  const [y, m, d] = value.split('-').map(Number)
  if (!y || !m || !d) return value
  return new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' }).format(
    new Date(y, m - 1, d),
  )
}

/** `2026-12-11T04:00:00` → relative phrase (`in 3 days`, `2 hours ago`). */
export function formatRelative(value?: string | null): string {
  const date = toDate(value)
  if (!date) return '—'
  const diffMs = date.getTime() - Date.now()
  const abs = Math.abs(diffMs)
  const rtf = new Intl.RelativeTimeFormat(undefined, { numeric: 'auto' })
  const minute = 60_000
  const hour = 60 * minute
  const day = 24 * hour

  if (abs < minute) return rtf.format(Math.round(diffMs / 1000), 'second')
  if (abs < hour) return rtf.format(Math.round(diffMs / minute), 'minute')
  if (abs < day) return rtf.format(Math.round(diffMs / hour), 'hour')
  if (abs < 30 * day) return rtf.format(Math.round(diffMs / day), 'day')
  return formatDate(value)
}

/** True when `dueDate` is in the past (used for LATE / overdue badges). */
export function isPast(value?: string | null): boolean {
  const date = toDate(value)
  return date ? date.getTime() < Date.now() : false
}

/** True when the ISO date is today (UTC-safe: compares calendar days). */
export function isToday(value?: string | null): boolean {
  const date = toDate(value)
  if (!date) return false
  const now = new Date()
  return (
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate()
  )
}

/**
 * `<input type="datetime-local">` value ↔ backend ISO local date-time.
 * `2026-12-11T04:00` → `2026-12-11T04:00:00`
 */
export function toIsoLocal(value: string): string {
  if (!value) return value
  return value.length === 16 ? `${value}:00` : value
}

/** Inverse of {@link toIsoLocal} for prefilling form inputs. */
export function toDateTimeLocal(value?: string | null): string {
  if (!value) return ''
  return value.slice(0, 16)
}

function toDate(value?: string | null): Date | null {
  if (!value) return null
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}
