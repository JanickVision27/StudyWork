import { api, isNotFound } from './api'
import type {
  CreateFeedbackRequest,
  FeedbackResponse,
  GradingSummaryResponse,
  UpdateFeedbackRequest,
} from '@/types/feedback'

/**
 * Feedback service — `FeedbackController`
 * (see `docs/api-integration.md` §7.5).
 *
 * Grading is TEACHER-only and restricted to the teacher who owns the
 * submission's classroom; AI never assigns grades (no such endpoint exists).
 * A submission can only be graded once — use `update` afterwards (409 on
 * a second POST).
 */
export const feedbackService = {
  /** POST /feedback/{submissionId} (owner TEACHER) → 201, status → GRADED. */
  async grade(
    submissionId: string,
    payload: CreateFeedbackRequest,
  ): Promise<FeedbackResponse> {
    const { data } = await api.post<FeedbackResponse>(
      `/feedback/${submissionId}`,
      payload,
    )
    return data
  },

  /** PUT /feedback/{feedbackId} (the creating teacher only). */
  async update(
    feedbackId: string,
    payload: UpdateFeedbackRequest,
  ): Promise<FeedbackResponse> {
    const { data } = await api.put<FeedbackResponse>(
      `/feedback/${feedbackId}`,
      payload,
    )
    return data
  },

  /**
   * GET /feedback/{submissionId} — owning student or classroom teacher.
   * Returns `null` when the submission has not been graded yet (404).
   */
  async get(submissionId: string): Promise<FeedbackResponse | null> {
    try {
      const { data } = await api.get<FeedbackResponse>(
        `/feedback/${submissionId}`,
      )
      return data
    } catch (error) {
      if (isNotFound(error)) return null
      throw error
    }
  },

  /** GET /feedback/summary?classroomId= (owner TEACHER). */
  async getSummary(classroomId: string): Promise<GradingSummaryResponse> {
    const { data } = await api.get<GradingSummaryResponse>('/feedback/summary', {
      params: { classroomId },
    })
    return data
  },
}
