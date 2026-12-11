import { api } from './api'
import type {
  StudentDashboardResponse,
  TeacherDashboardResponse,
} from '@/types/dashboard'

/**
 * Dashboard service — `DashboardController`
 * (see `docs/api-integration.md` §7.7).
 *
 * Role-scoped and computed entirely in PostgreSQL (no AI):
 *  - `/dashboard/student` → STUDENT only (teachers get 403)
 *  - `/dashboard/teacher` → TEACHER only (students get 403)
 * Data is limited to the caller's own memberships / owned classrooms.
 */
export const dashboardService = {
  /** GET /dashboard/student */
  async getStudentDashboard(): Promise<StudentDashboardResponse> {
    const { data } = await api.get<StudentDashboardResponse>(
      '/dashboard/student',
    )
    return data
  },

  /** GET /dashboard/teacher */
  async getTeacherDashboard(): Promise<TeacherDashboardResponse> {
    const { data } = await api.get<TeacherDashboardResponse>(
      '/dashboard/teacher',
    )
    return data
  },
}
