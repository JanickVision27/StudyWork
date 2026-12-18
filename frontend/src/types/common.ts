/**
 * Shared API shapes — see `docs/api-integration.md` §3 and §5.
 *
 * Every backend response is wrapped in `ApiResponse<T>` (success *and*
 * failure); paginated list endpoints put `PageResponse<T>` inside `data`.
 */

/** Envelope returned by EVERY endpoint (backend `ApiResponse`). */
export interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
  /** `field: message` entries on validation failures, otherwise null. */
  errors: string[] | null
}

/** Pagination envelope (backend `PageResponse`) returned as `data`. */
export interface PageResponse<T> {
  content: T[]
  /** 0-based page index. */
  page: number
  /** Page size actually applied (backend caps it at 100). */
  size: number
  totalElements: number
  totalPages: number
}

/** Query parameters shared by every paginated list endpoint. */
export interface PageParams {
  page?: number
  size?: number
}

/** Roles recognised by the backend (`com.studywork.enums.Role`). */
export type Role = 'STUDENT' | 'TEACHER' | 'ADMIN'

/** Administrator-controlled portal access state. */
export type AccountStatus = 'PENDING' | 'APPROVED' | 'REJECTED'
