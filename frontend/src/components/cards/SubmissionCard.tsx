import type { ReactNode } from 'react'
import { CalendarClock, FileText, Layers, Link as LinkIcon } from 'lucide-react'
import Badge from '@/components/common/Badge'
import Card from '@/components/common/Card'
import { formatDate, formatRelative } from '@/utils/dates'
import { cn } from '@/utils/cn'

/**
 * SubmissionCard — one submission (student's own, or a teacher's grading row).
 *
 * Props (structurally compatible with `SubmissionResponse`,
 * see `docs/api-integration.md` §8):
 *
 * submission : { id, assignmentId, studentId?, studentName?, status,
 *                submittedAt, latestAttempt, attempts }
 * latestAttempt: { attemptNumber, textResponse?, fileUrl?, externalLink?,
 *                submittedAt } | null
 *
 * showStudent : renders the student name (teacher view)
 * grade       : { marksAwarded, comments } — shown when already graded
 * actions     : View / Grade / Resubmit buttons
 * variant     : 'default' | 'compact'
 */
export interface SubmissionCardProps {
  submission: {
    id: string
    assignmentId?: string
    studentId?: string
    studentName?: string | null
    status: string
    submittedAt?: string | null
    attempts?: number
    latestAttempt?: {
      attemptNumber?: number | null
      textResponse?: string | null
      fileUrl?: string | null
      externalLink?: string | null
      submittedAt?: string | null
    } | null
  }
  assignmentTitle?: string
  /** Extra line under the title (e.g. the classroom name). */
  meta?: ReactNode
  showStudent?: boolean
  grade?: { marksAwarded: number; comments?: string | null }
  totalMarks?: number | null
  actions?: ReactNode
  variant?: 'default' | 'compact'
  className?: string
}

export default function SubmissionCard({
  submission,
  assignmentTitle,
  meta,
  showStudent = false,
  grade,
  totalMarks,
  actions,
  variant = 'default',
  className,
}: SubmissionCardProps) {
  const isCompact = variant === 'compact'
  const attempt = submission.latestAttempt

  return (
    <Card className={cn('flex flex-col gap-3', className)}>
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          {showStudent && submission.studentName ? (
            <h3
              className={cn(
                'font-semibold text-slate-900',
                isCompact ? 'text-sm' : 'text-base',
              )}
            >
              {submission.studentName}
            </h3>
          ) : assignmentTitle ? (
            <h3
              className={cn(
                'font-semibold text-slate-900',
                isCompact ? 'text-sm' : 'text-base',
              )}
            >
              {assignmentTitle}
            </h3>
          ) : null}

          {meta ? (
            <p className="mt-0.5 truncate text-sm text-slate-500">{meta}</p>
          ) : null}

          <p className="mt-0.5 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-slate-500">
            {submission.submittedAt ? (
              <span className="flex items-center gap-1.5">
                <CalendarClock className="h-3.5 w-3.5" aria-hidden="true" />
                {formatDate(submission.submittedAt)}
                <span className="text-slate-400">
                  · {formatRelative(submission.submittedAt)}
                </span>
              </span>
            ) : null}
            <span className="flex items-center gap-1.5">
              <Layers className="h-3.5 w-3.5" aria-hidden="true" />
              {submission.attempts ?? (attempt ? 1 : 0)}{' '}
              {(submission.attempts ?? (attempt ? 1 : 0)) === 1
                ? 'attempt'
                : 'attempts'}
            </span>
          </p>
        </div>

        <div className="flex shrink-0 flex-col items-end gap-1.5">
          <Badge status={submission.status} dot />
          {attempt && typeof attempt.attemptNumber === 'number' ? (
            <span className="text-xs text-slate-400">
              #{attempt.attemptNumber}
            </span>
          ) : null}
        </div>
      </div>

      {attempt && (attempt.textResponse || attempt.fileUrl || attempt.externalLink) ? (
        <div className="rounded-lg border border-slate-100 bg-slate-50 p-3 text-sm">
          {attempt.textResponse ? (
            <p className="line-clamp-3 whitespace-pre-wrap text-slate-600">
              {attempt.textResponse}
            </p>
          ) : null}
          <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1">
            {attempt.fileUrl ? (
              <a
                href={attempt.fileUrl}
                target="_blank"
                rel="noreferrer noopener"
                className="flex items-center gap-1 text-primary-600 hover:underline"
                onClick={(event) => event.stopPropagation()}
              >
                <FileText className="h-3.5 w-3.5" aria-hidden="true" />
                Attached file
              </a>
            ) : null}
            {attempt.externalLink ? (
              <a
                href={attempt.externalLink}
                target="_blank"
                rel="noreferrer noopener"
                className="flex items-center gap-1 text-primary-600 hover:underline"
                onClick={(event) => event.stopPropagation()}
              >
                <LinkIcon className="h-3.5 w-3.5" aria-hidden="true" />
                External link
              </a>
            ) : null}
          </div>
        </div>
      ) : null}

      {grade ? (
        <div className="rounded-lg border border-success-100 bg-success-50 p-3">
          <p className="text-sm font-semibold text-success-700">
            {grade.marksAwarded}
            {typeof totalMarks === 'number' ? ` / ${totalMarks}` : ''} marks
          </p>
          {grade.comments ? (
            <p className="mt-1 text-sm leading-6 text-slate-600">{grade.comments}</p>
          ) : null}
        </div>
      ) : null}

      {actions ? (
        <div className="flex flex-wrap gap-2 border-t border-slate-100 pt-3">
          {actions}
        </div>
      ) : null}
    </Card>
  )
}
