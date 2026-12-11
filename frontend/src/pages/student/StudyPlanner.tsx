import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  AlertTriangle,
  CalendarRange,
  Check,
  ChevronDown,
  History,
  Sparkles,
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
    await queryClient.invalidateQueries({ queryKey: ['ai', 'study-plans'] })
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
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<GenerateValues>({
    resolver: zodResolver(generateSchema),
    defaultValues: {
      startDate: '',
      endDate: '',
      availableHoursPerDay: '2',
    },
  })

  const mutation = useMutation({
    mutationFn: (values: GenerateValues) =>
      studyPlanService.generate({
        startDate: values.startDate,
        endDate: values.endDate,
        availableHoursPerDay: Number(values.availableHoursPerDay),
      }),
    onSuccess: async () => {
      await onSaved()
      toast.success('Study plan generated — review the draft below')
      reset()
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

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

        <div className="grid gap-4 sm:grid-cols-3">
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
              Requires at least one pending study task.
            </span>
          )}
        </div>
      </form>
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
