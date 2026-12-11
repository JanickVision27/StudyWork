import type { ReactNode } from 'react'
import { BookOpen, CalendarClock, Trophy } from 'lucide-react'
import Badge from '@/components/common/Badge'
import Card from '@/components/common/Card'
import { formatDate, formatRelative, isPast } from '@/utils/dates'
import { cn } from '@/utils/cn'

/**
 * AssignmentCard — one assignment in a list/grid.
 *
 * Props (structurally compatible with `AssignmentSummaryResponse`,
 * see `docs/api-integration.md` §8):
 *
 * assignment : { id, title, status, dueDate, totalMarks, classroomId, createdAt }
 *              plus the optional extras the detail view adds.
 * classroomName : shown as the subtitle when the list endpoint does not
 *                 include it (the paginated list returns only `classroomId`).
 * meta       : extra chips rendered next to the badges (e.g. submission state)
 * action     : trailing control (button/menu)
 * onClick    : whole-card click (renders as a <button> wrapper for a11y)
 * variant    : 'default' (list) | 'compact' (dense teacher table)
 *
 * Overdue styling: a PUBLISHED/… assignment past its due date gets a red
 * due-date line; the status badge still reflects the server value.
 */
export interface AssignmentCardProps {
  assignment: {
    id: string
    title: string
    status: string
    dueDate?: string | null
    totalMarks?: number | null
    description?: string | null
    classroomId?: string
    createdAt?: string
  }
  classroomName?: string
  meta?: ReactNode
  action?: ReactNode
  onClick?: () => void
  variant?: 'default' | 'compact'
  className?: string
}

export default function AssignmentCard({
  assignment,
  classroomName,
  meta,
  action,
  onClick,
  variant = 'default',
  className,
}: AssignmentCardProps) {
  const overdue =
    assignment.status === 'PUBLISHED' && isPast(assignment.dueDate)
  const isCompact = variant === 'compact'

  const body = (
    <>
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h3
            className={cn(
              'font-semibold text-slate-900',
              isCompact ? 'text-sm' : 'text-base',
            )}
          >
            {assignment.title}
          </h3>
          {classroomName ? (
            <p className="mt-0.5 flex items-center gap-1 text-sm text-slate-500">
              <BookOpen className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span className="truncate">{classroomName}</span>
            </p>
          ) : null}
        </div>
        <Badge status={assignment.status} dot />
      </div>

      <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-2 text-sm">
        <span
          className={cn(
            'flex items-center gap-1.5',
            overdue ? 'font-medium text-danger-600' : 'text-slate-500',
          )}
        >
          <CalendarClock className="h-4 w-4 shrink-0" aria-hidden="true" />
          {assignment.dueDate ? (
            <>
              <span>{formatDate(assignment.dueDate)}</span>
              <span className="text-slate-400">
                · {formatRelative(assignment.dueDate)}
              </span>
            </>
          ) : (
            <span>No due date</span>
          )}
        </span>

        {typeof assignment.totalMarks === 'number' ? (
          <span className="flex items-center gap-1.5 text-slate-500">
            <Trophy className="h-4 w-4 shrink-0" aria-hidden="true" />
            {assignment.totalMarks} marks
          </span>
        ) : null}

        {meta}
      </div>

      {action ? <div className="mt-4 flex flex-wrap gap-2">{action}</div> : null}
    </>
  )

  if (onClick) {
    return (
      <button
        type="button"
        onClick={onClick}
        className={cn(
          'block w-full rounded-xl border border-slate-200 bg-white p-5 text-left shadow-card',
          'transition-shadow hover:-translate-y-0.5 hover:shadow-md hover:ring-1 hover:ring-primary-100',
          'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary-500',
          className,
        )}
      >
        {body}
      </button>
    )
  }

  return (
    <Card hover className={cn('block', className)}>
      {body}
    </Card>
  )
}
