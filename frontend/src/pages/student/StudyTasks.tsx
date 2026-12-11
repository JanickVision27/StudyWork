import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ListTodo, Pencil, Plus, Trash2 } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { statusLabel } from '@/components/common/Badge'
import Button from '@/components/common/Button'
import ConfirmDialog from '@/components/common/ConfirmDialog'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import Modal from '@/components/common/Modal'
import Select from '@/components/common/Select'
import Skeleton from '@/components/common/Skeleton'
import Textarea from '@/components/common/Textarea'
import { useToast } from '@/components/common/Toast'
import StudyTaskCard from '@/components/cards/StudyTaskCard'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { getErrorMessage } from '@/services/api'
import { studyTaskService } from '@/services/studyTaskService'
import {
  STUDY_TASK_TRANSITIONS,
  type StudyTaskPriority,
  type StudyTaskStatus,
} from '@/types/studyTask'

/**
 * StudyTasks (student) — `/student/tasks`.
 *
 * `GET /study-tasks` with status/priority/sort filters (the backend
 * whitelists `dueDate|createdAt|updatedAt|title|priority`), plus create,
 * status-change and delete. Only transitions the backend allows
 * (`STUDY_TASK_TRANSITIONS`) are offered, so a change can never 422.
 *
 * Everything is scoped to the signed-in student — foreign tasks 404.
 */
const PRIORITY_OPTIONS: Array<{ value: string; label: string }> = [
  { value: 'LOW', label: 'Low' },
  { value: 'MEDIUM', label: 'Medium' },
  { value: 'HIGH', label: 'High' },
  { value: 'URGENT', label: 'Urgent' },
]

const STATUS_OPTIONS: Array<{ value: string; label: string }> = [
  { value: '', label: 'All statuses' },
  { value: 'TODO', label: 'To do' },
  { value: 'IN_PROGRESS', label: 'In progress' },
  { value: 'COMPLETED', label: 'Completed' },
  { value: 'CANCELLED', label: 'Cancelled' },
]

const SORT_OPTIONS: Array<{ value: string; label: string }> = [
  { value: 'dueDate,asc', label: 'Due date ↑' },
  { value: 'dueDate,desc', label: 'Due date ↓' },
  { value: 'createdAt,desc', label: 'Newest first' },
  { value: 'title,asc', label: 'Title A–Z' },
  { value: 'priority,desc', label: 'Priority (high first)' },
]

const createSchema = z.object({
  title: z.string().min(1, 'Title is required').max(255, 'Max 255 characters'),
  description: z.string().max(4000, 'Max 4000 characters').optional(),
  priority: z.enum(['LOW', 'MEDIUM', 'HIGH', 'URGENT']),
  estimatedHours: z
    .string()
    .min(1, 'Estimated hours are required')
    .refine((value) => Number(value) > 0, 'Estimated hours must be greater than 0'),
  dueDate: z.string().optional(),
})
type CreateValues = z.infer<typeof createSchema>

export default function StudyTasks() {
  useDocumentTitle('Study tasks')
  const toast = useToast()
  const queryClient = useQueryClient()

  const [status, setStatus] = useState<StudyTaskStatus | ''>('')
  const [priority, setPriority] = useState<StudyTaskPriority | ''>('')
  const [sort, setSort] = useState('dueDate,asc')
  const [createOpen, setCreateOpen] = useState(false)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [deletingId, setDeletingId] = useState<string | null>(null)

  const tasksQuery = useQuery({
    queryKey: ['study-tasks', status, priority, sort],
    queryFn: () =>
      studyTaskService.getAll({
        status: status || undefined,
        priority: priority || undefined,
        sort,
        page: 0,
        size: 100,
      }),
  })

  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: ['study-tasks'] })
    await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
    await queryClient.invalidateQueries({ queryKey: ['ai', 'study-plans'] })
  }

  const statusMutation = useMutation({
    mutationFn: ({ id, next }: { id: string; next: StudyTaskStatus }) =>
      studyTaskService.updateStatus(id, { status: next }),
    onSuccess: async () => {
      await invalidate()
      toast.success('Task status updated')
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => studyTaskService.remove(id),
    onSuccess: async () => {
      await invalidate()
      toast.success('Task deleted')
      setDeletingId(null)
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      setDeletingId(null)
    },
  })

  const tasks = tasksQuery.data?.content ?? []

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Study tasks
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Personal tasks — completing one never changes an assignment
            submission.
          </p>
        </div>
        <Button
          leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
          onClick={() => {
            setEditingId(null)
            setCreateOpen(true)
          }}
        >
          New task
        </Button>
      </div>

      {/* Filters */}
      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-card">
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          <Select
            label="Status"
            name="statusFilter"
            value={status}
            onChange={(event) => setStatus(event.target.value as StudyTaskStatus | '')}
            options={STATUS_OPTIONS}
          />
          <Select
            label="Priority"
            name="priorityFilter"
            value={priority}
            onChange={(event) =>
              setPriority(event.target.value as StudyTaskPriority | '')
            }
            placeholder="All priorities"
            options={PRIORITY_OPTIONS}
          />
          <Select
            label="Sort by"
            name="sortFilter"
            value={sort}
            onChange={(event) => setSort(event.target.value)}
            options={SORT_OPTIONS}
          />
        </div>
      </div>

      {/* List */}
      {tasksQuery.isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3" aria-busy="true">
          {Array.from({ length: 6 }, (_, index) => (
            <Skeleton key={index} variant="card" />
          ))}
        </div>
      ) : tasksQuery.error ? (
        <ErrorMessage
          size="lg"
          title="Could not load your tasks"
          message={
            tasksQuery.error instanceof Error
              ? tasksQuery.error.message
              : 'Unknown error'
          }
          onRetry={() => void tasksQuery.refetch()}
        />
      ) : tasks.length === 0 ? (
        <EmptyState
          icon={<ListTodo className="h-6 w-6" />}
          title="No study tasks yet"
          description="Break your assignments into small tasks and track them here."
          action={
            <Button
              leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
              onClick={() => {
                setEditingId(null)
                setCreateOpen(true)
              }}
            >
              Create your first task
            </Button>
          }
        />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {tasks.map((task) => {
            const current = task.status as StudyTaskStatus
            const allowed = STUDY_TASK_TRANSITIONS[current] ?? []
            return (
              <StudyTaskCard
                key={task.id}
                task={task}
                statusBusy={
                  statusMutation.isPending && statusMutation.variables?.id === task.id
                }
                availableStatuses={[
                  { value: current, label: statusLabel(current) },
                  ...allowed.map((next) => ({
                    value: next,
                    label: statusLabel(next),
                  })),
                ]}
                onStatusChange={(next) =>
                  statusMutation.mutate({ id: task.id, next: next as StudyTaskStatus })
                }
                actions={
                  <>
                    <Button
                      variant="ghost"
                      size="sm"
                      leftIcon={<Pencil className="h-4 w-4" aria-hidden="true" />}
                      onClick={() => {
                        setEditingId(task.id)
                        setCreateOpen(true)
                      }}
                    >
                      Edit
                    </Button>
                    <Button
                      variant="ghost"
                      size="sm"
                      className="text-danger-600 hover:bg-danger-50"
                      leftIcon={<Trash2 className="h-4 w-4" aria-hidden="true" />}
                      onClick={() => setDeletingId(task.id)}
                    >
                      Delete
                    </Button>
                  </>
                }
              />
            )
          })}
        </div>
      )}

      {/* Create / edit dialog */}
      <TaskFormModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        taskId={editingId}
        initial={
          editingId
            ? (tasks.find((task) => task.id === editingId) ?? null)
            : null
        }
        onSaved={invalidate}
      />

      {/* Delete confirmation */}
      <ConfirmDialog
        open={deletingId !== null}
        onClose={() => setDeletingId(null)}
        onConfirm={() => deletingId && deleteMutation.mutate(deletingId)}
        title="Delete this task?"
        message="The task is removed permanently. Assignments and submissions are not affected."
        confirmLabel="Delete task"
        loading={deleteMutation.isPending}
      />
    </div>
  )
}

/** Shared create/edit dialog for a study task. */
function TaskFormModal({
  open,
  onClose,
  taskId,
  initial,
  onSaved,
}: {
  open: boolean
  onClose: () => void
  taskId: string | null
  initial: {
    title: string
    description?: string | null
    priority: string
    estimatedHours: number
    dueDate?: string | null
  } | null
  onSaved: () => Promise<void>
}) {
  const toast = useToast()
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<CreateValues>({
    resolver: zodResolver(createSchema),
    defaultValues: {
      title: '',
      description: '',
      priority: 'MEDIUM',
      estimatedHours: '1',
      dueDate: '',
    },
  })

  // Reseed whenever the dialog opens or the target task changes.
  useEffect(() => {
    if (!open) return
    reset({
      title: initial?.title ?? '',
      description: initial?.description ?? '',
      priority: (initial?.priority as CreateValues['priority']) ?? 'MEDIUM',
      estimatedHours: String(initial?.estimatedHours ?? 1),
      dueDate: initial?.dueDate ? initial.dueDate.slice(0, 16) : '',
    })
  }, [open, initial, reset])

  const mutation = useMutation({
    mutationFn: async (values: CreateValues) => {
      const payload = {
        title: values.title.trim(),
        description: values.description?.trim() || undefined,
        priority: values.priority,
        estimatedHours: Number(values.estimatedHours),
        dueDate: values.dueDate ? `${values.dueDate}:00` : undefined,
      }
      return taskId
        ? studyTaskService.update(taskId, payload)
        : studyTaskService.create(payload)
    },
    onSuccess: async () => {
      await onSaved()
      toast.success(taskId ? 'Task updated' : 'Task created')
      reset()
      onClose()
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={taskId ? 'Edit task' : 'New study task'}
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button
            type="submit"
            form="study-task-form"
            loading={mutation.isPending}
          >
            {taskId ? 'Save changes' : 'Create task'}
          </Button>
        </>
      }
    >
      <form
        id="study-task-form"
        onSubmit={handleSubmit((values) => mutation.mutate(values))}
        noValidate
        className="space-y-4"
      >
        <Input
          label="Title"
          placeholder="Read chapter 4 and take notes"
          error={errors.title?.message}
          required
          {...register('title')}
        />

        <Textarea
          label="Description"
          rows={3}
          placeholder="Optional details — what “done” looks like"
          error={errors.description?.message}
          {...register('description')}
        />

        <div className="grid gap-4 sm:grid-cols-2">
          <Select
            label="Priority"
              error={errors.priority?.message}
            options={PRIORITY_OPTIONS}
            {...register('priority')}
          />
          <Input
            label="Estimated hours"
              type="number"
            min="0.01"
            step="0.25"
            error={errors.estimatedHours?.message}
            required
            {...register('estimatedHours')}
          />
        </div>

        <Input
          label="Due date"
          type="datetime-local"
          hint="Optional — used for sorting and overdue warnings"
          error={errors.dueDate?.message}
          {...register('dueDate')}
        />
      </form>
    </Modal>
  )
}
