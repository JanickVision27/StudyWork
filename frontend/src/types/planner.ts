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
  title: string
  description: string
  priority: 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'
  durationMinutes: number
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
export interface CalendarEvent {
  type: 'ASSIGNMENT_DUE' | 'STUDY_TASK'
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
