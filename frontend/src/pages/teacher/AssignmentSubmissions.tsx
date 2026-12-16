import { useMemo } from 'react'
import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, FileCheck2, PenLine, Trophy } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import Badge, { statusLabel } from '@/components/common/Badge'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { classroomService } from '@/services/classroomService'
import { feedbackService } from '@/services/feedbackService'
import { submissionService } from '@/services/submissionService'
import type { FeedbackResponse } from '@/types/feedback'
import { needsGrade } from '@/hooks/useGradingQueue'
import { formatDate, formatDateTime } from '@/utils/dates'
import { cn } from '@/utils/cn'

/**
 * AssignmentSubmissions — `/teacher/assignments/:assignmentId/submissions`.
 *
 * `GET /submissions/assignment/{assignmentId}` is **owner-TEACHER only**
 * (`docs/api-integration.md` §7.4 #26 — a student calling it gets 403), joined
 * with `GET /classrooms/{id}/members` for student emails and
 * `GET /feedback/{submissionId}` per row for the grading state.
 *
 * Clicking a row opens the full grading view.
 */
export default function AssignmentSubmissions() {
  const { assignmentId = '' } = useParams<{ assignmentId: string }>()
  const navigate = useNavigate()
  useDocumentTitle('Submissions')

  const assignmentQuery = useQuery({
    queryKey: ['assignments', assignmentId],
    queryFn: () => assignmentService.getById(assignmentId),
    enabled: assignmentId !== '',
    retry: false,
  })

  const submissionsQuery = useQuery({
    queryKey: ['submissions', 'assignment', assignmentId],
    queryFn: () => submissionService.getByAssignment(assignmentId),
    enabled: assignmentId !== '',
  })

  const classroomId = assignmentQuery.data?.classroomId ?? ''

  const membersQuery = useQuery({
    queryKey: ['classrooms', classroomId, 'members'],
    queryFn: () => classroomService.getMembers(classroomId),
    enabled: classroomId !== '',
    retry: false,
  })

  const submissions = submissionsQuery.data ?? []

  const feedbackQuery = useQuery({
    queryKey: ['feedback', 'batch', submissions.map((s) => s.id).join(',')],
    queryFn: async () => {
      const results = await Promise.allSettled(
        submissions.map((item) => feedbackService.get(item.id)),
      )
      const map: Record<string, FeedbackResponse> = {}
      submissions.forEach((item, index) => {
        const result = results[index]
        if (result?.status === 'fulfilled' && result.value) map[item.id] = result.value
      })
      return map
    },
    enabled: submissions.length > 0,
  })

  const emailByStudentId = useMemo(() => {
    const map = new Map<string, string>()
    membersQuery.data?.forEach((member) => map.set(member.studentId, member.email))
    return map
  }, [membersQuery.data])

  const feedbackMap = feedbackQuery.data ?? {}
  const gradedCount = submissions.filter((s) => !needsGrade(s.status)).length
  const pendingCount = submissions.length - gradedCount

  if (assignmentQuery.isLoading || submissionsQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label="Loading submissions">
        <Skeleton variant="title" width="18rem" height="1.75rem" />
        <Skeleton variant="rect" height="6rem" />
        <Skeleton variant="rect" height="18rem" />
      </div>
    )
  }

  if (assignmentQuery.error || submissionsQuery.error) {
    const error = assignmentQuery.error ?? submissionsQuery.error
    return (
      <div className="space-y-4">
        <BackButton onClick={() => navigate(classroomId ? `/teacher/classrooms/${classroomId}` : '/teacher/classrooms')} />
        <ErrorMessage
          size="lg"
          title="Could not load submissions"
          message={error instanceof Error ? error.message : 'Unknown error'}
          onRetry={() => {
            void assignmentQuery.refetch()
            void submissionsQuery.refetch()
          }}
        />
      </div>
    )
  }

  const assignment = assignmentQuery.data
  if (!assignment) {
    return (
      <div className="space-y-4">
        <BackButton onClick={() => navigate(classroomId ? `/teacher/classrooms/${classroomId}` : '/teacher/classrooms')} />
        <EmptyState
          icon={<FileCheck2 className="h-6 w-6" />}
          title="Assignment not found"
          description="It may have been deleted."
          action={
            <Button onClick={() => navigate(classroomId ? `/teacher/classrooms/${classroomId}` : '/teacher/classrooms')}>
              Back to classroom
            </Button>
          }
        />
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <BackButton onClick={() => navigate(classroomId ? `/teacher/classrooms/${classroomId}` : '/teacher/classrooms')} />

      {/* Assignment header */}
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {assignment.title}
              </h1>
              <Badge status={assignment.status} dot />
            </div>
            <p className="mt-1 text-sm text-slate-500">
              Due {formatDate(assignment.dueDate)} · {assignment.totalMarks} marks
            </p>
          </div>
          <Button
            variant="secondary"
            size="sm"
            leftIcon={<PenLine className="h-4 w-4" aria-hidden="true" />}
            onClick={() => navigate('/teacher/grading')}
          >
            Open grading queue
          </Button>
        </div>

        {assignment.description && <p className="mt-3 whitespace-pre-wrap text-sm text-slate-700">{assignment.description}</p>}
        {assignment.instructions && <p className="mt-2 whitespace-pre-wrap text-sm text-slate-600">{assignment.instructions}</p>}
        <p className="mt-2 text-xs text-slate-500">Submission format: {assignment.submissionType}</p>
        {/* Summary */}
        <dl className="mt-4 grid gap-3 sm:grid-cols-3">
          <div className="rounded-lg bg-slate-50 px-3 py-2.5">
            <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
              Total submissions
            </dt>
            <dd className="mt-0.5 text-lg font-semibold text-slate-900">
              {submissions.length}
            </dd>
          </div>
          <div className="rounded-lg bg-success-50 px-3 py-2.5">
            <dt className="text-xs font-medium uppercase tracking-wide text-success-700">
              Graded
            </dt>
            <dd className="mt-0.5 text-lg font-semibold text-success-700">
              {gradedCount}
            </dd>
          </div>
          <div className="rounded-lg bg-warning-50 px-3 py-2.5">
            <dt className="text-xs font-medium uppercase tracking-wide text-warning-700">
              Pending
            </dt>
            <dd className="mt-0.5 text-lg font-semibold text-warning-700">
              {pendingCount}
            </dd>
          </div>
        </dl>
      </section>

      {/* Rows */}
      {submissions.length === 0 ? (
        <EmptyState
          icon={<FileCheck2 className="h-6 w-6" />}
          title="No submissions yet"
          description="Nobody has submitted work for this assignment so far."
          action={
            <Button
              variant="secondary"
              onClick={() => void submissionsQuery.refetch()}
            >
              Refresh
            </Button>
          }
        />
      ) : submissionsQuery.isLoading ? (
        <Skeleton variant="rect" height="16rem" />
      ) : (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-card">
          <div className="overflow-x-auto">
            <table className="min-w-full text-left text-sm">
              <thead className="border-b border-slate-200 bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                <tr>
                  <th scope="col" className="px-4 py-3">
                    Student
                  </th>
                  <th scope="col" className="px-4 py-3">
                    Email
                  </th>
                  <th scope="col" className="px-4 py-3">
                    Status
                  </th>
                  <th scope="col" className="px-4 py-3">
                    Submitted
                  </th>
                  <th scope="col" className="px-4 py-3">
                    Grading
                  </th>
                  <th scope="col" className="px-4 py-3 text-right">
                    <span className="sr-only">Actions</span>
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {submissions.map((submission) => {
                  const graded = !needsGrade(submission.status)
                  return (
                    <tr
                      key={submission.id}
                      className={cn(
                        'cursor-pointer transition hover:bg-primary-50/60',
                        graded && 'bg-success-50/40',
                      )}
                      onClick={() => navigate(`/teacher/grading/${submission.id}`)}
                    >
                      <td className="px-4 py-3 font-medium text-slate-800">
                        {submission.studentName}
                      </td>
                      <td className="px-4 py-3 text-slate-500">
                        {emailByStudentId.get(submission.studentId) ?? '—'}
                      </td>
                      <td className="px-4 py-3">
                        <Badge status={submission.status} dot />
                      </td>
                      <td className="px-4 py-3 text-slate-500">
                        {submission.submittedAt
                          ? formatDateTime(submission.submittedAt)
                          : '—'}
                      </td>
                      <td className="px-4 py-3">
                        {graded ? (
                          <span className="flex items-center gap-1.5 text-success-700">
                            <Trophy className="h-4 w-4" aria-hidden="true" />
                            {feedbackMap[submission.id]
                              ? `${feedbackMap[submission.id].marksAwarded} / ${assignment.totalMarks}`
                              : 'Graded'}
                          </span>
                        ) : (
                          <span className="text-warning-700">
                            Pending · {statusLabel(submission.status)}
                          </span>
                        )}
                      </td>
                      <td className="px-4 py-3 text-right">
                        <Button
                          variant="secondary"
                          size="sm"
                          onClick={(event) => {
                            event.stopPropagation()
                            navigate(`/teacher/grading/${submission.id}`)
                          }}
                        >
                          {graded ? 'Review' : 'Grade'}
                        </Button>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}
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
      Back to classroom
    </Button>
  )
}
