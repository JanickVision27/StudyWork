import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { ArrowDownUp, BookOpen, Search, X } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import AssignmentCard from '@/components/cards/AssignmentCard'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import Select from '@/components/common/Select'
import Skeleton from '@/components/common/Skeleton'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { classroomService } from '@/services/classroomService'
import { submissionService } from '@/services/submissionService'
import type { SubmissionResponse } from '@/types/submission'

/**
 * StudentAssignments — `GET /assignments` (published rows of the classrooms
 * the student is enrolled in; drafts are filtered out by the backend).
 *
 * Extra client-side views on top of that list:
 *  - search by title
 *  - filter by classroom (dropdown built from `GET /classrooms`)
 *  - filter by submission status (Not Submitted / Submitted / Late / Graded)
 *  - sort by due date (toggle)
 *
 * Submission state per assignment is resolved with one parallel
 * `GET /submissions/my/assignment/{id}` round (404 → "not submitted"),
 * collected into a single query so the whole page is still one cache entry.
 */
type SubmissionFilter = '' | 'NOT_SUBMITTED' | 'SUBMITTED' | 'LATE' | 'GRADED'

const STATUS_OPTIONS: Array<{ value: SubmissionFilter; label: string }> = [
  { value: '', label: 'All statuses' },
  { value: 'NOT_SUBMITTED', label: 'Not submitted' },
  { value: 'SUBMITTED', label: 'Submitted' },
  { value: 'LATE', label: 'Late' },
  { value: 'GRADED', label: 'Graded' },
]

export default function StudentAssignments() {
  useDocumentTitle('Assignments')
  const navigate = useNavigate()

  const [search, setSearch] = useState('')
  const [classroomId, setClassroomId] = useState('')
  const [status, setStatus] = useState<SubmissionFilter>('')
  const [sortAsc, setSortAsc] = useState(true)

  const classroomsQuery = useQuery({
    queryKey: ['classrooms'],
    queryFn: () => classroomService.getAll(),
  })

  const assignmentsQuery = useQuery({
    queryKey: ['assignments', 'all'],
    queryFn: () => assignmentService.getAll(0, 100),
  })

  const assignmentIds = useMemo(
    () => assignmentsQuery.data?.content.map((item) => item.id) ?? [],
    [assignmentsQuery.data],
  )

  // One parallel batch of "my submission" reads for the visible assignments.
  const submissionsQuery = useQuery({
    queryKey: ['submissions', 'mine-by-assignment', assignmentIds],
    queryFn: async (): Promise<Record<string, SubmissionResponse | null>> => {
      const results = await Promise.allSettled(
        assignmentIds.map((id) => submissionService.getMine(id)),
      )
      const map: Record<string, SubmissionResponse | null> = {}
      assignmentIds.forEach((id, index) => {
        const result = results[index]
        map[id] = result?.status === 'fulfilled' ? result.value : null
      })
      return map
    },
    enabled: assignmentIds.length > 0,
  })

  const classroomNameById = useMemo(() => {
    const map = new Map<string, string>()
    classroomsQuery.data?.forEach((classroom) =>
      map.set(classroom.id, classroom.className),
    )
    return map
  }, [classroomsQuery.data])

  if (assignmentsQuery.isLoading) return <AssignmentsSkeleton />

  if (assignmentsQuery.error) {
    return (
      <ErrorMessage
        size="lg"
        title="Could not load assignments"
        message={
          assignmentsQuery.error instanceof Error
            ? assignmentsQuery.error.message
            : 'Unknown error'
        }
        onRetry={() => void assignmentsQuery.refetch()}
      />
    )
  }

  const submissions = submissionsQuery.data ?? {}
  const all = assignmentsQuery.data?.content ?? []

  const filtered = all
    .map((assignment) => ({
      assignment,
      submission: submissions[assignment.id] ?? null,
      classroomName: classroomNameById.get(assignment.classroomId) ?? '',
    }))
    .filter((row) => {
      if (search && !row.assignment.title.toLowerCase().includes(search.toLowerCase())) {
        return false
      }
      if (classroomId && row.assignment.classroomId !== classroomId) return false
      if (status) {
        const current: SubmissionFilter =
          row.submission === null ? 'NOT_SUBMITTED' : (row.submission.status as SubmissionFilter)
        if (current !== status) return false
      }
      return true
    })
    .sort((a, b) => {
      const left = new Date(a.assignment.dueDate).getTime()
      const right = new Date(b.assignment.dueDate).getTime()
      return sortAsc ? left - right : right - left
    })

  const hasFilters = Boolean(search || classroomId || status)

  const clearFilters = () => {
    setSearch('')
    setClassroomId('')
    setStatus('')
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Assignments
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {all.length === 0
              ? 'No published assignments yet.'
              : `${all.length} published assignment${all.length === 1 ? '' : 's'}`}
          </p>
        </div>
      </div>

      {/* ---------- Filters ---------- */}
      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-card">
        <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-4">
          <Input
            label="Search"
            name="search"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Search by title…"
            leftIcon={<Search className="h-4 w-4" aria-hidden="true" />}
            rightIcon={
              search ? (
                <button
                  type="button"
                  onClick={() => setSearch('')}
                  aria-label="Clear search"
                  className="rounded p-1 hover:text-slate-600"
                >
                  <X className="h-4 w-4" aria-hidden="true" />
                </button>
              ) : undefined
            }
          />

          <Select
            label="Classroom"
            name="classroomFilter"
            value={classroomId}
            onChange={(event) => setClassroomId(event.target.value)}
            placeholder="All classrooms"
            options={(classroomsQuery.data ?? []).map((classroom) => ({
              value: classroom.id,
              label: classroom.className,
            }))}
          />

          <Select
            label="Status"
            name="statusFilter"
            value={status}
            onChange={(event) => setStatus(event.target.value as SubmissionFilter)}
            options={STATUS_OPTIONS}
          />

          <div className="flex items-end gap-2">
            <Button
              variant="secondary"
              className="flex-1"
              onClick={() => setSortAsc((asc) => !asc)}
              leftIcon={<ArrowDownUp className="h-4 w-4" aria-hidden="true" />}
            >
              Due date {sortAsc ? '↑' : '↓'}
            </Button>
            {hasFilters ? (
              <Button variant="ghost" onClick={clearFilters}>
                Clear
              </Button>
            ) : null}
          </div>
        </div>
      </div>

      {/* ---------- Results ---------- */}
      {all.length === 0 ? (
        <EmptyState
          icon={<BookOpen className="h-6 w-6" />}
          title="No assignments available"
          description="Once your teachers publish work, it will show up here."
          action={
            <Button
              variant="secondary"
              onClick={() => void assignmentsQuery.refetch()}
            >
              Refresh
            </Button>
          }
        />
      ) : filtered.length === 0 ? (
        <EmptyState
          size="sm"
          icon={<Search className="h-6 w-6" />}
          title="No assignments match your filters"
          description="Try a different search term, classroom or status."
          action={
            <Button variant="secondary" onClick={clearFilters}>
              Clear filters
            </Button>
          }
        />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {filtered.map(({ assignment, submission, classroomName }) => (
            <AssignmentCard
              key={assignment.id}
              assignment={assignment}
              classroomName={classroomName}
              onClick={() => navigate(`/student/assignments/${assignment.id}`)}
              meta={
                submission ? (
                  <Badge status={submission.status} dot />
                ) : (
                  <Badge tone="neutral" dot>
                    Not submitted
                  </Badge>
                )
              }
            />
          ))}
        </div>
      )}
    </div>
  )
}

function AssignmentsSkeleton() {
  return (
    <div className="space-y-6" aria-busy="true" aria-label="Loading assignments">
      <div>
        <Skeleton variant="title" width="10rem" height="1.75rem" />
        <div className="mt-2">
          <Skeleton variant="text" width="16rem" />
        </div>
      </div>
      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-card">
        <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-4">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} variant="rect" height="3.75rem" />
          ))}
        </div>
      </div>
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {Array.from({ length: 6 }, (_, index) => (
          <Skeleton key={index} variant="card" />
        ))}
      </div>
    </div>
  )
}
