export type ReminderType = "NONE" | "SAME_DAY" | "DAY_BEFORE"
/**
 * Study-task types — `StudyTaskController`
 * (see `docs/api-integration.md` §7.6).
 *
 * All endpoints are STUDENT-only and scoped to the caller.
 */

/** `com.studywork.enums.StudyTaskStatus` */
export type StudyTaskStatus =
  | 'TODO'
  | 'IN_PROGRESS'
  | 'COMPLETED'
  | 'CANCELLED'

/** `com.studywork.enums.StudyTaskPriority` */
export type StudyTaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'

/** GET /study-tasks/… (backend `StudyTaskResponse`). */
export interface StudyTaskResponse {
  reminderType?: ReminderType
  id: string
  title: string
  description?: string | null
  priority: StudyTaskPriority | string
  status: StudyTaskStatus | string
  dueDate?: string | null
  estimatedHours: number
  /** Present only when the task links to an assignment. */
  assignmentTitle?: string | null
  /** AI execution guide (3-4 numbered steps) stored with the approved plan. */
  guideSteps?: string[] | null
  createdAt?: string
  updatedAt?: string
}

/** POST /study-tasks (backend `CreateStudyTaskRequest`). */
export interface CreateStudyTaskRequest {
  title: string
  description?: string
  /** Defaults to `MEDIUM` on the backend when omitted. */
  priority?: StudyTaskPriority
  dueDate?: string | null
  /** Must be > 0 (backend `@DecimalMin("0.01")`). */
  estimatedHours: number
  /** Optional link; requires enrolment in that assignment's classroom. */
  assignmentId?: string | null
}

/** PUT /study-tasks/{id} (backend `UpdateStudyTaskRequest`) — all optional. */
export interface UpdateStudyTaskRequest {
  reminderType?: ReminderType
  title?: string
  description?: string
  priority?: StudyTaskPriority
  dueDate?: string | null
  estimatedHours?: number
}

/** PUT /study-tasks/{id}/status (backend `UpdateStudyTaskStatusRequest`). */
export interface UpdateStudyTaskStatusRequest {
  status: StudyTaskStatus
}

/** Whitelisted `sort` values accepted by GET /study-tasks. */
export type StudyTaskSortField =
  | 'dueDate'
  | 'createdAt'
  | 'updatedAt'
  | 'title'
  | 'priority'

/** Query filters for GET /study-tasks. */
export interface StudyTaskQuery {
  status?: StudyTaskStatus
  priority?: StudyTaskPriority
  /** ISO local date-time bounds. */
  dueFrom?: string
  dueTo?: string
  /** `field,asc` | `field,desc` — any other field is rejected with 400. */
  sort?: string
  page?: number
  size?: number
}

/**
 * Legal status transitions (backend `StudyTaskService.ALLOWED_TRANSITIONS`).
 * Invalid transitions answer 422, so the UI only offers these.
 */
export const STUDY_TASK_TRANSITIONS: Record<
  StudyTaskStatus,
  StudyTaskStatus[]
> = {
  TODO: ['IN_PROGRESS', 'COMPLETED', 'CANCELLED'],
  IN_PROGRESS: ['TODO', 'COMPLETED', 'CANCELLED'],
  COMPLETED: ['IN_PROGRESS'],
  CANCELLED: ['TODO'],
}
