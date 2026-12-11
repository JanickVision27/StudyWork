import { useMemo } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  BookOpen,
  FileCheck2,
  FileClock,
  PenLine,
  Users,
  School,
} from 'lucide-react'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import Badge from '@/components/common/Badge'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import StatCard from '@/components/cards/StatCard'
import { dashboardService } from '@/services/dashboardService'
import { formatDate, formatRelative } from '@/utils/dates'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { usePageCrumbs } from '@/context/LayoutContext'

/**
 * Teacher dashboard — `GET /dashboard/teacher` (TEACHER only, 403 otherwise).
 *
 * All figures come from the backend and are scoped to the classrooms the
 * caller owns. The chart plots enrolment vs. submission progress per class.
 */
export default function TeacherDashboard() {
  useDocumentTitle('Teacher dashboard')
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

  if (isLoading) {
    return (
      <div className="space-y-6">
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {Array.from({ length: 4 }, (_, index) => (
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

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Teacher dashboard
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Classrooms, assignments and grading workload across your classes.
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

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard
          label="Classrooms"
          value={data.totalClassrooms}
          icon={<School className="h-5 w-5" />}
          tone="indigo"
          hint={`${data.totalEnrolledStudents} students enrolled`}
        />
        <StatCard
          label="Assignments"
          value={`${data.publishedAssignments}/${data.publishedAssignments + data.draftAssignments}`}
          icon={<BookOpen className="h-5 w-5" />}
          tone="info"
          hint={`${data.draftAssignments} still in draft`}
        />
        <StatCard
          label="Submissions"
          value={data.totalSubmissions}
          icon={<FileCheck2 className="h-5 w-5" />}
          tone="success"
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

      {/* Classroom progress chart */}
      <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="text-base font-semibold text-slate-900">
            Classroom progress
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
                <Bar dataKey="students" name="Students" fill="#4f46e5" radius={[4, 4, 0, 0]} />
                <Bar dataKey="submissions" name="Submissions" fill="#0ea5e9" radius={[4, 4, 0, 0]} />
                <Bar dataKey="graded" name="Graded" fill="#16a34a" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        )}
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        {/* Recent assignments */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <h2 className="text-base font-semibold text-slate-900">
            Recent assignments
          </h2>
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

        {/* Upcoming deadlines */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <h2 className="text-base font-semibold text-slate-900">
            Upcoming deadlines
          </h2>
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
      </div>

      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Users className="h-4 w-4" aria-hidden="true" />
        {data.totalEnrolledStudents} students across {data.totalClassrooms}{' '}
        classroom{data.totalClassrooms === 1 ? '' : 's'}.
      </p>
    </div>
  )
}
