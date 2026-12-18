import { useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Check,
  Clock3,
  Search,
  ShieldCheck,
  UserCheck,
  Users,
  X,
} from 'lucide-react'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import ConfirmDialog from '@/components/common/ConfirmDialog'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Skeleton from '@/components/common/Skeleton'
import { useToast } from '@/components/common/Toast'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { getErrorMessage } from '@/services/api'
import { adminService } from '@/services/adminService'
import type { AdminDecision, AdminUser } from '@/types/admin'
import type { AccountStatus } from '@/types/common'
import { formatDate } from '@/utils/dates'
import { cn } from '@/utils/cn'

type Filter = AccountStatus | 'ALL'

const FILTERS: Array<{ value: Filter; label: string }> = [
  { value: 'PENDING', label: 'Pending' },
  { value: 'APPROVED', label: 'Approved' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'ALL', label: 'All accounts' },
]

export default function AdminDashboard() {
  useDocumentTitle('Administration')
  const toast = useToast()
  const queryClient = useQueryClient()
  const [filter, setFilter] = useState<Filter>('PENDING')
  const [search, setSearch] = useState('')
  const [rejectTarget, setRejectTarget] = useState<AdminUser | null>(null)

  const usersQuery = useQuery({
    queryKey: ['admin', 'users'],
    queryFn: () => adminService.getUsers(),
  })

  const reviewMutation = useMutation({
    mutationFn: ({ user, decision }: { user: AdminUser; decision: AdminDecision }) =>
      adminService.reviewUser(user.id, decision),
    onSuccess: async (updated) => {
      await queryClient.invalidateQueries({ queryKey: ['admin', 'users'] })
      toast.success(
        updated.accountStatus === 'APPROVED'
          ? `${updated.name} can now log in`
          : `${updated.name}'s portal access was rejected`,
      )
      setRejectTarget(null)
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const users = useMemo(() => usersQuery.data ?? [], [usersQuery.data])
  const counts = useMemo(() => ({
    PENDING: users.filter((user) => user.accountStatus === 'PENDING').length,
    APPROVED: users.filter((user) => user.accountStatus === 'APPROVED').length,
    REJECTED: users.filter((user) => user.accountStatus === 'REJECTED').length,
    ALL: users.length,
  }), [users])

  const visibleUsers = useMemo(() => {
    const needle = search.trim().toLowerCase()
    return users.filter((user) => {
      if (filter !== 'ALL' && user.accountStatus !== filter) return false
      if (!needle) return true
      return user.name.toLowerCase().includes(needle) ||
        user.email.toLowerCase().includes(needle) ||
        user.role.toLowerCase().includes(needle)
    })
  }, [users, filter, search])

  const review = (user: AdminUser, decision: AdminDecision) => {
    reviewMutation.mutate({ user, decision })
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <div className="flex items-center gap-2">
            <ShieldCheck className="h-7 w-7 text-primary-600" aria-hidden="true" />
            <h1 className="text-2xl font-bold tracking-tight text-slate-900">Administration</h1>
          </div>
          <p className="mt-1 max-w-2xl text-sm leading-6 text-slate-500">
            Review student and teacher registrations. Users can enter the portal only
            after their email is verified and you approve their account.
          </p>
        </div>
        <Badge status="ADMIN" dot>Global administrator</Badge>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <SummaryCard label="Pending review" value={counts.PENDING} icon={<Clock3 className="h-5 w-5" />} tone="warning" />
        <SummaryCard label="Approved accounts" value={counts.APPROVED} icon={<UserCheck className="h-5 w-5" />} tone="success" />
        <SummaryCard label="Students" value={users.filter((user) => user.role === 'STUDENT').length} icon={<Users className="h-5 w-5" />} tone="indigo" />
        <SummaryCard label="Teachers" value={users.filter((user) => user.role === 'TEACHER').length} icon={<Users className="h-5 w-5" />} tone="purple" />
      </div>

      <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-card sm:p-5">
        <div className="flex flex-col gap-4 xl:flex-row xl:items-center xl:justify-between">
          <div className="flex flex-wrap gap-2" aria-label="Filter accounts by status">
            {FILTERS.map((item) => (
              <button
                key={item.value}
                type="button"
                aria-pressed={filter === item.value}
                onClick={() => setFilter(item.value)}
                className={cn(
                  'rounded-full border px-3 py-1.5 text-xs font-semibold transition',
                  filter === item.value
                    ? 'border-primary-600 bg-primary-600 text-white'
                    : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50',
                )}
              >
                {item.label} ({counts[item.value]})
              </button>
            ))}
          </div>
          <div className="relative w-full xl:max-w-sm">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="search"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              aria-label="Search accounts"
              placeholder="Search name, email or role…"
              className="h-10 w-full rounded-lg border border-slate-200 bg-white pl-9 pr-3 text-sm focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100"
            />
          </div>
        </div>
      </section>

      {usersQuery.isLoading ? (
        <div className="space-y-3" aria-busy="true" aria-label="Loading accounts">
          {Array.from({ length: 4 }, (_, index) => <Skeleton key={index} variant="rect" height="7rem" />)}
        </div>
      ) : usersQuery.error ? (
        <ErrorMessage
          size="lg"
          title="Could not load accounts"
          message={getErrorMessage(usersQuery.error)}
          onRetry={() => void usersQuery.refetch()}
        />
      ) : visibleUsers.length === 0 ? (
        <EmptyState
          icon={<UserCheck className="h-6 w-6" />}
          title={search ? 'No accounts match your search' : `No ${filter.toLowerCase()} accounts`}
          description={search ? 'Try a different name, email or role.' : 'Accounts will appear here when they match this status.'}
        />
      ) : (
        <ul className="space-y-3">
          {visibleUsers.map((user) => (
            <li key={user.id} className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-5">
              <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="truncate text-base font-semibold text-slate-900">{user.name}</h2>
                    <Badge status={user.role} />
                    <Badge status={user.accountStatus} dot />
                  </div>
                  <p className="mt-1 truncate text-sm text-slate-600">{user.email}</p>
                  <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-500">
                    <span className={user.emailVerified ? 'text-success-700' : 'text-warning-700'}>
                      {user.emailVerified ? 'Email verified' : 'Email not verified'}
                    </span>
                    <span>Joined {user.createdAt ? formatDate(user.createdAt) : '—'}</span>
                  </div>
                </div>
                <div className="flex shrink-0 flex-wrap gap-2">
                  {user.accountStatus !== 'APPROVED' ? (
                    <Button
                      size="sm"
                      leftIcon={<Check className="h-4 w-4" />}
                      disabled={!user.emailVerified || reviewMutation.isPending}
                      title={!user.emailVerified ? 'The user must verify their email first' : undefined}
                      onClick={() => review(user, 'APPROVED')}
                    >
                      Approve
                    </Button>
                  ) : null}
                  {user.accountStatus !== 'REJECTED' ? (
                    <Button
                      size="sm"
                      variant="ghost"
                      className="text-danger-600 hover:bg-danger-50"
                      leftIcon={<X className="h-4 w-4" />}
                      disabled={reviewMutation.isPending}
                      onClick={() => setRejectTarget(user)}
                    >
                      Reject
                    </Button>
                  ) : null}
                </div>
              </div>
              {!user.emailVerified && user.accountStatus === 'PENDING' ? (
                <p className="mt-3 rounded-lg bg-warning-50 px-3 py-2 text-xs text-warning-800">
                  Waiting for this user to verify their email. You can approve the account after verification.
                </p>
              ) : null}
            </li>
          ))}
        </ul>
      )}

      <ConfirmDialog
        open={rejectTarget !== null}
        onClose={() => setRejectTarget(null)}
        onConfirm={() => rejectTarget && review(rejectTarget, 'REJECTED')}
        title="Reject portal access?"
        message={`${rejectTarget?.name ?? 'This user'} will not be able to log in. Any existing session token will also stop working. You can approve the account again later.`}
        confirmLabel="Reject account"
        destructive
        loading={reviewMutation.isPending}
      />
    </div>
  )
}

function SummaryCard({
  label,
  value,
  icon,
  tone,
}: {
  label: string
  value: number
  icon: ReactNode
  tone: 'warning' | 'success' | 'indigo' | 'purple'
}) {
  const tones = {
    warning: 'bg-warning-50 text-warning-700',
    success: 'bg-success-50 text-success-700',
    indigo: 'bg-primary-50 text-primary-700',
    purple: 'bg-violet-50 text-violet-700',
  }
  return (
    <div className="flex items-center gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <span className={cn('flex h-10 w-10 items-center justify-center rounded-xl', tones[tone])}>{icon}</span>
      <div>
        <p className="text-2xl font-bold text-slate-900">{value}</p>
        <p className="text-xs font-medium text-slate-500">{label}</p>
      </div>
    </div>
  )
}
