/**
 * Submission types — `SubmissionController`
 * (see `docs/api-integration.md` §7.4).
 */

/** `com.studywork.enums.SubmissionStatus` */
export type SubmissionStatus =
  | 'SUBMITTED'
  | 'LATE'
  | 'RESUBMISSION_REQUESTED'
  | 'GRADED'

/** One immutable attempt (backend `SubmissionAttemptResponse`). */
export interface SubmissionAttemptResponse {
  id: string
  attemptNumber: number
  textResponse?: string | null
  fileUrl?: string | null
  fileName?: string | null
  fileSize?: number | null
  externalLink?: string | null
  submittedAt: string
}

/** GET /submissions/… (backend `SubmissionResponse`). */
export interface SubmissionResponse {
  id: string
  assignmentId: string
  studentId: string
  studentName: string
  status: SubmissionStatus | string
  submittedAt: string | null
  latestAttempt: SubmissionAttemptResponse | null
  /** Number of attempts (append-only history). */
  attempts: number
}

/** POST /submissions/assignment/{assignmentId} (backend `CreateSubmissionRequest`). */
export interface CreateSubmissionRequest {
  textResponse?: string
  /** ≤ 1000 chars. */
  fileUrl?: string
  /** ≤ 1000 chars. */
  externalLink?: string
}

/** POST /submissions/{id}/resubmit (backend `ResubmitRequest`) — same rules. */
export type ResubmitRequest = CreateSubmissionRequest
