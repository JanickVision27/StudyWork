import type { KeyboardEvent, MouseEvent, ReactNode } from 'react'
import { BookOpen, Hash, Users } from 'lucide-react'
import Badge from '@/components/common/Badge'
import Card from '@/components/common/Card'
import { cn } from '@/utils/cn'

/**
 * ClassroomCard — one classroom in the student/teacher grid.
 *
 * Props (structurally compatible with `ClassroomResponse`,
 * see `docs/api-integration.md` §8):
 *
 * classroom : { id, className, description?, joinCode?, isActive,
 *               memberCount, teacherName?, createdAt }
 * action    : trailing controls (Open / Edit / Delete / Copy code)
 * onClick   : whole-card navigation
 * showJoinCode: renders the 7-char code with a copy button (teacher view)
 *
 * Variants: 'default' | 'compact' (denser, no description).
 */
export interface ClassroomCardProps {
  classroom: {
    id: string
    className: string
    description?: string | null
    joinCode?: string | null
    isActive?: boolean
    memberCount?: number
    teacherName?: string | null
    createdAt?: string
  }
  /** Role of the viewer — students never see the join code. */
  viewerRole?: 'STUDENT' | 'TEACHER'
  action?: ReactNode
  onClick?: () => void
  variant?: 'default' | 'compact'
  className?: string
}

export default function ClassroomCard({
  classroom,
  viewerRole = 'STUDENT',
  action,
  onClick,
  variant = 'default',
  className,
}: ClassroomCardProps) {
  const isCompact = variant === 'compact'
  const canSeeCode = viewerRole === 'TEACHER' && classroom.joinCode

  const handleCardClick = (event: MouseEvent<HTMLDivElement>) => {
    // Let nested action controls (copy, edit, etc.) handle their own clicks.
    if ((event.target as HTMLElement).closest('button, a, input, select, textarea, [role="button"]') !== event.currentTarget) return
    onClick?.()
  }

  const handleCardKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.target !== event.currentTarget) return
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault()
      onClick?.()
    }
  }

  const body = (
    <>
      <div className="flex items-start justify-between gap-3">
        <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-primary-50 text-primary-600">
          <BookOpen className="h-5 w-5" aria-hidden="true" />
        </span>
        <div className="flex flex-wrap items-center justify-end gap-2">
          {canSeeCode ? (
            <span className="inline-flex items-center gap-1 rounded-full border border-slate-200 bg-slate-50 px-2 py-0.5 font-mono text-xs font-semibold tracking-wider text-slate-700">
              <Hash className="h-3 w-3" aria-hidden="true" />
              {classroom.joinCode}
            </span>
          ) : null}
          <Badge tone={classroom.isActive === false ? 'warning' : 'success'}>
            {classroom.isActive === false ? 'Inactive' : 'Active'}
          </Badge>
        </div>
      </div>

      <h3
        className={cn(
          'mt-3 font-semibold text-slate-900',
          isCompact ? 'text-sm' : 'text-base',
        )}
      >
        {classroom.className}
      </h3>

      {classroom.teacherName ? (
        <p className="mt-0.5 text-sm text-slate-500">
          Taught by {classroom.teacherName}
        </p>
      ) : null}

      {!isCompact && classroom.description ? (
        <p className="mt-2 line-clamp-2 text-sm leading-6 text-slate-500">
          {classroom.description}
        </p>
      ) : null}

      <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
        <span className="flex items-center gap-1.5 text-sm text-slate-500">
          <Users className="h-4 w-4" aria-hidden="true" />
          {classroom.memberCount ?? 0}{' '}
          {classroom.memberCount === 1 ? 'member' : 'members'}
        </span>
        {action ? <div className="flex flex-wrap gap-2">{action}</div> : null}
      </div>
    </>
  )

  if (onClick) {
    return (
      <div
        role="button"
        tabIndex={0}
        onClick={handleCardClick}
        onKeyDown={handleCardKeyDown}
        className={cn(
          'block w-full rounded-xl border border-slate-200 bg-white p-5 text-left shadow-card',
          'transition-shadow hover:-translate-y-0.5 hover:shadow-md hover:ring-1 hover:ring-primary-100',
          'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary-500',
          className,
        )}
      >
        {body}
      </div>
    )
  }

  return (
    <Card hover className={cn('block', className)}>
      {body}
    </Card>
  )
}
