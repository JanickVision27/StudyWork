import { useNavigate } from 'react-router-dom'
import { useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Check,
  ChevronDown,
  Lightbulb,
  ListChecks,
  Sparkles,
} from 'lucide-react'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import ConfirmDialog from '@/components/common/ConfirmDialog'
import ErrorMessage from '@/components/common/ErrorMessage'
import Modal from '@/components/common/Modal'
import Skeleton from '@/components/common/Skeleton'
import { useToast } from '@/components/common/Toast'
import { aiService } from '@/services/aiService'
import { getErrorMessage, getStatus, isNetworkError } from '@/services/api'
import type { BreakdownTaskSuggestion } from '@/types/ai'
import { cn } from '@/utils/cn'

/**
 * AiPanel — the AI assistant dialog opened from an assignment detail page.
 *
 * Modes
 * -----
 * `explain`    → `POST /ai/assignments/{id}/explain`, renders the backend's
 *                structured 7-field answer in collapsible sections.
 * `breakdown`  → `POST /ai/assignments/{id}/breakdown`, shows the task
 *                suggestions as selectable cards. **Nothing is ever
 *                auto-saved**: the student ticks the ones they want and
 *                confirms via a dialog before `…/breakdown/tasks` is POSTed.
 *
 * Both calls are STUDENT-only, require the assignment to be PUBLISHED and
 * take up to 30 s (Gemini) — hence the dedicated loading copy and the
 * retryable error state. A backend without `GEMINI_API_KEY` answers 503,
 * which surfaces as "AI service unavailable. Please try again later."
 */
export interface AiPanelProps {
  open: boolean
  onClose: () => void
  assignmentId: string
  /** Which tab to open on (default `explain`). */
  initialMode?: Mode
}

type Mode = 'explain' | 'breakdown'

/** Copy used whenever the AI itself fails (503 no key, 429/502/504 upstream). */
export const AI_UNAVAILABLE = 'AI service unavailable. Please try again later.'

/**
 * Backend message → user copy. Infra failures get the generic AI message;
 * permission/business errors keep the backend's specific text so the student
 * knows it is not a transient AI problem.
 */
export function mapAiError(error: unknown): string {
  // `getStatus` answers 0 when there is no HTTP response at all (offline).
  const status = getStatus(error)
  if (
    isNetworkError(error) ||
    status === 0 ||
    status === 429 ||
    status === 502 ||
    status === 503 ||
    status === 504
  ) {
    return AI_UNAVAILABLE
  }
  return getErrorMessage(error)
}

export default function AiPanel({
  open,
  onClose,
  assignmentId,
  initialMode = 'explain',
}: AiPanelProps) {
  const navigate = useNavigate()
  const [mode, setMode] = useState<Mode>(initialMode)
  const [selected, setSelected] = useState<Set<number>>(new Set())
  const [confirmOpen, setConfirmOpen] = useState(false)

  // Reset the panel whenever it is reopened (or the target mode changes).
  useEffect(() => {
    if (open) {
      setMode(initialMode)
      setSelected(new Set())
      setConfirmOpen(false)
    }
  }, [open, initialMode])

  const explanation = useQuery({
    queryKey: ['ai', 'explain', assignmentId],
    queryFn: () => aiService.explain(assignmentId),
    enabled: open && mode === 'explain',
    staleTime: 5 * 60_000,
    retry: 1,
  })

  const breakdown = useQuery({
    queryKey: ['ai', 'breakdown', assignmentId],
    queryFn: () => aiService.breakdown(assignmentId),
    enabled: open && mode === 'breakdown',
    staleTime: 5 * 60_000,
    retry: 1,
  })

  const suggestions: BreakdownTaskSuggestion[] = useMemo(
    () => breakdown.data?.suggestions ?? [],
    [breakdown.data],
  )

  const toggle = (index: number) => {
    setSelected((current) => {
      const next = new Set(current)
      if (next.has(index)) next.delete(index)
      else next.add(index)
      return next
    })
  }

  const toast = useToast()
  const queryClient = useQueryClient()

  const saveMutation = useMutation({
    mutationFn: () =>
      aiService.saveBreakdownTasks(assignmentId, {
        suggestions: Array.from(selected)
          .map((index) => suggestions[index])
          .filter(Boolean),
      }),
    onSuccess: async (saved) => {
      setConfirmOpen(false)
      toast.success(
        `${saved.length} task${saved.length === 1 ? '' : 's'} saved to your study tasks`,
      )
      await queryClient.invalidateQueries({ queryKey: ['study-tasks'] })
      await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      onClose()
    },
    onError: (error) => {
      setConfirmOpen(false)
      toast.error(mapAiError(error))
    },
  })

  const canSave = selected.size > 0 && !saveMutation.isPending

  return (
    <Modal
      open={open}
      onClose={onClose}
      size="lg"
      title="AI assignment assistant"
      description="Powered by the backend AI service — explanations are read-only, breakdowns are suggestions you choose to save."
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Close
          </Button>
          {mode === 'breakdown' && (
            <Button variant="secondary" onClick={() => navigate(`/student/plans?assignment=${encodeURIComponent(assignmentId)}`)}>
              Open in Study Planner
            </Button>
          )}
          {mode === 'breakdown' ? (
            <Button
              onClick={() => setConfirmOpen(true)}
              disabled={!canSave}
              leftIcon={<Check className="h-4 w-4" aria-hidden="true" />}
            >
              Save selected tasks
            </Button>
          ) : null}
        </>
      }
    >
      {/* Mode switch */}
      <div
        role="tablist"
        aria-label="AI features"
        className="mb-4 flex gap-2 rounded-lg bg-slate-100 p-1"
      >
        <TabButton
          active={mode === 'explain'}
          onClick={() => setMode('explain')}
          icon={<Lightbulb className="h-4 w-4" aria-hidden="true" />}
          label="Understand with AI"
        />
        <TabButton
          active={mode === 'breakdown'}
          onClick={() => setMode('breakdown')}
          icon={<ListChecks className="h-4 w-4" aria-hidden="true" />}
          label="Break Down Assignment"
        />
      </div>

      {/* ---------- Explain ---------- */}
      {mode === 'explain' ? (
        explanation.isLoading ? (
          <AiLoading label="Generating explanation…" />
        ) : explanation.error ? (
          <ErrorMessage
            size="lg"
            title={AI_UNAVAILABLE}
            message={mapAiError(explanation.error)}
            onRetry={() => void explanation.refetch()}
          />
        ) : explanation.data ? (
          <div className="space-y-2">
            <Section label="Simple Explanation">
              <p className="whitespace-pre-wrap">
                {explanation.data.simpleExplanation}
              </p>
            </Section>
            <Section label="Main Objective">
              <p className="whitespace-pre-wrap">
                {explanation.data.mainObjective}
              </p>
            </Section>
            <Section label="Important Requirements">
              <BulletList items={explanation.data.importantRequirements} />
            </Section>
            <Section label="Expected Deliverables">
              <BulletList items={explanation.data.expectedDeliverables} />
            </Section>
            <Section label="Important Constraints">
              <BulletList items={explanation.data.importantConstraints} />
            </Section>
            <Section label="Suggested Approach">
              <p className="whitespace-pre-wrap">
                {explanation.data.suggestedApproach}
              </p>
            </Section>
            <Section label="Potentially Confusing Parts">
              <BulletList items={explanation.data.potentiallyConfusingParts} />
            </Section>
          </div>
        ) : null
      ) : null}

      {/* ---------- Breakdown ---------- */}
      {mode === 'breakdown' ? (
        breakdown.isLoading ? (
          <AiLoading label="Breaking down assignment…" />
        ) : breakdown.error ? (
          <ErrorMessage
            size="lg"
            title={AI_UNAVAILABLE}
            message={mapAiError(breakdown.error)}
            onRetry={() => void breakdown.refetch()}
          />
        ) : suggestions.length === 0 ? (
          <p className="rounded-lg bg-slate-50 px-4 py-3 text-sm text-slate-500">
            The AI returned no suggestions for this assignment.
          </p>
        ) : (
          <div className="space-y-3">
            <p className="text-sm text-slate-500">
              Tick the tasks you want to keep — nothing is saved until you
              press “Save selected tasks” and confirm.{' '}
              <span className="font-medium text-slate-700">
                {selected.size}/{suggestions.length} selected
              </span>
            </p>

            <ul className="space-y-2">
              {suggestions.map((suggestion, index) => (
                <li key={`${suggestion.title}-${index}`}>
                  <label
                    className={cn(
                      'flex cursor-pointer items-start gap-3 rounded-lg border p-3 transition-colors',
                      selected.has(index)
                        ? 'border-primary-500 bg-primary-50'
                        : 'border-slate-200 bg-white hover:bg-slate-50',
                    )}
                  >
                    <input
                      type="checkbox"
                      checked={selected.has(index)}
                      onChange={() => toggle(index)}
                      className="mt-1 h-4 w-4 rounded border-slate-300 text-primary-600 focus:ring-primary-500"
                    />
                    <span className="min-w-0 flex-1">
                      <span className="flex flex-wrap items-center gap-2">
                        <span className="text-sm font-medium text-slate-900">
                          {suggestion.title}
                        </span>
                        {suggestion.suggestedPriority ? (
                          <Badge status={suggestion.suggestedPriority} />
                        ) : null}
                        {typeof suggestion.estimatedHours === 'number' ? (
                          <span className="text-xs text-slate-500">
                            {suggestion.estimatedHours} h estimated
                          </span>
                        ) : null}
                      </span>
                      {suggestion.description ? (
                        <span className="mt-1 block text-sm leading-6 text-slate-500">
                          {suggestion.description}
                        </span>
                      ) : null}
                    </span>
                  </label>
                </li>
              ))}
            </ul>

            {saveMutation.isError ? (
              <ErrorMessage message={mapAiError(saveMutation.error)} />
            ) : null}
          </div>
        )
      ) : null}

      {/* Explicit confirmation before anything is written */}
      <ConfirmDialog
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        onConfirm={() => saveMutation.mutate()}
        title={`Save ${selected.size} task${selected.size === 1 ? '' : 's'}?`}
        message={`These ${selected.size} suggestion${selected.size === 1 ? '' : 's'} will be created as real study tasks you can edit and track. Nothing has been saved yet.`}
        confirmLabel="Save tasks"
        destructive={false}
        loading={saveMutation.isPending}
      />
    </Modal>
  )
}

function TabButton({
  active,
  onClick,
  icon,
  label,
}: {
  active: boolean
  onClick: () => void
  icon: ReactNode
  label: string
}) {
  return (
    <button
      type="button"
      role="tab"
      aria-selected={active}
      onClick={onClick}
      className={cn(
        'flex flex-1 items-center justify-center gap-2 rounded-md px-3 py-2 text-sm font-medium transition-colors',
        active
          ? 'bg-white text-primary-700 shadow-sm'
          : 'text-slate-600 hover:text-slate-900',
      )}
    >
      {icon}
      {label}
    </button>
  )
}

function AiLoading({ label }: { label: string }) {
  return (
    <div className="space-y-3" aria-busy="true" aria-live="polite">
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Sparkles className="h-4 w-4 animate-pulse text-primary-600" aria-hidden="true" />
        {label} This can take up to 30 seconds.
      </p>
      <Skeleton variant="text" lines={3} />
      <Skeleton variant="text" lines={2} />
      <Skeleton variant="rect" height="6rem" />
    </div>
  )
}

/**
 * One collapsible section of the explanation. Every section starts expanded;
 * the header toggles it, so a long answer can be folded down to the part the
 * student cares about.
 */
function Section({ label, children }: { label: string; children: ReactNode }) {
  const [open, setOpen] = useState(true)
  return (
    <div className="overflow-hidden rounded-lg border border-slate-200 bg-white">
      <button
        type="button"
        onClick={() => setOpen((value) => !value)}
        aria-expanded={open}
        className="flex w-full items-center justify-between gap-2 bg-slate-50 px-3 py-2.5 text-left"
      >
        <h4 className="text-xs font-semibold uppercase tracking-wide text-slate-500">
          {label}
        </h4>
        <ChevronDown
          className={cn(
            'h-4 w-4 shrink-0 text-slate-400 transition-transform',
            open ? 'rotate-180' : 'rotate-0',
          )}
          aria-hidden="true"
        />
      </button>
      {open ? (
        <div className="px-3 py-3 text-sm leading-7 text-slate-700">
          {children}
        </div>
      ) : null}
    </div>
  )
}

function BulletList({ items }: { items: string[] }) {
  if (!items || items.length === 0) {
    return <p className="text-sm text-slate-400">Nothing listed.</p>
  }
  return (
    <ul className="space-y-1.5">
      {items.map((item, index) => (
        <li key={index} className="flex gap-2">
          <span className="mt-2.5 h-1.5 w-1.5 shrink-0 rounded-full bg-primary-400" />
          <span className="whitespace-pre-wrap">{item}</span>
        </li>
      ))}
    </ul>
  )
}
