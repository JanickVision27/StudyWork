import { useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Archive,
  ClipboardList,
  Pencil,
  Plus,
  Send,
  Trash2,
} from 'lucide-react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import AssignmentCard from '@/components/cards/AssignmentCard'
import Button from '@/components/common/Button'
import ConfirmDialog from '@/components/common/ConfirmDialog'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import Modal from '@/components/common/Modal'
import Skeleton from '@/components/common/Skeleton'
import Textarea from '@/components/common/Textarea'
import { useToast } from '@/components/common/Toast'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { getErrorMessage } from '@/services/api'
import { classroomService } from '@/services/classroomService'
import { submissionService } from '@/services/submissionService'
import { toDateTimeLocal } from '@/utils/dates'

/**
 * TeacherAssignments — `/teacher/assignments`.
 *
 * `GET /assignments/classroom/{classroomId}` (owner or enrolled student;
 * drafts are hidden from students — see `API_INTEGRATION.md` §7.3).
 *
 * Actions are exactly the ones the backend exposes, chosen from `status`:
 *   DRAFT      → Edit · Publish · Delete
 *   PUBLISHED  → Edit · Archive · Delete
 *   ARCHIVED   → Delete
 * There is no "duplicate" or "regenerate AI criteria" endpoint, so neither
 * is offered. Submission counts come from the teacher-only
 * `GET /submissions/assignment/{assignmentId}`.
 */
type AssignmentFormValues = z.infer<typeof assignmentSchema>

const assignmentSchema = z.object({
  title: z.string().min(1, 'Title is required').max(255, 'Max 255 characters'),
  description: z.string().max(4000, 'Max 4000 characters').optional(),
  instructions: z.string().max(8000, 'Max 8000 characters').optional(),
  totalMarks: z
    .string()
    .min(1, 'Maximum marks are required')
    .refine((value) => Number(value) > 0, 'Maximum marks must be greater than 0'),
  dueDate: z.string().min(1, 'Due date is required'),
})

interface ConfirmState {
  kind: 'delete' | 'publish' | 'archive'
  id: string
}

export default function TeacherAssignments() {
  useDocumentTitle('Assignments')
  const toast = useToast()
  const queryClient = useQueryClient()

  const [selectedId, setSelectedId] = useState<string>('')
  const [formOpen, setFormOpen] = useState(false)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [confirm, setConfirm] = useState<ConfirmState | null>(null)

  const classroomsQuery = useQuery({
    queryKey: ['classrooms', 'all'],
    queryFn: () => classroomService.getAll(),
  })

  const classrooms = classroomsQuery.data ?? []
  const activeId = selectedId || classrooms[0]?.id || ''

  const assignmentsQuery = useQuery({
    queryKey: ['classrooms', activeId, 'assignments', 'teacher'],
    queryFn: () => assignmentService.getByClassroom(activeId, 0, 100),
    enabled: activeId !== '',
  })

  const assignments = assignmentsQuery.data?.content ?? []

  // Submission counts per assignment (teacher-only endpoint).
  const countsQuery = useQuery({
    queryKey: [
      'classrooms',
      activeId,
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
    enabled: activeId !== '' && assignments.length > 0,
  })

  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: ['classrooms'] })
    await queryClient.invalidateQueries({ queryKey: ['assignments'] })
    await queryClient.invalidateQueries({ queryKey: ['submissions'] })
    await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  const actionMutation = useMutation({
    mutationFn: async ({ kind, id }: ConfirmState) => {
      switch (kind) {
        case 'delete':
          return assignmentService.remove(id)
        case 'publish':
          return assignmentService.publish(id)
        case 'archive':
          return assignmentService.archive(id)
      }
    },
    onSuccess: async (_data, variables) => {
      await invalidate()
      toast.success(
        variables.kind === 'delete'
          ? 'Assignment deleted'
          : variables.kind === 'publish'
            ? 'Assignment published — students can see it now'
            : 'Assignment archived',
      )
      setConfirm(null)
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      setConfirm(null)
    },
  })

  const openCreate = () => {
    setEditingId(null)
    setFormOpen(true)
  }
  const openEdit = (id: string) => {
    setEditingId(id)
    setFormOpen(true)
  }

  const editing = useMemo(
    () => assignments.find((item) => item.id === editingId) ?? null,
    [assignments, editingId],
  )

  const activeClassroomName = classrooms.find((c) => c.id === activeId)?.className

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Assignments
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage the work you set for each classroom — draft, publish,
            archive or delete.
          </p>
        </div>
        <Button
          leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
          disabled={activeId === ''}
          onClick={openCreate}
        >
          New assignment
        </Button>
      </div>

      {/* Classroom picker */}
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
          <label className="block max-w-md">
            <span className="mb-1.5 block text-sm font-medium text-slate-700">
              Classroom
            </span>
            <select
              value={activeId}
              onChange={(event) => setSelectedId(event.target.value)}
              className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2.5 text-sm text-slate-900 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-500/20"
            >
              {classrooms.map((classroom) => (
                <option key={classroom.id} value={classroom.id}>
                  {classroom.className} · {classroom.memberCount} member
                  {classroom.memberCount === 1 ? '' : 's'}
                </option>
              ))}
            </select>
          </label>
        )}
      </div>

      {/* List */}
      {activeId === '' ? null : assignmentsQuery.isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3" aria-busy="true">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} variant="card" />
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
      ) : assignments.length === 0 ? (
        <EmptyState
          icon={<ClipboardList className="h-6 w-6" />}
          title="No assignments in this classroom"
          description="Create the first assignment — it starts as a draft and becomes visible to students when you publish it."
          action={
            <Button
              leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
              onClick={openCreate}
            >
              New assignment
            </Button>
          }
        />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {assignments.map((assignment) => {
            const busy =
              actionMutation.isPending && actionMutation.variables?.id === assignment.id
            const count = countsQuery.data?.[assignment.id]
            return (
              <div key={assignment.id} className="flex flex-col gap-2">
                <AssignmentCard
                  assignment={assignment}
                  classroomName={activeClassroomName}
                  meta={
                    countsQuery.data
                      ? `${count ?? 0} submission${(count ?? 0) === 1 ? '' : 's'}`
                      : undefined
                  }
                />
                <div className="flex flex-wrap gap-2">
                  {assignment.status !== 'ARCHIVED' ? (
                    <Button
                      variant="secondary"
                      size="sm"
                      leftIcon={<Pencil className="h-4 w-4" aria-hidden="true" />}
                      onClick={() => openEdit(assignment.id)}
                    >
                      Edit
                    </Button>
                  ) : null}

                  {assignment.status === 'DRAFT' ? (
                    <Button
                      variant="ghost"
                      size="sm"
                      leftIcon={<Send className="h-4 w-4" aria-hidden="true" />}
                      loading={busy && confirm?.kind === 'publish'}
                      onClick={() => setConfirm({ kind: 'publish', id: assignment.id })}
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
                      onClick={() => setConfirm({ kind: 'archive', id: assignment.id })}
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
                    onClick={() => setConfirm({ kind: 'delete', id: assignment.id })}
                  >
                    Delete
                  </Button>
                </div>
              </div>
            )
          })}
        </div>
      )}

      <AssignmentFormModal
        open={formOpen}
        classroomId={activeId}
        initial={
          editing
            ? {
                id: editing.id,
                title: editing.title,
                totalMarks: editing.totalMarks,
                dueDate: editing.dueDate,
              }
            : null
        }
        onClose={() => setFormOpen(false)}
        onSaved={invalidate}
      />

      <ConfirmDialog
        open={confirm !== null}
        onClose={() => setConfirm(null)}
        onConfirm={() => confirm && actionMutation.mutate(confirm)}
        title={
          confirm?.kind === 'delete'
            ? 'Delete this assignment?'
            : confirm?.kind === 'publish'
              ? 'Publish this assignment?'
              : 'Archive this assignment?'
        }
        message={
          confirm?.kind === 'delete'
            ? 'All submissions and grades for this assignment are removed permanently. If submissions already exist the backend archives it instead of deleting.'
            : confirm?.kind === 'publish'
              ? 'Students in the classroom will immediately see the assignment and can submit against it.'
              : 'The assignment stops accepting submissions. Existing submissions and grades are kept.'
        }
        confirmLabel={
          confirm?.kind === 'delete'
            ? 'Delete'
            : confirm?.kind === 'publish'
              ? 'Publish'
              : 'Archive'
        }
        loading={actionMutation.isPending}
      />
    </div>
  )
}

function AssignmentFormModal({
  open,
  classroomId,
  initial,
  onClose,
  onSaved,
}: {
  open: boolean
  classroomId: string
  initial: {
    id: string
    title: string
    totalMarks: number
    dueDate: string
  } | null
  onClose: () => void
  onSaved: () => Promise<void>
}) {
  const toast = useToast()
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<AssignmentFormValues>({
    resolver: zodResolver(assignmentSchema),
    defaultValues: {
      title: '',
      description: '',
      instructions: '',
      totalMarks: '100',
      dueDate: '',
    },
  })

  const mutation = useMutation({
    mutationFn: async (values: AssignmentFormValues) => {
      const payload = {
        title: values.title.trim(),
        description: values.description?.trim() || undefined,
        instructions: values.instructions?.trim() || undefined,
        totalMarks: Number(values.totalMarks),
        dueDate: `${values.dueDate}:00`,
      }
      return initial
        ? assignmentService.update(initial.id, payload)
        : assignmentService.create(classroomId, payload)
    },
    onSuccess: async () => {
      await onSaved()
      toast.success(initial ? 'Assignment updated' : 'Assignment created as draft')
      reset()
      onClose()
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  // Reseed whenever the dialog opens for a different assignment.
  const seedKey = initial ? initial.id : 'new'
  useEffect(() => {
    if (!open) return
    reset({
      title: initial?.title ?? '',
      description: '',
      instructions: '',
      totalMarks: String(initial?.totalMarks ?? 100),
      dueDate: initial ? toDateTimeLocal(initial.dueDate) : '',
    })
    // `reset` is stable; re-run only when the target changes.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, seedKey])

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={initial ? 'Edit assignment' : 'New assignment'}
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button type="submit" form="assignment-form" loading={mutation.isPending}>
            {initial ? 'Save changes' : 'Create assignment'}
          </Button>
        </>
      }
    >
      <form
        id="assignment-form"
        onSubmit={handleSubmit((values) => mutation.mutate(values))}
        noValidate
        className="space-y-4"
      >
        <Input
          label="Title"
          placeholder="Photosynthesis lab report"
          error={errors.title?.message}
          required
          {...register('title')}
        />

        <Textarea
          label="Description"
          rows={3}
          placeholder="What students must do and how it will be marked."
          error={errors.description?.message}
          {...register('description')}
        />

        <Textarea
          label="Instructions"
          rows={4}
          placeholder="Step-by-step requirements, resources and submission format."
          error={errors.instructions?.message}
          {...register('instructions')}
        />

        <div className="grid gap-4 sm:grid-cols-2">
          <Input
            label="Maximum marks"
            type="number"
            min="1"
            step="1"
            error={errors.totalMarks?.message}
            required
            {...register('totalMarks')}
          />
          <Input
            label="Due date"
            type="datetime-local"
            hint="Must be in the future"
            error={errors.dueDate?.message}
            required
            {...register('dueDate')}
          />
        </div>

        <p className="rounded-lg bg-slate-50 px-3 py-2.5 text-xs leading-5 text-slate-500">
          New assignments are created as <strong>drafts</strong>. Use
          <strong> Publish</strong> to make them visible to students — students
          never see drafts.
        </p>
      </form>
    </Modal>
  )
}
