import { api, aiApi } from './api'
import type { PlannerAssignment, PlannerDraft, CalendarEvent } from '@/types/planner'
import type { StudyPlanResponse } from '@/types/studyPlan'

export const plannerService = {
  async assignments(): Promise<PlannerAssignment[]> {
    const { data } = await api.get<PlannerAssignment[]>('/study-plans/assignments')
    return data
  },
  async generate(payload: Omit<PlannerDraft, 'assignmentTitle' | 'days'>): Promise<PlannerDraft> {
    const { data } = await aiApi.post<PlannerDraft>('/study-plans/generate', payload)
    return data
  },
  async modify(currentDraft: PlannerDraft, userMessage: string): Promise<{ draft: PlannerDraft; assistantMessage: string }> {
    const { data } = await aiApi.post<{ draft: PlannerDraft; assistantMessage: string }>(
      '/study-plans/chat-modify', { currentDraft, userMessage },
    )
    return data
  },
  async approve(draft: PlannerDraft): Promise<StudyPlanResponse> {
    const { data } = await api.post<StudyPlanResponse>('/study-plans/approve', draft)
    return data
  },
  async deletePlan(id: string): Promise<void> {
    await api.delete(`/study-plans/${id}`)
  },
  async events(startDate: string, endDate: string): Promise<CalendarEvent[]> {
    const { data } = await api.get<CalendarEvent[]>('/calendar/events', { params: { startDate, endDate } })
    return data
  },
  async toggleComplete(id: string): Promise<void> {
    await api.patch(`/study-tasks/${id}/toggle-complete`)
  },
}
