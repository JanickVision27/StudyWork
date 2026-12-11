import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { ChevronDown, FileCheck2, History, Send, Trophy } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import SubmissionCard from '@/components/cards/SubmissionCard'
import Badge, { statusLabel } from '@/components/common/Badge'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import SubmitAssignmentModal from '@/components/assignment/SubmitAssignmentModal'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { classroomService } from '@/services/classroomService'
import { feedbackService } from '@/services/feedbackService'
import { submissionService } from '@/services/submissionService'
import type { FeedbackResponse } from '@/types/feedback'
import type { SubmissionResponse } from '@/types/submission'
import { cn } from '@/utils/cn'
import { formatDate, formatDateTime } from '@/utils/dates'

/**
 * MySubmissions — every assignment the student has actually submitted.
 *
 * There is no "list all my submissions" endpoint (see `docs/api-integration.md`
 * §10), so the list is derived: the student's assignments ×
 * `GET /submissions/my/assignment/{id}` in one parallel batch (404 → not
 * submitted), then feedback for the graded ones.
 *
 * Each row expands into a detail panel that lazily loads
 * `GET /submissions/{id}/attempts` (full attempt history) plus the teacher's
 * feedback, and offers **Resubmit** when the backend still allows it —
 * a resubmission appends attempt N+1 and never overwrites an earlier one
 * (`POST /submissions/{id}/resubmit`).
 */
interface Row {
  assignmentId: string
  assignmentTitle: string
  assignmentStatus: string
  classroomName: string
  submission: SubmissionResponse
  feedback: FeedbackResponse | null
}

export default function MySubmissions() {
  useDocumentTitle('My submissions')
  const navigate = useNavigate()

  const [expandedId, setExpandedId] = useState<string | null>(null)
  const [resubmitTarget, setResubmitTarget] = useState<Row | null>(null)

  const assignmentsQuery = useQuery({
    queryKey: ['assignments', 'all'],
    queryFn: () => assignmentService.getAll(0, 100),
  })

  const classroomsQuery = useQuery({
    queryKey: ['classrooms', 'all'],
    queryFn: () => classroomService.getAll(),
  })

  const classroomNameById = useMemo(() => {
    const map = new Map<string, string>()
    classroomsQuery.data?.forEach((classroom) =>
      map.set(classroom.id, classroom.className),
    )
    return map
  }, [classroomsQuery.data])

  const assignmentIds = useMemo(
    () => assignmentsQuery.data?.content.map((item) => item.id) ?? [],
    [assignmentsQuery.data],
  )

  const rowsQuery = useQuery({
    queryKey: ['submissions', 'mine-all', assignmentIds],
    queryFn: async (): Promise<Row[]> => {
      const results = await Promise.allSettled(
        assignmentIds.map((id) => submissionService.getMine(id)),
      )

      const submitted: Row[] = []
      assignmentIds.forEach((id, index) => {
        const result = results[index]
        if (result?.status !== 'fulfilled' || !result.value) return
        const assignment = assignmentsQuery.data?.content.find((a) => a.id === id)
        submitted.push({
          assignmentId: id,
          assignmentTitle: assignment?.title ?? 'Assignment',
          assignmentStatus: assignment?.status ?? 'PUBLISHED',
          classroomName: classroomNameById.get(assignment?.classroomId ?? '') ?? '',
          submission: result.value,
          feedback: null,
        })
      })

      // Grades only exist for GRADED submissions — fetch just those.
      const gradedIndexes = submitted
        .map((row, index) => ({ row, index }))
        .filter(({ row }) => row.submission.status === 'GRADED')
        .map(({ index }) => index)

      const feedbackResults = await Promise.allSettled(
        gradedIndexes.map((index) =>
          feedbackService.get(submitted[index].submission.id),
        ),
      )
      gradedIndexes.forEach((rowIndex, position) => {
        const result = feedbackResults[position]
        if (result?.status === 'fulfilled') {
          submitted[rowIndex].feedback = result.value
        }
      })

      return submitted.sort(
        (a, b) =>
          new Date(b.submission.submittedAt ?? 0).getTime() -
          new Date(a.submission.submittedAt ?? 0).getTime(),
      )
    },
    enabled: assignmentIds.length > 0,
  })

  if (assignmentsQuery.isLoading || rowsQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label="Loading submissions">
        <Skeleton variant="title" width="12rem" height="1.75rem" />
        <div className="grid gap-4 sm:grid-cols-2">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} variant="card" />
          ))}
        </div>
      </div>
    )
  }

  if (assignmentsQuery.error || rowsQuery.error) {
    const error = assignmentsQuery.error ?? rowsQuery.error
    return (
      <ErrorMessage
        size="lg"
        title="Could not load your submissions"
        message={error instanceof Error ? error.message : 'Unknown error'}
        onRetry={() => {
          void assignmentsQuery.refetch()
          void rowsQuery.refetch()
        }}
      />
    )
  }

  const rows = rowsQuery.data ?? []

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">
          My submissions
        </h1>
        <p className="mt-1 text-sm text-slate-500">
          {rows.length === 0
            ? 'You have not submitted any work yet.'
            : `${rows.length} submission${rows.length === 1 ? '' : 's'} across your classes`}
        </p>
      </div>

      {rows.length === 0 ? (
        <EmptyState
          icon={<FileCheck2 className="h-6 w-6" />}
          title="No submissions yet"
          description="Open an assignment and submit your work — it will appear here with its grade."
          action={
            <Button onClick={() => navigate('/student/assignments')}>
              Browse assignments
            </Button>
          }
        />
      ) : (
        <div className="space-y-4">
          {rows.map((row) => {
            const expanded = expandedId === row.submission.id
            const canResubmit =
              row.submission.status !== 'GRADED' &&
              row.assignmentStatus !== 'ARCHIVED'
            return (
              <div key={row.submission.id} className="rounded-xl">
                <SubmissionCard
                  submission={row.submission}
                  assignmentTitle={row.assignmentTitle}
                  meta={row.classroomName || undefined}
                  grade={
                    row.feedback
                      ? {
                          marksAwarded: row.feedback.marksAwarded,
                          comments: row.feedback.comments,
                        }
                      : undefined
                  }
                  actions={
                    <>
                      <Button
                        variant="secondary"
                        size="sm"
                        leftIcon={
                          <ChevronDown
                            className={cn(
                              'h-4 w-4 transition-transform',
                              expanded && 'rotate-180',
                            )}
                            aria-hidden="true"
                          />
                        }
                        onClick={() =>
                          setExpandedId(expanded ? null : row.submission.id)
                        }
                        aria-expanded={expanded}
                      >
                        {expanded ? 'Hide details' : 'View details'}
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => navigate(`/student/assignments/${row.assignmentId}`)}
                      >
                        Open assignment
                      </Button>
                      {canResubmit ? (
                        <Button
                          size="sm"
                          leftIcon={<Send className="h-4 w-4" aria-hidden="true" />}
                          onClick={() => setResubmitTarget(row)}
                        >
                          Resubmit
                        </Button>
                      ) : null}
                      {row.feedback ? (
                        <span className="ml-auto flex items-center gap-1 text-xs text-success-600">
                          <Trophy className="h-3.5 w-3.5" aria-hidden="true" />
                          {row.feedback.marksAwarded} marks
                        </span>
                      ) : null}
                    </>
                  }
                />

                {expanded ? (
                  <SubmissionDetail row={row} />
                ) : null}
              </div>
            )
          })}
        </div>
      )}

      <SubmitAssignmentModal
        open={resubmitTarget !== null}
        onClose={() => setResubmitTarget(null)}
        assignmentId={resubmitTarget?.assignmentId ?? ''}
        submission={resubmitTarget?.submission ?? null}
        onSaved={() => {
          void rowsQuery.refetch()
          setExpandedId(resubmitTarget?.submission.id ?? null)
        }}
      />
    </div>
  )
}

/**
 * Expanded detail for one submission: assignment info, status, attempt
 * history, latest attempt content and the teacher's feedback. The attempts
 * are only fetched once the panel is opened.
 */
function SubmissionDetail({ row }: { row: Row }) {
  const attemptsQuery = useQuery({
    queryKey: ['submissions', row.submission.id, 'attempts'],
    queryFn: () => submissionService.getAttempts(row.submission.id),
    staleTime: 30_000,
  })

  const attempts = attemptsQuery.data ?? []
  const latest = row.submission.latestAttempt

  return (
    <div className="mt-3 space-y-4 rounded-xl border border-slate-200 bg-slate-50/60 p-4">
      {/* Assignment + status */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-sm font-semibold text-slate-900">
            {row.assignmentTitle}
          </h3>
          <p className="text-xs text-slate-500">
            {row.classroomName ? `${row.classroomName} · ` : ''}
            Submitted{' '}
            {row.submission.submittedAt
              ? formatDateTime(row.submission.submittedAt)
              : '—'}
          </p>
        </div>
        <Badge status={row.submission.status} dot />
      </div>

      {/* Latest attempt content */}
      <section className="rounded-lg border border-slate-200 bg-white p-3">
        <h4 className="text-xs font-semibold uppercase tracking-wide text-slate-400">
          Latest attempt content
        </h4>
        {latest ? (
          <div className="mt-2 space-y-2 text-sm leading-6 text-slate-700">
            <p className="whitespace-pre-wrap">
              {latest.textResponse || 'No written response.'}
            </p>
            {latest.fileUrl ? (
              <a
                href={latest.fileUrl}
                target="_blank"
                rel="noreferrer noopener"
                className="block truncate text-primary-600 hover:underline"
              >
                {latest.fileUrl}
              </a>
            ) : null}
            {latest.externalLink ? (
              <a
                href={latest.externalLink}
                target="_blank"
                rel="noreferrer noopener"
                className="block truncate text-primary-600 hover:underline"
              >
                {latest.externalLink}
              </a>
            ) : null}
          </div>
        ) : (
          <p className="mt-2 text-sm text-slate-500">No content recorded.</p>
        )}
      </section>

      {/* Attempt history */}
      <section className="rounded-lg border border-slate-200 bg-white p-3">
        <h4 className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-slate-400">
          <History className="h-3.5 w-3.5" aria-hidden="true" />
          Attempt history
        </h4>
        {attemptsQuery.isLoading ? (
          <Skeleton variant="text" lines={3} className="mt-2" />
        ) : attemptsQuery.error ? (
          <ErrorMessage
            size="sm"
            title="Could not load attempts"
            message={
              attemptsQuery.error instanceof Error
                ? attemptsQuery.error.message
                : 'Unknown error'
            }
            onRetry={() => void attemptsQuery.refetch()}
          />
        ) : attempts.length === 0 ? (
          <p className="mt-2 text-sm text-slate-500">No attempts recorded.</p>
        ) : (
          <ol className="mt-2 space-y-2">
            {attempts.map((attempt) => (
              <li
                key={attempt.id}
                className="rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="text-sm font-medium text-slate-800">
                    Attempt #{attempt.attemptNumber}
                  </span>
                  <span className="text-xs text-slate-500">
                    {formatDateTime(attempt.submittedAt)}
                  </span>
                </div>
                <p className="mt-1 whitespace-pre-wrap text-sm leading-6 text-slate-600">
                  {attempt.textResponse || 'No written response.'}
                </p>
                <div className="mt-1.5 flex flex-wrap gap-x-4 gap-y-1 text-xs">
                  {attempt.fileUrl ? (
                    <a
                      href={attempt.fileUrl}
                      target="_blank"
                      rel="noreferrer noopener"
                      className="text-primary-600 hover:underline"
                    >
                      File link
                    </a>
                  ) : null}
                  {attempt.externalLink ? (
                    <a
                      href={attempt.externalLink}
                      target="_blank"
                      rel="noreferrer noopener"
                      className="text-primary-600 hover:underline"
                    >
                      External link
                    </a>
                  ) : null}
                </div>
              </li>
            ))}
          </ol>
        )}
      </section>

      {/* Teacher feedback */}
      <section className="rounded-lg border border-slate-200 bg-white p-3">
        <h4 className="text-xs font-semibold uppercase tracking-wide text-slate-400">
          Teacher feedback
        </h4>
        {row.submission.status !== 'GRADED' ? (
          <p className="mt-2 text-sm text-slate-500">
            Not graded yet — you will see marks and comments here once your
            teacher grades this submission.
          </p>
        ) : row.feedback ? (
          <div className="mt-2">
            <p className="text-sm font-semibold text-slate-800">
              {row.feedback.marksAwarded} marks
            </p>
            <p className="mt-1 whitespace-pre-wrap text-sm leading-6 text-slate-600">
              {row.feedback.comments || 'No written comments.'}
            </p>
            <p className="mt-2 text-xs text-slate-400">
              {row.feedback.teacherName ? `${row.feedback.teacherName} · ` : ''}
              {row.feedback.createdAt
                ? formatDate(row.feedback.createdAt)
                : ''}
            </p>
          </div>
        ) : (
          <p className="mt-2 text-sm text-slate-500">
            Feedback could not be loaded.{' '}
            {statusLabel(row.submission.status)}
          </p>
        )}
      </section>
    </div>
  )
}
