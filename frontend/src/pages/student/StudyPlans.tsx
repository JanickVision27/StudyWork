import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarRange, Check, History, Sparkles } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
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
import type { StudyPlanResponse } from '@/types/studyPlan'
import { formatLocalDate } from '@/utils/dates'

/**
 * AI Study Planner (student) — `/student/plans`.
 *
 * `GET /ai/study-plans` lists only the caller's own plans (others → 404).
 * Workflow matches the backend exactly:
 *   generate → DRAFT → approve (APPROVED) or revise (new DRAFT, old → ARCHIVED)
 * `generate` and `revise` call Gemini and can take up to 30 s.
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
        message: 'End date must be on or after the start date',
      })
    }
  })
type GenerateValues = z.infer<typeof generateSchema>

const reviseSchema = z.object({
  feedback: z.string().min(1, 'Tell the AI what to change'),
})
type ReviseValues = z.infer<typeof reviseSchema>

export default function StudyPlans() {
  useDocumentTitle('AI study planner')
  const toast = useToast()
  const queryClient = useQueryClient()

  const [generateOpen, setGenerateOpen] = useState(false)
  const [reviseTarget, setReviseTarget] = useState<StudyPlanResponse | null>(null)
  const [expandedId, setExpandedId] = useState<string | null>(null)

  const plansQuery = useQuery({
    queryKey: ['ai', 'study-plans'],
    queryFn: () => studyPlanService.getAll(),
  })

  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: ['ai', 'study-plans'] })
  }

  const approveMutation = useMutation({
    mutationFn: (planId: string) => studyPlanService.approve(planId),
    onSuccess: async () => {
      await invalidate()
      toast.success('Study plan approved')
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const plans = plansQuery.data ?? []

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            AI study planner
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Let the AI schedule your pending tasks across a date window, then
            approve or revise the draft.
          </p>
        </div>
        <Button
          leftIcon={<Sparkles className="h-4 w-4" aria-hidden="true" />}
          onClick={() => setGenerateOpen(true)}
        >
          Generate a plan
        </Button>
      </div>

      {plansQuery.isLoading ? (
        <div className="space-y-4" aria-busy="true">
          <Skeleton variant="rect" height="12rem" />
          <Skeleton variant="rect" height="12rem" />
        </div>
      ) : plansQuery.error ? (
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
      ) : plans.length === 0 ? (
        <EmptyState
          icon={<CalendarRange className="h-6 w-6" />}
          title="No study plans yet"
          description="Create a few study tasks first — the AI needs pending work to schedule."
          action={
            <Button
              leftIcon={<Sparkles className="h-4 w-4" aria-hidden="true" />}
              onClick={() => setGenerateOpen(true)}
            >
              Generate a plan
            </Button>
          }
        />
      ) : (
        <div className="space-y-4">
          {plans.map((plan) => {
            const isDraft = plan.status === 'DRAFT'
            const expanded = expandedId === plan.id
            return (
              <article
                key={plan.id}
                className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
              >
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="text-base font-semibold text-slate-900">
                        {formatLocalDate(plan.startDate)} →{' '}
                        {formatLocalDate(plan.endDate)}
                      </h2>
                      <Badge status={plan.status} dot />
                    </div>
                    <p className="mt-1 text-sm text-slate-500">
                      {plan.availableHoursPerDay} h/day · {plan.items.length}{' '}
                      scheduled item{plan.items.length === 1 ? '' : 's'}
                    </p>
                  </div>

                  <div className="flex flex-wrap gap-2">
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => setExpandedId(expanded ? null : plan.id)}
                    >
                      {expanded ? 'Hide schedule' : 'View schedule'}
                    </Button>
                    {isDraft ? (
                      <>
                        <Button
                          variant="primary"
                          size="sm"
                          leftIcon={<Check className="h-4 w-4" aria-hidden="true" />}
                          loading={
                            approveMutation.isPending &&
                            approveMutation.variables === plan.id
                          }
                          onClick={() => approveMutation.mutate(plan.id)}
                        >
                          Approve
                        </Button>
                        <Button
                          variant="secondary"
                          size="sm"
                          leftIcon={<History className="h-4 w-4" aria-hidden="true" />}
                          onClick={() => setReviseTarget(plan)}
                        >
                          Revise
                        </Button>
                      </>
                    ) : null}
                  </div>
                </div>

                {expanded ? (
                  <ol className="mt-4 space-y-2 border-t border-slate-100 pt-4">
                    {plan.items.length === 0 ? (
                      <li className="text-sm text-slate-500">
                        This plan has no scheduled items.
                      </li>
                    ) : (
                      plan.items.map((item, index) => (
                        <li
                          key={`${item.taskId}-${index}`}
                          className="flex flex-wrap items-start justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
                        >
                          <div className="min-w-0">
                            <p className="text-sm font-medium text-slate-800">
                              <span className="mr-2 text-slate-400">
                                #{index + 1}
                              </span>
                              {item.taskTitle}
                            </p>
                            {item.aiReason ? (
                              <p className="mt-0.5 text-xs leading-5 text-slate-500">
                                {item.aiReason}
                              </p>
                            ) : null}
                          </div>
                          <div className="shrink-0 text-right">
                            <p className="text-sm font-medium text-slate-700">
                              {formatLocalDate(item.scheduledDate)}
                            </p>
                            <p className="text-xs text-slate-500">
                              {item.allocatedHours} h
                            </p>
                          </div>
                        </li>
                      ))
                    )}
                  </ol>
                ) : null}
              </article>
            )
          })}
        </div>
      )}

      <GeneratePlanModal
        open={generateOpen}
        onClose={() => setGenerateOpen(false)}
        onSaved={async () => {
          await invalidate()
        }}
      />

      <RevisePlanModal
        plan={reviseTarget}
        onClose={() => setReviseTarget(null)}
        onSaved={invalidate}
      />
    </div>
  )
}

function GeneratePlanModal({
  open,
  onClose,
  onSaved,
}: {
  open: boolean
  onClose: () => void
  onSaved: () => Promise<void>
}) {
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
      toast.success('Study plan generated as draft')
      reset()
      onClose()
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Generate a study plan"
      description="The AI schedules your pending tasks inside the window you choose. Nothing is approved automatically."
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button
            type="submit"
            form="generate-plan-form"
            loading={mutation.isPending}
            leftIcon={<Sparkles className="h-4 w-4" aria-hidden="true" />}
          >
            {mutation.isPending ? 'Generating…' : 'Generate plan'}
          </Button>
        </>
      }
    >
      <form
        id="generate-plan-form"
        onSubmit={handleSubmit((values) => mutation.mutate(values))}
        noValidate
        className="space-y-4"
      >
        {mutation.isError ? (
          <ErrorMessage message={getErrorMessage(mutation.error)} />
        ) : null}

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

        <Input
          label="Available hours per day"
          type="number"
          min="0.25"
          step="0.25"
          hint="How many hours you can realistically study each day"
          error={errors.availableHoursPerDay?.message}
          required
          {...register('availableHoursPerDay')}
        />

        {mutation.isPending ? (
          <p className="rounded-lg bg-primary-50 px-3 py-2.5 text-sm text-primary-700">
            Building your plan — this can take up to 30 seconds while the AI
            works.
          </p>
        ) : null}
      </form>
    </Modal>
  )
}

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
      toast.success('Plan revised — a new draft was created')
      reset()
      onClose()
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  return (
    <Modal
      open={plan !== null}
      onClose={onClose}
      title="Revise this plan"
      description="Describe what should change. The current draft is kept as history and a new draft is generated."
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
            {mutation.isPending ? 'Revising…' : 'Revise plan'}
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
