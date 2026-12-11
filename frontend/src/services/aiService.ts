import { aiApi } from './api'
import type {
  AiBreakdownResponse,
  AiExplanationResponse,
  SaveBreakdownTasksRequest,
} from '@/types/ai'
import type { StudyTaskResponse } from '@/types/studyTask'

/**
 * AI service — the assignment half of `AiController`
 * (see `docs/api-integration.md` §7.8).
 *
 * All three calls are STUDENT-only, require enrolment in the assignment's
 * classroom and a PUBLISHED assignment, and are proxied through Gemini.
 * Because the backend's Gemini read timeout is 30 s, these use the 30 s
 * axios instance. A missing `GEMINI_API_KEY` yields **503**.
 *
 * Nothing is auto-saved: `breakdown` only proposes suggestions; the student
 * explicitly POSTs the ones they picked to `saveBreakdownTasks`.
 */
export const aiService = {
  /** POST /ai/assignments/{id}/explain — structured 7-field explanation. */
  async explain(assignmentId: string): Promise<AiExplanationResponse> {
    const { data } = await aiApi.post<AiExplanationResponse>(
      `/ai/assignments/${assignmentId}/explain`,
    )
    return data
  },

  /** POST /ai/assignments/{id}/breakdown — suggestions only, nothing saved. */
  async breakdown(assignmentId: string): Promise<AiBreakdownResponse> {
    const { data } = await aiApi.post<AiBreakdownResponse>(
      `/ai/assignments/${assignmentId}/breakdown`,
    )
    return data
  },

  /** POST /ai/assignments/{id}/breakdown/tasks — save the SELECTED suggestions. */
  async saveBreakdownTasks(
    assignmentId: string,
    payload: SaveBreakdownTasksRequest,
  ): Promise<StudyTaskResponse[]> {
    const { data } = await aiApi.post<StudyTaskResponse[]>(
      `/ai/assignments/${assignmentId}/breakdown/tasks`,
      payload,
    )
    return data
  },
}
