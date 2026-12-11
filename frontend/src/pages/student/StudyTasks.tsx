import { useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ListTodo, Pencil, Plus, Search, Trash2 } from 'lucide-react'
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
import { assignmentService } from '@/services/assignmentService'
import { getErrorMessage } from '@/services/api'
import { studyTaskService } from '@/services/studyTaskService'
import {
  STUDY_TASK_TRANSITIONS,
  type StudyTaskPriority,
  type StudyTaskStatus,
} from '@/types/studyTask'
import type { StudyTaskResponse } from '@/types/studyTask'
import { cn } from '@/utils/cn'

/**
 * StudyTasks (student) — `/student/tasks`.
 *
 * `GET /study-tasks` with the backend's status/priority/sort filters
 * (sort whitelist: `dueDate|createdAt|updatedAt|title|priority`), plus
 * create, status-change and delete. Only transitions the backend allows
 * (`STUDY_TASK_TRANSITIONS`) are offered, so a change can never 422.
 *
 * Tabs
 * ----
 * `All / To Do / In Progress / Completed` map onto the server-side `status`
 * filter; **High Priority** has no single backend value (it is HIGH *or*
 * URGENT), so that tab filters client-side. Title search is client-side too —
 * the backend exposes no title filter (see `docs/api-integration.md` §7.6).
 *
 * Everything is scoped to the signed-in student: foreign tasks answer 404,
 * so only your own rows are ever visible. Completing a task never touches an
 * assignment or submission — `PUT /study-tasks/{id}/status` only mutates the
 * task row.
 */
const PRIORITY_OPTIONS: Array<{ value: string; label: string }> = [
  { value: 'LOW', label: 'Low' },
  { value: 'MEDIUM', label: 'Medium' },
  { value: 'HIGH', label: 'High' },
  { value: 'URGENT', label: 'Urgent' },
]

const SORT_OPTIONS: Array<{ value: string; label: string }> = [
  { value: 'dueDate,asc', label: 'Due date (soonest)' },
  { value: 'dueDate,desc', label: 'Due date (latest)' },
  { value: 'priority,desc', label: 'Priority (high first)' },
  { value: 'createdAt,desc', label: 'Created date (newest)' },
  { value: 'createdAt,asc', label: 'Created date (oldest)' },
  { value: 'title,asc', label: 'Title A–Z' },
]

type Tab = 'all' | StudyTaskStatus | 'high'

const TABS: Array<{ id: Tab; label: string }> = [
  { id: 'all', label: 'All' },
  { id: 'TODO', label: 'To Do' },
  { id: 'IN_PROGRESS', label: 'In Progress' },
  { id: 'COMPLETED', label: 'Completed' },
  { id: 'high', label: 'High Priority' },
]

const HIGH_PRIORITIES = new Set<StudyTaskPriority>(['HIGH', 'URGENT'])

const createSchema = z.object({
  title: z.string().min(1, 'Title is required').max(255, 'Max 255 characters'),
  description: z.string().max(4000, 'Max 4000 characters').optional(),
  priority: z.enum(['LOW', 'MEDIUM', 'HIGH', 'URGENT']),
  estimatedHours: z
    .string()
    .min(1, 'Estimated hours are required')
    .refine((value) => Number(value) > 0, 'Estimated hours must be greater than 0'),
  dueDate: z.string().optional(),
  /** Optional link — only settable when creating (see UpdateStudyTaskRequest). */
  assignmentId: z.string().optional(),
})
type CreateValues = z.infer<typeof createSchema>

export default function StudyTasks() {
  useDocumentTitle('Study tasks')
  const toast = useToast()
  const queryClient = useQueryClient()

  const [tab, setTab] = useState<Tab>('all')
  const [search, setSearch] = useState('')
  const [sort, setSort] = useState('dueDate,asc')
  const [createOpen, setCreateOpen] = useState(false)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [deletingId, setDeletingId] = useState<string | null>(null)

  /** Server-side status filter (undefined for All / High Priority). */
  const statusFilter =
    tab === 'all' || tab === 'high' ? undefined : (tab as StudyTaskStatus)

  const tasksQuery = useQuery({
    queryKey: ['study-tasks', statusFilter ?? 'all', sort],
    queryFn: () =>
      studyTaskService.getAll({
        status: statusFilter,
        sort,
        page: 0,
        size: 100,
      }),
  })

  /**
   * Unfiltered snapshot used only for the completion bar, so switching tabs
   * never makes the percentage jump around.
   */
  const progressQuery = useQuery({
    queryKey: ['study-tasks', 'progress'],
    queryFn: () => studyTaskService.getAll({ page: 0, size: 100 }),
    staleTime: 30_000,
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

  const allTasks = tasksQuery.data?.content ?? []

  /** Tab + title search, applied after the server has done its filtering. */
  const tasks = useMemo(() => {
    const needle = search.trim().toLowerCase()
    return allTasks.filter((task) => {
      if (tab === 'high' && !HIGH_PRIORITIES.has(task.priority as StudyTaskPriority)) {
        return false
      }
      if (needle && !task.title.toLowerCase().includes(needle)) return false
      return true
    })
  }, [allTasks, tab, search])

  const progressAll = progressQuery.data?.content ?? []
  const completedCount = progressAll.filter(
    (task) => task.status === 'COMPLETED',
  ).length
  const totalForProgress = progressAll.length
  const completionPct =
    totalForProgress === 0
      ? 0
      : Math.round((completedCount / totalForProgress) * 100)

  const openCreate = () => {
    setEditingId(null)
    setCreateOpen(true)
  }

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
          onClick={openCreate}
        >
          New task
        </Button>
      </div>

      {/* Completion progress */}
      <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="text-base font-semibold text-slate-900">
            Task progress
          </h2>
          <p className="text-sm text-slate-500">
            {totalForProgress === 0
              ? 'No tasks yet'
              : `${completedCount} of ${totalForProgress} completed · ${completionPct}%`}
          </p>
        </div>
        <div
          role="progressbar"
          aria-valuenow={completionPct}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-label="Task completion"
          className="mt-3 h-2.5 w-full overflow-hidden rounded-full bg-slate-100"
        >
          <div
            className="h-full rounded-full bg-success-500 transition-[width] duration-500"
            style={{ width: `${completionPct}%` }}
          />
        </div>
      </div>

      {/* Tabs + search + sort */}
      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-card">
        <div
          role="tablist"
          aria-label="Filter tasks"
          className="flex flex-wrap gap-2"
        >
          {TABS.map((item) => (
            <button
              key={item.id}
              type="button"
              role="tab"
              aria-selected={tab === item.id}
              onClick={() => setTab(item.id)}
              className={cn(
                'rounded-full px-3.5 py-1.5 text-sm font-medium transition',
                tab === item.id
                  ? 'bg-primary-600 text-white'
                  : 'bg-slate-100 text-slate-600 hover:bg-slate-200',
              )}
            >
              {item.label}
            </button>
          ))}
        </div>

        <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          <div className="relative">
            <Search
              className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
              aria-hidden="true"
            />
            <input
              type="search"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              placeholder="Search by title…"
              aria-label="Search tasks by title"
              className="w-full rounded-lg border border-slate-300 bg-white py-2.5 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100"
            />
          </div>

          <Select
            label="Sort by"
            name="sortFilter"
            value={sort}
            onChange={(event) => setSort(event.target.value)}
            options={SORT_OPTIONS}
            containerClassName="lg:col-span-2"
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
          description={
            search || tab !== 'all'
              ? 'No tasks match the current filter — try another tab or clear the search.'
              : 'Break your assignments into small tasks and track them here.'
          }
          action={
            search || tab !== 'all' ? (
              <Button
                variant="secondary"
                onClick={() => {
                  setSearch('')
                  setTab('all')
                }}
              >
                Clear filters
              </Button>
            ) : (
              <Button
                leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
                onClick={openCreate}
              >
                Create your first task
              </Button>
            )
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
          editingId ? (tasks.find((task) => task.id === editingId) ?? null) : null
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
  initial: StudyTaskResponse | null
  onSaved: () => Promise<void>
}) {
  const toast = useToast()
  const isEdit = taskId !== null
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
      assignmentId: '',
    },
  })

  // Only fetched when the dialog is open — the dropdown is create-only.
  const assignmentsQuery = useQuery({
    queryKey: ['assignments', 'all'],
    queryFn: () => assignmentService.getAll(0, 100),
    enabled: open && !isEdit,
    staleTime: 60_000,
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
      assignmentId: '',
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
        // `UpdateStudyTaskRequest` has no assignmentId — the link is set once.
        assignmentId: !isEdit && values.assignmentId ? values.assignmentId : undefined,
      }
      return taskId
        ? studyTaskService.update(taskId, payload)
        : studyTaskService.create(payload)
    },
    onSuccess: async () => {
      await onSaved()
      toast.success(isEdit ? 'Task updated' : 'Task created')
      reset()
      onClose()
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const assignmentOptions = [
    { value: '', label: 'Not linked to an assignment' },
    ...(assignmentsQuery.data?.content ?? []).map((assignment) => ({
      value: assignment.id,
      label: assignment.title,
    })),
  ]

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={isEdit ? 'Edit task' : 'New study task'}
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button type="submit" form="study-task-form" loading={mutation.isPending}>
            {isEdit ? 'Save changes' : 'Create task'}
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

        <Select
          label="Linked assignment"
          hint={
            isEdit
              ? 'The link is set when a task is created and cannot be changed later.'
              : 'Optional — shows on the task card so you know what it belongs to.'
          }
          options={assignmentOptions}
          disabled={isEdit || assignmentsQuery.isLoading}
          error={errors.assignmentId?.message}
          {...register('assignmentId')}
        />
      </form>
    </Modal>
  )
}
