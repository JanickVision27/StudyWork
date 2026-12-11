import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Archive,
  ClipboardList,
  Eye,
  Pencil,
  Plus,
  Search,
  Send,
  Trash2,
} from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import Badge, { type BadgeTone } from '@/components/common/Badge'
import Button from '@/components/common/Button'
import ConfirmDialog from '@/components/common/ConfirmDialog'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Select from '@/components/common/Select'
import Skeleton from '@/components/common/Skeleton'
import { useToast } from '@/components/common/Toast'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { classroomService } from '@/services/classroomService'
import { getErrorMessage } from '@/services/api'
import { submissionService } from '@/services/submissionService'
import { formatDate } from '@/utils/dates'

/**
 * ManageAssignments — `/teacher/assignments`.
 *
 * `GET /assignments/classroom/{classroomId}` per classroom (owner or
 * enrolled student; drafts are hidden from students — `docs/api-integration.md`
 * §7.3). Filters: classroom + status + title search (client-side — the
 * backend has no title filter). Actions map 1:1 onto real endpoints:
 * publish → `POST /{id}/publish`, archive → `POST /{id}/archive`,
 * delete → `DELETE /{id}` (archives instead when submissions exist).
 *
 * Status colours follow the brief: DRAFT yellow, PUBLISHED green,
 * ARCHIVED grey.
 */
const STATUS_TONE: Record<string, BadgeTone> = {
  DRAFT: 'warning',
  PUBLISHED: 'success',
  ARCHIVED: 'neutral',
}

type ConfirmState =
  | { kind: 'publish'; id: string; title: string }
  | { kind: 'archive'; id: string; title: string }
  | { kind: 'delete'; id: string; title: string }

export default function ManageAssignments() {
  useDocumentTitle('Assignments')
  const toast = useToast()
  const navigate = useNavigate()
  const queryClient = useQueryClient()

  const [classroomId, setClassroomId] = useState('')
  const [status, setStatus] = useState('')
  const [search, setSearch] = useState('')
  const [confirm, setConfirm] = useState<ConfirmState | null>(null)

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

  // Submission counts — teacher-only `GET /submissions/assignment/{id}`.
  const countsQuery = useQuery({
    queryKey: [
      'classrooms',
      activeClassroomId,
      'submission-counts',
      assignments.map((a) => a.id).join(','),
    ],
    queryFn: async () => {
      const results = await Promise.allSettled(
        assignments.map((assignment) =>
          submissionService.getByAssignment(assignment.id),
        ),
      )
      const map: Record<string, number> = {}
      assignments.forEach((assignment, index) => {
        const result = results[index]
        map[assignment.id] = result.status === 'fulfilled' ? result.value.length : 0
      })
      return map
    },
    enabled: activeClassroomId !== '' && assignments.length > 0,
  })

  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: ['assignments'] })
    await queryClient.invalidateQueries({ queryKey: ['classrooms'] })
    await queryClient.invalidateQueries({ queryKey: ['submissions'] })
    await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  const actionMutation = useMutation({
    mutationFn: ({ kind, id }: ConfirmState) => {
      if (kind === 'publish') return assignmentService.publish(id)
      if (kind === 'archive') return assignmentService.archive(id)
      return assignmentService.remove(id)
    },
    onSuccess: async (_data, variables) => {
      await invalidate()
      toast.success(
        variables.kind === 'publish'
          ? 'Assignment published — students can see it now'
          : variables.kind === 'archive'
            ? 'Assignment archived'
            : 'Assignment deleted',
      )
      setConfirm(null)
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      setConfirm(null)
    },
  })

  const classroomNameById = useMemo(() => {
    const map = new Map<string, string>()
    classrooms.forEach((classroom) => map.set(classroom.id, classroom.className))
    return map
  }, [classrooms])

  const rows = assignments.filter((assignment) => {
    if (status && assignment.status !== status) return false
    const needle = search.trim().toLowerCase()
    if (needle && !assignment.title.toLowerCase().includes(needle)) return false
    return true
  })

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Assignments
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Draft, publish and archive the work you set for each classroom.
          </p>
        </div>
        <Button
          leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
          disabled={classrooms.length === 0}
          onClick={() => navigate('/teacher/assignments/new')}
        >
          New assignment
        </Button>
      </div>

      {/* Filters */}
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
          <p className="text-sm text-slate-500">
            You have no classrooms yet — create one from{' '}
            <span className="font-medium text-slate-700">My classrooms</span> first.
          </p>
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <Select
              label="Classroom"
              name="classroomFilter"
              value={activeClassroomId}
              onChange={(event) => setClassroomId(event.target.value)}
              options={classrooms.map((classroom) => ({
                value: classroom.id,
                label: classroom.className,
              }))}
            />
            <Select
              label="Status"
              name="statusFilter"
              value={status}
              onChange={(event) => setStatus(event.target.value)}
              options={[
                { value: '', label: 'All statuses' },
                { value: 'DRAFT', label: 'Draft' },
                { value: 'PUBLISHED', label: 'Published' },
                { value: 'ARCHIVED', label: 'Archived' },
              ]}
            />
            <div className="relative">
              <Search
                className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                aria-hidden="true"
              />
              <label className="mb-1.5 block text-sm font-medium text-slate-700">
                Search
              </label>
              <input
                type="search"
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Search by title…"
                aria-label="Search assignments by title"
                className="w-full rounded-lg border border-slate-300 bg-white py-2.5 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100"
              />
            </div>
          </div>
        )}
      </div>

      {/* List */}
      {activeClassroomId === '' ? null : assignmentsQuery.isLoading ? (
        <div className="space-y-3" aria-busy="true">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} variant="rect" height="5rem" />
          ))}
        </div>
      ) : assignmentsQuery.error ? (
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
      ) : rows.length === 0 ? (
        <EmptyState
          icon={<ClipboardList className="h-6 w-6" />}
          title={
            assignments.length === 0
              ? 'No assignments in this classroom'
              : 'No assignments match your filters'
          }
          description={
            assignments.length === 0
              ? 'Create the first assignment — it starts as a draft.'
              : 'Try another status or clear the search.'
          }
          action={
            assignments.length === 0 ? (
              <Button
                leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
                onClick={() => navigate('/teacher/assignments/new')}
              >
                New assignment
              </Button>
            ) : (
              <Button
                variant="secondary"
                onClick={() => {
                  setStatus('')
                  setSearch('')
                }}
              >
                Clear filters
              </Button>
            )
          }
        />
      ) : (
        <div className="space-y-3">
          {rows.map((assignment) => {
            const busy =
              actionMutation.isPending &&
              actionMutation.variables?.id === assignment.id
            const count = countsQuery.data?.[assignment.id]
            return (
              <article
                key={assignment.id}
                className="rounded-xl border border-slate-200 bg-white p-4 shadow-card"
              >
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="text-base font-semibold text-slate-900">
                        {assignment.title}
                      </h2>
                      <Badge status={assignment.status} tone={STATUS_TONE[assignment.status]} dot />
                    </div>
                    <p className="mt-1 text-sm text-slate-500">
                      {classroomNameById.get(assignment.classroomId) ?? 'Classroom'} ·
                      due {formatDate(assignment.dueDate)} · {assignment.totalMarks}{' '}
                      marks
                      {countsQuery.data
                        ? ` · ${count ?? 0} submission${(count ?? 0) === 1 ? '' : 's'}`
                        : ''}
                    </p>
                  </div>
                </div>

                <div className="mt-3 flex flex-wrap gap-2">
                  <Button
                    variant="secondary"
                    size="sm"
                    leftIcon={<Pencil className="h-4 w-4" aria-hidden="true" />}
                    onClick={() =>
                      navigate(`/teacher/assignments/${assignment.id}/edit`)
                    }
                  >
                    Edit
                  </Button>
                  <Button
                    variant="ghost"
                    size="sm"
                    leftIcon={<Eye className="h-4 w-4" aria-hidden="true" />}
                    onClick={() =>
                      navigate(`/teacher/assignments/${assignment.id}/submissions`)
                    }
                  >
                    View submissions
                  </Button>
                  {assignment.status === 'DRAFT' ? (
                    <Button
                      variant="ghost"
                      size="sm"
                      leftIcon={<Send className="h-4 w-4" aria-hidden="true" />}
                      loading={busy && confirm?.kind === 'publish'}
                      onClick={() =>
                        setConfirm({
                          kind: 'publish',
                          id: assignment.id,
                          title: assignment.title,
                        })
                      }
                    >
                      Publish
                    </Button>
                  ) : null}
                  {assignment.status === 'PUBLISHED' ? (
                    <Button
                      variant="ghost"
                      size="sm"
                      leftIcon={<Archive className="h-4 w-4" aria-hidden="true" />}
                      loading={busy && confirm?.kind === 'archive'}
                      onClick={() =>
                        setConfirm({
                          kind: 'archive',
                          id: assignment.id,
                          title: assignment.title,
                        })
                      }
                    >
                      Archive
                    </Button>
                  ) : null}
                  <Button
                    variant="ghost"
                    size="sm"
                    className="text-danger-600 hover:bg-danger-50"
                    leftIcon={<Trash2 className="h-4 w-4" aria-hidden="true" />}
                    loading={busy && confirm?.kind === 'delete'}
                    onClick={() =>
                      setConfirm({
                        kind: 'delete',
                        id: assignment.id,
                        title: assignment.title,
                      })
                    }
                  >
                    Delete
                  </Button>
                </div>
              </article>
            )
          })}
        </div>
      )}

      <ConfirmDialog
        open={confirm !== null}
        onClose={() => setConfirm(null)}
        onConfirm={() => confirm && actionMutation.mutate(confirm)}
        title={
          confirm?.kind === 'publish'
            ? `Publish “${confirm.title}”?`
            : confirm?.kind === 'archive'
              ? `Archive “${confirm.title}”?`
              : `Delete “${confirm?.title}”?`
        }
        message={
          confirm?.kind === 'publish'
            ? 'Students in the classroom will immediately see the assignment and can submit against it.'
            : confirm?.kind === 'archive'
              ? 'The assignment stops accepting submissions. Existing submissions and grades are kept.'
              : 'All submissions and grades are removed permanently. If submissions already exist, the backend archives it instead of deleting.'
        }
        confirmLabel={
          confirm?.kind === 'publish'
            ? 'Publish'
            : confirm?.kind === 'archive'
              ? 'Archive'
              : 'Delete'
        }
        destructive={confirm?.kind === 'delete'}
        loading={actionMutation.isPending}
      />
    </div>
  )
}
