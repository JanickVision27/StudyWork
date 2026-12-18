import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ArrowLeft, GraduationCap, Mail } from 'lucide-react'
import Button from '@/components/common/Button'
import ErrorMessage from '@/components/common/ErrorMessage'
import { useToast } from '@/components/common/Toast'
import { useAuth } from '@/context/AuthContext'
import { roleHomePath } from '@/routes/RoleBasedRoute'
import { approvalNavigationState } from '@/utils/approval'
import useDocumentTitle from '@/hooks/useDocumentTitle'

export default function VerifyOtp() {
  useDocumentTitle('Verify your email')
  const location = useLocation()
  const navigate = useNavigate()
  const toast = useToast()
  const { verifyOtp } = useAuth()
  const state = location.state as { email?: string } | null
  const [email, setEmail] = useState(state?.email ?? new URLSearchParams(location.search).get('email') ?? '')
  const [otp, setOtp] = useState('')
  const [seconds, setSeconds] = useState(60)
  const [busy, setBusy] = useState(false)
  const [resending, setResending] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    if (seconds <= 0) return
    const timer = window.setTimeout(() => setSeconds((value) => value - 1), 1000)
    return () => window.clearTimeout(timer)
  }, [seconds])

  const submit = async (event: React.FormEvent) => {
    event.preventDefault()
    setError('')
    setBusy(true)
    try {
      const user = await verifyOtp(email.trim(), otp)
      const approval = approvalNavigationState(user)
      if (approval) {
        if (approval.status === 'REJECTED') {
          toast.error('Email verified, but this registration was not approved.')
        } else {
          toast.success('Email verified. Your account now needs an administrator decision.')
        }
        navigate('/approval-pending', { replace: true, state: approval })
        return
      }
      toast.success('Email verified. Welcome to StudyWork!')
      navigate(roleHomePath(user.role), { replace: true })
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Unable to verify code')
    } finally {
      setBusy(false)
    }
  }

  const resend = async () => {
    setError('')
    setResending(true)
    try {
      const { authService } = await import('@/services/authService')
      await authService.resendOtp(email.trim())
      setSeconds(60)
      toast.success('A new verification code has been sent.')
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Unable to resend code')
    } finally {
      setResending(false)
    }
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-surface px-4 py-12">
      <section className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-7 shadow-card">
        <div className="text-center">
          <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-primary-600 text-white"><GraduationCap className="h-6 w-6" /></span>
          <span className="mx-auto mt-5 flex h-12 w-12 items-center justify-center rounded-full bg-primary-50 text-primary-600"><Mail className="h-6 w-6" /></span>
          <h1 className="mt-4 text-2xl font-bold text-slate-900">Verify your email</h1>
          <p className="mt-2 text-sm text-slate-600">We sent a 6-digit verification code to your email.</p>
        </div>
        <form className="mt-6 space-y-4" onSubmit={submit}>
          {error ? <ErrorMessage message={error} /> : null}
          <label className="block text-sm font-medium text-slate-700">Email address
            <input type="email" required autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} className="mt-1.5 h-11 w-full rounded-lg border border-slate-300 px-3 focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100" />
          </label>
          <label className="block text-sm font-medium text-slate-700">6-digit code
            <input type="text" required inputMode="numeric" autoComplete="one-time-code" maxLength={6} pattern="[0-9]{6}" value={otp} onChange={(event) => setOtp(event.target.value.replace(/\D/g, '').slice(0, 6))} onPaste={(event) => { event.preventDefault(); setOtp(event.clipboardData.getData('text').replace(/\D/g, '').slice(0, 6)) }} placeholder="000000" className="mt-1.5 h-14 w-full rounded-lg border border-slate-300 text-center font-mono text-2xl tracking-[0.5em] focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100" />
          </label>
          <Button type="submit" className="w-full" size="lg" loading={busy}>Verify Email</Button>
        </form>
        <div className="mt-5 text-center text-sm text-slate-600">
          {seconds > 0 ? <p>Resend code in <span className="font-semibold">{seconds}s</span></p> : <button type="button" disabled={resending || !email} onClick={resend} className="font-semibold text-primary-600 hover:underline disabled:opacity-50">{resending ? 'Sending…' : 'Resend OTP'}</button>}
        </div>
        <button type="button" onClick={() => navigate('/login')} className="mx-auto mt-5 flex items-center gap-2 text-sm text-slate-500 hover:text-slate-800"><ArrowLeft className="h-4 w-4" /> Back to log in</button>
      </section>
    </main>
  )
}
