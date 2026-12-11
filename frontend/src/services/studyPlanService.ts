import { aiApi, api } from './api'
import type {
  GenerateStudyPlanRequest,
  ReviseStudyPlanRequest,
  StudyPlanResponse,
} from '@/types/studyPlan'

/**
 * Study-plan service — the plan half of `AiController`
 * (see `docs/api-integration.md` §7.8).
 *
 * Workflow: `generate` → DRAFT, then `approve` (DRAFT → APPROVED) or
 * `revise` (new DRAFT; the previous one is archived as history).
 * Only the owning STUDENT can read or mutate a plan (others → 404).
 *
 * `generate` and `revise` call Gemini → they use the 30 s `aiApi` instance;
 * the plain reads/approve use the 10 s default.
 */
export const studyPlanService = {
  /** POST /ai/study-plans/generate → 201 with a DRAFT plan. */
  async generate(payload: GenerateStudyPlanRequest): Promise<StudyPlanResponse> {
    const { data } = await aiApi.post<StudyPlanResponse>(
      '/ai/study-plans/generate',
      payload,
    )
    return data
  },

  /** POST /ai/study-plans/{id}/approve — DRAFT → APPROVED. */
  async approve(planId: string): Promise<StudyPlanResponse> {
    const { data } = await api.post<StudyPlanResponse>(
      `/ai/study-plans/${planId}/approve`,
    )
    return data
  },

  /** POST /ai/study-plans/{id}/revise — new DRAFT version (old → ARCHIVED). */
  async revise(
    planId: string,
    payload: ReviseStudyPlanRequest,
  ): Promise<StudyPlanResponse> {
    const { data } = await aiApi.post<StudyPlanResponse>(
      `/ai/study-plans/${planId}/revise`,
      payload,
    )
    return data
  },

  /** GET /ai/study-plans/{id} — owning student only. */
  async getById(planId: string): Promise<StudyPlanResponse> {
    const { data } = await api.get<StudyPlanResponse>(
      `/ai/study-plans/${planId}`,
    )
    return data
  },

  /** GET /ai/study-plans — only the caller's own plans. */
  async getAll(): Promise<StudyPlanResponse[]> {
    const { data } = await api.get<StudyPlanResponse[]>('/ai/study-plans')
    return data
  },
}
