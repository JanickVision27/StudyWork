import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Plus, School } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import ClassroomCard from '@/components/cards/ClassroomCard'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import JoinClassroomModal from '@/components/classroom/JoinClassroomModal'
import { useAuth } from '@/context/AuthContext'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { classroomService } from '@/services/classroomService'

/**
 * MyClassrooms (student) — `GET /classrooms`.
 *
 * Students only receive the classrooms they are enrolled in (backend rule).
 * "Join Classroom" opens `JoinClassroomModal`; after a successful join the
 * query is invalidated by the modal, so this list refreshes on its own.
 *
 * Clicking a card navigates to `/student/classrooms/:id`.
 */
export default function MyClassrooms() {
  useDocumentTitle('My classrooms')
  const navigate = useNavigate()
  const { role } = useAuth()
  const [joinOpen, setJoinOpen] = useState(false)

  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['classrooms'],
    queryFn: () => classroomService.getAll(),
  })

  if (isLoading) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label="Loading classrooms">
        <div className="flex items-center justify-between gap-3">
          <Skeleton variant="title" width="12rem" height="1.75rem" />
          <Skeleton variant="rect" width="10rem" height="2.5rem" />
        </div>
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {Array.from({ length: 6 }, (_, index) => (
            <Skeleton key={index} variant="card" />
          ))}
        </div>
      </div>
    )
  }

  if (error) {
    return (
      <ErrorMessage
        size="lg"
        title="Could not load your classrooms"
        message={error instanceof Error ? error.message : 'Unknown error'}
        onRetry={() => void refetch()}
      />
    )
  }

  const classrooms = data ?? []

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            My classrooms
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {classrooms.length === 0
              ? 'You have not joined a classroom yet.'
              : `${classrooms.length} classroom${classrooms.length === 1 ? '' : 's'} you are enrolled in`}
          </p>
        </div>

        <Button
          leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
          onClick={() => setJoinOpen(true)}
        >
          Join classroom
        </Button>
      </div>

      {classrooms.length === 0 ? (
        <EmptyState
          icon={<School className="h-6 w-6" />}
          title="No classrooms joined yet"
          description="Ask your teacher for a join code, then use “Join classroom” to enrol."
          action={
            <Button
              leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
              onClick={() => setJoinOpen(true)}
            >
              Join classroom
            </Button>
          }
        />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {classrooms.map((classroom) => (
            <ClassroomCard
              key={classroom.id}
              classroom={classroom}
              viewerRole={role ?? 'STUDENT'}
              onClick={() => navigate(`/student/classrooms/${classroom.id}`)}
            />
          ))}
        </div>
      )}

      <JoinClassroomModal open={joinOpen} onClose={() => setJoinOpen(false)} />
    </div>
  )
}
