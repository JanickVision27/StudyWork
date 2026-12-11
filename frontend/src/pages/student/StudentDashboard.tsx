import { useMemo } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  BookOpen,
  CalendarCheck,
  CalendarClock,
  ClipboardList,
  GraduationCap,
  ListTodo,
  MessageSquare,
  Trophy,
} from 'lucide-react'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import Button from '@/components/common/Button'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import StatCard from '@/components/cards/StatCard'
import { useAuth } from '@/context/AuthContext'
import { usePageCrumbs } from '@/context/LayoutContext'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { dashboardService } from '@/services/dashboardService'
import {
  formatDateTime,
  formatDate,
  formatRelative,
  isPast,
} from '@/utils/dates'
import { cn } from '@/utils/cn'

/**
 * Student dashboard — `GET /dashboard/student` (STUDENT only, 403 otherwise).
 *
 * Every figure, list and chart value comes from the backend response; nothing
 * is faked. Sections:
 *
 *  1. greeting (name + local date)
 *  2. statistics row (StatCard × 5)
 *  3. upcoming deadlines with relative countdown
 *  4. recent feedback (marks + teacher comments)
 *  5. task-progress panel with completion %
 *  6. charts — task-completion pie and assignment-status bars
 *
 * States: skeleton while loading, `ErrorMessage` + retry on failure,
 * per-section empty states when the lists are empty.
 */
export default function StudentDashboard() {
  const { user } = useAuth()
  useDocumentTitle('Student dashboard')
  usePageCrumbs(
    useMemo(
      () => [
        { label: 'Dashboard', to: '/student' },
        { label: 'Overview' },
      ],
      [],
    ),
  )

  const { data, isLoading, error, refetch, isFetching } = useQuery({
    queryKey: ['dashboard', 'student'],
    queryFn: () => dashboardService.getStudentDashboard(),
  })

  if (isLoading) return <DashboardSkeleton />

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

  // --- greeting -----------------------------------------------------------
  const hour = new Date().getHours()
  const greeting =
    hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening'

  // --- task-completion pie (real counters) --------------------------------
  const taskChart = [
    { name: 'Completed', value: data.completedTasks, color: '#16a34a' },
    {
      name: 'In progress / to do',
      value: Math.max(data.totalStudyTasks - data.completedTasks, 0),
      color: '#e2e8f0',
    },
  ]
  const hasTasks = data.totalStudyTasks > 0

  // --- assignment-status bars (real counters) -----------------------------
  const assignmentChart = [
    { name: 'Pending', value: data.pendingAssignments, color: '#f59e0b' },
    { name: 'Submitted', value: data.submittedAssignments, color: '#4f46e5' },
    { name: 'Overdue', value: data.overdueAssignments, color: '#ef4444' },
  ]
  const hasAssignments =
    data.pendingAssignments +
      data.submittedAssignments +
      data.overdueAssignments >
    0

  const donePercent = Math.round(data.taskCompletionPercentage)

  return (
    <div className="space-y-6">
      {/* ---------- 1. Greeting ---------- */}
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            {greeting}, {user?.name?.split(' ')[0] ?? 'there'}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Here is what is going on with your classes today ·{' '}
            {formatDate(new Date().toISOString())}
          </p>
        </div>
        <Button
          variant="secondary"
          size="sm"
          loading={isFetching}
          onClick={() => void refetch()}
        >
          {isFetching ? 'Refreshing…' : 'Refresh'}
        </Button>
      </div>

      {/* ---------- 2. Statistics ---------- */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-5">
        <StatCard
          label="Enrolled classrooms"
          value={data.enrolledClassrooms}
          icon={<GraduationCap className="h-5 w-5" />}
          tone="indigo"
        />
        <StatCard
          label="Pending assignments"
          value={data.pendingAssignments}
          icon={<CalendarCheck className="h-5 w-5" />}
          tone="warning"
          hint={`${data.availablePublishedAssignments} published in total`}
        />
        <StatCard
          label="Submitted assignments"
          value={data.submittedAssignments}
          icon={<ClipboardList className="h-5 w-5" />}
          tone="success"
        />
        <StatCard
          label="Overdue assignments"
          value={data.overdueAssignments}
          icon={<CalendarClock className="h-5 w-5" />}
          tone="danger"
          hint={
            data.overdueAssignments > 0
              ? 'Past due with no submission'
              : 'Nothing overdue'
          }
        />
        <StatCard
          label="Completed study tasks"
          value={`${data.completedTasks}/${data.totalStudyTasks}`}
          icon={<ListTodo className="h-5 w-5" />}
          tone="indigo"
          hint={`${donePercent}% complete`}
        />
      </div>

      {/* ---------- 3 + 4. Deadlines & feedback ---------- */}
      <div className="grid gap-4 lg:grid-cols-2">
        <section
          aria-labelledby="deadlines-heading"
          className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
        >
          <h2
            id="deadlines-heading"
            className="text-base font-semibold text-slate-900"
          >
            Upcoming deadlines
          </h2>

          {data.upcomingDeadlines.length === 0 ? (
            <EmptyState
              size="sm"
              className="mt-4"
              icon={<CalendarClock className="h-6 w-6" />}
              title="No upcoming deadlines"
              description="Nothing is due in the near future."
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
            <ul className="mt-4 space-y-3">
              {data.upcomingDeadlines.map((deadline) => (
                <li
                  key={`${deadline.assignmentTitle}-${deadline.dueDate}`}
                  className="flex items-start justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-slate-800">
                      {deadline.assignmentTitle}
                    </p>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {formatDateTime(deadline.dueDate)}
                    </p>
                  </div>
                  <Countdown dueDate={deadline.dueDate} />
                </li>
              ))}
            </ul>
          )}
        </section>

        <section
          aria-labelledby="feedback-heading"
          className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
        >
          <h2
            id="feedback-heading"
            className="text-base font-semibold text-slate-900"
          >
            Recent feedback
          </h2>

          {data.recentFeedback.length === 0 && data.recentGrades.length === 0 ? (
            <EmptyState
              size="sm"
              className="mt-4"
              icon={<MessageSquare className="h-6 w-6" />}
              title="No feedback yet"
              description="Grades and teacher comments appear here once your work is marked."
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
            <ul className="mt-4 space-y-3">
              {data.recentGrades.map((grade, index) => {
                const comments = data.recentFeedback[index]?.comments
                return (
                  <li
                    key={`${grade.assignmentTitle}-${index}`}
                    className="rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
                  >
                    <div className="flex items-start justify-between gap-3">
                      <p className="min-w-0 truncate text-sm font-medium text-slate-800">
                        {grade.assignmentTitle}
                      </p>
                      <span className="flex shrink-0 items-center gap-1 text-sm font-semibold text-success-700">
                        <Trophy className="h-3.5 w-3.5" aria-hidden="true" />
                        {grade.marksAwarded}
                      </span>
                    </div>
                    {comments ? (
                      <p className="mt-1 text-sm leading-6 text-slate-500">
                        {comments}
                      </p>
                    ) : null}
                  </li>
                )
              })}
            </ul>
          )}
        </section>
      </div>

      {/* ---------- 5 + 6. Task progress & charts ---------- */}
      <div className="grid gap-4 lg:grid-cols-3">
        <section
          aria-labelledby="progress-heading"
          className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
        >
          <h2
            id="progress-heading"
            className="text-base font-semibold text-slate-900"
          >
            Task progress
          </h2>

          {hasTasks ? (
            <>
              <div className="mt-4 h-44">
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie
                      data={taskChart}
                      dataKey="value"
                      nameKey="name"
                      innerRadius={48}
                      outerRadius={72}
                      paddingAngle={2}
                      isAnimationActive={false}
                    >
                      {taskChart.map((entry) => (
                        <Cell key={entry.name} fill={entry.color} />
                      ))}
                    </Pie>
                    <Tooltip />
                  </PieChart>
                </ResponsiveContainer>
              </div>

              <div className="mt-2">
                <div className="flex items-baseline justify-between text-sm">
                  <span className="text-slate-500">Completion</span>
                  <span className="font-semibold text-slate-900">
                    {donePercent}%
                  </span>
                </div>
                <div
                  className="mt-2 h-2.5 w-full overflow-hidden rounded-full bg-slate-100"
                  role="progressbar"
                  aria-valuenow={donePercent}
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-label="Study task completion"
                >
                  <div
                    className="h-full rounded-full bg-primary-600 transition-all"
                    style={{ width: `${donePercent}%` }}
                  />
                </div>
                <p className="mt-2 text-xs text-slate-500">
                  {data.completedTasks} of {data.totalStudyTasks} tasks completed ·{' '}
                  {data.pendingTasks} still pending
                </p>
              </div>
            </>
          ) : (
            <EmptyState
              size="sm"
              className="mt-4"
              icon={<ListTodo className="h-6 w-6" />}
              title="No study tasks yet"
              description="Create a task and your progress will show up here."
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
          )}
        </section>

        <section
          aria-labelledby="assignment-chart-heading"
          className="rounded-xl border border-slate-200 bg-white p-5 shadow-card lg:col-span-2"
        >
          <h2
            id="assignment-chart-heading"
            className="text-base font-semibold text-slate-900"
          >
            Assignment status
          </h2>

          {hasAssignments ? (
            <>
              <div className="mt-4 h-56">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={assignmentChart} barSize={48}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} />
                    <XAxis
                      dataKey="name"
                      tick={{ fontSize: 12 }}
                      tickLine={false}
                      axisLine={false}
                    />
                    <YAxis
                      allowDecimals={false}
                      tick={{ fontSize: 12 }}
                      width={32}
                    />
                    <Tooltip cursor={{ fill: '#f1f5f9' }} />
                    <Bar dataKey="value" name="Assignments" radius={[6, 6, 0, 0]}>
                      {assignmentChart.map((entry) => (
                        <Cell key={entry.name} fill={entry.color} />
                      ))}
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
              </div>
              <div className="mt-3 flex flex-wrap gap-x-5 gap-y-2 text-sm text-slate-500">
                <LegendDot
                  color="#f59e0b"
                  label={`Pending · ${data.pendingAssignments}`}
                />
                <LegendDot
                  color="#4f46e5"
                  label={`Submitted · ${data.submittedAssignments}`}
                />
                <LegendDot
                  color="#ef4444"
                  label={`Overdue · ${data.overdueAssignments}`}
                />
              </div>
            </>
          ) : (
            <EmptyState
              size="sm"
              className="mt-4"
              icon={<BookOpen className="h-6 w-6" />}
              title="No assignments yet"
              description="Published assignments from your classrooms appear here."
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
          )}
        </section>
      </div>

      <p className="flex flex-wrap items-center gap-2 text-sm text-slate-500">
        <BookOpen className="h-4 w-4" aria-hidden="true" />
        {data.availablePublishedAssignments} published assignment
        {data.availablePublishedAssignments === 1 ? '' : 's'} available ·{' '}
        {data.enrolledClassrooms} enrolled classroom
        {data.enrolledClassrooms === 1 ? '' : 's'}
      </p>
    </div>
  )
}

/** Relative countdown chip used by the deadlines list. */
function Countdown({ dueDate }: { dueDate: string }) {
  const overdue = isPast(dueDate)
  return (
    <span
      className={cn(
        'shrink-0 whitespace-nowrap rounded-full px-2 py-0.5 text-xs font-medium',
        overdue
          ? 'bg-danger-50 text-danger-700'
          : 'bg-primary-50 text-primary-700',
      )}
      title={formatDateTime(dueDate)}
    >
      {overdue ? 'was due ' : 'in '}
      {formatRelative(dueDate)}
    </span>
  )
}

function LegendDot({ color, label }: { color: string; label: string }) {
  return (
    <span className="flex items-center gap-1.5">
      <span
        className="h-2.5 w-2.5 rounded-sm"
        style={{ backgroundColor: color }}
        aria-hidden="true"
      />
      {label}
    </span>
  )
}

/** Skeleton mirroring the loaded layout to avoid layout shift. */
function DashboardSkeleton() {
  return (
    <div className="space-y-6" aria-busy="true" aria-label="Loading dashboard">
      <div>
        <Skeleton variant="title" width="16rem" height="1.75rem" />
        <div className="mt-2">
          <Skeleton variant="text" width="22rem" />
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-5">
        {Array.from({ length: 5 }, (_, index) => (
          <div
            key={index}
            className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
          >
            <div className="flex items-start gap-4">
              <Skeleton variant="rect" width="2.75rem" height="2.75rem" />
              <div className="flex-1">
                <Skeleton variant="text" width="70%" />
                <div className="mt-3">
                  <Skeleton variant="title" width="40%" height="1.5rem" />
                </div>
              </div>
            </div>
          </div>
        ))}
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Skeleton variant="rect" height="14rem" />
        <Skeleton variant="rect" height="14rem" />
      </div>

      <div className="grid gap-4 lg:grid-cols-3">
        <Skeleton variant="rect" height="18rem" />
        <Skeleton variant="rect" height="18rem" className="lg:col-span-2" />
      </div>
    </div>
  )
}
