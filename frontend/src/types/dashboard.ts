/**
 * Dashboard types — `DashboardController`
 * (see `frontend/API_INTEGRATION.md` §7.7).
 *
 * Student data is scoped to the caller's memberships/submissions/tasks;
 * teacher data to the classrooms they own. Wrong role → 403.
 */

/** Shared: a deadline row (backend `DashboardDeadlineResponse`). */
export interface DashboardDeadlineResponse {
  assignmentTitle: string
  dueDate: string
}

/** Student only (backend `DashboardGradeResponse`). */
export interface DashboardGradeResponse {
  assignmentTitle: string
  marksAwarded: number
}

/** Student only (backend `DashboardFeedbackResponse`). */
export interface DashboardFeedbackResponse {
  assignmentTitle: string
  comments?: string | null
}

/** GET /dashboard/student (backend `StudentDashboardResponse`). */
export interface StudentDashboardResponse {
  enrolledClassrooms: number
  availablePublishedAssignments: number
  submittedAssignments: number
  pendingAssignments: number
  overdueAssignments: number
  upcomingDeadlines: DashboardDeadlineResponse[]
  recentGrades: DashboardGradeResponse[]
  recentFeedback: DashboardFeedbackResponse[]
  totalStudyTasks: number
  completedTasks: number
  pendingTasks: number
  /** 0–100. */
  taskCompletionPercentage: number
}

/** Teacher only (backend `DashboardAssignmentInfo`). */
export interface DashboardAssignmentInfo {
  id: string
  title: string
  status: string
  dueDate: string
  classroomName?: string | null
}

/** Teacher only (backend `ClassroomProgressResponse`). */
export interface ClassroomProgressResponse {
  classroomId: string
  className: string
  enrolledStudents: number
  totalSubmissions: number
  gradedSubmissions: number
}

/** GET /dashboard/teacher (backend `TeacherDashboardResponse`). */
export interface TeacherDashboardResponse {
  totalClassrooms: number
  totalEnrolledStudents: number
  publishedAssignments: number
  draftAssignments: number
  totalSubmissions: number
  pendingSubmissions: number
  pendingGrading: number
  recentAssignments: DashboardAssignmentInfo[]
  upcomingDeadlines: DashboardDeadlineResponse[]
  classroomProgress: ClassroomProgressResponse[]
}
