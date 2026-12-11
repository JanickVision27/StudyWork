import type { StudyTaskPriority } from './studyTask'

/**
 * AI feature types — `AiController` / `AiService`
 * (see `frontend/API_INTEGRATION.md` §7.8).
 *
 * All AI endpoints require a STUDENT JWT; the backend validates enrolment,
 * ownership and assignment status before calling Gemini. A missing
 * `GEMINI_API_KEY` makes every AI endpoint answer **503**.
 */

/** POST /ai/assignments/{id}/explain (backend `AssignmentExplanationResponse`). */
export interface AiExplanationResponse {
  simpleExplanation: string
  mainObjective: string
  importantRequirements: string[]
  expectedDeliverables: string[]
  importantConstraints: string[]
  suggestedApproach: string
  potentiallyConfusingParts: string[]
}
/** Alias matching the brief's naming. */
export type AiExplanation = AiExplanationResponse

/** One AI-suggested task (backend `BreakdownTaskSuggestion`). */
export interface BreakdownTaskSuggestion {
  title: string
  description?: string | null
  suggestedPriority?: StudyTaskPriority | null
  estimatedHours?: number | null
  suggestedOrder?: number | null
}

/** POST /ai/assignments/{id}/breakdown (backend `AssignmentBreakdownResponse`). */
export interface AiBreakdownResponse {
  /** Suggestions only — the backend never auto-saves them. */
  suggestions: BreakdownTaskSuggestion[]
}
/** Alias matching the brief's naming. */
export type BreakdownResponse = AiBreakdownResponse

/** POST /ai/assignments/{id}/breakdown/tasks (backend `SaveBreakdownTasksRequest`). */
export interface SaveBreakdownTasksRequest {
  /** The student's SELECTED suggestions — at least one (backend `@NotEmpty`). */
  suggestions: BreakdownTaskSuggestion[]
}
