import { useMemo } from 'react'
import { useQuery } from '@tanstack/react-query'
import { FileCheck2, Trophy } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import SubmissionCard from '@/components/cards/SubmissionCard'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { feedbackService } from '@/services/feedbackService'
import { submissionService } from '@/services/submissionService'
import type { FeedbackResponse } from '@/types/feedback'
import type { SubmissionResponse } from '@/types/submission'

/**
 * MySubmissions — every assignment the student has actually submitted.
 *
 * There is no "list all my submissions" endpoint (see `API_INTEGRATION.md`
 * §10), so this page derives the list: it reads the student's assignments
 * and resolves `GET /submissions/my/assignment/{id}` for each in one
 * parallel batch (404 → not submitted), then fetches feedback for the
 * graded ones to show marks.
 */
interface Row {
  assignmentId: string
  assignmentTitle: string
  submission: SubmissionResponse
  feedback: FeedbackResponse | null
}

export default function MySubmissions() {
  useDocumentTitle('My submissions')
  const navigate = useNavigate()

  const assignmentsQuery = useQuery({
    queryKey: ['assignments', 'all'],
    queryFn: () => assignmentService.getAll(0, 100),
  })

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
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {rows.map((row) => (
            <SubmissionCard
              key={row.submission.id}
              submission={row.submission}
              assignmentTitle={row.assignmentTitle}
              grade={
                row.feedback
                  ? { marksAwarded: row.feedback.marksAwarded, comments: row.feedback.comments }
                  : undefined
              }
              actions={
                <>
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => navigate(`/student/assignments/${row.assignmentId}`)}
                  >
                    Open assignment
                  </Button>
                  {row.feedback ? (
                    <Badge status="GRADED" dot />
                  ) : (
                    <span className="flex items-center gap-1 text-xs text-slate-400">
                      <Trophy className="h-3.5 w-3.5" aria-hidden="true" />
                      Awaiting grade
                    </span>
                  )}
                </>
              }
            />
          ))}
        </div>
      )}
    </div>
  )
}
