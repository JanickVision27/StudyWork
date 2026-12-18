import { useMemo, useRef, useState } from 'react'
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
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Modal from '@/components/common/Modal'
import Skeleton from '@/components/common/Skeleton'
import { useToast } from '@/components/common/Toast'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { getErrorMessage, getStatus } from '@/services/api'
import { adminService } from '@/services/adminService'
import type { AdminDecision, AdminUser } from '@/types/admin'
import type { AccountStatus } from '@/types/common'
import { formatDate } from '@/utils/dates'
import { cn } from '@/utils/cn'

type Filter = AccountStatus | 'ALL'

interface ReviewTarget {
  user: AdminUser
  decision: AdminDecision
}

interface ReviewVariables extends ReviewTarget {
  reason?: string
}

const FILTERS: Array<{ value: Filter; label: string }> = [
  { value: 'PENDING', label: 'Pending' },
  { value: 'APPROVED', label: 'Approved' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'ALL', label: 'All accounts' },
]

const REASON_MAX_LENGTH = 1000

export default function AdminDashboard() {
  useDocumentTitle('Administration')
  const toast = useToast()
  const queryClient = useQueryClient()
  const [filter, setFilter] = useState<Filter>('PENDING')
  const [search, setSearch] = useState('')
  const [reviewTarget, setReviewTarget] = useState<ReviewTarget | null>(null)
  const [reason, setReason] = useState('')
  const [reasonError, setReasonError] = useState<string | null>(null)
  const [reviewError, setReviewError] = useState<string | null>(null)
  // React state disables the button after render; this ref also closes the
  // same-event-loop double-click window before that render occurs.
  const submissionLock = useRef(false)

  const usersQuery = useQuery({
    queryKey: ['admin', 'users'],
    queryFn: () => adminService.getUsers(),
  })

  const reviewMutation = useMutation({
    mutationFn: ({ user, decision, reason: reviewReason }: ReviewVariables) =>
      adminService.reviewUser(user.id, decision, reviewReason),
    onSuccess: async (updated) => {
      setReviewTarget(null)
      setReason('')
      setReviewError(null)
      toast.success(
        updated.accountStatus === 'APPROVED'
          ? `${updated.name} can now log in`
          : `${updated.name}'s portal access was rejected`,
      )
      await queryClient.invalidateQueries({ queryKey: ['admin', 'users'] })
    },
    onError: async (error) => {
      if (getStatus(error) === 409) {
        setReviewTarget(null)
        setReason('')
        setReviewError(null)
        toast.error('This registration was already reviewed. Refreshing the account list.')
        await queryClient.invalidateQueries({ queryKey: ['admin', 'users'] })
        return
      }
      setReviewError(getErrorMessage(error))
    },
    onSettled: () => {
      submissionLock.current = false
    },
  })

  const users = useMemo(() => usersQuery.data ?? [], [usersQuery.data])
  const counts = useMemo(() => ({
    PENDING: users.filter((user) => user.accountStatus === 'PENDING').length,
    APPROVED: users.filter((user) => user.accountStatus === 'APPROVED').length,
    REJECTED: users.filter((user) => user.accountStatus === 'REJECTED').length,
    ALL: users.length,
  }), [users])
  const readyForReview = users.filter(
    (user) => user.accountStatus === 'PENDING' && user.emailVerified,
  ).length
  const awaitingVerification = users.filter(
    (user) => user.accountStatus === 'PENDING' && !user.emailVerified,
  ).length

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

  const openReview = (user: AdminUser, decision: AdminDecision) => {
    if (submissionLock.current || (decision === 'APPROVED' && !user.emailVerified)) return
    setReviewTarget({ user, decision })
    setReason('')
    setReasonError(null)
    setReviewError(null)
  }

  const closeReview = () => {
    if (submissionLock.current) return
    setReviewTarget(null)
    setReason('')
    setReasonError(null)
    setReviewError(null)
  }

  const confirmReview = () => {
    const target = reviewTarget
    if (!target || submissionLock.current) return

    const normalizedReason = reason.trim()
    if (target.decision === 'REJECTED' && !normalizedReason) {
      setReasonError('Rejection reason is required')
      return
    }
    if (target.decision === 'REJECTED' && reason.length > REASON_MAX_LENGTH) {
      setReasonError('Rejection reason must be at most 1000 characters')
      return
    }

    submissionLock.current = true
    setReasonError(null)
    setReviewError(null)
    reviewMutation.mutate({
      ...target,
      ...(target.decision === 'REJECTED' ? { reason: normalizedReason } : {}),
    })
  }

  const isRejecting = reviewTarget?.decision === 'REJECTED'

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
        <SummaryCard label="Ready for review" value={readyForReview} icon={<Clock3 className="h-5 w-5" />} tone="warning" />
        <SummaryCard label="Awaiting verification" value={awaitingVerification} icon={<Users className="h-5 w-5" />} tone="indigo" />
        <SummaryCard label="Approved accounts" value={counts.APPROVED} icon={<UserCheck className="h-5 w-5" />} tone="success" />
        <SummaryCard label="Rejected accounts" value={counts.REJECTED} icon={<X className="h-5 w-5" />} tone="danger" />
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
                {user.accountStatus === 'PENDING' ? (
                  <div className="flex shrink-0 flex-wrap gap-2">
                    <Button
                      size="sm"
                      leftIcon={<Check className="h-4 w-4" />}
                      disabled={!user.emailVerified || reviewMutation.isPending}
                      title={!user.emailVerified ? 'The user must verify their email first' : undefined}
                      onClick={() => openReview(user, 'APPROVED')}
                    >
                      Approve
                    </Button>
                    <Button
                      size="sm"
                      variant="ghost"
                      className="text-danger-600 hover:bg-danger-50"
                      leftIcon={<X className="h-4 w-4" />}
                      disabled={reviewMutation.isPending}
                      onClick={() => openReview(user, 'REJECTED')}
                    >
                      Reject
                    </Button>
                  </div>
                ) : null}
              </div>
              {!user.emailVerified && user.accountStatus === 'PENDING' ? (
                <p className="mt-3 rounded-lg bg-warning-50 px-3 py-2 text-xs text-warning-800">
                  Awaiting email verification; this account is not ready for approval. You can approve it after verification or reject it with a reason.
                </p>
              ) : null}
              {user.accountStatus === 'REJECTED' && user.rejectionReason ? (
                <div className="mt-3 rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm">
                  <p className="font-medium text-danger-900">Rejection reason</p>
                  <p className="mt-0.5 whitespace-pre-wrap break-words text-danger-800">{user.rejectionReason}</p>
                </div>
              ) : null}
            </li>
          ))}
        </ul>
      )}

      <Modal
        open={reviewTarget !== null}
        onClose={closeReview}
        title={isRejecting ? 'Reject portal access?' : 'Approve portal access?'}
        description={reviewTarget?.user.email}
        closeOnEsc={!reviewMutation.isPending}
        closeOnBackdrop={!reviewMutation.isPending}
        hideCloseButton={reviewMutation.isPending}
        footer={
          <>
            <Button variant="secondary" onClick={closeReview} disabled={reviewMutation.isPending}>
              Cancel
            </Button>
            <Button
              variant={isRejecting ? 'danger' : 'primary'}
              onClick={confirmReview}
              loading={reviewMutation.isPending}
            >
              {isRejecting ? 'Reject account' : 'Approve account'}
            </Button>
          </>
        }
      >
        {reviewTarget ? (
          <div className="space-y-4 text-sm leading-6 text-slate-600">
            <p>
              {isRejecting ? (
                <><strong className="text-slate-900">{reviewTarget.user.name}</strong> will not be able to log in. Any existing session token will also stop working.</>
              ) : (
                <><strong className="text-slate-900">{reviewTarget.user.name}</strong> will be able to log in and access their {reviewTarget.user.role.toLowerCase()} portal.</>
              )}
            </p>

            {isRejecting ? (
              <div>
                <label htmlFor="rejection-reason" className="block font-medium text-slate-700">
                  Rejection reason <span className="text-danger-500" aria-hidden="true">*</span>
                </label>
                <textarea
                  id="rejection-reason"
                  value={reason}
                  rows={4}
                  maxLength={REASON_MAX_LENGTH}
                  required
                  aria-invalid={reasonError ? true : undefined}
                  aria-describedby="rejection-reason-help"
                  disabled={reviewMutation.isPending}
                  onChange={(event) => {
                    setReason(event.target.value)
                    setReasonError(null)
                    setReviewError(null)
                  }}
                  placeholder="Explain what the applicant must correct or why access is denied"
                  className="mt-1.5 w-full resize-y rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100 disabled:bg-slate-50"
                />
                <div id="rejection-reason-help" className="mt-1 flex items-start justify-between gap-3 text-xs">
                  <span className={reasonError ? 'text-danger-600' : 'text-slate-500'} role={reasonError ? 'alert' : undefined}>
                    {reasonError ?? 'Required. The applicant sees this reason after entering valid credentials.'}
                  </span>
                  <span className="shrink-0 text-slate-400">{reason.length}/{REASON_MAX_LENGTH}</span>
                </div>
              </div>
            ) : (
              <p className="rounded-lg bg-success-50 px-3 py-2 text-success-800">
                The email address is verified. This records the approval and sends a decision notification.
              </p>
            )}

            {reviewError ? <ErrorMessage message={reviewError} /> : null}
          </div>
        ) : null}
      </Modal>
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
  tone: 'warning' | 'success' | 'indigo' | 'danger'
}) {
  const tones = {
    warning: 'bg-warning-50 text-warning-700',
    success: 'bg-success-50 text-success-700',
    indigo: 'bg-primary-50 text-primary-700',
    danger: 'bg-danger-50 text-danger-700',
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
