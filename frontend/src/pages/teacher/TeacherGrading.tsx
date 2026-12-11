import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { CheckCircle2, Inbox, Trophy } from 'lucide-react'
import Badge, { statusLabel } from '@/components/common/Badge'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import {
  needsGrade,
  useGradingQueue,
  type GradingQueueRow,
} from '@/hooks/useGradingQueue'
import { cn } from '@/utils/cn'
import { formatDate } from '@/utils/dates'

/**
 * TeacherGrading — `/teacher/grading`.
 *
 * The queue itself comes from `useGradingQueue` (there is no pending-
 * submissions endpoint — see `docs/api-integration.md` §7.4). Selecting a row
 * opens the full grading view at `/teacher/grading/:submissionId`, which is
 * where marks and feedback are entered; this page is only the list.
 */
type Filter = 'pending' | 'graded' | 'all'

export default function TeacherGrading() {
  useDocumentTitle('Grading')
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()

  const [filter, setFilter] = useState<Filter>('pending')

  const queueQuery = useGradingQueue()
  const rows = queueQuery.data ?? []

  const visible = useMemo(() => {
    if (filter === 'pending') return rows.filter((row) => needsGrade(row.status))
    if (filter === 'graded') return rows.filter((row) => !needsGrade(row.status))
    return rows
  }, [rows, filter])

  const pendingCount = rows.filter((row) => needsGrade(row.status)).length

  // Deep link from the dashboard / submissions list.
  const linkedId = searchParams.get('submission')
  useEffect(() => {
    if (linkedId) {
      navigate(`/teacher/grading/${linkedId}`, { replace: true })
      setSearchParams({}, { replace: true })
    }
  }, [linkedId, navigate, setSearchParams])

  if (queueQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label="Loading grading queue">
        <Skeleton variant="title" width="10rem" height="1.75rem" />
        <div className="space-y-3">
          {Array.from({ length: 5 }, (_, index) => (
            <Skeleton key={index} variant="rect" height="4.5rem" />
          ))}
        </div>
      </div>
    )
  }

  if (queueQuery.error) {
    return (
      <ErrorMessage
        size="lg"
        title="Could not load the grading queue"
        message={
          queueQuery.error instanceof Error
            ? queueQuery.error.message
            : 'Unknown error'
        }
        onRetry={() => void queueQuery.refetch()}
      />
    )
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Grading
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {rows.length === 0
              ? 'No submissions across your classrooms yet.'
              : `${pendingCount} of ${rows.length} submission${
                  rows.length === 1 ? '' : 's'
                } still need a grade`}
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          {(
            [
              { id: 'pending', label: `Needs a grade (${pendingCount})` },
              { id: 'graded', label: `Graded (${rows.length - pendingCount})` },
              { id: 'all', label: `All (${rows.length})` },
            ] as const
          ).map((chip) => (
            <button
              key={chip.id}
              type="button"
              onClick={() => setFilter(chip.id)}
              aria-pressed={filter === chip.id}
              className={cn(
                'rounded-full px-3 py-1.5 text-sm font-medium transition',
                filter === chip.id
                  ? 'bg-primary-600 text-white'
                  : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50',
              )}
            >
              {chip.label}
            </button>
          ))}
        </div>
      </div>

      {rows.length === 0 ? (
        <EmptyState
          icon={<Inbox className="h-6 w-6" />}
          title="Nothing to grade yet"
          description="As soon as students submit work for your assignments it appears here."
          action={
            <Button
              variant="secondary"
              onClick={() => void queueQuery.refetch()}
            >
              Refresh
            </Button>
          }
        />
      ) : visible.length === 0 ? (
        <EmptyState
          icon={<CheckCircle2 className="h-6 w-6" />}
          title={filter === 'pending' ? 'All caught up' : 'Nothing in this view'}
          description={
            filter === 'pending'
              ? 'Every submission you can see has already been graded.'
              : 'Switch the filter above to see other submissions.'
          }
          action={
            <Button variant="secondary" onClick={() => setFilter('all')}>
              Show all submissions
            </Button>
          }
        />
      ) : (
        <ul className="space-y-3">
          {visible.map((row) => (
            <li key={row.submissionId}>
              <QueueRowCard row={row} onOpen={() => navigate(`/teacher/grading/${row.submissionId}`)} />
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function QueueRowCard({
  row,
  onOpen,
}: {
  row: GradingQueueRow
  onOpen: () => void
}) {
  const graded = !needsGrade(row.status)
  return (
    <article className="rounded-xl border border-slate-200 bg-white p-4 shadow-card">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-base font-semibold text-slate-900">
              {row.studentName}
            </h2>
            <Badge status={row.status} dot />
          </div>
          <p className="mt-1 text-sm text-slate-500">
            {row.assignmentTitle} · {row.classroomName}
          </p>
          <p className="mt-0.5 text-xs text-slate-400">
            {row.submittedAt ? formatDate(row.submittedAt) : '—'} ·{' '}
            {row.totalMarks} marks available
          </p>
        </div>

        <Button
          variant={graded ? 'secondary' : 'primary'}
          size="sm"
          leftIcon={<Trophy className="h-4 w-4" aria-hidden="true" />}
          onClick={onOpen}
        >
          {graded ? 'Review' : 'Grade'} · {statusLabel(row.status)}
        </Button>
      </div>
    </article>
  )
}
