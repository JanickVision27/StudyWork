import ReminderChoice, { SavedReminder } from './ReminderChoice'
import { providerUnavailable, retryBusyProvider, starterDraft } from './plannerRecovery'
import { withDraftReminders } from './draftReminders'
import { useEffect, useMemo, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  AlertTriangle,
  BookOpen,
  CalendarRange,
  CalendarDays,
  Check,
  ChevronDown,
  History,
  Pencil,
  Sparkles,
  Plus,
  Timer,
  Trash2,
  Trophy,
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
import type {
  PlannerDraft,
  PlannerGeneratePayload,
  PlannerTaskDraft,
} from '@/types/planner'
import { Link, useSearchParams } from 'react-router-dom'

/**
 * AI Study Planner (student) — `/student/plans`.
 *
 * Three clean blocks, beginner-first, zero clutter:
 *
 *  1. **Plan Your Studies with AI** — a Plan Type selector: classroom
 *     assignments listed as `[Classroom] Assignment Title`, or
 *     **Custom Subject / Self-Study** (reveals Subject / Topic Name +
 *     optional focus fields), a date window with a live "Due in X days"
 *     badge, a 1 / 1.5 / 2 / 3 hr daily-time stepper and the
 *     "✨ Generate AI Study Plan" button with a loading skeleton.
 *  2. **Draft roadmap** — no wall of inputs: day containers
 *     (`Day 1 • Monday, Dec 14 • Total 2.0 hrs`) with read-only milestone
 *     cards (bold title, rose/amber/blue priority badge, `⏱️ 45m` pill,
 *     muted description, subtle Edit), a conversational **Tweak with AI**
 *     bar (chips + free text → `POST /study-plans/chat-modify`), and a
 *     footer with the gradient "Approve Plan & Add to Calendar" button and
 *     a ghost "Discard Draft". Nothing is ever approved automatically.
 *  3. **Approved plan tracker** — an interactive checklist: a progress card
 *     ("3 of 6 tasks completed (50%)" + green badge at 100 %), day-by-day
 *     task cards with circular checkboxes (`PATCH /study-tasks/{id}/toggle`),
 *     priority + duration tags, a "How to do this task" accordion that
 *     prefers the guideSteps stored with the plan (Gemini guide endpoint as
 *     fallback), and a red-outline "Clear / Delete Study Plan" action with a
 *     confirmation dialog.
 *
 * `GET /ai/study-plans` lists only the caller's own plans (others → 404).
 * Workflow matches the backend exactly:
 * generate → draft state → approve (APPROVED) | revise (new DRAFT, old → ARCHIVED).
 */
const generateSchema = z
  .object({
    planType: z
      .string()
      .min(1, 'Choose a classroom assignment or Custom Subject / Self-Study'),
    customSubject: z.string().optional(),
    customFocus: z.string().optional(),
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
    if (values.planType === 'custom' && !values.customSubject?.trim()) {
      ctx.addIssue({
        code: 'custom',
        path: ['customSubject'],
        message: 'Subject / topic name is required',
      })
    }
  })
type GenerateValues = z.infer<typeof generateSchema>

const reviseSchema = z.object({
  feedback: z.string().min(1, 'Tell the AI what to change'),
})
type ReviseValues = z.infer<typeof reviseSchema>

const DAY_MS = 86_400_000

/** Daily study-time choices for the segmented stepper. */
const DAILY_TIME_CHOICES: Array<{ value: number; label: string }> = [
  { value: 1, label: '1 hr' },
  { value: 1.5, label: '1.5 hrs' },
  { value: 2, label: '2 hrs' },
  { value: 3, label: '3 hrs' },
]

/** One-tap prompts for the "Tweak with AI" bar (label → backend command). */
const TWEAK_CHIPS: Array<{ label: string; prompt: string }> = [
  { label: '⚡ 30m Micro-Sessions', prompt: 'Make all tasks 30 minutes long' },
  {
    label: '📅 Finish 1 Day Early',
    prompt: 'Finish the plan 1 day earlier without dropping any task',
  },
  {
    label: '💻 More Hands-on Practice',
    prompt:
      'Add more hands-on practice like exercises, coding drills and past-paper questions',
  },
  {
    label: '🧪 Add Dedicated Review Day',
    prompt: 'Add a dedicated review day at the end of the plan',
  },
]

/** Priority pill colours for draft milestones: rose / amber / blue. */
const PRIORITY_PILLS: Record<string, string> = {
  HIGH: 'bg-rose-50 text-rose-700 ring-rose-200',
  URGENT: 'bg-rose-50 text-rose-700 ring-rose-200',
  MEDIUM: 'bg-amber-50 text-amber-700 ring-amber-200',
  LOW: 'bg-blue-50 text-blue-700 ring-blue-200',
}

function PriorityBadge({ priority }: { priority: string }) {
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-full px-2 py-0.5 text-[11px] font-bold uppercase tracking-wide ring-1',
        PRIORITY_PILLS[priority] ?? PRIORITY_PILLS.MEDIUM,
      )}
    >
      {priority}
    </span>
  )
}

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

  /** Real task rows — status / priority / due date for the tracker. */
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
      toast.success('Study plan approved — your tracker is ready')
      setApprovingId(null)
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      setApprovingId(null)
    },
  })

  const deletePlanMutation = useMutation({
    mutationFn: (id: string) => plannerService.deletePlan(id),
    onSuccess: async () => {
      await invalidate()
      setDeletingPlanId(null)
      toast.success('Study plan cleared — start fresh anytime')
    },
    onError: (error) => {
      setDeletingPlanId(null)
      toast.error(getErrorMessage(error))
    },
  })

  const toggleTaskMutation = useMutation({
    mutationFn: (taskId: string) => plannerService.toggleComplete(taskId),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['study-tasks'] }),
        queryClient.invalidateQueries({ queryKey: ['ai', 'study-plans'] }),
        queryClient.invalidateQueries({ queryKey: ['dashboard'] }),
      ])
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const plans = plansQuery.data ?? []
  const draftPlan =
    plans.find((plan) => plan.status === 'DRAFT') ?? null
  const approvedPlan =
    plans.find((plan) => plan.status === 'APPROVED') ?? null
  const history = plans.filter(
    (plan) => plan.id !== draftPlan?.id && plan.id !== approvedPlan?.id,
  )

  const taskById = useMemo(() => {
    const map = new Map(
      (tasksQuery.data?.content ?? []).map((task) => [task.id, task]),
    )
    return map
  }, [tasksQuery.data])

  const draftDayGroups = useMemo(
    () => groupByDay(draftPlan?.items ?? []),
    [draftPlan],
  )

  const warnings = useMemo(
    () =>
      draftPlan ? planWarnings(draftPlan, draftDayGroups, taskById) : [],
    [draftPlan, draftDayGroups, taskById],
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
      {/* ---------- Page header + beginner guide pill ---------- */}
      <div>
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            AI Study Planner
          </h1>
          <span className="inline-flex items-center gap-1.5 rounded-full border border-primary-200 bg-primary-50 px-3 py-1 text-xs font-semibold text-primary-700">
            <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
            Beginner friendly — nothing is scheduled until you approve it
          </span>
        </div>
        <p className="mt-1 text-sm text-slate-500">
          Three steps: pick an assignment or a custom subject, choose your
          dates, generate. Then approve the plan and tick tasks off day by day.
        </p>
      </div>

      {/* ---------- 1. Generation form ---------- */}
      <GeneratePlanForm onSaved={invalidate} />

      {/* ---------- 2. Draft awaiting review ---------- */}
      {draftPlan ? (
        <DraftReviewCard
          plan={draftPlan}
          dayGroups={draftDayGroups}
          warnings={warnings}
          onApprove={() => setApprovingId(draftPlan.id)}
          onRevise={() => setReviseTarget(draftPlan)}
        />
      ) : null}

      {/* ---------- 3. Approved tracker ---------- */}
      {approvedPlan ? (
        <ApprovedPlanTracker
          plan={approvedPlan}
          taskById={taskById}
          togglingTaskId={
            toggleTaskMutation.isPending
              ? (toggleTaskMutation.variables ?? null)
              : null
          }
          onToggle={(taskId) => toggleTaskMutation.mutate(taskId)}
          onDelete={() => setDeletingPlanId(approvedPlan.id)}
        />
      ) : null}

      {/* ---------- Empty ---------- */}
      {plans.length === 0 ? (
        <EmptyState
          icon={<CalendarRange className="h-6 w-6" />}
          title="No study plans yet"
          description="Pick an assignment — or a custom subject — above and let the AI build your first day-by-day plan."
          action={
            <Button
              variant="secondary"
              onClick={() => void plansQuery.refetch()}
            >
              Refresh
            </Button>
          }
        />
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
        message="The plan moves from DRAFT to APPROVED and becomes your active checklist. You can always generate a new plan later."
        confirmLabel="Approve plan"
        destructive={false}
        loading={approveMutation.isPending}
      />
      <ConfirmDialog
        open={deletingPlanId !== null}
        onClose={() => setDeletingPlanId(null)}
        onConfirm={() => deletingPlanId && deletePlanMutation.mutate(deletingPlanId)}
        title="Clear your study plan?"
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
/* 1. Plan generation form ("Plan Your Studies with AI")               */
/* ------------------------------------------------------------------ */

function GeneratePlanForm({ onSaved }: { onSaved: () => Promise<void> }) {
  const toast = useToast()
  const [draft, setDraft] = useState<PlannerDraft | null>(null)
  const [lastRequest, setLastRequest] = useState<PlannerGeneratePayload | null>(null)
  const [chatText, setChatText] = useState('')
  const [chatMessages, setChatMessages] = useState<Array<{ from: 'you' | 'ai'; text: string }>>([])
  const [editTarget, setEditTarget] = useState<{ dayIndex: number; taskIndex: number } | null>(null)
  const [params] = useSearchParams()
  const requestedAssignment = params.get('assignment')
  const assignmentsQuery = useQuery({ queryKey: ['planner', 'assignments'], staleTime: 0, refetchOnWindowFocus: true, queryFn: () => plannerService.assignments() })
  const {
    register,
    handleSubmit,
    watch,
    getValues,
    setValue,
    formState: { errors },
  } = useForm<GenerateValues>({
    resolver: zodResolver(generateSchema),
    defaultValues: {
      planType: '',
      customSubject: '',
      customFocus: '',
      startDate: '',
      endDate: '',
      availableHoursPerDay: '2',
    },
  })

  const [starter, setStarter] = useState(false)
  const mutation = useMutation({
    ...retryBusyProvider,
    mutationFn: (payload: PlannerGeneratePayload) => plannerService.generate(payload),
    onSuccess: (value) => {
      setStarter(false)
      chatMutation.reset()
      setDraft(withDraftReminders(value))
      setChatMessages([])
      setEditTarget(null)
      toast.success('Draft ready — review it, then approve.')
    },
    onError: (error) => {
      if (!providerUnavailable(error)) toast.error(getErrorMessage(error))
    },
  })
  const appliedLink = useRef<string | null>(null)
  useEffect(() => {
    if (!assignmentsQuery.data) return
    const current = getValues('planType')
    if (current && current !== 'custom' && !assignmentsQuery.data.some(row => row.id === current)) {
      setValue('planType', '')
    }
    if (requestedAssignment && requestedAssignment !== appliedLink.current &&
        assignmentsQuery.data.some(row => row.id === requestedAssignment)) {
      appliedLink.current = requestedAssignment
      setValue('planType', requestedAssignment, { shouldValidate: true })
    }
  }, [requestedAssignment, assignmentsQuery.data, getValues, setValue])
  const planType = watch('planType')
  const startDate = watch('startDate')
  const endDate = watch('endDate')
  const dailyHours = watch('availableHoursPerDay')
  const selectedAssignmentId = planType && planType !== 'custom' ? planType : null

  const customWindow = useRef<{ startDate: string; endDate: string } | null>(null)
  const previousMode = useRef(planType)
  useEffect(() => {
    if (planType === 'custom' && previousMode.current === 'custom' && startDate && endDate) {
      customWindow.current = { startDate, endDate }
    }
    previousMode.current = planType
  }, [planType, startDate, endDate])
  /** Assignment due dates auto-fill the window (custom subjects keep manual dates). */
  useEffect(() => {
    if (!selectedAssignmentId) return
    const selected = assignmentsQuery.data?.find((assignment) => assignment.id === selectedAssignmentId)
    if (!selected?.dueDate) return
    const due = selected.dueDate.slice(0, 10)
    const today = new Date().toISOString().slice(0, 10)
    setValue('startDate', today <= due ? today : due, { shouldValidate: true })
    setValue('endDate', due, { shouldValidate: true })
  }, [selectedAssignmentId, assignmentsQuery.data, setValue])

  /** Custom Subject mode defaults to a 7-day window when none is chosen yet. */
  useEffect(() => {
    if (planType !== 'custom') return
    const today = new Date()
    const localDate = new Date(today.getTime() - today.getTimezoneOffset() * 60000)
    const window = customWindow.current ?? {
      startDate: localDate.toISOString().slice(0, 10),
      endDate: new Date(localDate.getTime() + 6 * DAY_MS).toISOString().slice(0, 10),
    }
    setValue('startDate', window.startDate, { shouldValidate: true })
    setValue('endDate', window.endDate, { shouldValidate: true })
  }, [planType, setValue])

  /** "Due in X days" helper badge (assignment due date first, else end date). */
  const selectedDue = selectedAssignmentId
    ? assignmentsQuery.data?.find((assignment) => assignment.id === selectedAssignmentId)?.dueDate
    : undefined
  const dueBadge = dueInDaysBadge(selectedDue?.slice(0, 10) ?? endDate)

  const chatMutation = useMutation({
    ...retryBusyProvider,
    mutationFn: (message: string) => plannerService.modify(draft!, message),
    onSuccess: (result, message) => {
      setStarter(false)
      setDraft(withDraftReminders(result.draft, draft))
      setValue('endDate', result.draft.endDate)
      setValue('availableHoursPerDay', String(result.draft.availableHoursPerDay))
      setLastRequest(previous => previous && ({ ...previous, availableHoursPerDay: result.draft.availableHoursPerDay }))
      setEditTarget(null)
      setChatMessages((history) => [...history, { from: 'you', text: message }, { from: 'ai', text: result.assistantMessage }])
      setChatText('')
    },
  })
  const approveMutation = useMutation({
    mutationFn: () => plannerService.approve(draft!),
    onSuccess: async () => { setDraft(null); await onSaved(); await toast.success('Plan approved and synced to your calendar') },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const changeDate = (dayIndex: number, date: string) => {
    setDraft((value) => value && ({ ...value, days: value.days.map((day, index) => index === dayIndex ? { ...day, date } : day).sort((a, b) => a.date.localeCompare(b.date)) }))
  }
  const changeTask = (dayIndex: number, taskIndex: number, changes: Partial<PlannerTaskDraft>) => {
    setDraft((value) => value && ({ ...value, days: value.days.map((day, d) => d !== dayIndex ? day : ({ ...day, tasks: day.tasks.map((task, t) => t !== taskIndex ? task : ({ ...task, ...changes })) })) }))
  }
  const addTask = (dayIndex: number) => {
    setDraft((value) => {
      if (!value) return value
      const task: PlannerTaskDraft = {
        title: 'New study subtask',
        reminderType: 'NONE',
        description: '',
        priority: 'MEDIUM',
        durationMinutes: 30,
        guideSteps: [
          '1. Review your notes on this topic',
          '2. Work through one example or practice question',
          '3. Summarise the key points in your own words',
        ],
      }
      if (!value.days.length) return { ...value, days: [{ date: value.startDate, tasks: [task] }] }
      return { ...value, days: value.days.map((day, index) => index === dayIndex ? { ...day, tasks: [...day.tasks, task] } : day) }
    })
  }
  const removeTask = (dayIndex: number, taskIndex: number) => {
    setDraft((value) => value && ({ ...value, days: value.days.map((day, d) => d !== dayIndex ? day : ({ ...day, tasks: day.tasks.filter((_, t) => t !== taskIndex) })) }))
  }

  const buildRequest = (values: GenerateValues): PlannerGeneratePayload => {
    const custom = values.planType === 'custom'
    return {
      assignmentId: !custom && values.planType ? values.planType : null,
      customSubject: custom ? values.customSubject?.trim() || null : null,
      customFocus: custom ? values.customFocus?.trim() || null : null,
      startDate: values.startDate,
      endDate: values.endDate,
      availableHoursPerDay: Number(values.availableHoursPerDay),
    }
  }
  const onSubmit = handleSubmit((values) => {
    const payload = buildRequest(values)
    setLastRequest(payload)
    mutation.mutate(payload)
  })

  const editingTask =
    editTarget && draft
      ? draft.days[editTarget.dayIndex]?.tasks[editTarget.taskIndex]
      : undefined

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-primary-600 to-indigo-800 text-white">
            <Sparkles className="h-5 w-5" aria-hidden="true" />
          </span>
          <div>
            <h2 className="text-base font-semibold text-slate-900">
              Plan Your Studies with AI
            </h2>
            <p className="mt-0.5 text-sm text-slate-500">
              Pick a classroom assignment or a custom subject — Gemini turns it
              into a realistic day-by-day plan.
            </p>
          </div>
        </div>
        <span className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-slate-50 px-3 py-1 text-xs font-medium text-slate-600">
          1 · Plan type → 2 · Dates &amp; time → 3 · Generate
        </span>
      </div>

      <form onSubmit={onSubmit} noValidate className="mt-5 space-y-4">
        {mutation.isError ? (
          providerUnavailable(mutation.error) ? (
            <div role="alert" className="space-y-2 rounded-xl bg-amber-50 p-4 text-sm text-amber-900">
              <p>AI planning is unavailable right now. Try Generate again or use an editable starter plan without AI.</p>
              <Button type="button" variant="secondary" onClick={handleSubmit(values => {
                const request = buildRequest(values)
                const assignment = assignmentsQuery.data?.find(a => a.id === request.assignmentId)
                if (request.assignmentId && !assignment) return toast.error('Choose an available assignment.')
                setDraft(withDraftReminders(starterDraft(request, assignment)))
                setStarter(true)
                setLastRequest(request)
                setEditTarget(null)
                setChatMessages([])
                chatMutation.reset()
                mutation.reset()
              })}>{draft ? 'Replace draft with starter plan' : 'Create starter plan'}</Button>
            </div>
          ) : <ErrorMessage message={getErrorMessage(mutation.error)} />
        ) : null}

        {/* Plan type: classroom assignment OR Custom Subject / Self-Study */}
        <label className="block text-sm font-medium text-slate-700">
          Plan type
          <select
            className="mt-1.5 h-11 w-full rounded-lg border border-slate-300 bg-white px-3 text-sm text-slate-900 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100"
            {...register('planType')}
          >
            <option value="">Choose an option…</option>
            <optgroup label="Classroom Assignments">
              {(assignmentsQuery.data ?? []).map((assignment) => (
                <option value={assignment.id} key={assignment.id}>
                  [{assignment.classroomName}] {assignment.title}
                </option>
              ))}
            </optgroup>
            <option value="custom">Custom Subject / Self-Study</option>
          </select>
          {requestedAssignment && assignmentsQuery.data && !assignmentsQuery.data.some(row => row.id === requestedAssignment) && (
            <p role="alert">This assignment is unavailable. Choose another assignment or Custom Subject.</p>
          )}
          {errors.planType ? (
            <p className="mt-1.5 text-sm text-danger-600">
              {errors.planType.message}
            </p>
          ) : null}
        </label>

        {/* Custom subject fields */}
        {planType === 'custom' ? (
          <div className="grid gap-4 rounded-lg border border-primary-100 bg-primary-50/40 p-4 sm:grid-cols-2 animate-swipe-in">
            <Input
              label="Subject / Topic Name"
              required
              placeholder="e.g., Operating Systems, React.js, Database Management"
              error={errors.customSubject?.message}
              {...register('customSubject')}
            />
            <Input
              label="What do you want to focus on? (Optional)"
              placeholder="e.g., Virtual Memory, past papers, weak areas"
              error={errors.customFocus?.message}
              {...register('customFocus')}
            />
          </div>
        ) : null}

        {/* Date window + due badge */}
        <div className="grid gap-4 sm:grid-cols-2">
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
        </div>
        {dueBadge ? (
          <p
            className="-mt-2 inline-flex items-center gap-1.5 rounded-full bg-warning-50 px-3 py-1 text-xs font-semibold text-warning-700 ring-1 ring-warning-100"
            aria-live="polite"
          >
            <CalendarDays className="h-3.5 w-3.5" aria-hidden="true" />
            {dueBadge}
          </p>
        ) : null}

        {/* Daily study time stepper */}
        <div>
          <span className="block text-sm font-medium text-slate-700">
            Daily study time
          </span>
          <div
            role="group"
            aria-label="Daily study time"
            className="mt-1.5 inline-flex flex-wrap gap-1 rounded-lg border border-slate-300 bg-white p-1"
          >
            {DAILY_TIME_CHOICES.map((choice) => (
              <button
                key={choice.value}
                type="button"
                onClick={() =>
                  setValue('availableHoursPerDay', String(choice.value), {
                    shouldValidate: true,
                  })
                }
                aria-pressed={Number(dailyHours) === choice.value}
                className={cn(
                  'rounded-md px-3.5 py-1.5 text-sm font-semibold transition-colors',
                  Number(dailyHours) === choice.value
                    ? 'bg-primary-600 text-white shadow-sm'
                    : 'text-slate-600 hover:bg-slate-100',
                )}
              >
                {choice.label}
              </button>
            ))}
          </div>
          {errors.availableHoursPerDay ? (
            <p className="mt-1.5 text-sm text-danger-600">
              {errors.availableHoursPerDay.message}
            </p>
          ) : null}
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <Button
            type="submit"
            size="lg"
            loading={mutation.isPending}
            leftIcon={<Sparkles className="h-4 w-4" aria-hidden="true" />}
          >
            {mutation.isPending ? (mutation.failureCount ? 'AI busy · retrying…' : 'Generating…') : 'Generate AI Study Plan'}
          </Button>
          <span className="text-xs text-slate-400">
            The result always arrives as a draft for you to review.
          </span>
        </div>

        {/* Loading skeleton during generation and provider failover */}
        {mutation.isPending ? (
          <div
            className="space-y-3 rounded-lg border border-slate-100 bg-slate-50 p-4"
            aria-busy="true"
            aria-live="polite"
          >
            <div className="flex items-center gap-2">
              <Skeleton variant="circle" width="1.5rem" height="1.5rem" />
              <Skeleton variant="text" width="14rem" />
            </div>
            <Skeleton variant="rect" height="5rem" />
            <p className="text-xs text-slate-500">
              Building your plan — keep this page open while the AI responds.
            </p>
          </div>
        ) : null}
      </form>

      {/* ================= Draft roadmap ================= */}
      {draft ? (
        <div className="mt-6 space-y-5 border-t border-slate-200 pt-5">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <div className="flex items-center gap-2">
                <span className="rounded-full bg-amber-50 px-3 py-1 text-xs font-semibold text-amber-800 ring-1 ring-amber-200">
                  {starter ? 'Starter plan · Not AI-generated' : 'Draft · Pending Your Review'}
                </span>
                <span className="text-sm font-semibold text-slate-800">
                  {draft.assignmentTitle}
                </span>
              </div>
              <p className="mt-1 text-xs text-slate-500">
                {draft.startDate} – {draft.endDate} · up to{' '}
                {draft.availableHoursPerDay} hours per day
              </p>
            </div>
            <Link
              to="/student/calendar"
              className="inline-flex items-center gap-1 text-sm font-medium text-primary-600 hover:underline"
            >
              <CalendarDays className="h-4 w-4" />
              Study Calendar
            </Link>
          </div>

          {/* Day containers with read-only milestone cards */}
          {draft.days.length === 0 ? (
            <p className="text-sm text-slate-500">
              The draft has no scheduled days yet — ask the AI to add some
              below.
            </p>
          ) : (
            <div className="space-y-4">
              {draft.days.map((day, dayIndex) => {
                const totalMinutes = day.tasks.reduce(
                  (sum, task) => sum + task.durationMinutes,
                  0,
                )
                return (
                  <section
                    key={`${day.date}-${dayIndex}`}
                    className="overflow-hidden rounded-xl border border-slate-200 bg-white"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 bg-slate-50/70 px-4 py-2.5">
                      <span className="text-sm font-bold text-slate-900">
                        Day {dayIndex + 1} • {formatDayHeader(day.date)} • Total{' '}
                        {(totalMinutes / 60).toFixed(1)} hrs
                      </span>
                      <span className="flex items-center gap-2">
                        <label className="inline-flex items-center gap-1.5 text-xs text-slate-500">
                          Date
                          <input
                            aria-label={`Study date for day ${dayIndex + 1}`}
                            type="date"
                            value={day.date}
                            min={draft.startDate}
                            max={draft.endDate}
                            onChange={(event) =>
                              changeDate(dayIndex, event.target.value)
                            }
                            className="rounded-md border border-slate-200 bg-white px-2 py-1 text-xs text-slate-700"
                          />
                        </label>
                        <Button
                          type="button"
                          variant="ghost"
                          size="sm"
                          leftIcon={<Plus className="h-3.5 w-3.5" aria-hidden="true" />}
                          onClick={() => addTask(dayIndex)}
                        >
                          Add subtask
                        </Button>
                      </span>
                    </div>
                    <ul className="divide-y divide-slate-100">
                      {day.tasks.map((task, taskIndex) => (
                        <li
                          key={`${task.title}-${taskIndex}`}
                          className="flex flex-col items-start sm:flex-row gap-3 px-4 py-3"
                        >
                          <div className="min-w-0 break-words sm:flex-1">
                            <div className="flex flex-wrap items-center gap-2">
                              <p className="text-sm font-bold text-slate-900">
                                {task.title}
                              </p>
                              <PriorityBadge priority={task.priority} />
                              <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2 py-0.5 text-xs font-semibold text-slate-600">
                                <Timer className="h-3 w-3" aria-hidden="true" />
                                {formatTaskDuration(task.durationMinutes)}
                              </span>
                              <ReminderChoice title={task.title} value={task.reminderType} disabled={approveMutation.isPending || chatMutation.isPending}
                                onChange={(reminderType: PlannerTaskDraft['reminderType']) => changeTask(dayIndex, taskIndex, { reminderType })} />
                            </div>
                            {task.description ? (
                              <p className="mt-1 text-xs leading-5 text-slate-500">
                                {task.description}
                              </p>
                            ) : null}
                          </div>
                          <div className="flex shrink-0 items-center gap-1">
                            <button
                              type="button"
                              aria-label={`Edit ${task.title}`}
                              onClick={() =>
                                setEditTarget({ dayIndex, taskIndex })
                              }
                              className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-xs font-semibold text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-700"
                            >
                              <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                              Edit
                            </button>
                            <button
                              type="button"
                              aria-label={`Remove ${task.title}`}
                              onClick={() => removeTask(dayIndex, taskIndex)}
                              className="rounded-md p-1.5 text-slate-400 transition-colors hover:bg-rose-50 hover:text-rose-600"
                            >
                              <Trash2 className="h-4 w-4" aria-hidden="true" />
                            </button>
                          </div>
                        </li>
                      ))}
                      {day.tasks.length === 0 ? (
                        <li className="px-4 py-3 text-xs text-slate-400">
                          No tasks on this day yet — add one or ask the AI.
                        </li>
                      ) : null}
                    </ul>
                  </section>
                )
              })}
            </div>
          )}

          {/* ---- Tweak with AI (conversational bar) ---- */}
          <div className="rounded-xl border border-indigo-200/70 bg-gradient-to-br from-indigo-50/80 via-white to-primary-50/60 p-4 shadow-sm">
            <div className="flex items-center gap-2.5">
              <span className="relative flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-primary-500 to-indigo-600 text-white shadow-[0_0_14px_rgba(99,102,241,0.55)]">
                <Sparkles className="h-4.5 w-4.5" aria-hidden="true" />
              </span>
              <div>
                <p className="text-sm font-bold text-slate-900">
                  Tweak with AI
                </p>
                <p className="text-xs text-slate-500">
                  Try “Set my plan to 3 hours per day and remove tasks on Sundays”. Hours are shared across each day’s tasks.
                </p>
              </div>
            </div>

            <div className="mt-3 flex flex-wrap gap-2">
              {TWEAK_CHIPS.map((chip) => (
                <button
                  key={chip.label}
                  type="button"
                  disabled={chatMutation.isPending}
                  onClick={() => { setChatText(chip.prompt); chatMutation.mutate(chip.prompt) }}
                  className="rounded-full border border-indigo-200 bg-white px-3 py-1.5 text-xs font-semibold text-indigo-700 shadow-sm transition hover:border-indigo-300 hover:bg-indigo-50 disabled:opacity-50"
                >
                  {chip.label}
                </button>
              ))}
            </div>

            {chatMutation.isError && <ErrorMessage message={providerUnavailable(chatMutation.error) ? "AI is unavailable. Your draft and instructions are intact. Retry the update here or edit tasks manually. No restart needed." : getErrorMessage(chatMutation.error)} />}
            {chatMessages.length > 0 ? (
              <div
                className="mt-3 max-h-36 space-y-2 overflow-auto rounded-lg bg-white/80 p-2.5 ring-1 ring-slate-100"
                aria-live="polite"
              >
                {chatMessages.map((message, index) => (
                  <p
                    key={index}
                    className={cn(
                      'rounded-lg p-2 text-xs',
                      message.from === 'ai'
                        ? 'bg-white text-slate-700 ring-1 ring-slate-100'
                        : 'ml-6 bg-indigo-100 text-indigo-900',
                    )}
                  >
                    <b>{message.from === 'ai' ? 'Assistant' : 'You'}:</b>{' '}
                    {message.text}
                  </p>
                ))}
              </div>
            ) : null}

            <form
              className="mt-3 flex flex-col gap-2 sm:flex-row"
              onSubmit={(event) => {
                event.preventDefault()
                if (!chatMutation.isPending && chatText.trim()) chatMutation.mutate(chatText.trim())
              }}
            >
              <input
                disabled={chatMutation.isPending}
                value={chatText}
                onChange={(event) => setChatText(event.target.value)}
                aria-label="Ask AI to modify this plan"
                placeholder="Ask AI to modify this plan (e.g., 'Make sessions shorter', 'Skip weekends', 'Focus more on coding')..."
                className="min-w-0 flex-1 rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100"
              />
              <Button
                type="submit"
                loading={chatMutation.isPending}
                leftIcon={<Sparkles className="h-4 w-4" aria-hidden="true" />}
              >
                {chatMutation.isPending ? 'Updating…' : chatMutation.isError && chatMutation.variables === chatText.trim() ? 'Retry update' : 'Update with AI'}
              </Button>
            </form>
          </div>

          {/* ---- Footer actions ---- */}
          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-4">
            <p className="text-xs text-slate-400">
              Nothing is scheduled until you approve — the draft stays yours.
            </p>
            <div className="flex flex-wrap items-center gap-2">
              <Button
                variant="ghost"
                size="sm"
                disabled={!lastRequest || mutation.isPending}
                onClick={() => lastRequest && mutation.mutate(lastRequest)}
              >
                Regenerate
              </Button>
              <Button
                variant="ghost"
                disabled={approveMutation.isPending}
                onClick={() => {
                  setDraft(null)
                  setChatMessages([])
                  setEditTarget(null)
                }}
              >
                Discard Draft
              </Button>
              <Button
                loading={approveMutation.isPending}
                onClick={() => approveMutation.mutate()}
                className="bg-gradient-to-r from-primary-600 to-indigo-700 text-white shadow-sm hover:from-primary-700 hover:to-indigo-800 active:from-primary-800 active:to-indigo-900"
                leftIcon={<Check className="h-4 w-4" aria-hidden="true" />}
              >
                Approve Plan &amp; Add to Calendar
              </Button>
            </div>
          </div>

          {/* ---- Edit one task modal ---- */}
          {editTarget && editingTask ? (
            <EditTaskModal
              key={`${editTarget.dayIndex}-${editTarget.taskIndex}`}
              task={editingTask}
              onClose={() => setEditTarget(null)}
              onSave={(changes) => {
                changeTask(editTarget.dayIndex, editTarget.taskIndex, changes)
                setEditTarget(null)
                toast.success('Subtask updated')
              }}
            />
          ) : null}
        </div>
      ) : null}
    </section>
  )
}

/* ------------------------------------------------------------------ */
/* Edit a single milestone (draft)                                     */
/* ------------------------------------------------------------------ */

function EditTaskModal({
  task,
  onClose,
  onSave,
}: {
  task: PlannerTaskDraft
  onClose: () => void
  onSave: (changes: Partial<PlannerTaskDraft>) => void
}) {
  const [title, setTitle] = useState(task.title)
  const [description, setDescription] = useState(task.description ?? '')
  const [priority, setPriority] = useState<string>(task.priority)
  const [durationMinutes, setDurationMinutes] = useState<number>(
    task.durationMinutes,
  )
  const [titleError, setTitleError] = useState<string | null>(null)

  const submit = () => {
    if (!title.trim()) {
      setTitleError('Title is required')
      return
    }
    onSave({
      title: title.trim(),
      description: description.trim(),
      priority: priority as PlannerTaskDraft['priority'],
      durationMinutes,
    })
  }

  const priorityOptions = ['HIGH', 'MEDIUM', 'LOW']
  if (!priorityOptions.includes(priority)) priorityOptions.unshift(priority)

  return (
    <Modal
      open
      onClose={onClose}
      title="Edit subtask"
      description="Fine-tune this milestone — the AI plan around it stays untouched."
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button onClick={submit} leftIcon={<Check className="h-4 w-4" aria-hidden="true" />}>
            Save subtask
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <Input
          label="Subtask title"
          required
          value={title}
          error={titleError ?? undefined}
          onChange={(event) => {
            setTitle(event.target.value)
            if (titleError) setTitleError(null)
          }}
        />
        <Textarea
          label="Description"
          rows={3}
          placeholder="What exactly will you do in this session?"
          value={description}
          onChange={(event) => setDescription(event.target.value)}
        />
        <div className="grid gap-4 sm:grid-cols-2">
          <label className="block text-sm font-medium text-slate-700">
            Priority
            <select
              value={priority}
              onChange={(event) => setPriority(event.target.value)}
              className="mt-1.5 h-10 w-full rounded-lg border border-slate-300 bg-white px-3 text-sm text-slate-900 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100"
            >
              {priorityOptions.map((option) => (
                <option value={option} key={option}>
                  {option}
                </option>
              ))}
            </select>
          </label>
          <label className="block text-sm font-medium text-slate-700">
            Duration
            <select
              value={durationMinutes}
              onChange={(event) => setDurationMinutes(Number(event.target.value))}
              className="mt-1.5 h-10 w-full rounded-lg border border-slate-300 bg-white px-3 text-sm text-slate-900 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100"
            >
              {Array.from({ length: 16 }, (_, index) => (index + 1) * 15).map(
                (minutes) => (
                  <option value={minutes} key={minutes}>
                    {minutes < 60 ? `${minutes}m` : `${minutes / 60}h`}
                  </option>
                ),
              )}
            </select>
          </label>
        </div>
        <p className="rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-500">
          Need bigger changes? Ask the AI in the Tweak bar — it rewrites the
          whole plan on request.
        </p>
      </div>
    </Modal>
  )
}

/* ------------------------------------------------------------------ */
/* 2. Draft review card                                                */
/* ------------------------------------------------------------------ */

function DraftReviewCard({
  plan,
  dayGroups,
  warnings,
  onApprove,
  onRevise,
}: {
  plan: StudyPlanResponse
  dayGroups: DayGroup[]
  warnings: string[]
  onApprove: () => void
  onRevise: () => void
}) {
  return (
    <section
      aria-labelledby="draft-plan-heading"
      className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
    >
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h2
              id="draft-plan-heading"
              className="text-base font-semibold text-slate-900"
            >
              {formatDate(plan.startDate)} → {formatDate(plan.endDate)}
            </h2>
            <span className="inline-flex items-center gap-1 rounded-full bg-warning-50 px-2.5 py-1 text-xs font-semibold text-warning-700 ring-1 ring-warning-200">
              <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
              DRAFT — review required
            </span>
          </div>
          <p className="mt-1 text-sm text-slate-500">
            {plan.availableHoursPerDay} h/day available · {dayGroups.length}{' '}
            day{dayGroups.length === 1 ? '' : 's'} · {plan.items.length} scheduled
            item{plan.items.length === 1 ? '' : 's'}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Button
            leftIcon={<Check className="h-4 w-4" aria-hidden="true" />}
            onClick={onApprove}
          >
            Approve plan
          </Button>
          <Button
            variant="secondary"
            leftIcon={<History className="h-4 w-4" aria-hidden="true" />}
            onClick={onRevise}
          >
            Request revision
          </Button>
        </div>
      </div>

      {warnings.length > 0 ? (
        <ul className="mt-4 space-y-2">
          {warnings.map((warning) => (
            <li
              key={warning}
              className="flex items-start gap-2 rounded-lg bg-warning-50 px-3 py-2.5 text-sm text-warning-700 ring-1 ring-warning-200"
            >
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{warning}</span>
            </li>
          ))}
        </ul>
      ) : null}

      {dayGroups.length === 0 ? (
        <p className="mt-4 text-sm text-slate-500">
          This plan has no scheduled items.
        </p>
      ) : (
        <ol className="mt-4 space-y-3">
          {dayGroups.map((group) => (
            <li
              key={group.date}
              className="rounded-lg border border-slate-200 bg-slate-50 p-3"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-sm font-semibold text-slate-800">
                  {formatLocalDate(group.date)}
                </span>
                <span className="text-xs font-medium text-slate-500">
                  {group.totalHours} h scheduled of {plan.availableHoursPerDay} h
                  available
                </span>
              </div>
              <ul className="mt-2 space-y-2">
                {group.items.map((item, index) => (
                  <li
                    key={`${item.taskId}-${index}`}
                    className="flex flex-wrap items-start justify-between gap-2 rounded-md border border-slate-100 bg-white px-3 py-2.5"
                  >
                    <div className="min-w-0">
                      <p className="flex flex-wrap items-center gap-2 text-sm font-medium text-slate-800">
                        {item.taskTitle}
                        <span className="rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600">
                          {formatDuration(item.allocatedHours)}
                        </span>
                      </p>
                      <SavedReminder item={item} />
                      {item.aiReason ? (
                        <p className="mt-0.5 text-xs leading-5 text-slate-500">
                          {item.aiReason}
                        </p>
                      ) : null}
                    </div>
                    <span className="shrink-0 text-sm font-medium text-slate-700">
                      {item.allocatedHours} h
                    </span>
                  </li>
                ))}
              </ul>
            </li>
          ))}
        </ol>
      )}
    </section>
  )
}

/* ------------------------------------------------------------------ */
/* 3. Approved plan tracker (interactive checklist)                    */
/* ------------------------------------------------------------------ */

function ApprovedPlanTracker({
  plan,
  taskById,
  togglingTaskId,
  onToggle,
  onDelete,
}: {
  plan: StudyPlanResponse
  taskById: Map<
    string,
    {
      status?: string
      priority?: string
      description?: string | null
      dueDate?: string | null
      estimatedHours?: number
      guideSteps?: string[] | null
    }
  >
  togglingTaskId: string | null
  onToggle: (taskId: string) => void
  onDelete: () => void
}) {
  const dayGroups = useMemo(() => groupByDay(plan.items), [plan.items])
  const total = plan.items.length
  const completed = plan.items.filter(
    (item) => taskById.get(item.taskId)?.status === 'COMPLETED',
  ).length
  const percent = total > 0 ? Math.round((completed * 100) / total) : 0
  const allDone = total > 0 && completed === total

  const [expandedTaskId, setExpandedTaskId] = useState<string | null>(null)
  const [guides, setGuides] = useState<Record<string, string>>({})
  const [guideLoading, setGuideLoading] = useState<string | null>(null)
  const [guideError, setGuideError] = useState<string | null>(null)

  const loadGuide = async (taskId: string) => {
    if (guides[taskId] || guideLoading === taskId) return
    setGuideLoading(taskId)
    setGuideError(null)
    try {
      const result = await plannerService.taskGuide(taskId)
      setGuides((current) => ({ ...current, [taskId]: result.guide }))
    } catch (error) {
      setGuideError(getErrorMessage(error))
    } finally {
      setGuideLoading(null)
    }
  }

  const toggleAccordion = (taskId: string) => {
    const next = expandedTaskId === taskId ? null : taskId
    setExpandedTaskId(next)
    // Stored guideSteps win — only call the Gemini guide endpoint as fallback.
    if (next && !taskById.get(taskId)?.guideSteps?.length) void loadGuide(next)
  }

  return (
    <section
      aria-labelledby="approved-plan-heading"
      className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
    >
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h2
              id="approved-plan-heading"
              className="text-base font-semibold text-slate-900"
            >
              Your study plan
            </h2>
            <Badge status="APPROVED" dot />
          </div>
          <p className="mt-1 text-sm text-slate-500">
            {formatDate(plan.startDate)} → {formatDate(plan.endDate)} ·{' '}
            {plan.availableHoursPerDay} h/day · {dayGroups.length} day
            {dayGroups.length === 1 ? '' : 's'}
          </p>
        </div>
      </div>

      {/* ---------- Top progress card ---------- */}
      <div className="mt-4 rounded-xl border border-primary-100 bg-gradient-to-r from-primary-50/80 to-white p-4">
        <div className="flex items-center justify-between gap-3">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <p className="text-sm font-bold text-slate-900" role="status">
                {completed} of {total} tasks completed ({percent}%)
              </p>
              {allDone ? (
                <span className="inline-flex items-center gap-1 rounded-full bg-success-50 px-2.5 py-1 text-xs font-bold text-success-700 ring-1 ring-success-200">
                  <Check className="h-3 w-3" aria-hidden="true" />
                  All tasks completed
                </span>
              ) : null}
            </div>
            <p className="mt-0.5 text-xs text-slate-500">
              {allDone
                ? '🎉 All tasks finished — outstanding work!'
                : 'Tick a task off whenever you finish it — the bar updates instantly.'}
            </p>
          </div>
          <span
            className={cn(
              'flex h-11 w-11 shrink-0 items-center justify-center rounded-full',
              allDone
                ? 'bg-warning-100 text-warning-600 animate-bounce'
                : 'bg-slate-100 text-slate-400',
            )}
            aria-hidden="true"
          >
            <Trophy className="h-6 w-6" />
          </span>
        </div>
        <div
          className="mt-3 h-3 w-full overflow-hidden rounded-full bg-slate-200"
          role="progressbar"
          aria-valuenow={percent}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-label="Study plan progress"
        >
          <div
            className={cn(
              'h-full rounded-full transition-all duration-500',
              allDone ? 'bg-success-500' : 'bg-primary-600',
            )}
            style={{ width: `${percent}%` }}
          />
        </div>
      </div>

      {/* ---------- Day-by-day task cards ---------- */}
      {dayGroups.length === 0 ? (
        <p className="mt-4 text-sm text-slate-500">
          This plan has no scheduled items yet.
        </p>
      ) : (
        <ol className="mt-4 space-y-4">
          {dayGroups.map((group, groupIndex) => (
            <li
              key={group.date}
              className="rounded-xl border border-slate-200 bg-slate-50/60 p-3.5"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-sm font-bold text-slate-900">
                  Day {groupIndex + 1}: {formatDayHeader(group.date)} —{' '}
                  {formatHours(group.totalHours)}
                </span>
                <span className="text-xs font-medium text-slate-500">
                  {group.items.length} task{group.items.length === 1 ? '' : 's'}
                </span>
              </div>

              <ul className="mt-3 space-y-2.5">
                {group.items.map((item) => {
                  const task = taskById.get(item.taskId)
                  const done = task?.status === 'COMPLETED'
                  const expanded = expandedTaskId === item.taskId
                  const storedGuide =
                    task?.guideSteps && task.guideSteps.length > 0
                      ? task.guideSteps
                      : null
                  const guide = guides[item.taskId]
                  const loadingGuide = guideLoading === item.taskId
                  return (
                    <li
                      key={item.taskId}
                      className={cn(
                        'rounded-lg border bg-white px-3.5 py-3 transition-colors',
                        done ? 'border-success-100 bg-success-50/30' : 'border-slate-200',
                      )}
                    >
                      <div className="flex items-start gap-3">
                        {/* Interactive circular checkbox */}
                        <button
                          type="button"
                          role="checkbox"
                          aria-checked={done}
                          aria-label={
                            done
                              ? `Mark incomplete: ${item.taskTitle}`
                              : `Mark complete: ${item.taskTitle}`
                          }
                          disabled={togglingTaskId === item.taskId}
                          onClick={() => onToggle(item.taskId)}
                          className={cn(
                            'mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full border-2 transition-all focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary-500 disabled:opacity-60',
                            done
                              ? 'border-primary-600 bg-primary-600 text-white'
                              : 'border-slate-300 bg-white text-transparent hover:border-primary-500 hover:bg-primary-50',
                          )}
                        >
                          <Check className="h-3.5 w-3.5" aria-hidden="true" />
                        </button>

                        <div className="min-w-0 flex-1">
                          <div className="flex flex-wrap items-center gap-2">
                            <p
                              className={cn(
                                'text-sm font-medium text-slate-800 transition-all',
                                done && 'text-slate-400 line-through',
                              )}
                            >
                              {item.taskTitle}
                            </p>
                            {task?.priority ? (
                              <Badge status={task.priority} />
                            ) : null}
                            <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600">
                              <Timer className="h-3 w-3" aria-hidden="true" />
                              {formatDuration(item.allocatedHours)}
                            </span>
                          </div>
                          {task?.description && <p className="mt-1 break-words text-xs leading-5 text-slate-600">{task.description}</p>}
                          <SavedReminder item={item} />
                          {item.aiReason ? (
                            <p className="mt-1 text-xs leading-5 text-slate-500">
                              {item.aiReason}
                            </p>
                          ) : null}

                          {/* 📖 How to do this task — expandable guide */}
                          <button
                            type="button"
                            onClick={() => toggleAccordion(item.taskId)}
                            aria-expanded={expanded}
                            className="mt-2 inline-flex items-center gap-1.5 text-xs font-semibold text-primary-600 hover:text-primary-700"
                          >
                            <BookOpen className="h-3.5 w-3.5" aria-hidden="true" />
                            How to do this task
                            <ChevronDown
                              className={cn(
                                'h-3.5 w-3.5 transition-transform',
                                expanded && 'rotate-180',
                              )}
                              aria-hidden="true"
                            />
                          </button>

                          {expanded ? (
                            <div className="mt-2 overflow-hidden">
                              <div
                                className="rounded-lg border border-primary-100 bg-primary-50/50 p-3.5 text-sm leading-6 text-slate-700 animate-swipe-in"
                                aria-live="polite"
                              >
                                {storedGuide ? (
                                  <ol className="list-decimal space-y-1.5 pl-4">
                                    {storedGuide.map((step, index) => (
                                      <li key={index}>{step}</li>
                                    ))}
                                  </ol>
                                ) : loadingGuide ? (
                                  <div className="space-y-2" aria-busy="true">
                                    <Skeleton variant="text" lines={3} />
                                  </div>
                                ) : guideError ? (
                                  <div className="space-y-2">
                                    <p className="text-xs text-danger-600">
                                      {guideError}
                                    </p>
                                    <Button
                                      size="sm"
                                      variant="secondary"
                                      onClick={() => void loadGuide(item.taskId)}
                                    >
                                      Try again
                                    </Button>
                                  </div>
                                ) : (
                                  <p className="whitespace-pre-wrap">{guide}</p>
                                )}
                              </div>
                            </div>
                          ) : null}
                        </div>
                      </div>
                    </li>
                  )
                })}
              </ul>
            </li>
          ))}
        </ol>
      )}

      {/* ---------- Bottom action: clear / delete ---------- */}
      <div className="mt-5 flex justify-end border-t border-slate-100 pt-4">
        <Button
          variant="danger-outline"
          leftIcon={<Trash2 className="h-4 w-4" aria-hidden="true" />}
          onClick={onDelete}
        >
          Clear / Delete Study Plan
        </Button>
      </div>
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

/** `2026-12-14` → `Monday, Dec 14` (day-group header, spec format). */
function formatDayHeader(isoDate: string): string {
  const [y, m, d] = isoDate.split('-').map(Number)
  if (!y || !m || !d) return isoDate
  return new Intl.DateTimeFormat('en-US', {
    weekday: 'long',
    month: 'short',
    day: 'numeric',
  }).format(new Date(y, m - 1, d))
}

/** 45 → `45m`, 90 → `1h 30m`, 120 → `2h` (draft milestone pill). */
function formatTaskDuration(minutes: number): string {
  const total = Math.round(Number(minutes ?? 0))
  if (total < 60) return `${total}m`
  const hours = Math.floor(total / 60)
  const rest = total % 60
  return rest === 0 ? `${hours}h` : `${hours}h ${rest}m`
}

/** 0.75 h → `45 mins`, 1.5 h → `1.5 hrs` (duration tag). */
function formatDuration(hours: number): string {
  const minutes = Math.round(Number(hours ?? 0) * 60)
  if (minutes <= 0) return '0 mins'
  if (minutes < 60) return `${minutes} mins`
  const wholeHours = minutes / 60
  return Number.isInteger(wholeHours)
    ? `${wholeHours} hr${wholeHours === 1 ? '' : 's'}`
    : `${wholeHours} hrs`
}

/** 1.5 → `1.5 hrs` (day header). */
function formatHours(hours: number): string {
  const value = Number(hours ?? 0)
  return `${value} hr${value === 1 ? '' : 's'}`
}

/** `2026-12-17` → `Due in 5 days` (or `Due today` / `Due tomorrow`). */
function dueInDaysBadge(dueDate?: string | null): string | null {
  if (!dueDate) return null
  const [y, m, d] = dueDate.slice(0, 10).split('-').map(Number)
  if (!y || !m || !d) return null
  const due = new Date(y, m - 1, d)
  const now = new Date()
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  const days = Math.round((due.getTime() - today.getTime()) / DAY_MS)
  if (days < 0) return 'Past due date'
  if (days === 0) return 'Due today'
  if (days === 1) return 'Due tomorrow'
  return `Due in ${days} days`
}

/**
 * Warnings derived only from backend numbers (draft review):
 *  - a day scheduled beyond `availableHoursPerDay`
 *  - the whole window without enough capacity for the scheduled hours
 *  - tasks scheduled on/after their real due date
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
  for (const day of days) {
    for (const item of day.items) {
      const due = taskById.get(item.taskId)?.dueDate
      if (!due) continue
      const dueDay = due.slice(0, 10)
      if (item.scheduledDate >= dueDay) late.add(item.taskTitle)
    }
  }
  if (late.size > 0) {
    warnings.push(
      `Conflicting deadlines: ${Array.from(late)
        .slice(0, 3)
        .join(', ')} ${late.size === 1 ? 'is' : 'are'} scheduled on or after its due date.`,
    )
  }

  return warnings
}
