/**
 * Assignment types — `AssignmentController`
 * (see `docs/api-integration.md` §7.3).
 */

/** `com.studywork.enums.AssignmentStatus` */
export type AssignmentStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'
export type SubmissionType = 'TEXT' | 'FILE_UPLOAD' | 'BOTH'

/** GET /assignments/{id} (backend `AssignmentResponse`). */
export interface AttachmentResponse {
  id: string
  fileName: string
  fileUrl: string
  contentType?: string | null
  createdAt?: string
}

/** GET /assignments/{id} (backend `AssignmentResponse`). */
export interface AssignmentResponse {
  id: string
  classroomId: string
  teacherName: string
  title: string
  description?: string | null
  instructions?: string | null
  totalMarks: number
  dueDate: string
  status: AssignmentStatus | string
  submissionType: SubmissionType
  /** Read-only: the backend exposes no attachment write endpoint. */
  attachments: AttachmentResponse[] | null
  createdAt?: string
  updatedAt?: string
}

/** List rows (backend `AssignmentSummaryResponse`). */
export interface AssignmentSummaryResponse {
  id: string
  classroomId: string
  title: string
  totalMarks: number
  dueDate: string
  submissionType?: SubmissionType
  status: AssignmentStatus | string
  createdAt?: string
}

/** POST /assignments/classroom/{classroomId} (backend `CreateAssignmentRequest`). */
export interface CreateAssignmentRequest {
  title: string
  description?: string
  instructions?: string
  /** Must be > 0 (backend-validated). */
  totalMarks: number
  /** ISO local date-time, must be in the future. */
  dueDate: string
}

/** PUT /assignments/{id} (backend `UpdateAssignmentRequest`) — all optional. */
export interface UpdateAssignmentRequest {
  title?: string
  description?: string
  instructions?: string
  totalMarks?: number
  dueDate?: string
  submissionType?: SubmissionType
}
