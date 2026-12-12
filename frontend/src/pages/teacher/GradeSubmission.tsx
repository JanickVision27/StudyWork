import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  ChevronDown,
  FileText,
  Link as LinkIcon,
  MessageSquare,
  RefreshCw,
  Trophy,
  User,
} from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import Badge, { statusLabel } from '@/components/common/Badge'
import Button from '@/components/common/Button'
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
import { cn } from '@/utils/cn'
import { formatDate, formatDateTime } from '@/utils/dates'

/**
 * GradeSubmission — `/teacher/grading/:submissionId`.
 *
 * Endpoints used (all owner-teacher scoped, `docs/api-integration.md` §7.4/§7.5):
 *   GET  /submissions/{id}           → the submission
 *   GET  /submissions/{id}/attempts  → attempt history
 *   GET  /assignments/{id}           → total marks + due date
 *   GET  /classrooms/{id}/members    → the student's email
 *   GET  /feedback/{submissionId}    → existing grade (404 → none yet)
 *   POST /feedback/{submissionId}    → first grade (submission → GRADED)
 *   PUT  /feedback/{feedbackId}      → correct an existing grade
 *
 * Marks are validated 0…totalMarks and feedback is required by the form;
 * the backend additionally rejects marks outside that range with 400.
 * This route is behind `RoleBasedRoute role="TEACHER"`, so a student can
 * never reach the grading form.
 */
const gradeSchema = z.object({
  marks: z
    .string()
    .min(1, 'Marks are required')
    .refine(
      (value) => Number.isFinite(Number(value)) && Number(value) >= 0,
      'Marks must be 0 or greater',
    ),
  comments: z.string().min(1, 'Feedback is required'),
})
type GradeValues = z.infer<typeof gradeSchema>

export default function GradeSubmission() {
  const { submissionId = '' } = useParams<{ submissionId: string }>()
  const navigate = useNavigate()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [attemptsOpen, setAttemptsOpen] = useState(false)
  const [savedBanner, setSavedBanner] = useState<string | null>(null)
  useDocumentTitle('Grade submission')

  const submissionQuery = useQuery({
    queryKey: ['submissions', submissionId],
    queryFn: () => submissionService.getById(submissionId),
    enabled: submissionId !== '',
    retry: false,
  })
  const submission = submissionQuery.data

  const assignmentQuery = useQuery({
    queryKey: ['assignments', submission?.assignmentId],
    queryFn: () => assignmentService.getById(submission!.assignmentId),
    enabled: Boolean(submission?.assignmentId),
    retry: false,
  })
  const assignment = assignmentQuery.data
  const totalMarks = assignment?.totalMarks ?? 0

  const attemptsQuery = useQuery({
    queryKey: ['submissions', submissionId, 'attempts'],
    queryFn: () => submissionService.getAttempts(submissionId),
    enabled: submissionId !== '' && attemptsOpen,
    retry: false,
  })

  const feedbackQuery = useQuery({
    queryKey: ['feedback', submissionId],
    queryFn: () => feedbackService.get(submissionId),
    enabled: submissionId !== '',
    retry: false,
  })
  const existing = feedbackQuery.data ?? null

  const membersQuery = useQuery({
    queryKey: ['classrooms', assignment?.classroomId, 'members'],
    queryFn: () => classroomService.getMembers(assignment!.classroomId),
    enabled: Boolean(assignment?.classroomId),
    retry: false,
  })
  const studentEmail =
    membersQuery.data?.find(
      (member) => member.studentId === submission?.studentId,
    )?.email ?? null

  const {
    register,
    handleSubmit,
    reset,
    watch,
    formState: { errors },
  } = useForm<GradeValues>({
    resolver: zodResolver(gradeSchema),
    defaultValues: { marks: '', comments: '' },
  })

  const marksValue = watch('marks')
  const numericMarks = Number(marksValue)
  const rangeValid =
    marksValue !== '' &&
    Number.isFinite(numericMarks) &&
    numericMarks >= 0 &&
    numericMarks <= totalMarks

  // Seed the form once real feedback arrives (never overwrite typing).
  const seedKey = existing?.id ?? 'none'
  useEffect(() => {
    if (!existing) return
    reset({
      marks: String(existing.marksAwarded),
      comments: existing.comments ?? '',
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [seedKey, existing])

  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: ['feedback'] })
    await queryClient.invalidateQueries({ queryKey: ['submissions'] })
    await queryClient.invalidateQueries({ queryKey: ['grading'] })
    await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  const gradeMutation = useMutation({
    mutationFn: (values: GradeValues) => {
      const payload = {
        marksAwarded: Number(values.marks),
        comments: values.comments.trim(),
      }
      return existing
        ? feedbackService.update(existing.id, payload)
        : feedbackService.grade(submissionId, payload)
    },
    onSuccess: async () => {
      // Refresh submission/feedback/grading/dashboard caches so the status
      // badge flips to GRADED with the saved marks immediately.
      await invalidate()
      const message = existing
        ? 'Grade updated and notification email sent to student!'
        : 'Grade saved and notification email sent to student!'
      setSavedBanner(message)
      toast.success(message)
      window.setTimeout(() => setSavedBanner(null), 5000)
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  if (submissionQuery.isLoading || assignmentQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label="Loading submission">
        <Skeleton variant="title" width="16rem" height="1.75rem" />
        <div className="grid gap-4 lg:grid-cols-[1fr_22rem]">
          <Skeleton variant="rect" height="22rem" />
          <Skeleton variant="rect" height="22rem" />
        </div>
      </div>
    )
  }

  if (submissionQuery.error || assignmentQuery.error) {
    const error = submissionQuery.error ?? assignmentQuery.error
    return (
      <div className="space-y-4">
        <BackButton onClick={() => navigate('/teacher/grading')} />
        <ErrorMessage
          size="lg"
          title="Could not load this submission"
          message={error instanceof Error ? error.message : 'Unknown error'}
          onRetry={() => {
            void submissionQuery.refetch()
            void assignmentQuery.refetch()
          }}
        />
      </div>
    )
  }

  if (!submission || !assignment) {
    return (
      <div className="space-y-4">
        <BackButton onClick={() => navigate('/teacher/grading')} />
        <ErrorMessage
          size="lg"
          title="Submission not found"
          message="It may have been removed."
          onRetry={() => navigate('/teacher/grading')}
        />
      </div>
    )
  }

  const isLate = submission.status === 'LATE'
  const isGraded = submission.status === 'GRADED'
  const latest = submission.latestAttempt
  const attempts = attemptsQuery.data ?? []

  return (
    <div className="space-y-6">
      <BackButton onClick={() => navigate('/teacher/grading')} />

      <div className="grid gap-4 lg:grid-cols-[1fr_22rem]">
        {/* ---------- Left: context + content ---------- */}
        <div className="space-y-4">
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                    {submission.studentName}
                  </h1>
                  <Badge status={submission.status} dot />
                  {isLate ? (
                    <span className="inline-flex items-center gap-1 rounded-full bg-danger-50 px-2.5 py-1 text-xs font-semibold text-danger-700 ring-1 ring-danger-200">
                      <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
                      Late submission
                    </span>
                  ) : null}
                </div>
                <p className="mt-1 flex items-center gap-1.5 text-sm text-slate-500">
                  <User className="h-4 w-4" aria-hidden="true" />
                  {studentEmail ?? 'Email unavailable'}
                </p>
              </div>
            </div>

            <dl className="mt-4 grid gap-3 rounded-lg bg-slate-50 p-3 text-sm sm:grid-cols-3">
              <div>
                <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
                  Assignment
                </dt>
                <dd className="text-slate-700">{assignment.title}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
                  Due
                </dt>
                <dd className="text-slate-700">{formatDate(assignment.dueDate)}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
                  Submitted
                </dt>
                <dd className="text-slate-700">
                  {submission.submittedAt
                    ? formatDateTime(submission.submittedAt)
                    : '—'}
                </dd>
              </div>
            </dl>
          </section>

          {/* Submission content */}
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
            <h2 className="text-base font-semibold text-slate-900">
              Submission content
            </h2>
            {latest ? (
              <div className="mt-3 space-y-3 text-sm leading-7 text-slate-700">
                <p className="whitespace-pre-wrap">
                  {latest.textResponse || 'No written response.'}
                </p>
                {latest.fileUrl ? (
                  <a
                    href={latest.fileUrl}
                    target="_blank"
                    rel="noreferrer noopener"
                    className="inline-flex items-center gap-2 rounded-lg bg-primary-50 px-3 py-2 font-medium text-primary-700 hover:bg-primary-100"
                  >
                    <FileText className="h-4 w-4 shrink-0" aria-hidden="true" />
                    Download Submitted Project ({latest.fileName ?? 'file'}){latest.fileSize != null ? ` · ${(latest.fileSize / (1024 * 1024)).toFixed(2)} MB` : ''}
                  </a>
                ) : null}
                {latest.externalLink ? (
                  <a
                    href={latest.externalLink}
                    target="_blank"
                    rel="noreferrer noopener"
                    className="flex items-center gap-1.5 break-all text-primary-600 hover:underline"
                  >
                    <LinkIcon className="h-4 w-4 shrink-0" aria-hidden="true" />
                    {latest.externalLink}
                  </a>
                ) : null}
              </div>
            ) : (
              <p className="mt-3 text-sm text-slate-500">
                This submission has no readable content.
              </p>
            )}
          </section>

          {/* Attempt history (expandable) */}
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
            <button
              type="button"
              onClick={() => setAttemptsOpen((value) => !value)}
              aria-expanded={attemptsOpen}
              className="flex w-full items-center justify-between gap-2 text-left"
            >
              <h2 className="text-base font-semibold text-slate-900">
                Attempt history ({submission.attempts})
              </h2>
              <ChevronDown
                className={cn(
                  'h-4 w-4 text-slate-400 transition-transform',
                  attemptsOpen && 'rotate-180',
                )}
                aria-hidden="true"
              />
            </button>

            {attemptsOpen ? (
              attemptsQuery.isLoading ? (
                <div className="mt-3 space-y-2" aria-busy="true">
                  <Skeleton variant="text" lines={3} />
                </div>
              ) : attemptsQuery.error ? (
                <ErrorMessage
                  size="sm"
                  className="mt-3"
                  title="Could not load attempts"
                  message={
                    attemptsQuery.error instanceof Error
                      ? attemptsQuery.error.message
                      : 'Unknown error'
                  }
                  onRetry={() => void attemptsQuery.refetch()}
                />
              ) : attempts.length === 0 ? (
                <p className="mt-3 text-sm text-slate-500">
                  No attempts recorded.
                </p>
              ) : (
                <ol className="mt-3 space-y-2">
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
                    </li>
                  ))}
                </ol>
              )
            ) : null}
          </section>
        </div>

        {/* ---------- Right: grading form ---------- */}
        <aside className="space-y-4">
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
            <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900">
              <Trophy className="h-4 w-4 text-warning-500" aria-hidden="true" />
              {isGraded ? 'Update grade' : 'Grade this submission'}
            </h2>

            {savedBanner ? (
              <p
                className="mt-3 flex items-center gap-2 rounded-lg bg-success-50 px-3 py-2.5 text-sm text-success-700"
                role="status"
              >
                <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                {savedBanner}
              </p>
            ) : null}

            {existing ? (
              <p className="mt-3 rounded-lg bg-slate-50 px-3 py-2.5 text-sm text-slate-600">
                Currently{' '}
                <span className="font-semibold text-slate-900">
                  {existing.marksAwarded} / {totalMarks}
                </span>{' '}
                — saving replaces this grade.
              </p>
            ) : null}

            <form
              onSubmit={handleSubmit((values) => gradeMutation.mutate(values))}
              noValidate
              className="mt-4 space-y-4"
            >
              {gradeMutation.isError ? (
                <ErrorMessage message={getErrorMessage(gradeMutation.error)} />
              ) : null}

              <label className="block">
                <span className="mb-1.5 block text-sm font-medium text-slate-700">
                  Marks awarded <span className="text-danger-500">*</span>
                </span>
                <input
                  type="number"
                  min={0}
                  max={totalMarks}
                  step="0.5"
                  required
                  aria-invalid={errors.marks ? true : undefined}
                  className={cn(
                    'w-full rounded-lg border bg-white px-3 py-2.5 text-sm text-slate-900 focus:outline-none focus:ring-2',
                    errors.marks || (marksValue !== '' && !rangeValid)
                      ? 'border-danger-500 focus:border-danger-500 focus:ring-danger-100'
                      : 'border-slate-300 focus:border-primary-500 focus:ring-primary-100',
                  )}
                  {...register('marks')}
                />
                <span
                  className={cn(
                    'mt-1 block text-xs',
                    errors.marks || (marksValue !== '' && !rangeValid)
                      ? 'text-danger-600'
                      : 'text-slate-400',
                  )}
                >
                  {errors.marks?.message ??
                    (marksValue !== '' && !rangeValid
                      ? `Must be between 0 and ${totalMarks}`
                      : `0 – ${totalMarks}`)}
                </span>
              </label>

              <Textarea
                label="Feedback"
                rows={6}
                placeholder="What did the student do well, and what should they improve?"
                error={errors.comments?.message}
                required
                {...register('comments')}
              />

              <Button
                type="submit"
                className="w-full"
                loading={gradeMutation.isPending}
                disabled={!rangeValid}
                leftIcon={
                  isGraded ? (
                    <RefreshCw className="h-4 w-4" aria-hidden="true" />
                  ) : (
                    <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                  )
                }
              >
                {isGraded ? 'Update Grade' : 'Submit Grade & Notify Student'}
              </Button>

              <p className="flex items-start gap-1.5 text-xs leading-5 text-slate-400">
                <MessageSquare className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                Feedback is required. The student is emailed their grade as
                soon as it is saved — the submission moves to{' '}
                {statusLabel('GRADED')}.
              </p>
            </form>
          </section>
        </aside>
      </div>
    </div>
  )
}

function BackButton({ onClick }: { onClick: () => void }) {
  return (
    <Button
      variant="ghost"
      size="sm"
      className="-ml-2"
      leftIcon={<ArrowLeft className="h-4 w-4" aria-hidden="true" />}
      onClick={onClick}
    >
      Back to grading
    </Button>
  )
}
