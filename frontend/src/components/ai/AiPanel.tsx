import { useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, Lightbulb, ListChecks, Sparkles } from 'lucide-react'
import Button from '@/components/common/Button'
import ErrorMessage from '@/components/common/ErrorMessage'
import Modal from '@/components/common/Modal'
import Skeleton from '@/components/common/Skeleton'
import { useToast } from '@/components/common/Toast'
import { aiService } from '@/services/aiService'
import { getErrorMessage } from '@/services/api'
import type { BreakdownTaskSuggestion } from '@/types/ai'
import { statusLabel } from '@/components/common/Badge'
import { cn } from '@/utils/cn'

/**
 * AiPanel — the AI assistant dialog opened from an assignment detail page.
 *
 * Modes
 * -----
 * `explain`    → `POST /ai/assignments/{id}/explain`, renders the backend's
 *                structured 7-field answer.
 * `breakdown`  → `POST /ai/assignments/{id}/breakdown`, shows the task
 *                suggestions as a checklist. **Nothing is saved** until the
 *                student ticks items and presses “Save selected as tasks”,
 *                which POSTs them to `…/breakdown/tasks`.
 *
 * Both calls are STUDENT-only, require the assignment to be PUBLISHED and
 * take up to 30 s (Gemini) — hence the dedicated loading copy and the
 * retryable error state. A backend without `GEMINI_API_KEY` answers 503,
 * which surfaces here as a readable message.
 */
export interface AiPanelProps {
  open: boolean
  onClose: () => void
  assignmentId: string
  /** Which tab to open on (default `explain`). */
  initialMode?: Mode
}

type Mode = 'explain' | 'breakdown'

export default function AiPanel({
  open,
  onClose,
  assignmentId,
  initialMode = 'explain',
}: AiPanelProps) {
  const [mode, setMode] = useState<Mode>(initialMode)
  const [selected, setSelected] = useState<Set<number>>(new Set())

  // Reset the panel whenever it is reopened (or the target mode changes).
  useEffect(() => {
    if (open) {
      setMode(initialMode)
      setSelected(new Set())
    }
  }, [open, initialMode])

  const explanation = useQuery({
    queryKey: ['ai', 'explain', assignmentId],
    queryFn: () => aiService.explain(assignmentId),
    enabled: open && mode === 'explain',
    staleTime: 5 * 60_000,
  })

  const breakdown = useQuery({
    queryKey: ['ai', 'breakdown', assignmentId],
    queryFn: () => aiService.breakdown(assignmentId),
    enabled: open && mode === 'breakdown',
    staleTime: 5 * 60_000,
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
      toast.success(
        `${saved.length} task${saved.length === 1 ? '' : 's'} saved to your study list`,
      )
      await queryClient.invalidateQueries({ queryKey: ['study-tasks'] })
      await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      onClose()
    },
    onError: (error) => toast.error(getErrorMessage(error)),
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
          {mode === 'breakdown' ? (
            <Button
              onClick={() => saveMutation.mutate()}
              loading={saveMutation.isPending}
              disabled={!canSave}
              leftIcon={<Check className="h-4 w-4" aria-hidden="true" />}
            >
              Save selected as tasks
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
          label="Break down assignment"
        />
      </div>

      {/* ---------- Explain ---------- */}
      {mode === 'explain' ? (
        explanation.isLoading ? (
          <AiLoading label="Asking the AI to explain this assignment…" />
        ) : explanation.error ? (
          <ErrorMessage
            size="lg"
            title="The AI could not generate an explanation"
            message={getErrorMessage(explanation.error)}
            onRetry={() => void explanation.refetch()}
          />
        ) : explanation.data ? (
          <div className="space-y-4 text-sm leading-7 text-slate-700">
            <Field label="Simple explanation" text={explanation.data.simpleExplanation} />
            <Field label="Main objective" text={explanation.data.mainObjective} />
            <FieldList label="Important requirements" items={explanation.data.importantRequirements} />
            <FieldList label="Expected deliverables" items={explanation.data.expectedDeliverables} />
            <FieldList label="Important constraints" items={explanation.data.importantConstraints} />
            <Field label="Suggested approach" text={explanation.data.suggestedApproach} />
            <FieldList
              label="Potentially confusing parts"
              items={explanation.data.potentiallyConfusingParts}
            />
          </div>
        ) : null
      ) : null}

      {/* ---------- Breakdown ---------- */}
      {mode === 'breakdown' ? (
        breakdown.isLoading ? (
          <AiLoading label="Breaking the assignment into tasks…" />
        ) : breakdown.error ? (
          <ErrorMessage
            size="lg"
            title="The AI could not break down this assignment"
            message={getErrorMessage(breakdown.error)}
            onRetry={() => void breakdown.refetch()}
          />
        ) : suggestions.length === 0 ? (
          <p className="rounded-lg bg-slate-50 px-4 py-3 text-sm text-slate-500">
            The AI returned no suggestions for this assignment.
          </p>
        ) : (
          <div className="space-y-3">
            <p className="text-sm text-slate-500">
              Tick the tasks you want to keep — nothing is saved until you press
              “Save selected as tasks”.{' '}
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
                          <span className="rounded-full border border-slate-200 bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600">
                            {statusLabel(suggestion.suggestedPriority)}
                          </span>
                        ) : null}
                        {typeof suggestion.estimatedHours === 'number' ? (
                          <span className="text-xs text-slate-500">
                            {suggestion.estimatedHours} h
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
              <ErrorMessage message={getErrorMessage(saveMutation.error)} />
            ) : null}
          </div>
        )
      ) : null}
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

function Field({ label, text }: { label: string; text?: string | null }) {
  if (!text) return null
  return (
    <div>
      <h4 className="text-xs font-semibold uppercase tracking-wide text-slate-400">
        {label}
      </h4>
      <p className="mt-1 whitespace-pre-wrap">{text}</p>
    </div>
  )
}

function FieldList({ label, items }: { label: string; items: string[] }) {
  if (!items || items.length === 0) return null
  return (
    <div>
      <h4 className="text-xs font-semibold uppercase tracking-wide text-slate-400">
        {label}
      </h4>
      <ul className="mt-1 space-y-1.5">
        {items.map((item, index) => (
          <li key={index} className="flex gap-2">
            <span className="mt-2.5 h-1.5 w-1.5 shrink-0 rounded-full bg-primary-400" />
            <span className="whitespace-pre-wrap">{item}</span>
          </li>
        ))}
      </ul>
    </div>
  )
}
