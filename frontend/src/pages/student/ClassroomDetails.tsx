import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, BookOpen, Hash, User as UserIcon } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import ClassroomCard from '@/components/cards/ClassroomCard'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import { useAuth } from '@/context/AuthContext'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { classroomService } from '@/services/classroomService'
import { formatDate } from '@/utils/dates'

/**
 * ClassroomDetails — `/student/classrooms/:id`.
 *
 * Shows the classroom header (name, teacher, description, member count) and
 * the student's assignments for that class, each opening the assignment
 * detail page.
 *
 * NOTE: students deliberately never call `GET /classrooms/{id}/members`,
 * `/join` or `/regenerate-join-code` here — membership is fixed once the
 * join modal has succeeded, and those endpoints are teacher-only
 * (403 for STUDENT). Joining is handled exclusively by
 * `JoinClassroomModal` on the list page.
 */
export default function ClassroomDetails() {
  const { id = '' } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const { user } = useAuth()

  useDocumentTitle('Classroom')

  const classroomQuery = useQuery({
    queryKey: ['classrooms', id],
    queryFn: () => classroomService.getById(id),
    enabled: id !== '',
    retry: false,
  })

  const assignmentsQuery = useQuery({
    queryKey: ['classrooms', id, 'assignments'],
    queryFn: () => assignmentService.getByClassroom(id),
    enabled: id !== '',
    retry: false,
  })

  if (classroomQuery.isLoading || assignmentsQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label="Loading classroom">
        <Skeleton variant="title" width="18rem" height="1.75rem" />
        <Skeleton variant="rect" height="10rem" />
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {Array.from({ length: 3 }, (_, index) => (
            <Skeleton key={index} variant="card" />
          ))}
        </div>
      </div>
    )
  }

  if (classroomQuery.error || assignmentsQuery.error) {
    const error = classroomQuery.error ?? assignmentsQuery.error
    return (
      <div className="space-y-4">
        <Button
          variant="ghost"
          size="sm"
          leftIcon={<ArrowLeft className="h-4 w-4" aria-hidden="true" />}
          onClick={() => navigate('/student/classrooms')}
        >
          Back to my classrooms
        </Button>
        <ErrorMessage
          size="lg"
          title="Could not open this classroom"
          message={error instanceof Error ? error.message : 'Unknown error'}
          onRetry={() => {
            void classroomQuery.refetch()
            void assignmentsQuery.refetch()
          }}
        />
      </div>
    )
  }

  const classroom = classroomQuery.data
  const assignments = assignmentsQuery.data?.content ?? []

  if (!classroom) {
    return (
      <div className="space-y-4">
        <Button
          variant="ghost"
          size="sm"
          leftIcon={<ArrowLeft className="h-4 w-4" aria-hidden="true" />}
          onClick={() => navigate('/student/classrooms')}
        >
          Back to my classrooms
        </Button>
        <EmptyState
          icon={<Hash className="h-6 w-6" />}
          title="Classroom not found"
          description="It may have been removed by your teacher."
          action={
            <Button onClick={() => navigate('/student/classrooms')}>
              Back to my classrooms
            </Button>
          }
        />
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <Button
        variant="ghost"
        size="sm"
        leftIcon={<ArrowLeft className="h-4 w-4" aria-hidden="true" />}
        onClick={() => navigate('/student/classrooms')}
      >
        Back to my classrooms
      </Button>

      {/* Header */}
      <ClassroomCard classroom={classroom} viewerRole={user?.role ?? 'STUDENT'} />

      <section aria-labelledby="classroom-assignments">
        <div className="flex items-baseline justify-between gap-2">
          <h2
            id="classroom-assignments"
            className="text-lg font-semibold text-slate-900"
          >
            Assignments
          </h2>
          <span className="text-sm text-slate-500">
            {assignments.length} total
          </span>
        </div>

        {assignments.length === 0 ? (
          <div className="mt-4">
            <EmptyState
              icon={<BookOpen className="h-6 w-6" />}
              title="No assignments yet"
              description="Your teacher has not set any work for this classroom."
              action={
                <Button
                  size="sm"
                  variant="secondary"
                  onClick={() => void assignmentsQuery.refetch()}
                >
                  Refresh
                </Button>
              }
            />
          </div>
        ) : (
          <div className="mt-4 grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            {assignments.map((assignment) => (
              <button
                key={assignment.id}
                type="button"
                onClick={() => navigate(`/student/assignments/${assignment.id}`)}
                className="rounded-xl border border-slate-200 bg-white p-5 text-left shadow-card transition hover:border-primary-300 hover:shadow-card-hover focus:outline-none focus:ring-2 focus:ring-primary-500/30"
              >
                <div className="flex items-start justify-between gap-3">
                  <h3 className="text-sm font-semibold text-slate-800">
                    {assignment.title}
                  </h3>
                  <Badge status={assignment.status} dot />
                </div>
                <p className="mt-2 text-xs text-slate-500">
                  Due {formatDate(assignment.dueDate)} · {assignment.totalMarks}{' '}
                  marks
                </p>
                <p className="mt-2 flex items-center gap-1 text-xs text-slate-400">
                  <UserIcon className="h-3.5 w-3.5" aria-hidden="true" />
                  {classroom.teacherName}
                </p>
              </button>
            ))}
          </div>
        )}
      </section>
    </div>
  )
}
