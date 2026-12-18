/**
 * Classroom types — `ClassroomController`
 * (see `docs/api-integration.md` §7.2).
 */

/** `com.studywork.enums.ClassMemberStatus` */
export type ClassMemberStatus = 'ACTIVE' | 'INACTIVE' | 'REMOVED'

/** GET /classrooms/{id} (backend `ClassroomResponse`). */
export interface ClassroomResponse {
  id: string
  teacherName: string
  subject?: string | null
  className: string
  description?: string | null
  /** Subject-prefixed server-generated code; legacy codes remain possible. */
  joinCode: string
  isActive: boolean
  memberCount: number
  createdAt?: string
}

/** POST /classrooms (backend `CreateClassroomRequest`). */
export interface CreateClassroomRequest {
  subject: string
  className: string
  description?: string
}

/** PUT /classrooms/{id} (backend `UpdateClassroomRequest`) — all optional. */
export interface UpdateClassroomRequest {
  subject?: string
  className?: string
  description?: string
  isActive?: boolean
}

/** POST /classrooms/join (backend `JoinClassroomRequest`). */
export interface JoinClassroomRequest {
  /** 6–40 characters; the backend upper-cases it before lookup. */
  joinCode: string
}

/** GET /classrooms/{id}/members (backend `ClassMemberResponse`). */
export interface ClassMemberResponse {
  studentId: string
  fullName: string
  email: string
  joinedAt?: string
  status: ClassMemberStatus
}
