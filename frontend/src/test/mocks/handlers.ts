import { http, HttpResponse } from 'msw'
import type { UserResponse } from '@/types/auth'
import type { StudyTaskResponse } from '@/types/studyTask'
import type { TeacherDashboardResponse } from '@/types/dashboard'

/**
 * Mirrors `SESSION_STORAGE_KEY` from `@/services/api`. The value is duplicated
 * on purpose — importing `services/api` here would evaluate its Axios
 * instances during setup, before the fetch adapter is installed (see
 * `src/test/axiosAdapter.ts`), and every request would fall back to XHR,
 * which MSW cannot intercept under jsdom.
 */
const SESSION_KEY = 'studywork.session'

/** Axios `baseURL` — every handler is registered against the real origin. */
export const BASE = 'http://localhost:8080/api/v1'

/** Successful `ApiResponse<T>` envelope. */
export const ok = (data: unknown, message = 'OK') =>
  HttpResponse.json({ success: true, message, data, errors: null })

/** Failure `ApiResponse<T>` envelope with an HTTP status. */
export const fail = (status: number, message: string, errors: string[] = []) =>
  HttpResponse.json({ success: false, message, data: null, errors }, { status })

export const student: UserResponse = {
  id: 'u-1',
  name: 'Asha Student',
  email: 'asha@example.com',
  role: 'STUDENT',
  accountStatus: 'APPROVED',
  emailVerified: true,
}

export const teacher: UserResponse = {
  id: 'u-2',
  name: 'Ravi Teacher',
  email: 'ravi@example.com',
  role: 'TEACHER',
  accountStatus: 'APPROVED',
  emailVerified: true,
}

export const admin: UserResponse = {
  id: 'admin-1',
  name: 'Platform Admin',
  email: 'admin@example.com',
  role: 'ADMIN',
  accountStatus: 'APPROVED',
  emailVerified: true,
}

export const assignment = {
  id: 'a-1',
  classroomId: 'c-1',
  teacherName: 'Ravi Teacher',
  title: 'Photosynthesis lab report',
  description: 'Write up the lab.',
  instructions: 'Follow the rubric.',
  totalMarks: 100,
  dueDate: '2030-06-01T23:59:00',
  status: 'PUBLISHED',
  attachments: null,
}

export const classroom = {
  id: 'c-1',
  teacherName: 'Ravi Teacher',
  subject: 'Biology',
  className: 'Biology 101',
  description: 'Intro biology',
  joinCode: 'BIOLOGY-ABC234',
  isActive: true,
  memberCount: 12,
  createdAt: '2030-01-01T10:00:00',
}

export const paged = <T,>(content: T[]) =>
  ok({ content, page: 0, size: 100, totalElements: content.length, totalPages: 1 })

/**
 * Default handler set. Tests override individual routes with
 * `server.use(...)`; anything not listed here fails the test run rather
 * than silently reaching the network.
 */
export const handlers = [
  http.get(`${BASE}/auth/me`, () => {
    const raw = window.localStorage.getItem(SESSION_KEY)
    if (!raw) return fail(401, 'Unauthorized')
    try {
      return ok((JSON.parse(raw) as { user: UserResponse }).user)
    } catch {
      return fail(401, 'Unauthorized')
    }
  }),

  http.get(`${BASE}/assignments`, () => paged([assignment])),

  http.get(`${BASE}/assignments/:id`, () => ok(assignment)),

  http.get(`${BASE}/assignments/classroom/:id`, () => paged([assignment])),

  http.get(`${BASE}/classrooms`, () => ok([classroom])),

  http.get(`${BASE}/classrooms/:id`, () => ok(classroom)),

  http.get(`${BASE}/classrooms/:id/members`, () => ok([])),

  http.post(`${BASE}/classrooms/join`, () => ok(classroom)),

  http.post(`${BASE}/classrooms`, () => ok(classroom, 'created')),

  http.put(`${BASE}/classrooms/:id`, () => ok(classroom)),

  http.delete(`${BASE}/classrooms/:id`, () => ok(classroom)),

  http.get(`${BASE}/study-tasks`, () => paged([task])),

  http.post(`${BASE}/study-tasks`, () =>
    ok({
      id: 't-1',
      title: 'Read chapter 4',
      priority: 'HIGH',
      status: 'TODO',
      estimatedHours: 2,
    }),
  ),

  http.put(`${BASE}/study-tasks/:id`, () =>
    ok({ id: 't-1', title: 'Read chapter 4', priority: 'HIGH', status: 'TODO', estimatedHours: 2 }),
  ),

  http.put(`${BASE}/study-tasks/:id/status`, () =>
    ok({ id: 't-1', title: 'Read chapter 4', priority: 'HIGH', status: 'COMPLETED', estimatedHours: 2 }),
  ),

  http.delete(`${BASE}/study-tasks/:id`, () => ok(null)),

  http.get(`${BASE}/submissions/my/assignment/:id`, () =>
    fail(404, 'Submission not found'),
  ),

  http.get(`${BASE}/submissions/assignment/:id`, () => ok([])),

  http.get(`${BASE}/submissions/:id`, () =>
    ok({
      id: 's-1',
      assignmentId: 'a-1',
      studentId: 'u-1',
      studentName: 'Asha Student',
      status: 'SUBMITTED',
      submittedAt: '2030-05-20T10:00:00',
      attempts: 1,
      latestAttempt: {
        id: 'att-1',
        attemptNumber: 1,
        textResponse: 'My answer',
        submittedAt: '2030-05-20T10:00:00',
      },
    }),
  ),

  http.get(`${BASE}/submissions/:id/attempts`, () => ok([])),

  http.get(`${BASE}/feedback/:id`, () => fail(404, 'Feedback not found')),

  http.get(`${BASE}/dashboard/teacher`, () => ok(teacherDashboard)),

  http.get(`${BASE}/dashboard/student`, () =>
    ok({
      enrolledClassrooms: 1,
      availablePublishedAssignments: 2,
      submittedAssignments: 1,
      pendingAssignments: 1,
      overdueAssignments: 0,
      upcomingDeadlines: [],
      recentGrades: [],
      recentFeedback: [],
      totalStudyTasks: 3,
      completedTasks: 1,
      pendingTasks: 2,
      taskCompletionPercentage: 33,
    }),
  ),

  http.get(`${BASE}/ai/study-plans`, () => ok([])),

  http.post(`${BASE}/auth/login`, () =>
    ok({ token: 'jwt-token', tokenType: 'Bearer', expiresIn: 3600, user: student }),
  ),

  http.post(`${BASE}/auth/admin/login`, () =>
    ok({ token: 'admin-jwt-token', tokenType: 'Bearer', expiresIn: 3600, user: admin }),
  ),

  http.post(`${BASE}/auth/register`, async ({ request }) => {
    const body = await request.json() as { email: string }
    return ok({
      message: 'Registration initiated. Verify your email, then wait for administrator approval.',
      email: body.email,
      requiresVerification: true,
      requiresApproval: true,
    })
  }),

  http.post(`${BASE}/auth/verify-otp`, async ({ request }) => {
    const body = await request.json() as { email: string }
    return ok({
      token: null,
      tokenType: null,
      expiresIn: 0,
      requiresApproval: true,
      user: { ...student, email: body.email, accountStatus: 'PENDING', emailVerified: true },
    })
  }),

  http.post(`${BASE}/auth/resend-otp`, () => ok('New OTP sent successfully.')),

  http.post(`${BASE}/auth/forgot-password`, () =>
    ok({ message: 'Password reset code sent to your email.' }),
  ),

  http.post(`${BASE}/auth/reset-password`, () =>
    ok({
      message:
        'Password has been successfully reset. Please log in with your new password.',
    }),
  ),

  http.get(`${BASE}/notifications`, () => ok([])),

  http.get(`${BASE}/notifications/unread-count`, () =>
    ok({ unreadCount: 0 }),
  ),

  http.patch(`${BASE}/notifications/read-all`, () => ok(null)),

  http.patch(`${BASE}/notifications/:id/read`, () => ok(null)),

  http.post(`${BASE}/ai/study-tasks/:id/guide`, () =>
    ok({
      taskId: 't-1',
      guide: '1. Open your notes from the last lecture.\n2. Rewrite the key ideas in your own words.',
    }),
  ),

  http.get(`${BASE}/study-plans/assignments`, () => ok([])),

  http.post(`${BASE}/study-plans/generate`, () =>
    ok({
      assignmentId: null,
      assignmentTitle: 'Operating Systems',
      startDate: '2030-05-01',
      endDate: '2030-05-07',
      availableHoursPerDay: 2,
      days: [
        {
          date: '2030-05-01',
          tasks: [
            {
              title: 'Read virtual-memory fundamentals',
              description:
                'Read the chapter on virtual memory and take concise notes on paging, segmentation and page replacement.',
              priority: 'HIGH',
              durationMinutes: 45,
              guideSteps: [
                '1. Read pages 120-141 of the textbook',
                '2. Take notes on paging and segmentation',
                '3. Summarise the key terms in your own words',
              ],
            },
          ],
        },
      ],
    }),
  ),

  http.post(`${BASE}/study-plans/chat-modify`, async ({ request }) => {
    const body = (await request.json()) as { currentDraft?: unknown }
    return ok({
      draft: body.currentDraft,
      assistantMessage: 'Done — I adjusted the plan exactly as you asked.',
    })
  }),

  http.post(`${BASE}/study-plans/approve`, () =>
    ok({
      id: 'sp-1',
      startDate: '2030-05-01',
      endDate: '2030-05-07',
      availableHoursPerDay: 2,
      status: 'APPROVED',
      items: [],
    }),
  ),
]

/** `StudyTaskResponse` — one row of `GET /study-tasks`. */
export const task: StudyTaskResponse = {
  id: 't-1',
  title: 'Finish chemistry lab report',
  description: 'Write up the titration results and attach the graph.',
  status: 'IN_PROGRESS',
  priority: 'HIGH',
  estimatedHours: 2,
  dueDate: '2026-12-20T18:00:00',
  assignmentTitle: 'Photosynthesis lab report',
  createdAt: '2026-12-01T10:00:00',
  updatedAt: '2026-12-01T10:00:00',
}

/** `TeacherDashboardResponse` — `GET /dashboard/teacher`. */
export const teacherDashboard: TeacherDashboardResponse = {
  totalClassrooms: 1,
  totalEnrolledStudents: 24,
  publishedAssignments: 4,
  draftAssignments: 1,
  totalSubmissions: 18,
  pendingSubmissions: 3,
  pendingGrading: 2,
  recentAssignments: [
    {
      id: 'a-1',
      title: 'Photosynthesis lab report',
      status: 'PUBLISHED',
      dueDate: '2030-06-01T23:59:00',
      classroomName: 'Biology 101',
    },
  ],
  upcomingDeadlines: [
    { assignmentTitle: 'Photosynthesis lab report', dueDate: '2030-06-01T23:59:00' },
  ],
  classroomProgress: [
    {
      classroomId: 'c-1',
      className: 'Biology 101',
      enrolledStudents: 24,
      totalSubmissions: 18,
      gradedSubmissions: 15,
    },
  ],
}
