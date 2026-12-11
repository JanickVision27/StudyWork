import { useQuery } from '@tanstack/react-query'
import { assignmentService } from '@/services/assignmentService'
import { classroomService } from '@/services/classroomService'
import { submissionService } from '@/services/submissionService'
import type { AssignmentSummaryResponse } from '@/types/assignment'

/**
 * The teacher's grading queue, assembled from endpoints that exist — the
 * backend has **no pending-submissions endpoint** (see `docs/api-integration.md`
 * §7.4), so the rows are derived:
 *
 *   GET /classrooms                       → the teacher's classrooms
 *   GET /assignments/classroom/{id}       → their assignments
 *   GET /submissions/assignment/{id}      → submissions (owner TEACHER only)
 *
 * Shared by the Grading page and the dashboard's quick-link queue so the
 * two can never disagree about what "needs a grade" means.
 */
export interface GradingQueueRow {
  submissionId: string
  assignmentId: string
  assignmentTitle: string
  totalMarks: number
  classroomName: string
  studentName: string
  submittedAt: string | null
  status: string
}

/** SubmissionStatus values that still need marks (there is no `PENDING`). */
export const NEEDS_GRADE = new Set([
  'SUBMITTED',
  'LATE',
  'RESUBMISSION_REQUESTED',
])

export function needsGrade(status: string): boolean {
  return NEEDS_GRADE.has(status)
}

export function useGradingQueue(options: { enabled?: boolean } = {}) {
  const enabled = options.enabled ?? true
  return useQuery({
    queryKey: ['grading', 'queue'],
    enabled,
    queryFn: async (): Promise<GradingQueueRow[]> => {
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
        scoped.map((item) => submissionService.getByAssignment(item.assignment.id)),
      )

      const rows: GradingQueueRow[] = []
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
    // Only worth the fan-out when the dashboard actually reports work.
    staleTime: 30_000,
  })
}
