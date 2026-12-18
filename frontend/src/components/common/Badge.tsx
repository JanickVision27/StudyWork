import type { ReactNode } from 'react'
import { cn } from '@/utils/cn'

/**
 * Badge — small status pill.
 *
 * Two ways to use it:
 *  1. `status="PUBLISHED"` → picks the palette automatically for every
 *     backend enum value (see `STATUS_STYLES` below).
 *  2. `tone="neutral"` (or any tone) with free-form `children`.
 *
 * Backend enums covered
 * ---------------------
 * AssignmentStatus  : DRAFT, PUBLISHED, ARCHIVED
 * SubmissionStatus  : SUBMITTED, LATE, RESUBMISSION_REQUESTED, GRADED
 * StudyTaskStatus   : TODO, IN_PROGRESS, COMPLETED, CANCELLED
 * StudyTaskPriority : LOW, MEDIUM, HIGH, URGENT
 * StudyPlanStatus   : DRAFT, APPROVED, ARCHIVED
 * ClassMemberStatus : ACTIVE, INACTIVE, REMOVED
 *
 * Unknown values fall back to the neutral palette (never throws).
 */
export type BadgeTone =
  | 'neutral'
  | 'indigo'
  | 'success'
  | 'warning'
  | 'danger'
  | 'info'
  | 'purple'

export interface BadgeProps {
  status?: string
  tone?: BadgeTone
  children?: ReactNode
  /** Renders a small leading dot (status indicator). */
  dot?: boolean
  className?: string
  title?: string
}

const toneClasses: Record<BadgeTone, string> = {
  neutral: 'border-slate-200 bg-slate-100 text-slate-600',
  indigo: 'border-primary-200 bg-primary-50 text-primary-700',
  info: 'border-sky-200 bg-sky-50 text-sky-700',
  success: 'border-success-100 bg-success-50 text-success-700',
  warning: 'border-warning-100 bg-warning-50 text-warning-700',
  danger: 'border-danger-100 bg-danger-50 text-danger-700',
  purple: 'border-violet-200 bg-violet-50 text-violet-700',
}

/** Automatic palette per backend status/role/priority value. */
export const STATUS_STYLES: Record<string, BadgeTone> = {
  // AssignmentStatus
  DRAFT: 'neutral',
  PUBLISHED: 'success',
  ARCHIVED: 'neutral',
  // SubmissionStatus
  SUBMITTED: 'info',
  LATE: 'danger',
  RESUBMISSION_REQUESTED: 'warning',
  GRADED: 'success',
  // StudyTaskStatus
  TODO: 'neutral',
  IN_PROGRESS: 'info',
  COMPLETED: 'success',
  CANCELLED: 'danger',
  // StudyTaskPriority
  LOW: 'neutral',
  MEDIUM: 'info',
  HIGH: 'warning',
  URGENT: 'danger',
  // StudyPlanStatus
  APPROVED: 'success',
  // ClassMemberStatus
  ACTIVE: 'success',
  INACTIVE: 'warning',
  REMOVED: 'danger',
  // Account approval and roles
  PENDING: 'warning',
  REJECTED: 'danger',
  STUDENT: 'indigo',
  TEACHER: 'purple',
  ADMIN: 'danger',
}

/** Human-friendly label: `IN_PROGRESS` → `In progress`. */
export function statusLabel(status: string): string {
  if (!status) return ''
  const lower = status.toLowerCase()
  return lower.charAt(0).toUpperCase() + lower.slice(1).replace(/_/g, ' ')
}

export default function Badge({
  status,
  tone,
  children,
  dot = false,
  className,
  title,
}: BadgeProps) {
  const resolvedTone: BadgeTone =
    tone ?? (status ? (STATUS_STYLES[status] ?? 'neutral') : 'neutral')
  const label = children ?? (status ? statusLabel(status) : null)

  return (
    <span
      title={title ?? status}
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2 py-0.5 text-xs font-medium',
        toneClasses[resolvedTone],
        className,
      )}
    >
      {dot ? (
        <span
          className="h-1.5 w-1.5 rounded-full bg-current opacity-70"
          aria-hidden="true"
        />
      ) : null}
      {label}
    </span>
  )
}
