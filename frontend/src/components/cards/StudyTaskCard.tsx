import type { ReactNode } from 'react'
import { CalendarClock, Link2, Timer } from 'lucide-react'
import Badge, { statusLabel } from '@/components/common/Badge'
import Card from '@/components/common/Card'
import { formatDate, isPast } from '@/utils/dates'
import { cn } from '@/utils/cn'

/**
 * StudyTaskCard — one personal study task.
 *
 * Props (structurally compatible with `StudyTaskResponse`,
 * see `docs/api-integration.md` §8):
 *
 * task : { id, title, description?, priority, status, dueDate?,
 *          estimatedHours, assignmentTitle?, createdAt, updatedAt }
 *
 * onStatusChange : quick status control — the parent decides which
 *                  transitions are legal (the backend validates the matrix,
 *                  see `docs/api-integration.md` §7.6) and passes them as
 *                  `availableStatuses`.
 * availableStatuses: rendered as a <select> when provided.
 * actions : free-form trailing controls (edit / delete).
 * variant : 'default' | 'compact'.
 */
export interface StudyTaskCardProps {
  task: {
    id: string
    title: string
    description?: string | null
    priority: string
    status: string
    dueDate?: string | null
    estimatedHours?: number | null
    assignmentTitle?: string | null
    createdAt?: string
    updatedAt?: string
  }
  availableStatuses?: Array<{ value: string; label: string }>
  onStatusChange?: (status: string) => void
  statusBusy?: boolean
  actions?: ReactNode
  variant?: 'default' | 'compact'
  className?: string
}

export default function StudyTaskCard({
  task,
  availableStatuses,
  onStatusChange,
  statusBusy = false,
  actions,
  variant = 'default',
  className,
}: StudyTaskCardProps) {
  const isCompact = variant === 'compact'
  const overdue =
    task.status !== 'COMPLETED' &&
    task.status !== 'CANCELLED' &&
    isPast(task.dueDate)

  return (
    <Card className={cn('flex flex-col gap-3', className)}>
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h3
            className={cn(
              'font-semibold text-slate-900',
              isCompact ? 'text-sm' : 'text-base',
              task.status === 'COMPLETED' && 'text-slate-400 line-through',
            )}
          >
            {task.title}
          </h3>
          {task.assignmentTitle ? (
            <p className="mt-0.5 flex items-center gap-1 text-sm text-slate-500">
              <Link2 className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span className="truncate">{task.assignmentTitle}</span>
            </p>
          ) : null}
        </div>
        <div className="flex shrink-0 flex-wrap items-center justify-end gap-1.5">
          <Badge status={task.priority} />
          <Badge status={task.status} dot />
        </div>
      </div>

      {!isCompact && task.description ? (
        <p className="line-clamp-3 text-sm leading-6 text-slate-500">
          {task.description}
        </p>
      ) : null}

      <div className="flex flex-wrap items-center gap-x-4 gap-y-2 text-sm">
        <span
          className={cn(
            'flex items-center gap-1.5',
            overdue ? 'font-medium text-danger-600' : 'text-slate-500',
          )}
        >
          <CalendarClock className="h-4 w-4 shrink-0" aria-hidden="true" />
          {task.dueDate ? formatDate(task.dueDate) : 'No due date'}
          {overdue ? <span className="ml-1 text-xs uppercase">overdue</span> : null}
        </span>

        {typeof task.estimatedHours === 'number' ? (
          <span className="flex items-center gap-1.5 text-slate-500">
            <Timer className="h-4 w-4 shrink-0" aria-hidden="true" />
            {task.estimatedHours} h
          </span>
        ) : null}
      </div>

      {(availableStatuses && availableStatuses.length > 0) || actions ? (
        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3">
          {availableStatuses && availableStatuses.length > 0 && onStatusChange ? (
            <label className="flex items-center gap-2 text-sm text-slate-500">
              <span className="sr-only">Change status for {task.title}</span>
              <select
                value={task.status}
                disabled={statusBusy}
                onChange={(event) => onStatusChange(event.target.value)}
                className="h-8 rounded-lg border border-slate-300 bg-white px-2 text-sm text-slate-700 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100 disabled:opacity-60"
              >
                {availableStatuses.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </select>
              <span className="text-xs text-slate-400">
                {statusLabel(task.status)}
              </span>
            </label>
          ) : (
            <span />
          )}
          {actions ? <div className="flex flex-wrap gap-2">{actions}</div> : null}
        </div>
      ) : null}
    </Card>
  )
}
