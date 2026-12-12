import { api, isNotFound } from './api'
import type {
  CreateSubmissionRequest,
  ResubmitRequest,
  SubmissionAttemptResponse,
  SubmissionResponse,
} from '@/types/submission'

/**
 * Submission service — `SubmissionController`
 * (see `docs/api-integration.md` §7.4).
 *
 * Attempts are append-only: the first POST creates attempt #1, `resubmit`
 * appends the next one and is blocked once the submission is GRADED.
 * Reads: the owning student, or (for detail/attempts) the classroom teacher;
 * the per-assignment list is teacher-only.
 */
export const submissionService = {
  /** POST /submissions/assignment/{assignmentId} (enrolled STUDENT) → attempt #1. */
  async submit(
    assignmentId: string,
    payload: CreateSubmissionRequest & { file?: File | null },
  ): Promise<SubmissionResponse> {
    const form = new FormData()
    if (payload.textResponse) form.append('content', payload.textResponse)
    if (payload.file) form.append('file', payload.file)
    const { data } = await api.post<SubmissionResponse>(`/submissions/assignment/${assignmentId}`, form)
    return data
  },

  /** POST /submissions/{id}/resubmit (owner STUDENT) → attempt N+1. */
  async resubmit(
    submissionId: string,
    payload: ResubmitRequest & { file?: File | null },
  ): Promise<SubmissionResponse> {
    const form = new FormData()
    if (payload.textResponse) form.append('content', payload.textResponse)
    if (payload.file) form.append('file', payload.file)
    const { data } = await api.post<SubmissionResponse>(`/submissions/${submissionId}/resubmit`, form)
    return data
  },

  /**
   * GET /submissions/my/assignment/{assignmentId} (owner STUDENT).
   * Returns `null` when the student has not submitted yet (backend 404).
   */
  async getMine(assignmentId: string): Promise<SubmissionResponse | null> {
    try {
      const { data } = await api.get<SubmissionResponse>(
        `/submissions/my/assignment/${assignmentId}`,
      )
      return data
    } catch (error) {
      // The backend answers 404 when the student has not submitted yet.
      if (isNotFound(error)) return null
      throw error
    }
  },

  /** GET /submissions/{id} — owning student or classroom teacher. */
  async getById(submissionId: string): Promise<SubmissionResponse> {
    const { data } = await api.get<SubmissionResponse>(
      `/submissions/${submissionId}`,
    )
    return data
  },

  /** GET /submissions/{id}/attempts — full attempt history. */
  async getAttempts(submissionId: string): Promise<SubmissionAttemptResponse[]> {
    const { data } = await api.get<SubmissionAttemptResponse[]>(
      `/submissions/${submissionId}/attempts`,
    )
    return data
  },

  /** GET /submissions/assignment/{assignmentId} (owner TEACHER). */
  async getByAssignment(
    assignmentId: string,
  ): Promise<SubmissionResponse[]> {
    const { data } = await api.get<SubmissionResponse[]>(
      `/submissions/assignment/${assignmentId}`,
    )
    return data
  },
}
