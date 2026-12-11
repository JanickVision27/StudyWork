import { api } from './api'
import type {
  AssignmentResponse,
  AssignmentSummaryResponse,
  CreateAssignmentRequest,
  UpdateAssignmentRequest,
} from '@/types/assignment'
import type { PageResponse } from '@/types/common'

/**
 * Assignment service — `AssignmentController`
 * (see `docs/api-integration.md` §7.3).
 *
 * Visibility: students only ever see PUBLISHED assignments of classrooms
 * they are enrolled in (drafts answer 404 on detail). Create/update/publish/
 * archive/delete are owner-teacher only.
 */
export const assignmentService = {
  /** POST /assignments/classroom/{classroomId} (owner TEACHER) → starts DRAFT. */
  async create(
    classroomId: string,
    payload: CreateAssignmentRequest,
  ): Promise<AssignmentResponse> {
    const { data } = await api.post<AssignmentResponse>(
      `/assignments/classroom/${classroomId}`,
      payload,
    )
    return data
  },

  /** GET /assignments — paginated; scope depends on the caller's role. */
  async getAll(page = 0, size = 20): Promise<PageResponse<AssignmentSummaryResponse>> {
    const { data } = await api.get<PageResponse<AssignmentSummaryResponse>>(
      '/assignments',
      { params: { page, size } },
    )
    return data
  },

  /** GET /assignments/classroom/{classroomId} — paginated, drafts hidden from students. */
  async getByClassroom(
    classroomId: string,
    page = 0,
    size = 20,
  ): Promise<PageResponse<AssignmentSummaryResponse>> {
    const { data } = await api.get<PageResponse<AssignmentSummaryResponse>>(
      `/assignments/classroom/${classroomId}`,
      { params: { page, size } },
    )
    return data
  },

  /** GET /assignments/{id} — full detail (instructions, attachments, …). */
  async getById(id: string): Promise<AssignmentResponse> {
    const { data } = await api.get<AssignmentResponse>(`/assignments/${id}`)
    return data
  },

  /** PUT /assignments/{id} (owner) — partial update. */
  async update(
    id: string,
    payload: UpdateAssignmentRequest,
  ): Promise<AssignmentResponse> {
    const { data } = await api.put<AssignmentResponse>(
      `/assignments/${id}`,
      payload,
    )
    return data
  },

  /** POST /assignments/{id}/publish (owner) — DRAFT → PUBLISHED. */
  async publish(id: string): Promise<AssignmentResponse> {
    const { data } = await api.post<AssignmentResponse>(
      `/assignments/${id}/publish`,
    )
    return data
  },

  /** POST /assignments/{id}/archive (owner) — stops accepting submissions. */
  async archive(id: string): Promise<AssignmentResponse> {
    const { data } = await api.post<AssignmentResponse>(
      `/assignments/${id}/archive`,
    )
    return data
  },

  /** DELETE /assignments/{id} (owner) — archives instead when submissions exist. */
  async remove(id: string): Promise<AssignmentResponse> {
    const { data } = await api.delete<AssignmentResponse>(`/assignments/${id}`)
    return data
  },
}
