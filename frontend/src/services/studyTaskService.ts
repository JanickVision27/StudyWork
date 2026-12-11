import { api } from './api'
import type { PageResponse } from '@/types/common'
import type {
  CreateStudyTaskRequest,
  StudyTaskQuery,
  StudyTaskResponse,
  UpdateStudyTaskRequest,
  UpdateStudyTaskStatusRequest,
} from '@/types/studyTask'

/**
 * Study-task service — `StudyTaskController`
 * (see `docs/api-integration.md` §7.6).
 *
 * STUDENT-only; every row belongs to the caller (foreign ids → 404).
 * `sort` accepts only the backend whitelist `dueDate|createdAt|updatedAt|
 * title|priority` in the form `field,asc|desc`.
 */
export const studyTaskService = {
  /** POST /study-tasks (STUDENT) — `assignmentId` is optional. */
  async create(payload: CreateStudyTaskRequest): Promise<StudyTaskResponse> {
    const { data } = await api.post<StudyTaskResponse>('/study-tasks', payload)
    return data
  },

  /** GET /study-tasks — filtered, paginated, whitelisted sorting. */
  async getAll(query: StudyTaskQuery = {}): Promise<PageResponse<StudyTaskResponse>> {
    // Drop undefined filters so they are never serialised into the query string.
    const params: Record<string, string | number | undefined> = {
      status: query.status,
      priority: query.priority,
      dueFrom: query.dueFrom,
      dueTo: query.dueTo,
      sort: query.sort,
      page: query.page ?? 0,
      size: query.size ?? 20,
    }
    Object.keys(params).forEach((key) => {
      if (params[key] === undefined) delete params[key]
    })

    const { data } = await api.get<PageResponse<StudyTaskResponse>>(
      '/study-tasks',
      { params },
    )
    return data
  },

  /** GET /study-tasks/upcoming — future due date, not completed/cancelled. */
  async getUpcoming(
    page = 0,
    size = 20,
  ): Promise<PageResponse<StudyTaskResponse>> {
    const { data } = await api.get<PageResponse<StudyTaskResponse>>(
      '/study-tasks/upcoming',
      { params: { page, size } },
    )
    return data
  },

  /** GET /study-tasks/{id} — owning student only. */
  async getById(id: string): Promise<StudyTaskResponse> {
    const { data } = await api.get<StudyTaskResponse>(`/study-tasks/${id}`)
    return data
  },

  /** PUT /study-tasks/{id} — partial update; never touches linked assignments. */
  async update(
    id: string,
    payload: UpdateStudyTaskRequest,
  ): Promise<StudyTaskResponse> {
    const { data } = await api.put<StudyTaskResponse>(
      `/study-tasks/${id}`,
      payload,
    )
    return data
  },

  /**
   * PUT /study-tasks/{id}/status — the backend validates the transition
   * matrix; an illegal move answers 422 (see `STUDY_TASK_TRANSITIONS`).
   */
  async updateStatus(
    id: string,
    payload: UpdateStudyTaskStatusRequest,
  ): Promise<StudyTaskResponse> {
    const { data } = await api.put<StudyTaskResponse>(
      `/study-tasks/${id}/status`,
      payload,
    )
    return data
  },

  /** DELETE /study-tasks/{id} — owning student only. */
  async remove(id: string): Promise<void> {
    await api.delete(`/study-tasks/${id}`)
  },
}
