import { ArrowLeft, Clock3, Mail, ShieldCheck, XCircle } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import Button from '@/components/common/Button'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import type { ApprovalNavigationState } from '@/utils/approval'

/** Public explanation shown instead of creating a session for an unapproved account. */
export default function ApprovalPending() {
  const location = useLocation()
  const state = (location.state ?? {}) as Partial<ApprovalNavigationState>
  const queryStatus = new URLSearchParams(location.search).get('status')
  const status = state.status ?? (queryStatus === 'REJECTED' ? 'REJECTED' : 'PENDING')
  const isRejected = status === 'REJECTED'
  useDocumentTitle(isRejected ? 'Account not approved' : 'Approval pending')

  return (
    <main className="flex min-h-screen items-center justify-center bg-surface px-4 py-12">
      <section className="w-full max-w-lg rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-card">
        <span className={`mx-auto flex h-16 w-16 items-center justify-center rounded-full ${
          isRejected ? 'bg-danger-50 text-danger-600' : 'bg-warning-50 text-warning-700'
        }`}>
          {isRejected ? <XCircle className="h-8 w-8" /> : <Clock3 className="h-8 w-8" />}
        </span>
        <h1 className="mt-5 text-2xl font-bold tracking-tight text-slate-900">
          {isRejected ? 'Account not approved' : 'Waiting for admin approval'}
        </h1>
        <p className="mt-3 text-sm leading-6 text-slate-600">
          {isRejected
            ? 'An administrator has not approved this account for access to StudyWork.'
            : 'Your email is verified. An administrator still needs to review and approve your account before you can access the portal.'}
        </p>
        {state.email ? (
          <p className="mx-auto mt-5 flex max-w-full items-center justify-center gap-2 rounded-lg bg-slate-50 px-4 py-3 text-sm text-slate-700">
            <Mail className="h-4 w-4 shrink-0 text-slate-400" />
            <span className="truncate">{state.email}</span>
          </p>
        ) : null}

        {isRejected && state.rejectionReason ? (
          <div className="mt-5 rounded-xl border border-danger-200 bg-danger-50 p-4 text-left">
            <h2 className="text-sm font-semibold text-danger-900">Administrator’s reason</h2>
            <p className="mt-1 whitespace-pre-wrap break-words text-sm leading-6 text-danger-800">
              {state.rejectionReason}
            </p>
          </div>
        ) : null}

        <div className="mt-6 flex items-start gap-3 rounded-xl bg-primary-50 p-4 text-left text-sm leading-6 text-primary-900">
          <ShieldCheck className="mt-0.5 h-5 w-5 shrink-0 text-primary-600" />
          <p>
            {isRejected
              ? 'Contact your organization’s administrator if you believe this decision was made in error.'
              : 'You can return to this page by logging in again. Once approved, use your email and password to enter the portal.'}
          </p>
        </div>
        <Link to="/login" className="mt-7 inline-block">
          <Button leftIcon={<ArrowLeft className="h-4 w-4" />}>Back to log in</Button>
        </Link>
      </section>
    </main>
  )
}
