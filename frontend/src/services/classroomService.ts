import { api } from './api'
import type {
  ClassMemberResponse,
  ClassroomResponse,
  CreateClassroomRequest,
  JoinClassroomRequest,
  UpdateClassroomRequest,
} from '@/types/classroom'

/**
 * Classroom service — `ClassroomController`
 * (see `docs/api-integration.md` §7.2).
 *
 * Role rules enforced by the backend:
 *  - create → TEACHER only; join → STUDENT only
 *  - list → students get enrolled rooms, teachers get owned rooms
 *  - update/delete/members → owner teacher only
 */
export const classroomService = {
  /** POST /classrooms (TEACHER). */
  async create(payload: CreateClassroomRequest): Promise<ClassroomResponse> {
    const { data } = await api.post<ClassroomResponse>('/classrooms', payload)
    return data
  },

  /** GET /classrooms — caller's rooms (enrolled or owned, per role). */
  async getAll(): Promise<ClassroomResponse[]> {
    const { data } = await api.get<ClassroomResponse[]>('/classrooms')
    return data
  },

  /** POST /classrooms/join (STUDENT) — unknown code → 404, duplicate → 409. */
  async join(payload: JoinClassroomRequest): Promise<ClassroomResponse> {
    const { data } = await api.post<ClassroomResponse>(
      '/classrooms/join',
      payload,
    )
    return data
  },

  /** GET /classrooms/{id} — owner or enrolled member. */
  async getById(id: string): Promise<ClassroomResponse> {
    const { data } = await api.get<ClassroomResponse>(`/classrooms/${id}`)
    return data
  },

  /** PUT /classrooms/{id} (owner TEACHER) — only provided fields change. */
  async update(
    id: string,
    payload: UpdateClassroomRequest,
  ): Promise<ClassroomResponse> {
    const { data } = await api.put<ClassroomResponse>(
      `/classrooms/${id}`,
      payload,
    )
    return data
  },

  /** DELETE /classrooms/{id} (owner) — deactivates when assignments exist. */
  async remove(id: string): Promise<ClassroomResponse> {
    const { data } = await api.delete<ClassroomResponse>(`/classrooms/${id}`)
    return data
  },

  /** GET /classrooms/{id}/members (owner TEACHER only). */
  async getMembers(id: string): Promise<ClassMemberResponse[]> {
    const { data } = await api.get<ClassMemberResponse[]>(
      `/classrooms/${id}/members`,
    )
    return data
  },

  /** DELETE /classrooms/{id}/members/{studentId} (owner TEACHER only). */
  async removeMember(id: string, studentId: string): Promise<void> {
    await api.delete(`/classrooms/${id}/members/${studentId}`)
  },
}
