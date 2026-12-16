import { useMemo } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  ArrowRight,
  BookOpen,
  CalendarClock,
  FileCheck2,
  FileClock,
  PenLine,
  School,
  Trophy,
  Users,
} from 'lucide-react'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import StatCard from '@/components/cards/StatCard'
import { useAuth } from '@/context/AuthContext'
import { usePageCrumbs } from '@/context/LayoutContext'
import { needsGrade, useGradingQueue } from '@/hooks/useGradingQueue'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { dashboardService } from '@/services/dashboardService'
import { formatDate, formatRelative } from '@/utils/dates'

const GRADED_COLOR = '#16a34a'
const PENDING_COLOR = '#f59e0b'

/**
 * Teacher dashboard — `GET /dashboard/teacher` (TEACHER only, 403 otherwise).
 *
 * Every figure comes from the backend and is scoped to the classrooms the
 * caller owns. The two charts are:
 *   - submissions per classroom (grouped bar: students / submissions / graded)
 *   - grading progress (donut: graded vs. still-to-grade)
 *
 * The pending-grading queue is assembled by `useGradingQueue` because the
 * backend exposes no pending-submissions list (see `docs/api-integration.md` §7.4);
 * it only runs when the dashboard reports `pendingGrading > 0`.
 */
export default function TeacherDashboard() {
  useDocumentTitle('Teacher dashboard')
  const { user } = useAuth()
  const navigate = useNavigate()
  usePageCrumbs(
    useMemo(
      () => [
        { label: 'Dashboard', to: '/teacher' },
        { label: 'Overview' },
      ],
      [],
    ),
  )

  const { data, isLoading, error, refetch, isFetching } = useQuery({
    queryKey: ['dashboard', 'teacher'],
    queryFn: () => dashboardService.getTeacherDashboard(),
  })

  const queue = useGradingQueue({ enabled: (data?.pendingGrading ?? 0) > 0 })

  if (isLoading) {
    return (
      <div className="space-y-6">
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {Array.from({ length: 6 }, (_, index) => (
            <div
              key={index}
              className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
            >
              <Skeleton variant="title" width="60%" />
              <div className="mt-4">
                <Skeleton variant="title" width="40%" height="1.75rem" />
              </div>
            </div>
          ))}
        </div>
        <Skeleton variant="rect" height="16rem" />
      </div>
    )
  }

  if (error || !data) {
    return (
      <ErrorMessage
        size="lg"
        title="Could not load your dashboard"
        message={
          error instanceof Error
            ? error.message
            : 'The server did not return any data.'
        }
        onRetry={() => void refetch()}
      />
    )
  }

  const progressData = data.classroomProgress.map((classroom) => ({
    name: classroom.className,
    students: classroom.enrolledStudents,
    submissions: classroom.totalSubmissions,
    graded: classroom.gradedSubmissions,
  }))

  const gradedTotal = data.classroomProgress.reduce(
    (sum, classroom) => sum + classroom.gradedSubmissions,
    0,
  )
  const pendingTotal = Math.max(data.totalSubmissions - gradedTotal, 0)
  const pieData = [
    { name: 'Graded', value: gradedTotal },
    { name: 'To grade', value: pendingTotal },
  ].filter((slice) => slice.value > 0)

  const queueRows = (queue.data ?? [])
    .filter((row) => needsGrade(row.status))
    .slice(0, 5)

  const hour = new Date().getHours()
  const greeting =
    hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening'

  return (
    <div className="space-y-6">
      {/* ---------- Welcome ---------- */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            {greeting}, {user?.name ?? 'teacher'}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Classrooms, assignments and grading workload across your classes.
          </p>
        </div>
        <Button
          variant="secondary"
          onClick={() => void refetch()}
          loading={isFetching}
        >
          {isFetching ? 'Refreshing…' : 'Refresh'}
        </Button>
      </div>

      {/* ---------- Statistics ---------- */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        <StatCard
          label="Total classrooms"
          value={data.totalClassrooms}
          icon={<School className="h-5 w-5" />}
          tone="indigo"
          hint="You own these"
        />
        <StatCard
          label="Total students"
          value={data.totalEnrolledStudents}
          icon={<Users className="h-5 w-5" />}
          tone="info"
          hint="Enrolled across your classes"
        />
        <StatCard
          label="Published assignments"
          value={data.publishedAssignments}
          icon={<BookOpen className="h-5 w-5" />}
          tone="success"
          hint="Visible to students"
        />
        <StatCard
          label="Draft assignments"
          value={data.draftAssignments}
          icon={<FileClock className="h-5 w-5" />}
          tone={data.draftAssignments > 0 ? 'warning' : 'success'}
          hint={
            data.draftAssignments > 0 ? 'Not visible to students yet' : 'No drafts waiting'
          }
        />
        <StatCard
          label="Total submissions"
          value={data.totalSubmissions}
          icon={<FileCheck2 className="h-5 w-5" />}
          tone="info"
          hint={`${data.pendingSubmissions} awaiting review`}
        />
        <StatCard
          label="Pending grading"
          value={data.pendingGrading}
          icon={<PenLine className="h-5 w-5" />}
          tone={data.pendingGrading > 0 ? 'warning' : 'success'}
          hint={data.pendingGrading > 0 ? 'Needs your attention' : 'All caught up'}
        />
      </div>

      {/* ---------- Pending grading queue ---------- */}
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="text-base font-semibold text-slate-900">
            Pending grading queue
          </h2>
          <Link
            to="/teacher/grading"
            className="flex items-center gap-1 text-sm font-medium text-primary-600 hover:underline"
          >
            Open grading
            <ArrowRight className="h-4 w-4" aria-hidden="true" />
          </Link>
        </div>

        {data.pendingGrading === 0 ? (
          <p className="mt-4 flex items-center gap-2 text-sm text-slate-500">
            <Trophy className="h-4 w-4 text-success-500" aria-hidden="true" />
            Nothing is waiting for a grade — you are all caught up.
          </p>
        ) : queue.isLoading ? (
          <div className="mt-4 space-y-2" aria-busy="true">
            <Skeleton variant="text" lines={3} />
          </div>
        ) : queue.error ? (
          <ErrorMessage
            size="sm"
            className="mt-4"
            title="Could not load the queue"
            message={
              queue.error instanceof Error ? queue.error.message : 'Unknown error'
            }
            onRetry={() => void queue.refetch()}
          />
        ) : queueRows.length === 0 ? (
          <p className="mt-4 text-sm text-slate-500">
            The dashboard reports pending work but the queue came back empty —
            refresh to try again.
          </p>
        ) : (
          <ul className="mt-4 space-y-2">
            {queueRows.map((row) => (
              <li key={row.submissionId}>
                <button
                  type="button"
                  onClick={() =>
                    navigate(`/teacher/grading/${row.submissionId}`)
                  }
                  className="flex w-full items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5 text-left transition hover:border-primary-200 hover:bg-primary-50"
                >
                  <span className="min-w-0">
                    <span className="block truncate text-sm font-medium text-slate-800">
                      {row.studentName}
                    </span>
                    <span className="block truncate text-xs text-slate-500">
                      {row.assignmentTitle} · {row.classroomName}
                    </span>
                  </span>
                  <span className="flex shrink-0 items-center gap-2">
                    <span className="text-xs text-slate-400">
                      {row.submittedAt ? formatRelative(row.submittedAt) : ''}
                    </span>
                    <ArrowRight
                      className="h-4 w-4 text-slate-400"
                      aria-hidden="true"
                    />
                  </span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </section>

      {/* ---------- Charts ---------- */}
      <div className="grid gap-4 lg:grid-cols-3">
        {/* Submissions per classroom */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card lg:col-span-2">
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <h2 className="text-base font-semibold text-slate-900">
              Submissions per classroom
            </h2>
            <p className="text-xs text-slate-500">
              Enrolment vs. submissions vs. graded work
            </p>
          </div>

          {progressData.length === 0 ? (
            <EmptyState
              size="sm"
              className="mt-4"
              title="No classrooms yet"
              description="Create a classroom to start seeing progress here."
              action={
                <Button size="sm" onClick={() => navigate('/teacher/classrooms')}>
                  Create classroom
                </Button>
              }
            />
          ) : (
            <div className="mt-4 h-72">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={progressData} barGap={4}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} />
                  <XAxis
                    dataKey="name"
                    tick={{ fontSize: 12 }}
                    tickLine={false}
                    axisLine={false}
                  />
                  <YAxis allowDecimals={false} tick={{ fontSize: 12 }} width={32} />
                  <Tooltip />
                  <Legend />
                  <Bar
                    dataKey="students"
                    name="Students"
                    fill="#4f46e5"
                    radius={[4, 4, 0, 0]}
                  />
                  <Bar
                    dataKey="submissions"
                    name="Submissions"
                    fill="#0ea5e9"
                    radius={[4, 4, 0, 0]}
                  />
                  <Bar
                    dataKey="graded"
                    name="Graded"
                    fill={GRADED_COLOR}
                    radius={[4, 4, 0, 0]}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        {/* Grading progress donut */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <h2 className="text-base font-semibold text-slate-900">
            Grading progress
          </h2>

          {data.totalSubmissions === 0 ? (
            <EmptyState
              size="sm"
              className="mt-4"
              title="No submissions yet"
              description="The donut fills in once students start submitting."
              action={
                <Button
                  size="sm"
                  variant="secondary"
                  onClick={() => void refetch()}
                >
                  Refresh
                </Button>
              }
            />
          ) : (
            <>
              <div className="mt-4 h-52">
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie
                      data={pieData}
                      dataKey="value"
                      nameKey="name"
                      innerRadius="60%"
                      outerRadius="90%"
                      paddingAngle={2}
                    >
                      {pieData.map((slice) => (
                        <Cell
                          key={slice.name}
                          fill={
                            slice.name === 'Graded' ? GRADED_COLOR : PENDING_COLOR
                          }
                        />
                      ))}
                    </Pie>
                    <Tooltip />
                    <Legend />
                  </PieChart>
                </ResponsiveContainer>
              </div>
              <p className="mt-2 text-center text-sm text-slate-500">
                {gradedTotal} graded · {pendingTotal} to grade
              </p>
            </>
          )}
        </div>
      </div>

      {/* ---------- Lists ---------- */}
      <div className="grid gap-4 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <div className="flex items-baseline justify-between gap-2">
            <h2 className="text-base font-semibold text-slate-900">
              Recent assignments
            </h2>
            <Link
              to="/teacher/classrooms"
              className="text-sm font-medium text-primary-600 hover:underline"
            >
              Manage in classrooms
            </Link>
          </div>
          <div className="mt-4 space-y-3">
            {data.recentAssignments.length === 0 ? (
              <p className="text-sm text-slate-500">
                No assignments created yet.
              </p>
            ) : (
              data.recentAssignments.map((assignment) => (
                <div
                  key={assignment.id}
                  className="flex items-start justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-slate-800">
                      {assignment.title}
                    </p>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {assignment.classroomName ?? 'Classroom'} · due{' '}
                      {formatDate(assignment.dueDate)}
                    </p>
                  </div>
                  <Badge status={assignment.status} dot />
                </div>
              ))
            )}
          </div>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <div className="flex items-baseline justify-between gap-2">
            <h2 className="text-base font-semibold text-slate-900">
              Upcoming deadlines
            </h2>
            <Link
              to="/teacher/classrooms"
              className="text-sm font-medium text-primary-600 hover:underline"
            >
              My classrooms
            </Link>
          </div>
          <div className="mt-4 space-y-3">
            {data.upcomingDeadlines.length === 0 ? (
              <p className="flex items-center gap-2 text-sm text-slate-500">
                <FileClock className="h-4 w-4" aria-hidden="true" />
                No deadlines scheduled.
              </p>
            ) : (
              data.upcomingDeadlines.map((deadline) => (
                <div
                  key={`${deadline.assignmentTitle}-${deadline.dueDate}`}
                  className="flex items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
                >
                  <span className="flex min-w-0 items-center gap-2">
                    <CalendarClock
                      className="h-4 w-4 shrink-0 text-slate-400"
                      aria-hidden="true"
                    />
                    <span className="truncate text-sm font-medium text-slate-800">
                      {deadline.assignmentTitle}
                    </span>
                  </span>
                  <span className="shrink-0 text-xs text-slate-500">
                    {formatRelative(deadline.dueDate)}
                  </span>
                </div>
              ))
            )}
          </div>
        </div>
      </div>

      {/* ---------- Classroom activity ---------- */}
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="text-base font-semibold text-slate-900">
            Classroom activity
          </h2>
          <Link
            to="/teacher/classrooms"
            className="text-sm font-medium text-primary-600 hover:underline"
          >
            Manage classrooms
          </Link>
        </div>

        {data.classroomProgress.length === 0 ? (
          <EmptyState
            size="sm"
            className="mt-4"
            title="No classrooms yet"
            description="Create a classroom to start tracking activity."
            action={
              <Button size="sm" onClick={() => navigate('/teacher/classrooms')}>
                Create classroom
              </Button>
            }
          />
        ) : (
          <ul className="mt-4 space-y-3">
            {data.classroomProgress.map((classroom) => {
              const pct =
                classroom.totalSubmissions === 0
                  ? 0
                  : Math.round(
                      (classroom.gradedSubmissions / classroom.totalSubmissions) *
                        100,
                    )
              return (
                <li
                  key={classroom.classroomId}
                  className="rounded-lg border border-slate-100 bg-slate-50 px-3 py-3"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="text-sm font-medium text-slate-800">
                      {classroom.className}
                    </span>
                    <span className="text-xs text-slate-500">
                      {classroom.enrolledStudents} students ·{' '}
                      {classroom.totalSubmissions} submissions ·{' '}
                      {classroom.gradedSubmissions} graded
                    </span>
                  </div>
                  <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-slate-200">
                    <div
                      className="h-full rounded-full bg-success-500"
                      style={{ width: `${pct}%` }}
                    />
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </section>
    </div>
  )
}
