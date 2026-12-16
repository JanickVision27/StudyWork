import type { ReminderType } from "./studyTask"
/**
 * AI study-plan types — `AiController` (plan workflow)
 * (see `docs/api-integration.md` §7.8).
 */

/** `com.studywork.enums.StudyPlanStatus` */
export type StudyPlanStatus = 'DRAFT' | 'APPROVED' | 'ARCHIVED'

/** One scheduled task row (backend `StudyPlanItemResponse`). */
export interface StudyPlanItemResponse {
  reminderType?: ReminderType
  taskId: string
  taskTitle: string
  /** `LocalDate` → `YYYY-MM-DD`. */
  scheduledDate: string
  allocatedHours: number
  aiReason?: string | null
}

/** GET/POST /ai/study-plans… (backend `StudyPlanResponse`). */
export interface StudyPlanResponse {
  id: string
  /** `LocalDate` → `YYYY-MM-DD`. */
  startDate: string
  endDate: string
  availableHoursPerDay: number
  status: StudyPlanStatus | string
  items: StudyPlanItemResponse[]
}

/** POST /ai/study-plans/generate (backend `GenerateStudyPlanRequest`). */
export interface GenerateStudyPlanRequest {
  /** `LocalDate` → `YYYY-MM-DD` */
  startDate: string
  endDate: string
  /** Must be > 0. */
  availableHoursPerDay: number
}

/** POST /ai/study-plans/{id}/revise (backend `ReviseStudyPlanRequest`). */
export interface ReviseStudyPlanRequest {
  /** Non-blank revision feedback. */
  feedback: string
}
