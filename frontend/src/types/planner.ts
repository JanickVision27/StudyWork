import type { ReminderType } from "./studyTask"
export interface PlannerAssignment {
  id: string
  title: string
  instructions?: string | null
  description?: string | null
  classroomName: string
  dueDate?: string | null
  maxScore?: number | null
}
export interface PlannerTaskDraft {
  reminderType?: ReminderType
  title: string
  description: string
  priority: 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'
  durationMinutes: number
  /** 3-4 numbered AI instructions on how to execute this subtask. */
  guideSteps?: string[] | null
}
export interface PlannerDayDraft { date: string; tasks: PlannerTaskDraft[] }
export interface PlannerDraft {
  assignmentId: string | null
  assignmentTitle: string
  startDate: string
  endDate: string
  availableHoursPerDay: number
  days: PlannerDayDraft[]
}
/** POST /study-plans/generate — assignment mode OR Custom Subject / Self-Study mode. */
export interface PlannerGeneratePayload {
  assignmentId: string | null
  /** Required when assignmentId is null (Custom Subject / Self-Study mode). */
  customSubject?: string | null
  /** Optional focus note for the custom subject. */
  customFocus?: string | null
  startDate: string
  endDate: string
  availableHoursPerDay: number
}
export interface CalendarEvent {
  type: 'ASSIGNMENT' | 'STUDY_TASK'
  id: string
  title: string
  classroomName?: string | null
  assignmentTitle?: string | null
  date: string
  maxScore?: number | null
  durationMinutes?: number | null
  priority?: string | null
  isCompleted: boolean
}
