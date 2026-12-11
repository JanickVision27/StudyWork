import { useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, Inbox, MessageSquare, Trophy } from 'lucide-react'
import { useSearchParams } from 'react-router-dom'
import Badge, { statusLabel } from '@/components/common/Badge'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import Textarea from '@/components/common/Textarea'
import { useToast } from '@/components/common/Toast'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { classroomService } from '@/services/classroomService'
import { feedbackService } from '@/services/feedbackService'
import { getErrorMessage } from '@/services/api'
import { submissionService } from '@/services/submissionService'
import type { AssignmentSummaryResponse } from '@/types/assignment'
import { formatDate, formatDateTime } from '@/utils/dates'

/**
 * TeacherGrading — `/teacher/grading`.
 *
 * The backend has **no pending-submissions endpoint and no AI grading**
 * (see `API_INTEGRATION.md` §7.4/§7.5), so the queue is assembled from
 * endpoints that do exist:
 *
 *   GET /classrooms                         → the teacher's classrooms
 *   GET /assignments/classroom/{id}         → their assignments
 *   GET /submissions/assignment/{id}        → submissions per assignment (teacher-only)
 *   GET /feedback/{submissionId}            → marks already awarded (404 → none)
 *   GET /submissions/{id}/attempts          → the attempt history to read
 *   POST /feedback/{submissionId}           → grade (submission → GRADED)
 *   PUT  /feedback/{feedbackId}             → correct an existing grade
 *
 * "Needs a grade" = `SubmissionStatus` ≠ `GRADED`. Reachable directly as
 * `/teacher/grading?submission=<id>` — TeacherSubmissions links there.
 */
const NEEDS_GRADE = new Set(['SUBMITTED', 'LATE', 'RESUBMISSION_REQUESTED'])

interface QueueRow {
  submissionId: string
  assignmentId: string
  assignmentTitle: string
  totalMarks: number
  classroomName: string
  studentName: string
  submittedAt: string | null
  status: string
}

type Filter = 'pending' | 'graded' | 'all'

export default function TeacherGrading() {
  useDocumentTitle('Grading')
  const queryClient = useQueryClient()
  const [searchParams, setSearchParams] = useSearchParams()

  const [selectedId, setSelectedId] = useState<string | null>(null)
  const [filter, setFilter] = useState<Filter>('pending')

  const queueQuery = useQuery({
    queryKey: ['grading', 'queue'],
    queryFn: async (): Promise<QueueRow[]> => {
      const classrooms = await classroomService.getAll()

      const assignmentPages = await Promise.allSettled(
        classrooms.map((classroom) =>
          assignmentService.getByClassroom(classroom.id, 0, 100),
        ),
      )

      const scoped: Array<{
        assignment: AssignmentSummaryResponse
        classroomName: string
      }> = []
      assignmentPages.forEach((result, index) => {
        if (result.status !== 'fulfilled') return
        result.value.content.forEach((assignment) =>
          scoped.push({
            assignment,
            classroomName: classrooms[index].className,
          }),
        )
      })

      const submissionLists = await Promise.allSettled(
        scoped.map((item) =>
          submissionService.getByAssignment(item.assignment.id),
        ),
      )

      const rows: QueueRow[] = []
      submissionLists.forEach((result, index) => {
        if (result.status !== 'fulfilled') return
        const { assignment, classroomName } = scoped[index]
        result.value.forEach((submission) =>
          rows.push({
            submissionId: submission.id,
            assignmentId: assignment.id,
            assignmentTitle: assignment.title,
            totalMarks: assignment.totalMarks,
            classroomName,
            studentName: submission.studentName,
            submittedAt: submission.submittedAt,
            status: submission.status,
          }),
        )
      })

      return rows.sort(
        (a, b) =>
          new Date(b.submittedAt ?? 0).getTime() -
          new Date(a.submittedAt ?? 0).getTime(),
      )
    },
  })

  const rows = queueQuery.data ?? []

  const visible = useMemo(() => {
    if (filter === 'pending') return rows.filter((r) => NEEDS_GRADE.has(r.status))
    if (filter === 'graded') return rows.filter((r) => !NEEDS_GRADE.has(r.status))
    return rows
  }, [rows, filter])

  const pendingCount = rows.filter((r) => NEEDS_GRADE.has(r.status)).length
  const selected = visible.find((row) => row.submissionId === selectedId) ?? null

  // Deep link from the submissions list.
  const linkedId = searchParams.get('submission')
  useEffect(() => {
    if (linkedId) {
      setSelectedId(linkedId)
      setFilter('all')
    }
  }, [linkedId])

  // Keep a valid selection as the queue/filter changes.
  useEffect(() => {
    if (visible.length === 0) {
      if (selectedId !== null && !rows.some((r) => r.submissionId === selectedId)) {
        setSelectedId(null)
      }
      return
    }
    if (!visible.some((row) => row.submissionId === selectedId)) {
      setSelectedId(visible[0].submissionId)
    }
  }, [visible, selectedId, rows])

  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: ['grading'] })
    await queryClient.invalidateQueries({ queryKey: ['feedback'] })
    await queryClient.invalidateQueries({ queryKey: ['submissions'] })
    await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
    if (linkedId) setSearchParams({}, { replace: true })
  }

  if (queueQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label="Loading grading queue">
        <Skeleton variant="title" width="10rem" height="1.75rem" />
        <div className="grid gap-4 lg:grid-cols-[22rem_1fr]">
          <Skeleton variant="rect" height="24rem" />
          <Skeleton variant="rect" height="24rem" />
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
              {
                id: 'graded',
                label: `Graded (${rows.length - pendingCount})`,
              },
              { id: 'all', label: `All (${rows.length})` },
            ] as const
          ).map((chip) => (
            <button
              key={chip.id}
              type="button"
              onClick={() => setFilter(chip.id)}
              aria-pressed={filter === chip.id}
              className={`rounded-full px-3 py-1.5 text-sm font-medium transition ${
                filter === chip.id
                  ? 'bg-primary-600 text-white'
                  : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50'
              }`}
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
        />
      ) : (
        <div className="grid gap-4 lg:grid-cols-[22rem_1fr]">
          {/* Queue */}
          <div className="rounded-xl border border-slate-200 bg-white p-2 shadow-card">
            <ul className="max-h-[36rem] space-y-1 overflow-y-auto">
              {visible.map((row) => {
                const active = row.submissionId === selectedId
                return (
                  <li key={row.submissionId}>
                    <button
                      type="button"
                      onClick={() => setSelectedId(row.submissionId)}
                      className={`w-full rounded-lg px-3 py-2.5 text-left transition ${
                        active ? 'bg-primary-50 ring-1 ring-primary-200' : 'hover:bg-slate-50'
                      }`}
                    >
                      <p className="truncate text-sm font-medium text-slate-800">
                        {row.studentName}
                      </p>
                      <p className="truncate text-xs text-slate-500">
                        {row.assignmentTitle}
                      </p>
                      <p className="mt-1 truncate text-xs text-slate-400">
                        {row.classroomName} ·{' '}
                        {row.submittedAt ? formatDate(row.submittedAt) : '—'}
                      </p>
                    </button>
                  </li>
                )
              })}
            </ul>
          </div>

          {/* Panel */}
          {selected ? (
            <GradePanel key={selected.submissionId} row={selected} onDone={invalidate} />
          ) : (
            <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-card">
              <p className="text-sm text-slate-500">Select a submission to grade.</p>
            </div>
          )}
        </div>
      )}
    </div>
  )
}

function GradePanel({
  row,
  onDone,
}: {
  row: QueueRow
  onDone: () => Promise<void>
}) {
  const toast = useToast()

  const feedbackQuery = useQuery({
    queryKey: ['feedback', row.submissionId],
    queryFn: () => feedbackService.get(row.submissionId),
    retry: false,
  })

  const attemptsQuery = useQuery({
    queryKey: ['submissions', row.submissionId, 'attempts'],
    queryFn: () => submissionService.getAttempts(row.submissionId),
    retry: false,
  })

  const existing = feedbackQuery.data ?? null

  const [marks, setMarks] = useState('')
  const [comments, setComments] = useState('')
  const [seeded, setSeeded] = useState(false)

  // Seed the form once real feedback arrives (never overwrite typing).
  useEffect(() => {
    if (seeded || !existing) return
    setMarks(String(existing.marksAwarded))
    setComments(existing.comments ?? '')
    setSeeded(true)
  }, [existing, seeded])

  const gradeMutation = useMutation({
    mutationFn: async () => {
      const payload = { marksAwarded: Number(marks), comments: comments.trim() }
      return existing
        ? feedbackService.update(existing.id, payload)
        : feedbackService.grade(row.submissionId, payload)
    },
    onSuccess: async () => {
      await onDone()
      toast.success(
        existing ? 'Grade updated' : `Grade saved for ${row.studentName}`,
      )
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const numericMarks = Number(marks)
  const marksValid =
    marks !== '' &&
    Number.isFinite(numericMarks) &&
    numericMarks >= 0 &&
    numericMarks <= row.totalMarks

  const attempts = attemptsQuery.data ?? []
  const latest = attempts.length > 0 ? attempts[attempts.length - 1] : null

  return (
    <div className="space-y-4 rounded-xl border border-slate-200 bg-white p-5 shadow-card">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-base font-semibold text-slate-900">
            {row.studentName}
          </h2>
          <p className="text-sm text-slate-500">
            {row.assignmentTitle} · {row.classroomName}
          </p>
        </div>
        <Badge status={row.status} dot />
      </div>

      <dl className="grid gap-3 rounded-lg bg-slate-50 p-3 text-sm sm:grid-cols-3">
        <div>
          <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
            Submitted
          </dt>
          <dd className="text-slate-700">
            {row.submittedAt ? formatDateTime(row.submittedAt) : '—'}
          </dd>
        </div>
        <div>
          <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
            Maximum marks
          </dt>
          <dd className="text-slate-700">{row.totalMarks}</dd>
        </div>
        <div>
          <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
            Attempts
          </dt>
          <dd className="text-slate-700">{attempts.length || '—'}</dd>
        </div>
      </dl>

      {/* Submitted work */}
      <section className="rounded-lg border border-slate-200 p-3">
        <h3 className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-slate-400">
          <MessageSquare className="h-3.5 w-3.5" aria-hidden="true" />
          Latest attempt
        </h3>

        {attemptsQuery.isLoading ? (
          <Skeleton variant="text" lines={3} className="mt-2" />
        ) : attemptsQuery.error ? (
          <p className="mt-2 text-sm text-slate-500">
            Could not load the submission content.{' '}
            {attemptsQuery.error instanceof Error
              ? attemptsQuery.error.message
              : ''}
          </p>
        ) : !latest ? (
          <p className="mt-2 text-sm text-slate-500">
            This submission has no readable content.
          </p>
        ) : (
          <div className="mt-2 space-y-3">
            <p className="text-sm leading-6 whitespace-pre-wrap text-slate-700">
              {latest.textResponse || (
                <span className="text-slate-400">No written response.</span>
              )}
            </p>
            {latest.fileUrl ? (
              <a
                href={latest.fileUrl}
                target="_blank"
                rel="noreferrer"
                className="block truncate text-sm text-primary-600 underline-offset-2 hover:underline"
              >
                {latest.fileUrl}
              </a>
            ) : null}
            {latest.externalLink ? (
              <a
                href={latest.externalLink}
                target="_blank"
                rel="noreferrer"
                className="block truncate text-sm text-primary-600 underline-offset-2 hover:underline"
              >
                {latest.externalLink}
              </a>
            ) : null}
          </div>
        )}
      </section>

      {/* Existing grade */}
      {existing ? (
        <div className="rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm">
          <p className="font-medium text-slate-700">
            Current grade:{' '}
            <span className="text-slate-900">
              {existing.marksAwarded} / {row.totalMarks}
            </span>{' '}
            <span className="text-slate-400">— editing saves an update</span>
          </p>
          {existing.comments ? (
            <p className="mt-1 leading-6 text-slate-600">{existing.comments}</p>
          ) : null}
        </div>
      ) : null}

      {/* Grade form */}
      <form
        onSubmit={(event) => {
          event.preventDefault()
          if (marksValid) gradeMutation.mutate()
        }}
        noValidate
        className="space-y-4"
      >
        <div className="grid gap-4 sm:grid-cols-[10rem_1fr]">
          <label className="block">
            <span className="mb-1.5 block text-sm font-medium text-slate-700">
              Marks <span className="text-danger-500">*</span>
            </span>
            <input
              type="number"
              min={0}
              max={row.totalMarks}
              step="0.5"
              value={marks}
              onChange={(event) => setMarks(event.target.value)}
              required
              aria-label="Marks awarded"
              className={`w-full rounded-lg border bg-white px-3 py-2.5 text-sm text-slate-900 focus:outline-none focus:ring-2 ${
                marks !== '' && !marksValid
                  ? 'border-danger-300 focus:border-danger-500 focus:ring-danger-500/20'
                  : 'border-slate-200 focus:border-primary-500 focus:ring-primary-500/20'
              }`}
            />
            <span className="mt-1 block text-xs text-slate-400">
              0 – {row.totalMarks}
            </span>
          </label>

          <Textarea
            label="Comments"
            rows={5}
            showCount
            maxLength={4000}
            value={comments}
            onChange={(event) => setComments(event.target.value)}
            placeholder="What did the student do well, and what should they improve?"
          />
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <Button
            type="submit"
            disabled={!marksValid || gradeMutation.isPending}
            loading={gradeMutation.isPending}
            leftIcon={<Trophy className="h-4 w-4" aria-hidden="true" />}
          >
            {existing ? 'Update grade' : 'Submit grade'}
          </Button>
          {marksValid ? (
            <span className="flex items-center gap-1 text-xs text-success-600">
              <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
              Ready to save
            </span>
          ) : null}
        </div>
      </form>

      {gradeMutation.isError ? (
        <ErrorMessage message={getErrorMessage(gradeMutation.error)} />
      ) : null}

      <p className="text-xs text-slate-400">
        Current status: {statusLabel(row.status)}. Submitting a grade moves the
        submission to {statusLabel('GRADED')}.
      </p>
    </div>
  )
}
