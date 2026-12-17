import { getStatus, getErrorMessage } from '@/services/api'

// Never retry validation, access, or quota failures. Approval is not retried.
export const retryBusyProvider = {
  retry: (attempt, error) => attempt === 0 && getStatus(error) === 503 && !/disabled|not configured/i.test(getErrorMessage(error)),
  retryDelay: 1200,
}

export function providerUnavailable(error) {
  return [429, 502, 503, 504].includes(getStatus(error)) || ['ECONNABORTED', 'ETIMEDOUT', 'ERR_NETWORK'].includes(error?.code)
}

/** Build an editable, non-AI roadmap. Approval still goes through the regular API.
 * @param {import('@/types/planner').PlannerGeneratePayload} request
 * @param {import('@/types/planner').PlannerAssignment | undefined} assignment
 * @returns {import('@/types/planner').PlannerDraft}
 */
export function starterDraft(request, assignment) {
  const { startDate, endDate, availableHoursPerDay, assignmentId } = request
  const subject = assignment?.title || request.customSubject || 'Study session'
  const focus = request.customFocus || assignment?.instructions || subject
  const start = Date.parse(startDate)
  const span = Math.round((Date.parse(endDate) - start) / 86400000)
  const count = Math.min(span + 1, 14)
  const days = Array.from({ length: count }, (_, i) => {
    const offset = Math.floor(i * span / Math.max(1, count - 1))
    const date = new Date(start + offset * 86400000).toISOString().slice(0, 10)
    const review = i === count - 1
    const phase = count === 1 ? 'Study and review' : review ? 'Final review' : i === 0 ? 'Outline' : `Practice ${i}`
    return { date, tasks: [{
      title: `${phase}: ${subject}`.slice(0, 250),
      description: `${phase} — ${focus}`.slice(0, 1000),
      priority: review ? 'HIGH' : 'MEDIUM',
      durationMinutes: Math.min(120, Math.floor(availableHoursPerDay * 60)),
      guideSteps: review
        ? ['Summarize the key ideas from memory.', 'Check your answers against the material.', 'Correct gaps and finish any outstanding work.']
        : ['Choose the next topic or requirement.', 'Work through an example independently.', 'Record questions for the final review.'],
    }] }
  })
  return { assignmentId, assignmentTitle: subject, startDate, endDate, availableHoursPerDay, days }
}
