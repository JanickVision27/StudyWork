import { useQuery } from '@tanstack/react-query'
import {
  BookOpen,
  CalendarCheck,
  CalendarClock,
  ClipboardList,
  GraduationCap,
  ListTodo,
  Trophy,
} from 'lucide-react'
import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import StatCard from '@/components/cards/StatCard'
import { dashboardService } from '@/services/dashboardService'
import { formatRelative } from '@/utils/dates'
import useDocumentTitle from '@/hooks/useDocumentTitle'

/**
 * Student dashboard — `GET /dashboard/student` (STUDENT only, 403 otherwise).
 *
 * Every number comes from the backend (computed in PostgreSQL); nothing here
 * is hardcoded. Loading and failure states are both handled explicitly.
 */
export default function StudentDashboard() {
  useDocumentTitle('Student dashboard')
  const { data, isLoading, error, refetch, isFetching } = useQuery({
    queryKey: ['dashboard', 'student'],
    queryFn: () => dashboardService.getStudentDashboard(),
  })

  if (isLoading) {
    return (
      <div className="space-y-6">
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {Array.from({ length: 6 }, (_, index) => (
            <div
              key={index}
              className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
            >
              <Skeleton variant="title" width="55%" />
              <div className="mt-4">
                <Skeleton variant="title" width="35%" height="1.75rem" />
              </div>
            </div>
          ))}
        </div>
        <Skeleton variant="rect" height="14rem" />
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

  const taskChart = [
    { name: 'Completed', value: data.completedTasks, color: '#16a34a' },
    {
      name: 'Remaining',
      value: Math.max(data.totalStudyTasks - data.completedTasks, 0),
      color: '#e2e8f0',
    },
  ]
  const hasTasks = data.totalStudyTasks > 0

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Student dashboard
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Your classrooms, assignments and study progress at a glance.
          </p>
        </div>
        <button
          type="button"
          onClick={() => void refetch()}
          disabled={isFetching}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-700 shadow-sm hover:bg-slate-50 disabled:opacity-60"
        >
          {isFetching ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        <StatCard
          label="Enrolled classrooms"
          value={data.enrolledClassrooms}
          icon={<GraduationCap className="h-5 w-5" />}
          tone="indigo"
        />
        <StatCard
          label="Published assignments"
          value={data.availablePublishedAssignments}
          icon={<BookOpen className="h-5 w-5" />}
          tone="info"
        />
        <StatCard
          label="Submitted"
          value={data.submittedAssignments}
          icon={<ClipboardList className="h-5 w-5" />}
          tone="success"
        />
        <StatCard
          label="Pending"
          value={data.pendingAssignments}
          icon={<CalendarCheck className="h-5 w-5" />}
          tone="warning"
        />
        <StatCard
          label="Overdue"
          value={data.overdueAssignments}
          icon={<CalendarClock className="h-5 w-5" />}
          tone="danger"
          hint={
            data.overdueAssignments > 0
              ? 'Past due with no submission'
              : 'Nothing overdue — nice'
          }
        />
        <StatCard
          label="Study tasks"
          value={`${data.completedTasks}/${data.totalStudyTasks}`}
          icon={<ListTodo className="h-5 w-5" />}
          tone="indigo"
          hint={`${Math.round(data.taskCompletionPercentage)}% complete`}
        />
      </div>

      <div className="grid gap-4 lg:grid-cols-3">
        {/* Task completion */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <h2 className="text-base font-semibold text-slate-900">
            Task completion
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
              <p className="text-center text-sm text-slate-500">
                <span className="font-semibold text-slate-900">
                  {Math.round(data.taskCompletionPercentage)}
                </span>
                % of {data.totalStudyTasks} tasks done
              </p>
            </>
          ) : (
            <EmptyState
              size="sm"
              title="No study tasks yet"
              description="Create a task and it will show up here."
              className="mt-4"
            />
          )}
        </div>

        {/* Upcoming deadlines */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <h2 className="text-base font-semibold text-slate-900">
            Upcoming deadlines
          </h2>
          <div className="mt-4 space-y-3">
            {data.upcomingDeadlines.length === 0 ? (
              <p className="text-sm text-slate-500">
                Nothing due in the near future.
              </p>
            ) : (
              data.upcomingDeadlines.map((deadline) => (
                <div
                  key={`${deadline.assignmentTitle}-${deadline.dueDate}`}
                  className="flex items-start justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
                >
                  <span className="min-w-0 truncate text-sm font-medium text-slate-800">
                    {deadline.assignmentTitle}
                  </span>
                  <span className="shrink-0 text-xs text-slate-500">
                    {formatRelative(deadline.dueDate)}
                  </span>
                </div>
              ))
            )}
          </div>
        </div>

        {/* Recent grades */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <h2 className="text-base font-semibold text-slate-900">
            Recent grades
          </h2>
          <div className="mt-4 space-y-3">
            {data.recentGrades.length === 0 ? (
              <p className="text-sm text-slate-500">No grades yet.</p>
            ) : (
              data.recentGrades.map((grade) => (
                <div
                  key={`${grade.assignmentTitle}-${grade.marksAwarded}`}
                  className="flex items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
                >
                  <span className="min-w-0 truncate text-sm font-medium text-slate-800">
                    {grade.assignmentTitle}
                  </span>
                  <span className="flex shrink-0 items-center gap-1 text-sm font-semibold text-success-700">
                    <Trophy className="h-3.5 w-3.5" aria-hidden="true" />
                    {grade.marksAwarded}
                  </span>
                </div>
              ))
            )}
          </div>
        </div>
      </div>

      {/* Recent feedback */}
      <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
        <h2 className="text-base font-semibold text-slate-900">
          Recent feedback
        </h2>
        <div className="mt-4 space-y-3">
          {data.recentFeedback.length === 0 ? (
            <p className="text-sm text-slate-500">
              No feedback yet — it appears here once your teacher grades your
              work.
            </p>
          ) : (
            data.recentFeedback.map((feedback, index) => (
              <div
                key={`${feedback.assignmentTitle}-${index}`}
                className="rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
              >
                <p className="text-sm font-medium text-slate-800">
                  {feedback.assignmentTitle}
                </p>
                {feedback.comments ? (
                  <p className="mt-1 text-sm leading-6 text-slate-500">
                    {feedback.comments}
                  </p>
                ) : (
                  <p className="mt-1 text-sm italic text-slate-400">
                    No written comments
                  </p>
                )}
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  )
}
