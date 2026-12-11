/**
 * Grading & feedback types — `FeedbackController`
 * (see `frontend/API_INTEGRATION.md` §7.5).
 *
 * AI never assigns grades: there is no AI grading path in the backend.
 */

/** GET /feedback/{submissionId} (backend `FeedbackResponse`). */
export interface FeedbackResponse {
  id: string
  submissionId: string
  teacherName: string
  /** `0 ≤ marksAwarded ≤ assignment.totalMarks` (backend-validated). */
  marksAwarded: number
  comments?: string | null
  createdAt?: string
  updatedAt?: string
}

/** POST /feedback/{submissionId} (backend `CreateFeedbackRequest`). */
export interface CreateFeedbackRequest {
  marksAwarded: number
  comments?: string
}

/** PUT /feedback/{feedbackId} (backend `UpdateFeedbackRequest`). */
export interface UpdateFeedbackRequest {
  marksAwarded: number
  comments?: string
}

/** GET /feedback/summary?classroomId= (backend `GradingSummaryResponse`). */
export interface GradingSummaryResponse {
  classroomId: string
  totalSubmissions: number
  graded: number
  pending: number
  /** null when there is nothing graded yet. */
  averageMarks: number | null
}
