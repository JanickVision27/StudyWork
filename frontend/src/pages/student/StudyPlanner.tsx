import { useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  AlertTriangle,
  CalendarRange,
  CalendarDays,
  Check,
  ChevronDown,
  History,
  Sparkles,
  Plus,
  Trash2,
} from 'lucide-react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import Badge, { statusLabel } from '@/components/common/Badge'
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
import { getErrorMessage } from '@/services/api'
import { studyPlanService } from '@/services/studyPlanService'
import { studyTaskService } from '@/services/studyTaskService'
import type { StudyPlanItemResponse, StudyPlanResponse } from '@/types/studyPlan'
import { cn } from '@/utils/cn'
import { formatDate, formatLocalDate } from '@/utils/dates'
import { plannerService } from '@/services/plannerService'
import type { PlannerDraft } from '@/types/planner'
import { Link } from 'react-router-dom'

/**
 * AI Study Planner (student) — `/student/plans`.
 *
 * `GET /ai/study-plans` lists only the caller's own plans (others → 404).
 * Workflow matches the backend exactly:
 *
 *   generate → DRAFT → approve (APPROVED) | revise (new DRAFT, old → ARCHIVED)
 *
 * A plan is **never** approved automatically: `POST /ai/study-plans/{id}/approve`
 * only fires after the student presses "Approve plan" and confirms it.
 * `generate` and `revise` call Gemini and can take up to 30 s.
 *
 * Warnings below the schedule are computed purely from backend numbers —
 * allocated hours vs. `availableHoursPerDay`, total capacity over the window,
 * and the real due dates read from `GET /study-tasks`.
 */
const generateSchema = z
  .object({
    startDate: z.string().min(1, 'Start date is required'),
    endDate: z.string().min(1, 'End date is required'),
    assignmentId: z.string().optional(),
    availableHoursPerDay: z
      .string()
      .min(1, 'Available hours per day are required')
      .refine(
        (value) => Number(value) > 0,
        'Available hours per day must be greater than 0',
      ),
  })
  .superRefine((values, ctx) => {
    if (values.startDate && values.endDate && values.startDate > values.endDate) {
      ctx.addIssue({
        code: 'custom',
        path: ['endDate'],
        message: 'End date must be after the start date',
      })
    }
  })
type GenerateValues = z.infer<typeof generateSchema>

const reviseSchema = z.object({
  feedback: z.string().min(1, 'Tell the AI what to change'),
})
type ReviseValues = z.infer<typeof reviseSchema>

const DAY_MS = 86_400_000

interface DayGroup {
  date: string
  items: StudyPlanItemResponse[]
  totalHours: number
}

export default function StudyPlanner() {
  useDocumentTitle('AI study planner')
  const toast = useToast()
  const queryClient = useQueryClient()

  const [showHistory, setShowHistory] = useState(false)
  const [approvingId, setApprovingId] = useState<string | null>(null)
  const [deletingPlanId, setDeletingPlanId] = useState<string | null>(null)
  const [reviseTarget, setReviseTarget] = useState<StudyPlanResponse | null>(null)

  const plansQuery = useQuery({
    queryKey: ['ai', 'study-plans'],
    queryFn: () => studyPlanService.getAll(),
  })

  /** Real task rows — used for priority / due-date indicators on the schedule. */
  const tasksQuery = useQuery({
    queryKey: ['study-tasks', 'planner-map'],
    queryFn: () => studyTaskService.getAll({ page: 0, size: 100 }),
    staleTime: 60_000,
  })

  const invalidate = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['ai', 'study-plans'] }),
      queryClient.invalidateQueries({ queryKey: ['study-tasks'] }),
      queryClient.invalidateQueries({ queryKey: ['dashboard'] }),
      queryClient.invalidateQueries({ queryKey: ['calendar'] }),
    ])
  }

  const approveMutation = useMutation({
    mutationFn: (planId: string) => studyPlanService.approve(planId),
    onSuccess: async () => {
      await invalidate()
      toast.success('Study plan approved')
      setApprovingId(null)
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      setApprovingId(null)
    },
  })

  const deletePlanMutation = useMutation({
    mutationFn: (id: string) => plannerService.deletePlan(id),
    onSuccess: async () => { await invalidate(); setDeletingPlanId(null); toast.success('Current plan cleared') },
    onError: (error) => { setDeletingPlanId(null); toast.error(getErrorMessage(error)) },
  })

  const toggleTaskMutation = useMutation({
    mutationFn: (taskId: string) => plannerService.toggleComplete(taskId),
    onSuccess: async () => { await invalidate(); toast.success('Task completion updated') },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const plans = plansQuery.data ?? []
  const current =
    plans.find((plan) => plan.status === 'DRAFT') ??
    plans.find((plan) => plan.status === 'APPROVED') ??
    null
  const history = plans.filter((plan) => plan.id !== current?.id)

  const taskById = useMemo(() => {
    const map = new Map(
      (tasksQuery.data?.content ?? []).map((task) => [task.id, task]),
    )
    return map
  }, [tasksQuery.data])

  const dayGroups = useMemo(
    () => groupByDay(current?.items ?? []),
    [current],
  )

  const warnings = useMemo(
    () => (current ? planWarnings(current, dayGroups, taskById) : []),
    [current, dayGroups, taskById],
  )

  if (plansQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true">
        <Skeleton variant="title" width="16rem" height="1.75rem" />
        <Skeleton variant="rect" height="12rem" />
        <Skeleton variant="rect" height="18rem" />
      </div>
    )
  }

  if (plansQuery.error) {
    return (
      <ErrorMessage
        size="lg"
        title="Could not load your study plans"
        message={
          plansQuery.error instanceof Error
            ? plansQuery.error.message
            : 'Unknown error'
        }
        onRetry={() => void plansQuery.refetch()}
      />
    )
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">
          AI study planner
        </h1>
        <p className="mt-1 text-sm text-slate-500">
          The AI schedules your pending tasks across a date window. Nothing is
          approved until you review and approve it yourself.
        </p>
      </div>

      {/* ---------- Planning form ---------- */}
      <GeneratePlanForm onSaved={invalidate} />

      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
        <div className="flex items-center justify-between gap-3"><h2 className="text-base font-semibold text-slate-900">My study subtasks</h2><span className="text-xs text-slate-500">{(tasksQuery.data?.content ?? []).filter((task) => task.status !== 'COMPLETED' && task.status !== 'CANCELLED').length} pending</span></div>
        {tasksQuery.isLoading ? <p className="mt-3 text-sm text-slate-500">Loading tasks…</p> : (tasksQuery.data?.content ?? []).length === 0 ? <p className="mt-3 text-sm text-slate-500">No subtasks yet. Generate an assignment plan to get started.</p> : <ul className="mt-3 divide-y divide-slate-100">{tasksQuery.data!.content.map((task) => <li key={task.id} className="flex items-center justify-between gap-3 py-3"><div className="min-w-0"><p className={`truncate text-sm font-medium ${task.status === 'COMPLETED' ? 'text-emerald-700 line-through' : 'text-slate-800'}`}>{task.title}</p><p className="mt-0.5 text-xs text-slate-500">{task.assignmentTitle ?? 'General study'} · {task.estimatedHours} h{task.dueDate ? ` · scheduled ${formatDate(task.dueDate)}` : ''}</p></div><Button size="sm" variant={task.status === 'COMPLETED' ? 'secondary' : 'ghost'} loading={toggleTaskMutation.isPending && toggleTaskMutation.variables === task.id} onClick={() => toggleTaskMutation.mutate(task.id)}>{task.status === 'COMPLETED' ? 'Mark pending' : 'Complete'}</Button></li>)}</ul>}
      </section>

      {/* ---------- Current plan ---------- */}
      {plans.length === 0 ? (
        <EmptyState
          icon={<CalendarRange className="h-6 w-6" />}
          title="No study plans yet"
          description="Create a few study tasks first — the AI needs pending work to schedule."
          action={
            <Button
              variant="secondary"
              onClick={() => void plansQuery.refetch()}
            >
              Refresh
            </Button>
          }
        />
      ) : current ? (
        <section
          aria-labelledby="current-plan-heading"
          className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
        >
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <h2
                  id="current-plan-heading"
                  className="text-base font-semibold text-slate-900"
                >
                  {formatDate(current.startDate)} → {formatDate(current.endDate)}
                </h2>
                {current.status === 'DRAFT' ? (
                  <span className="inline-flex items-center gap-1 rounded-full bg-warning-50 px-2.5 py-1 text-xs font-semibold text-warning-700 ring-1 ring-warning-200">
                    <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
                    DRAFT — Review Required
                  </span>
                ) : (
                  <Badge status={current.status} dot />
                )}
              </div>
              <p className="mt-1 text-sm text-slate-500">
                {current.availableHoursPerDay} h/day available ·{' '}
                {dayGroups.length} day{dayGroups.length === 1 ? '' : 's'} ·{' '}
                {current.items.length} scheduled item
                {current.items.length === 1 ? '' : 's'}
              </p>
            </div>

            <div className="flex flex-wrap gap-2">
              {current.status === 'APPROVED' ? <Button variant="danger" leftIcon={<Trash2 className="h-4 w-4" />} onClick={() => setDeletingPlanId(current.id)}>Clear / Delete Current Plan</Button> : null}
              {current.status === 'DRAFT' ? (
                <>
                  <Button
                    leftIcon={<Check className="h-4 w-4" aria-hidden="true" />}
                    onClick={() => setApprovingId(current.id)}
                  >
                    Approve plan
                  </Button>
                  <Button
                    variant="secondary"
                    leftIcon={<History className="h-4 w-4" aria-hidden="true" />}
                    onClick={() => setReviseTarget(current)}
                  >
                    Request revision
                  </Button>
                </>
              ) : null}
            </div>
          </div>

          {/* Warnings */}
          {warnings.length > 0 ? (
            <ul className="mt-4 space-y-2">
              {warnings.map((warning) => (
                <li
                  key={warning}
                  className="flex items-start gap-2 rounded-lg bg-warning-50 px-3 py-2.5 text-sm text-warning-700 ring-1 ring-warning-200"
                >
                  <AlertTriangle
                    className="mt-0.5 h-4 w-4 shrink-0"
                    aria-hidden="true"
                  />
                  <span>{warning}</span>
                </li>
              ))}
            </ul>
          ) : null}

          {/* Day-by-day schedule */}
          {dayGroups.length === 0 ? (
            <p className="mt-4 text-sm text-slate-500">
              This plan has no scheduled items.
            </p>
          ) : (
            <ol className="mt-4 space-y-3">
              {dayGroups.map((group) => {
                const over =
                  group.totalHours > (current.availableHoursPerDay ?? 0)
                return (
                  <li
                    key={group.date}
                    className={cn(
                      'rounded-lg border p-3',
                      over ? 'border-warning-300 bg-warning-50/50' : 'border-slate-200 bg-slate-50',
                    )}
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="text-sm font-semibold text-slate-800">
                        {formatLocalDate(group.date)}
                      </span>
                      <span
                        className={cn(
                          'text-xs font-medium',
                          over ? 'text-warning-700' : 'text-slate-500',
                        )}
                      >
                        {group.totalHours} h scheduled of{' '}
                        {current.availableHoursPerDay} h available
                      </span>
                    </div>

                    <ul className="mt-2 space-y-2">
                      {group.items.map((item, index) => {
                        const task = taskById.get(item.taskId)
                        const due = task?.dueDate
                        const dueDay = due ? due.slice(0, 10) : null
                        const late =
                          dueDay !== null && item.scheduledDate > dueDay
                        const soon =
                          dueDay !== null &&
                          !late &&
                          (Date.parse(item.scheduledDate) - Date.parse(dueDay)) /
                            DAY_MS <=
                            2
                        return (
                          <li
                            key={`${item.taskId}-${index}`}
                            className="flex flex-wrap items-start justify-between gap-2 rounded-md border border-slate-100 bg-white px-3 py-2.5"
                          >
                            <div className="min-w-0">
                              <p className="flex flex-wrap items-center gap-2 text-sm font-medium text-slate-800">
                                {item.taskTitle}
                                {task ? <Badge status={task.priority} /> : null}
                                {late ? (
                                  <span className="rounded-full bg-danger-50 px-2 py-0.5 text-xs font-medium text-danger-700">
                                    after due date
                                  </span>
                                ) : soon ? (
                                  <span className="rounded-full bg-warning-50 px-2 py-0.5 text-xs font-medium text-warning-700">
                                    due soon
                                  </span>
                                ) : null}
                              </p>
                              {item.aiReason ? (
                                <p className="mt-0.5 text-xs leading-5 text-slate-500">
                                  {item.aiReason}
                                </p>
                              ) : null}
                              {due ? (
                                <p className="mt-0.5 text-xs text-slate-400">
                                  Task due {formatDate(due)}
                                </p>
                              ) : null}
                            </div>
                            <span className="shrink-0 text-sm font-medium text-slate-700">
                              {item.allocatedHours} h
                            </span>
                          </li>
                        )
                      })}
                    </ul>
                  </li>
                )
              })}
            </ol>
          )}
        </section>
      ) : null}

      {/* ---------- Previous plans ---------- */}
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-base font-semibold text-slate-900">
            Previous plans
          </h2>
          <Button
            variant="ghost"
            size="sm"
            leftIcon={
              <ChevronDown
                className={cn(
                  'h-4 w-4 transition-transform',
                  showHistory && 'rotate-180',
                )}
                aria-hidden="true"
              />
            }
            onClick={() => setShowHistory((value) => !value)}
            aria-expanded={showHistory}
          >
            View previous plans ({history.length})
          </Button>
        </div>

        {showHistory ? (
          history.length === 0 ? (
            <p className="mt-3 text-sm text-slate-500">
              No earlier plans — this is your first one.
            </p>
          ) : (
            <ul className="mt-3 space-y-2">
              {history.map((plan) => (
                <li
                  key={plan.id}
                  className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
                >
                  <div>
                    <p className="text-sm font-medium text-slate-800">
                      {formatDate(plan.startDate)} → {formatDate(plan.endDate)}
                    </p>
                    <p className="text-xs text-slate-500">
                      {plan.availableHoursPerDay} h/day · {plan.items.length}{' '}
                      item{plan.items.length === 1 ? '' : 's'}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <Badge status={plan.status} dot />
                    <span className="text-xs text-slate-400">
                      {statusLabel(plan.status)}
                    </span>
                  </div>
                </li>
              ))}
            </ul>
          )
        ) : null}
      </section>

      {/* ---------- Approve confirmation ---------- */}
      <ConfirmDialog
        open={approvingId !== null}
        onClose={() => setApprovingId(null)}
        onConfirm={() => approvingId && approveMutation.mutate(approvingId)}
        title="Approve this study plan?"
        message="The plan moves from DRAFT to APPROVED and becomes your active schedule. You can still request a revision afterwards by generating a new draft."
        confirmLabel="Approve plan"
        destructive={false}
        loading={approveMutation.isPending}
      />
      <ConfirmDialog
        open={deletingPlanId !== null}
        onClose={() => setDeletingPlanId(null)}
        onConfirm={() => deletingPlanId && deletePlanMutation.mutate(deletingPlanId)}
        title="Clear your current plan?"
        message="This will remove your current schedule and its uncompleted calendar study tasks. Completed study tasks will be kept."
        confirmLabel="Clear plan"
        destructive
        loading={deletePlanMutation.isPending}
      />

      {/* ---------- Revision ---------- */}
      <RevisePlanModal
        plan={reviseTarget}
        onClose={() => setReviseTarget(null)}
        onSaved={invalidate}
      />
    </div>
  )
}

/* ------------------------------------------------------------------ */
/* Planning form                                                       */
/* ------------------------------------------------------------------ */

function GeneratePlanForm({ onSaved }: { onSaved: () => Promise<void> }) {
  const toast = useToast()
  const [draft, setDraft] = useState<PlannerDraft | null>(null)
  const [lastRequest, setLastRequest] = useState<{ assignmentId: string | null; startDate: string; endDate: string; availableHoursPerDay: number } | null>(null)
  const [chatText, setChatText] = useState('')
  const [chatMessages, setChatMessages] = useState<Array<{ from: 'you' | 'ai'; text: string }>>([])
  const assignmentsQuery = useQuery({ queryKey: ['planner', 'assignments'], queryFn: () => plannerService.assignments() })
  const {
    register,
    handleSubmit,
    watch,
    setValue,
    formState: { errors },
  } = useForm<GenerateValues>({
    resolver: zodResolver(generateSchema),
    defaultValues: {
      startDate: '',
      endDate: '',
      availableHoursPerDay: '2',
      assignmentId: '',
    },
  })

  const mutation = useMutation({
    mutationFn: (values: GenerateValues) => {
      const request = { assignmentId: values.assignmentId || null, startDate: values.startDate,
        endDate: values.endDate, availableHoursPerDay: Number(values.availableHoursPerDay) }
      setLastRequest(request)
      return plannerService.generate(request)
    },
    onSuccess: (value) => {
      setDraft(value)
      setChatMessages([])
      toast.success('Draft ready. Adjust it before approving.')
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })
  const selectedAssignmentId = watch('assignmentId')
  useEffect(() => {
    const selected = assignmentsQuery.data?.find((assignment) => assignment.id === selectedAssignmentId)
    if (!selected?.dueDate) return
    const due = selected.dueDate.slice(0, 10)
    const today = new Date().toISOString().slice(0, 10)
    setValue('startDate', today <= due ? today : due, { shouldValidate: true })
    setValue('endDate', due, { shouldValidate: true })
  }, [selectedAssignmentId, assignmentsQuery.data, setValue])

  const chatMutation = useMutation({
    mutationFn: (message: string) => plannerService.modify(draft!, message),
    onSuccess: (result, message) => {
      setDraft(result.draft)
      setChatMessages((history) => [...history, { from: 'you', text: message }, { from: 'ai', text: result.assistantMessage }])
      setChatText('')
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })
  const approveMutation = useMutation({
    mutationFn: () => plannerService.approve(draft!),
    onSuccess: async () => { setDraft(null); await onSaved(); await toast.success('Plan approved and synced to your calendar') },
    onError: (error) => toast.error(getErrorMessage(error)),
  })
  const changeDuration = (dayIndex: number, taskIndex: number, minutes: number) => {
    setDraft((value) => value && ({ ...value, days: value.days.map((day, d) => d !== dayIndex ? day : ({ ...day, tasks: day.tasks.map((task, t) => t !== taskIndex ? task : ({ ...task, durationMinutes: minutes })) })) }))
  }
  const changeDate = (dayIndex: number, date: string) => {
    setDraft((value) => value && ({ ...value, days: value.days.map((day, index) => index === dayIndex ? { ...day, date } : day).sort((a, b) => a.date.localeCompare(b.date)) }))
  }
  const changeTask = (dayIndex: number, taskIndex: number, changes: Partial<PlannerDraft['days'][number]['tasks'][number]>) => {
    setDraft((value) => value && ({ ...value, days: value.days.map((day, d) => d !== dayIndex ? day : ({ ...day, tasks: day.tasks.map((task, t) => t !== taskIndex ? task : ({ ...task, ...changes })) })) }))
  }
  const addTask = (dayIndex: number) => {
    setDraft((value) => {
      if (!value) return value
      const task = { title: 'New study subtask', description: '', priority: 'MEDIUM' as const, durationMinutes: 30 }
      if (!value.days.length) return { ...value, days: [{ date: value.startDate, tasks: [task] }] }
      return { ...value, days: value.days.map((day, index) => index === dayIndex ? { ...day, tasks: [...day.tasks, task] } : day) }
    })
  }
  const removeTask = (dayIndex: number, taskIndex: number) => {
    setDraft((value) => value && ({ ...value, days: value.days.map((day, d) => d !== dayIndex ? day : ({ ...day, tasks: day.tasks.filter((_, t) => t !== taskIndex) })) }))
  }

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
      <h2 className="text-base font-semibold text-slate-900">Generate a plan</h2>
      <p className="mt-1 text-sm text-slate-500">
        Pick a window and how many hours a day you can really study. The result
        always arrives as a draft for you to review.
      </p>

      <form
        onSubmit={handleSubmit((values) => mutation.mutate(values))}
        noValidate
        className="mt-4 space-y-4"
      >
        {mutation.isError ? (
          <ErrorMessage message={getErrorMessage(mutation.error)} />
        ) : null}

        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <label className="block text-sm font-medium text-slate-700">Select assignment
            <select className="mt-1.5 h-11 w-full rounded-lg border border-slate-300 bg-white px-3" {...register('assignmentId')}>
              <option value="">General Study Plan</option>
              {(assignmentsQuery.data ?? []).map((assignment) => <option value={assignment.id} key={assignment.id}>[{assignment.classroomName}] {assignment.title}</option>)}
            </select>
          </label>
          <Input
            label="Start date"
            type="date"
            error={errors.startDate?.message}
            required
            {...register('startDate')}
          />
          <Input
            label="End date"
            type="date"
            error={errors.endDate?.message}
            required
            {...register('endDate')}
          />
          <Input
            label="Available hours per day"
            type="number"
            min="0.25"
            step="0.25"
            error={errors.availableHoursPerDay?.message}
            required
            {...register('availableHoursPerDay')}
          />
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <Button
            type="submit"
            loading={mutation.isPending}
            leftIcon={<Sparkles className="h-4 w-4" aria-hidden="true" />}
          >
            {mutation.isPending ? 'Generating…' : 'Generate Plan'}
          </Button>
          {mutation.isPending ? (
            <span className="text-sm text-slate-500" aria-live="polite">
              Building your plan — this can take up to 30 seconds.
            </span>
          ) : (
            <span className="text-xs text-slate-400">
              Choose an assignment or build a general study plan.
            </span>
          )}
        </div>
      </form>
      {draft ? <div className="mt-6 space-y-5 border-t border-slate-200 pt-5">
        <div className="flex flex-wrap items-center justify-between gap-3"><div><div className="flex items-center gap-2"><span className="rounded-full bg-amber-50 px-3 py-1 text-xs font-semibold text-amber-800">Draft · Pending Your Review</span><span className="text-sm font-semibold text-slate-800">{draft.assignmentTitle}</span></div><p className="mt-1 text-xs text-slate-500">{draft.startDate} – {draft.endDate} · up to {draft.availableHoursPerDay} hours per day</p></div><Link to="/student/calendar" className="inline-flex items-center gap-1 text-sm font-medium text-primary-600 hover:underline"><CalendarDays className="h-4 w-4" />Study Calendar</Link></div>
        <div className="grid gap-3 lg:grid-cols-2">{draft.days.map((day, dayIndex) => <section key={`${day.date}-${dayIndex}`} className="rounded-lg border border-slate-200 p-4"><label className="mb-3 block text-sm font-semibold text-slate-800">Study date <input aria-label="Scheduled date" type="date" value={day.date} min={draft.startDate} max={draft.endDate} onChange={(event) => changeDate(dayIndex, event.target.value)} className="ml-2 rounded border border-slate-300 px-2 py-1 text-xs" /></label><div className="space-y-3">{day.tasks.map((task, taskIndex) => <div key={`${task.title}-${taskIndex}`} className="rounded-lg bg-slate-50 p-3"><div className="flex items-start gap-2"><div className="min-w-0 flex-1"><input aria-label="Subtask title" value={task.title} onChange={(event) => changeTask(dayIndex, taskIndex, { title: event.target.value })} className="w-full rounded border border-slate-300 bg-white px-2 py-1 text-sm font-medium text-slate-900"/><textarea aria-label="Subtask description" value={task.description ?? ''} onChange={(event) => changeTask(dayIndex, taskIndex, { description: event.target.value })} rows={2} className="mt-1 w-full resize-y rounded border border-slate-200 bg-white px-2 py-1 text-xs text-slate-600"/></div><button type="button" aria-label="Remove subtask" onClick={() => removeTask(dayIndex, taskIndex)} className="rounded p-1 text-slate-400 hover:bg-rose-50 hover:text-rose-600"><Trash2 className="h-4 w-4"/></button></div><div className="mt-2 flex flex-wrap items-center gap-3"><label className="flex items-center gap-1 text-xs text-slate-600">Priority <select value={task.priority} onChange={(event) => changeTask(dayIndex, taskIndex, { priority: event.target.value as typeof task.priority })} className="rounded border border-slate-300 bg-white px-2 py-1">{['HIGH', 'MEDIUM', 'LOW'].map((priority) => <option value={priority} key={priority}>{priority}</option>)}</select></label><label className="flex items-center gap-2 text-xs text-slate-600">Duration <select value={task.durationMinutes} onChange={(event) => changeDuration(dayIndex, taskIndex, Number(event.target.value))} className="rounded border border-slate-300 bg-white px-2 py-1">{Array.from({ length: 16 }, (_, index) => (index + 1) * 15).map((minutes) => <option value={minutes} key={minutes}>{minutes < 60 ? `${minutes}m` : `${minutes / 60}h`}</option>)}</select></label></div></div>)}</div><Button type="button" variant="ghost" size="sm" className="mt-2" leftIcon={<Plus className="h-4 w-4"/>} onClick={() => addTask(dayIndex)}>Add Subtask</Button></section>)}{!draft.days.length ? <Button type="button" variant="secondary" leftIcon={<Plus className="h-4 w-4"/>} onClick={() => addTask(0)}>Add Subtask</Button> : null}</div>
        <div className="grid gap-5 lg:grid-cols-[1fr_20rem]"><div className="rounded-lg border border-indigo-100 bg-indigo-50/50 p-4"><h3 className="font-semibold text-slate-900">AI Plan Assistant</h3><div className="my-3 flex flex-wrap gap-2">{['Shift weekend tasks to weekdays', 'Break tasks into 30m intervals', 'Add testing phase'].map((chip) => <button key={chip} type="button" onClick={() => chatMutation.mutate(chip)} className="rounded-full border border-indigo-200 bg-white px-3 py-1 text-xs text-indigo-700 hover:bg-indigo-50">{chip}</button>)}</div><div className="max-h-36 space-y-2 overflow-auto">{chatMessages.map((message, index) => <p key={index} className={`rounded-lg p-2 text-xs ${message.from === 'ai' ? 'bg-white text-slate-700' : 'ml-6 bg-indigo-100 text-indigo-900'}`}><b>{message.from === 'ai' ? 'Assistant' : 'You'}:</b> {message.text}</p>)}</div><form className="mt-3 flex gap-2" onSubmit={(event) => { event.preventDefault(); if (chatText.trim()) chatMutation.mutate(chatText.trim()) }}><input value={chatText} onChange={(event) => setChatText(event.target.value)} placeholder="Ask to adjust your plan…" className="min-w-0 flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm"/><Button type="submit" loading={chatMutation.isPending}>Send</Button></form></div><div className="flex flex-col justify-end gap-2"><Button loading={approveMutation.isPending} onClick={() => approveMutation.mutate()}>Approve &amp; Add to Calendar</Button><Button variant="secondary" onClick={() => { setDraft(null); setChatMessages([]) }}>Discard Draft</Button><Button variant="ghost" disabled={!lastRequest || mutation.isPending} onClick={() => { if (lastRequest) mutation.mutate({ ...lastRequest, assignmentId: lastRequest.assignmentId ?? '', availableHoursPerDay: String(lastRequest.availableHoursPerDay) }) }}>Regenerate</Button></div></div>
      </div> : null}
    </section>
  )
}

/* ------------------------------------------------------------------ */
/* Revision                                                            */
/* ------------------------------------------------------------------ */

function RevisePlanModal({
  plan,
  onClose,
  onSaved,
}: {
  plan: StudyPlanResponse | null
  onClose: () => void
  onSaved: () => Promise<void>
}) {
  const toast = useToast()
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<ReviseValues>({
    resolver: zodResolver(reviseSchema),
    defaultValues: { feedback: '' },
  })

  const mutation = useMutation({
    mutationFn: (values: ReviseValues) =>
      studyPlanService.revise(plan!.id, { feedback: values.feedback.trim() }),
    onSuccess: async () => {
      await onSaved()
      toast.success('Revision requested — a new draft was generated')
      reset()
      onClose()
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  return (
    <Modal
      open={plan !== null}
      onClose={onClose}
      title="Request a revision"
      description="Tell the AI what to change. The current plan is archived as history and a brand-new draft is generated."
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button
            type="submit"
            form="revise-plan-form"
            loading={mutation.isPending}
            leftIcon={<History className="h-4 w-4" aria-hidden="true" />}
          >
            {mutation.isPending ? 'Revising…' : 'Request revision'}
          </Button>
        </>
      }
    >
      <form
        id="revise-plan-form"
        onSubmit={handleSubmit((values) => mutation.mutate(values))}
        noValidate
        className="space-y-4"
      >
        {mutation.isError ? (
          <ErrorMessage message={getErrorMessage(mutation.error)} />
        ) : null}
        <Textarea
          label="Revision feedback"
          rows={4}
          placeholder="e.g. Keep weekends free and finish the project task before the quiz."
          error={errors.feedback?.message}
          required
          {...register('feedback')}
        />
      </form>
    </Modal>
  )
}

/* ------------------------------------------------------------------ */
/* Helpers                                                             */
/* ------------------------------------------------------------------ */

/** Group plan items onto calendar days, ordered oldest → newest. */
function groupByDay(items: StudyPlanItemResponse[]): DayGroup[] {
  const map = new Map<string, DayGroup>()
  for (const item of items) {
    const existing = map.get(item.scheduledDate)
    if (existing) {
      existing.items.push(item)
      existing.totalHours += Number(item.allocatedHours ?? 0)
    } else {
      map.set(item.scheduledDate, {
        date: item.scheduledDate,
        items: [item],
        totalHours: Number(item.allocatedHours ?? 0),
      })
    }
  }
  return Array.from(map.values()).sort((a, b) => a.date.localeCompare(b.date))
}

/**
 * Warnings derived only from backend numbers:
 *  - a day scheduled beyond `availableHoursPerDay`
 *  - the whole window without enough capacity for the scheduled hours
 *  - tasks scheduled on/after their real due date, or two tasks with the
 *    same due date landing on one day
 */
function planWarnings(
  plan: StudyPlanResponse,
  days: DayGroup[],
  taskById: Map<string, { dueDate?: string | null; estimatedHours?: number }>,
): string[] {
  const warnings: string[] = []
  const perDay = Number(plan.availableHoursPerDay ?? 0)

  const overallocated = days.filter((day) => day.totalHours > perDay)
  if (overallocated.length > 0) {
    warnings.push(
      `${overallocated.length} day${overallocated.length === 1 ? '' : 's'} exceed your ${perDay} h/day availability (${overallocated
        .map((day) => formatLocalDate(day.date))
        .join(', ')}).`,
    )
  }

  const dayCount =
    (Date.parse(plan.endDate) - Date.parse(plan.startDate)) / DAY_MS + 1
  const capacity = dayCount * perDay
  const scheduled = days.reduce((sum, day) => sum + day.totalHours, 0)
  if (scheduled > capacity) {
    warnings.push(
      `Not enough hours: the plan schedules ${scheduled} h but the window only allows ${capacity} h.`,
    )
  }

  // Deadline problems, computed from the real task due dates.
  const late = new Set<string>()
  const shared = new Set<string>()
  for (const day of days) {
    const dueOnDay = new Map<string, number>()
    for (const item of day.items) {
      const due = taskById.get(item.taskId)?.dueDate
      if (!due) continue
      const dueDay = due.slice(0, 10)
      if (item.scheduledDate >= dueDay) late.add(item.taskTitle)
      dueOnDay.set(dueDay, (dueOnDay.get(dueDay) ?? 0) + 1)
    }
    dueOnDay.forEach((count, dueDay) => {
      if (count > 1) shared.add(dueDay)
    })
  }
  if (late.size > 0) {
    warnings.push(
      `Conflicting deadlines: ${Array.from(late)
        .slice(0, 3)
        .join(', ')} ${late.size === 1 ? 'is' : 'are'} scheduled on or after its due date.`,
    )
  }
  if (shared.size > 0) {
    warnings.push(
      `${shared.size} deadline${shared.size === 1 ? '' : 's'} collide — multiple tasks share a due date on the same day.`,
    )
  }

  return warnings
}
