import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { FileCheck2, Trophy } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import SubmissionCard from '@/components/cards/SubmissionCard'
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
import { formatDate } from '@/utils/dates'

/**
 * TeacherSubmissions — `/teacher/submissions`.
 *
 * Browse every submission of one assignment through the teacher-only
 * `GET /submissions/assignment/{assignmentId}` (`docs/api-integration.md` §7.4
 * #26 — a student calling it gets 403).
 *
 * There is no "pending submissions" endpoint: grading state is read from
 * `SubmissionStatus` (`SUBMITTED` / `LATE` / `RESUBMISSION_REQUESTED` need
 * a grade, `GRADED` is finished) and the marks come from
 * `GET /feedback/{submissionId}` for each row.
 */
const NEEDS_GRADE = new Set(['SUBMITTED', 'LATE', 'RESUBMISSION_REQUESTED'])

export default function TeacherSubmissions() {
  useDocumentTitle('Submissions')
  const navigate = useNavigate()

  const [classroomId, setClassroomId] = useState('')
  const [assignmentId, setAssignmentId] = useState('')
  const [filter, setFilter] = useState<'all' | 'pending' | 'graded'>('all')

  const classroomsQuery = useQuery({
    queryKey: ['classrooms', 'all'],
    queryFn: () => classroomService.getAll(),
  })

  const classrooms = classroomsQuery.data ?? []
  const activeClassroomId = classroomId || classrooms[0]?.id || ''

  const assignmentsQuery = useQuery({
    queryKey: ['classrooms', activeClassroomId, 'assignments', 'teacher'],
    queryFn: () => assignmentService.getByClassroom(activeClassroomId, 0, 100),
    enabled: activeClassroomId !== '',
  })

  const assignments = assignmentsQuery.data?.content ?? []
  const activeAssignmentId = assignmentId || assignments[0]?.id || ''
  const activeAssignment = assignments.find((a) => a.id === activeAssignmentId)

  const submissionsQuery = useQuery({
    queryKey: ['classrooms', activeClassroomId, 'submissions', activeAssignmentId],
    queryFn: () => submissionService.getByAssignment(activeAssignmentId),
    enabled: activeClassroomId !== '' && activeAssignmentId !== '',
  })

  // Grades for everything currently shown (404 → no feedback yet).
  const submissionIds = useMemo(
    () => submissionsQuery.data?.map((item) => item.id) ?? [],
    [submissionsQuery.data],
  )
  const feedbackQuery = useQuery({
    queryKey: ['feedback', 'batch', submissionIds],
    queryFn: async () => {
      const results = await Promise.allSettled(
        submissionIds.map((id) => feedbackService.get(id)),
      )
      const map: Record<string, FeedbackResponse> = {}
      submissionIds.forEach((id, index) => {
        const result = results[index]
        if (result?.status === 'fulfilled' && result.value) map[id] = result.value
      })
      return map
    },
    enabled: submissionIds.length > 0,
  })

  const feedbackMap = feedbackQuery.data ?? {}
  const allSubmissions = submissionsQuery.data ?? []

  const submissions = allSubmissions.filter((submission) => {
    const needsGrade = NEEDS_GRADE.has(submission.status)
    if (filter === 'pending') return needsGrade
    if (filter === 'graded') return !needsGrade
    return true
  })

  const pendingCount = allSubmissions.filter((s) => NEEDS_GRADE.has(s.status)).length

  const isLoading =
    classroomsQuery.isLoading ||
    (activeClassroomId !== '' && assignmentsQuery.isLoading) ||
    (activeAssignmentId !== '' && submissionsQuery.isLoading)

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">
          Submissions
        </h1>
        <p className="mt-1 text-sm text-slate-500">
          Every submission for a chosen assignment, with its grade once set.
        </p>
      </div>

      {/* Pickers */}
      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-card">
        {classroomsQuery.isLoading ? (
          <Skeleton variant="text" width="14rem" />
        ) : classroomsQuery.error ? (
          <ErrorMessage
            message={
              classroomsQuery.error instanceof Error
                ? classroomsQuery.error.message
                : 'Unknown error'
            }
            onRetry={() => void classroomsQuery.refetch()}
          />
        ) : classrooms.length === 0 ? (
          <p className="text-sm text-slate-500">You have no classrooms yet.</p>
        ) : (
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="block">
              <span className="mb-1.5 block text-sm font-medium text-slate-700">
                Classroom
              </span>
              <select
                value={activeClassroomId}
                onChange={(event) => {
                  setClassroomId(event.target.value)
                  setAssignmentId('')
                }}
                className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2.5 text-sm text-slate-900 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-500/20"
              >
                {classrooms.map((classroom) => (
                  <option key={classroom.id} value={classroom.id}>
                    {classroom.className}
                  </option>
                ))}
              </select>
            </label>

            <label className="block">
              <span className="mb-1.5 block text-sm font-medium text-slate-700">
                Assignment
              </span>
              <select
                value={activeAssignmentId}
                onChange={(event) => setAssignmentId(event.target.value)}
                disabled={assignments.length === 0}
                className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2.5 text-sm text-slate-900 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-500/20 disabled:cursor-not-allowed disabled:bg-slate-50"
              >
                {assignments.length === 0 ? (
                  <option value="">No assignments yet</option>
                ) : (
                  assignments.map((assignment) => (
                    <option key={assignment.id} value={assignment.id}>
                      {assignment.title}
                    </option>
                  ))
                )}
              </select>
            </label>
          </div>
        )}
      </div>

      {/* Filter chips */}
      {activeAssignmentId === '' || allSubmissions.length === 0 ? null : (
        <div className="flex flex-wrap gap-2">
          {(
            [
              { id: 'all', label: `All (${allSubmissions.length})` },
              { id: 'pending', label: `Needs a grade (${pendingCount})` },
              {
                id: 'graded',
                label: `Graded (${allSubmissions.length - pendingCount})`,
              },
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
      )}

      {/* List */}
      {activeAssignmentId === '' ? null : isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3" aria-busy="true">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} variant="card" />
          ))}
        </div>
      ) : submissionsQuery.error ? (
        <ErrorMessage
          size="lg"
          title="Could not load submissions"
          message={
            submissionsQuery.error instanceof Error
              ? submissionsQuery.error.message
              : 'Unknown error'
          }
          onRetry={() => void submissionsQuery.refetch()}
        />
      ) : allSubmissions.length === 0 ? (
        <EmptyState
          icon={<FileCheck2 className="h-6 w-6" />}
          title="No submissions yet"
          description={
            activeAssignment
              ? `Nobody has submitted "${activeAssignment.title}" so far.`
              : 'Nobody has submitted work for this assignment so far.'
          }
          action={
            <Button
              variant="secondary"
              onClick={() => void submissionsQuery.refetch()}
            >
              Refresh
            </Button>
          }
        />
      ) : submissions.length === 0 ? (
        <EmptyState
          icon={<FileCheck2 className="h-6 w-6" />}
          title={filter === 'pending' ? 'Nothing awaiting a grade' : 'Nothing graded yet'}
          description="Switch the filter above to see the other submissions."
          action={
            <Button
              variant="secondary"
              onClick={() => void submissionsQuery.refetch()}
            >
              Refresh
            </Button>
          }
        />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {submissions.map((submission) => {
            const feedback = feedbackMap[submission.id]
            const needsGrade = NEEDS_GRADE.has(submission.status)
            return (
              <SubmissionCard
                key={submission.id}
                submission={submission}
                assignmentTitle={activeAssignment?.title ?? 'Assignment'}
                showStudent
                totalMarks={activeAssignment?.totalMarks ?? null}
                grade={
                  feedback
                    ? { marksAwarded: feedback.marksAwarded, comments: feedback.comments }
                    : undefined
                }
                actions={
                  <div className="flex w-full flex-wrap items-center justify-between gap-2">
                    {needsGrade ? (
                      <Button
                        size="sm"
                        leftIcon={<Trophy className="h-4 w-4" aria-hidden="true" />}
                        onClick={() =>
                          navigate(`/teacher/grading/${submission.id}`)
                        }
                      >
                        Grade now
                      </Button>
                    ) : (
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() =>
                          navigate(`/teacher/grading/${submission.id}`)
                        }
                      >
                        Open in grading
                      </Button>
                    )}
                    <span className="text-xs text-slate-400">
                      {submission.submittedAt ? formatDate(submission.submittedAt) : '—'}
                    </span>
                  </div>
                }
              />
            )
          })}
        </div>
      )}
    </div>
  )
}
