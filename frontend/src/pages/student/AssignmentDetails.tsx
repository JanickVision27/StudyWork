import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  ArrowLeft,
  Paperclip,
  CalendarClock,
  ChevronDown,
  ChevronUp,
  FileText,
  Link as LinkIcon,
  Lightbulb,
  ListChecks,
  MessageSquare,
  Send,
  Trophy,
} from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import AiPanel from '@/components/ai/AiPanel'
import SubmitAssignmentModal from '@/components/assignment/SubmitAssignmentModal'
import { usePageCrumbs } from '@/context/LayoutContext'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { classroomService } from '@/services/classroomService'
import { feedbackService } from '@/services/feedbackService'
import { submissionService } from '@/services/submissionService'
import { isNotFound } from '@/services/api'
import { formatDateTime, formatDate, formatRelative, isPast } from '@/utils/dates'
import { cn } from '@/utils/cn'

/**
 * AssignmentDetails (student) — `/student/assignments/:id`.
 *
 * Data (all real, all permission-checked by the backend):
 *   GET /assignments/{id}                    — PUBLISHED only for students
 *   GET /classrooms/{id}                     — for the classroom name
 *   GET /submissions/my/assignment/{id}      — 404 → null (not submitted)
 *   GET /feedback/{submissionId}             — 404 → null (not graded yet)
 *   GET /submissions/{id}/attempts           — full attempt history
 *
 * Actions: **Understand with AI** and **Break down assignment** open
 * `AiPanel`; **Submit assignment** / **Resubmit** open
 * `SubmitAssignmentModal`; **View My Submission** expands the attempt
 * history inline.
 */
export default function AssignmentDetails() {
  const { id: assignmentId = '' } = useParams<{ id: string }>()
  const navigate = useNavigate()

  const [aiMode, setAiMode] = useState<'explain' | 'breakdown' | null>(null)
  const [submitOpen, setSubmitOpen] = useState(false)
  const [showAttempts, setShowAttempts] = useState(false)

  const assignmentQuery = useQuery({
    queryKey: ['assignments', assignmentId],
    queryFn: () => assignmentService.getById(assignmentId),
    enabled: Boolean(assignmentId),
  })
  const assignment = assignmentQuery.data

  const classroomQuery = useQuery({
    queryKey: ['classrooms', assignment?.classroomId],
    queryFn: () => classroomService.getById(assignment!.classroomId),
    enabled: Boolean(assignment?.classroomId),
  })

  const submissionQuery = useQuery({
    queryKey: ['submissions', 'mine', assignmentId],
    queryFn: () => submissionService.getMine(assignmentId),
    enabled: Boolean(assignmentId),
    // A missing submission is a normal state; the service translates 404 to
    // null, and this guard prevents retries if another path surfaces it.
    retry: (failureCount, error) => !isNotFound(error) && failureCount < 2,
  })
  const submission = submissionQuery.data ?? null

  const feedbackQuery = useQuery({
    queryKey: ['feedback', submission?.id],
    queryFn: () => feedbackService.get(submission!.id),
    enabled: Boolean(submission?.id),
  })

  const attemptsQuery = useQuery({
    queryKey: ['submissions', 'attempts', submission?.id],
    queryFn: () => submissionService.getAttempts(submission!.id),
    enabled: showAttempts && Boolean(submission?.id),
  })

  const assignmentTitle = assignment?.title ?? 'Assignment'
  useDocumentTitle(assignmentTitle)
  usePageCrumbs([
    { label: 'Assignments', to: '/student/assignments' },
    { label: assignmentTitle },
  ])

  if (assignmentQuery.isLoading) return <DetailsSkeleton />

  if (assignmentQuery.error || !assignment) {
    return (
      <div className="space-y-4">
        <BackButton onClick={() => navigate('/student/assignments')} />
        <ErrorMessage
          size="lg"
          title="Could not open this assignment"
          message={
            assignmentQuery.error instanceof Error
              ? assignmentQuery.error.message
              : 'The assignment does not exist or is not published.'
          }
          onRetry={() => void assignmentQuery.refetch()}
        />
      </div>
    )
  }

  const overdue = isPast(assignment.dueDate)
  const feedback = feedbackQuery.data ?? null
  const attempts = attemptsQuery.data ?? []
  const isGraded = submission?.status === 'GRADED'

  return (
    <div className="space-y-6">
      <BackButton onClick={() => navigate('/student/assignments')} />

      {/* ---------- Header ---------- */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-card">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {assignment.title}
              </h1>
              <Badge status={assignment.status} dot />
              {submission ? <Badge status={submission.status} dot /> : null}
            </div>
            <p className="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-500">
              <span>
                {classroomQuery.data?.className ?? 'Classroom'}
                {assignment.teacherName ? ` · ${assignment.teacherName}` : ''}
              </span>
            </p>
          </div>

          <div className="flex shrink-0 flex-col items-end gap-2">
            <span
              className={cn(
                'flex items-center gap-1.5 rounded-full px-3 py-1 text-sm font-medium',
                overdue
                  ? 'bg-danger-50 text-danger-700'
                  : 'bg-primary-50 text-primary-700',
              )}
            >
              <CalendarClock className="h-4 w-4" aria-hidden="true" />
              {formatRelative(assignment.dueDate)}
            </span>
            <span className="flex items-center gap-1.5 text-sm text-slate-500">
              <Trophy className="h-4 w-4" aria-hidden="true" />
              {assignment.totalMarks} marks
            </span>
          </div>
        </div>

        <dl className="mt-5 grid gap-4 border-t border-slate-100 pt-4 sm:grid-cols-3">
          <div>
            <dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">
              Due
            </dt>
            <dd className="mt-1 text-sm text-slate-700">
              {formatDateTime(assignment.dueDate)}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">
              Maximum marks
            </dt>
            <dd className="mt-1 text-sm text-slate-700">
              {assignment.totalMarks}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">
              Submission status
            </dt>
            <dd className="mt-1 text-sm text-slate-700">
              {submission ? (
                <Badge status={submission.status} dot />
              ) : (
                <Badge tone="neutral" dot>
                  Not submitted
                </Badge>
              )}
            </dd>
          </div>
        </dl>
      </section>

      {/* ---------- Content ---------- */}
      <div className="grid gap-4 lg:grid-cols-3">
        <div className="space-y-4 lg:col-span-2">
          {assignment.description ? (
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
              <h2 className="text-base font-semibold text-slate-900">
                Description
              </h2>
              <p className="mt-3 whitespace-pre-wrap text-sm leading-7 text-slate-600">
                {assignment.description}
              </p>
            </section>
          ) : null}

          {assignment.instructions ? (
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
              <h2 className="text-base font-semibold text-slate-900">
                Instructions
              </h2>
              <p className="mt-3 whitespace-pre-wrap text-sm leading-7 text-slate-600">
                {assignment.instructions}
              </p>
            </section>
          ) : null}

          {!assignment.description && !assignment.instructions ? (
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
              <EmptyState
                size="sm"
                title="No written details"
                description="Your teacher did not add a description or instructions."
              />
            </section>
          ) : null}

          {/* Attachments (read-only — the backend has no upload endpoint) */}
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
            <h2 className="text-base font-semibold text-slate-900">
              Attachments
            </h2>
            {assignment.attachments && assignment.attachments.length > 0 ? (
              <ul className="mt-3 space-y-2">
                {assignment.attachments.map((attachment) => (
                  <li key={attachment.id}>
                    <a
                      href={attachment.fileUrl}
                      target="_blank"
                      rel="noreferrer noopener"
                      className="flex items-center gap-2 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5 text-sm text-primary-600 hover:bg-slate-100"
                    >
                      <FileText className="h-4 w-4 shrink-0" aria-hidden="true" />
                      <span className="truncate">{attachment.fileName}</span>
                    </a>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="mt-3 flex items-center gap-2 text-sm text-slate-500">
                <Paperclip className="h-4 w-4" aria-hidden="true" />
                No attachments for this assignment.
              </p>
            )}
          </section>

          {/* ---------- My submission ---------- */}
          {submission ? (
            <section
              id="my-submission-anchor"
              className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
            >
              <div className="flex flex-wrap items-center justify-between gap-3">
                <h2 className="text-base font-semibold text-slate-900">
                  My submission
                </h2>
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => setShowAttempts((open) => !open)}
                  rightIcon={
                    showAttempts ? (
                      <ChevronUp className="h-4 w-4" aria-hidden="true" />
                    ) : (
                      <ChevronDown className="h-4 w-4" aria-hidden="true" />
                    )
                  }
                >
                  {showAttempts ? 'Hide attempts' : 'View my submission'}
                </Button>
              </div>

              <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-500">
                <Badge status={submission.status} dot />
                <span>
                  {submission.attempts} attempt
                  {submission.attempts === 1 ? '' : 's'}
                </span>
                {submission.submittedAt ? (
                  <span>Submitted {formatDateTime(submission.submittedAt)}</span>
                ) : null}
              </div>

              {showAttempts ? (
                <div className="mt-4 space-y-3">
                  {attemptsQuery.isLoading ? (
                    <Skeleton variant="text" lines={3} />
                  ) : attemptsQuery.error ? (
                    <ErrorMessage
                      message={
                        attemptsQuery.error instanceof Error
                          ? attemptsQuery.error.message
                          : 'Could not load attempts'
                      }
                      onRetry={() => void attemptsQuery.refetch()}
                    />
                  ) : (
                    attempts.map((attempt) => (
                      <article
                        key={attempt.id}
                        className="rounded-lg border border-slate-100 bg-slate-50 p-4"
                      >
                        <header className="flex flex-wrap items-center justify-between gap-2">
                          <span className="text-sm font-semibold text-slate-800">
                            Attempt #{attempt.attemptNumber}
                          </span>
                          <span className="text-xs text-slate-500">
                            {formatDateTime(attempt.submittedAt)}
                          </span>
                        </header>

                        {attempt.textResponse ? (
                          <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-slate-600">
                            {attempt.textResponse}
                          </p>
                        ) : null}

                        <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-sm">
                          {attempt.fileUrl ? (
                            <a
                              href={attempt.fileUrl}
                              target="_blank"
                              rel="noreferrer noopener"
                              className="flex items-center gap-1 text-primary-600 hover:underline"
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
                            >
                              <LinkIcon className="h-3.5 w-3.5" aria-hidden="true" />
                              External link
                            </a>
                          ) : null}
                          {!attempt.textResponse &&
                          !attempt.fileUrl &&
                          !attempt.externalLink ? (
                            <span className="text-slate-400">No content</span>
                          ) : null}
                        </div>
                      </article>
                    ))
                  )}

                  {/* Feedback (only exists once graded) */}
                  {isGraded ? (
                    <div className="rounded-lg border border-success-100 bg-success-50 p-4">
                      <h3 className="flex items-center gap-2 text-sm font-semibold text-success-700">
                        <MessageSquare className="h-4 w-4" aria-hidden="true" />
                        Teacher feedback
                      </h3>
                      {feedbackQuery.isLoading ? (
                        <div className="mt-2">
                          <Skeleton variant="text" lines={2} />
                        </div>
                      ) : feedback ? (
                        <>
                          <p className="mt-2 text-lg font-semibold text-slate-900">
                            {feedback.marksAwarded} / {assignment.totalMarks} marks
                          </p>
                          {feedback.comments ? (
                            <p className="mt-1 whitespace-pre-wrap text-sm leading-6 text-slate-600">
                              {feedback.comments}
                            </p>
                          ) : (
                            <p className="mt-1 text-sm italic text-slate-500">
                              No written comments.
                            </p>
                          )}
                          <p className="mt-2 text-xs text-slate-500">
                            Graded by {feedback.teacherName}
                            {feedback.updatedAt
                              ? ` · ${formatDate(feedback.updatedAt)}`
                              : ''}
                          </p>
                        </>
                      ) : feedbackQuery.error ? (
                        <ErrorMessage
                          className="mt-2"
                          message={
                            feedbackQuery.error instanceof Error
                              ? feedbackQuery.error.message
                              : 'Could not load feedback'
                          }
                          onRetry={() => void feedbackQuery.refetch()}
                        />
                      ) : (
                        <p className="mt-2 text-sm text-slate-600">
                          No feedback recorded yet.
                        </p>
                      )}
                    </div>
                  ) : null}
                </div>
              ) : null}
            </section>
          ) : null}
        </div>

        {/* ---------- Actions rail ---------- */}
        <aside className="space-y-4 lg:col-span-1">
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
            <h2 className="text-base font-semibold text-slate-900">
              What would you like to do?
            </h2>

            <div className="mt-4 space-y-2">
              <Button
                variant="primary"
                className="w-full justify-start"
                leftIcon={<Lightbulb className="h-4 w-4" aria-hidden="true" />}
                onClick={() => setAiMode('explain')}
              >
                Understand with AI
              </Button>

              <Button
                variant="secondary"
                className="w-full justify-start"
                leftIcon={<ListChecks className="h-4 w-4" aria-hidden="true" />}
                onClick={() => setAiMode('breakdown')}
              >
                Break Down Assignment
              </Button>

              {submission ? (
                <>
                  <Button
                    variant="secondary"
                    className="w-full justify-start"
                    leftIcon={<FileText className="h-4 w-4" aria-hidden="true" />}
                    onClick={() => {
                      setShowAttempts(true)
                      window.requestAnimationFrame(() => {
                        document
                          .getElementById('my-submission-anchor')
                          ?.scrollIntoView({ behavior: 'smooth', block: 'start' })
                      })
                    }}
                  >
                    View my submission
                  </Button>

                  <Button
                    variant="primary"
                    className="w-full justify-start"
                    leftIcon={<Send className="h-4 w-4" aria-hidden="true" />}
                    onClick={() => setSubmitOpen(true)}
                    disabled={isGraded || assignment.status === 'ARCHIVED'}
                    title={
                      isGraded
                        ? 'Graded submissions are locked'
                        : assignment.status === 'ARCHIVED'
                          ? 'This assignment no longer accepts submissions'
                          : undefined
                    }
                  >
                    Resubmit assignment
                  </Button>
                </>
              ) : (
                <Button
                  variant="primary"
                  className="w-full justify-start"
                  leftIcon={<Send className="h-4 w-4" aria-hidden="true" />}
                  onClick={() => setSubmitOpen(true)}
                  disabled={
                    assignment.status === 'ARCHIVED' ||
                    assignment.status === 'DRAFT'
                  }
                  title={
                    assignment.status === 'ARCHIVED'
                      ? 'This assignment no longer accepts submissions'
                      : assignment.status === 'DRAFT'
                        ? 'Not published yet'
                        : undefined
                  }
                >
                  Submit assignment
                </Button>
              )}
            </div>

            <p className="mt-4 rounded-lg bg-slate-50 px-3 py-2.5 text-xs leading-5 text-slate-500">
              AI suggestions are generated by the backend AI service and never
              graded automatically — your teacher assigns all marks.
            </p>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
            <h2 className="text-base font-semibold text-slate-900">Timeline</h2>
            <ul className="mt-3 space-y-3 text-sm">
              <li className="flex gap-2">
                <CalendarClock className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                <span className="text-slate-600">
                  Due {formatDateTime(assignment.dueDate)}
                  <span className={cn('block text-xs', overdue ? 'text-danger-600' : 'text-slate-400')}>
                    {overdue ? 'Past due' : formatRelative(assignment.dueDate)}
                  </span>
                </span>
              </li>
              <li className="flex gap-2">
                <Trophy className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                <span className="text-slate-600">
                  Worth {assignment.totalMarks} marks
                </span>
              </li>
              <li className="flex gap-2">
                <Send className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                <span className="text-slate-600">
                  {submission
                    ? `Submitted — ${submission.attempts} attempt${submission.attempts === 1 ? '' : 's'}`
                    : 'Not submitted yet'}
                </span>
              </li>
            </ul>
          </section>
        </aside>
      </div>

      {/* ---------- Modals ---------- */}
      <AiPanel
        open={aiMode !== null}
        initialMode={aiMode ?? 'explain'}
        assignmentId={assignmentId}
        onClose={() => setAiMode(null)}
      />

      <SubmitAssignmentModal
        open={submitOpen}
        onClose={() => setSubmitOpen(false)}
        assignmentId={assignmentId}
        submissionType={assignment.submissionType ?? 'TEXT'}
        submission={submission}
        onSaved={() => {
          void submissionQuery.refetch()
          void feedbackQuery.refetch()
        }}
      />
    </div>
  )
}

function BackButton({ onClick }: { onClick: () => void }) {
  return (
    <Button
      variant="ghost"
      size="sm"
      onClick={onClick}
      leftIcon={<ArrowLeft className="h-4 w-4" aria-hidden="true" />}
    >
      All assignments
    </Button>
  )
}

function DetailsSkeleton() {
  return (
    <div className="space-y-6" aria-busy="true" aria-label="Loading assignment">
      <Skeleton variant="rect" width="9rem" height="2.25rem" />
      <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-card">
        <Skeleton variant="title" width="60%" height="1.75rem" />
        <div className="mt-3">
          <Skeleton variant="text" width="30%" />
        </div>
        <div className="mt-6 border-t border-slate-100 pt-4">
          <Skeleton variant="text" lines={2} />
        </div>
      </div>
      <div className="grid gap-4 lg:grid-cols-3">
        <div className="space-y-4 lg:col-span-2">
          <Skeleton variant="rect" height="10rem" />
          <Skeleton variant="rect" height="8rem" />
        </div>
        <Skeleton variant="rect" height="16rem" />
      </div>
    </div>
  )
}
