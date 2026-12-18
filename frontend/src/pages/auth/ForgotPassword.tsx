import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import {
  ArrowLeft,
  GraduationCap,
  KeyRound,
  Lock,
  Mail,
  ShieldCheck,
} from 'lucide-react'
import { Link } from 'react-router-dom'
import Button from '@/components/common/Button'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import { useToast } from '@/components/common/Toast'
import { authService } from '@/services/authService'
import { useAuth } from '@/context/AuthContext'
import { getErrorMessage } from '@/services/api'
import useDocumentTitle from '@/hooks/useDocumentTitle'

/**
 * ForgotPassword — public two-step reset flow (`/forgot-password`).
 *
 * Step 1: email → `POST /api/v1/auth/forgot-password` (Brevo sends a
 *         6-digit code valid for 10 minutes; unknown email → 404 shown
 *         inline).
 * Step 2: 6-digit OTP + new password + confirm →
 *         `POST /api/v1/auth/reset-password` → success toast → `/login`.
 */
const emailSchema = z.object({
  email: z
    .string()
    .min(1, 'Email is required')
    .email('Enter a valid email address'),
})
type EmailValues = z.infer<typeof emailSchema>

const resetSchema = z
  .object({
    otp: z
      .string()
      .min(1, 'Reset code is required')
      .regex(/^\d{6}$/, 'Enter the 6-digit code from your email'),
    newPassword: z
      .string()
      .min(1, 'New password is required')
      .min(8, 'Password must be at least 8 characters'),
    confirmPassword: z.string().min(1, 'Please confirm your password'),
  })
  .refine((values) => values.newPassword === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Passwords do not match',
  })
type ResetValues = z.infer<typeof resetSchema>

export default function ForgotPassword() {
  useDocumentTitle('Forgot password')
  const { logout } = useAuth()
  const toast = useToast()

  const [step, setStep] = useState<1 | 2>(1)
  const [email, setEmail] = useState('')
  const [otpValue, setOtpValue] = useState('')
  const [submitError, setSubmitError] = useState<string | null>(null)
  const [sending, setSending] = useState(false)
  const [resetting, setResetting] = useState(false)

  const emailForm = useForm<EmailValues>({
    resolver: zodResolver(emailSchema),
    defaultValues: { email: '' },
  })

  const resetForm = useForm<ResetValues>({
    resolver: zodResolver(resetSchema),
    defaultValues: { otp: '', newPassword: '', confirmPassword: '' },
  })

  const sendCode = async (values: EmailValues) => {
    setSubmitError(null)
    setSending(true)
    try {
      const address = values.email.trim()
      const result = await authService.forgotPassword(address)
      setEmail(address)
      setOtpValue('')
      resetForm.setValue('otp', '')
      setStep(2)
      toast.success(
        result.message || 'Password reset code sent to your email.',
      )
    } catch (error) {
      setSubmitError(getErrorMessage(error))
    } finally {
      setSending(false)
    }
  }

  const resetPassword = async (values: ResetValues) => {
    setSubmitError(null)
    setResetting(true)
    try {
      const result = await authService.resetPassword({
        email,
        otp: values.otp.trim(),
        newPassword: values.newPassword,
      })
      toast.success(
        result.message ||
          'Password has been successfully reset. Please log in with your new password.',
      )
      // A reset ends the old browser session as well; otherwise the login
      // route would immediately redirect back to the previous dashboard.
      logout()
    } catch (error) {
      setSubmitError(getErrorMessage(error))
    } finally {
      setResetting(false)
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-surface px-4 py-12">
      <div className="w-full max-w-md">
        <div className="mb-6 text-center">
          <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-primary-600 text-white">
            <GraduationCap className="h-6 w-6" aria-hidden="true" />
          </span>
          <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">
            {step === 1 ? 'Forgot your password?' : 'Enter your reset code'}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {step === 1
              ? 'We will email you a 6-digit code to reset it.'
              : `We sent a code to ${email}. It is valid for 10 minutes.`}
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-card">
          {/* Step indicator */}
          <div className="mb-5 flex items-center gap-2" aria-hidden="true">
            <span
              className={`h-1.5 flex-1 rounded-full ${step === 1 ? 'bg-primary-600' : 'bg-primary-600'}`}
            />
            <span
              className={`h-1.5 flex-1 rounded-full ${step === 2 ? 'bg-primary-600' : 'bg-slate-200'}`}
            />
          </div>

          {submitError ? (
            <div className="mb-4">
              <ErrorMessage message={submitError} />
            </div>
          ) : null}

          {step === 1 ? (
            <form
              onSubmit={emailForm.handleSubmit(sendCode)}
              noValidate
              className="space-y-4"
            >
              <Input
                label="Email"
                type="email"
                autoComplete="email"
                placeholder="you@example.com"
                leftIcon={<Mail className="h-4 w-4" aria-hidden="true" />}
                error={emailForm.formState.errors.email?.message}
                required
                {...emailForm.register('email')}
              />
              <Button
                type="submit"
                className="w-full"
                size="lg"
                loading={sending}
                leftIcon={<KeyRound className="h-4 w-4" aria-hidden="true" />}
              >
                {sending ? 'Sending…' : 'Send Reset Code'}
              </Button>
            </form>
          ) : (
            <form
              onSubmit={resetForm.handleSubmit(resetPassword)}
              noValidate
              className="space-y-4"
            >
              <Input
                id="otp"
                label="6-digit reset code"
                inputMode="numeric"
                autoComplete="one-time-code"
                maxLength={6}
                placeholder="000000"
                leftIcon={<ShieldCheck className="h-4 w-4" aria-hidden="true" />}
                className="text-center font-mono text-lg tracking-[0.4em]"
                error={resetForm.formState.errors.otp?.message}
                required
                value={otpValue}
                onChange={(event) => {
                  const digits = event.target.value
                    .replace(/\D/g, '')
                    .slice(0, 6)
                  setOtpValue(digits)
                  resetForm.setValue('otp', digits, { shouldValidate: true })
                }}
              />
              <Input
                label="New password"
                type="password"
                autoComplete="new-password"
                placeholder="••••••••"
                leftIcon={<Lock className="h-4 w-4" aria-hidden="true" />}
                error={resetForm.formState.errors.newPassword?.message}
                required
                {...resetForm.register('newPassword')}
              />
              <Input
                label="Confirm password"
                type="password"
                autoComplete="new-password"
                placeholder="••••••••"
                leftIcon={<Lock className="h-4 w-4" aria-hidden="true" />}
                error={resetForm.formState.errors.confirmPassword?.message}
                required
                {...resetForm.register('confirmPassword')}
              />
              <Button
                type="submit"
                className="w-full"
                size="lg"
                loading={resetting}
              >
                {resetting ? 'Resetting…' : 'Reset Password'}
              </Button>
              <button
                type="button"
                onClick={() => {
                  setStep(1)
                  setSubmitError(null)
                }}
                className="mx-auto flex items-center gap-1.5 text-sm text-slate-500 hover:text-slate-700"
              >
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                Use a different email
              </button>
            </form>
          )}
        </div>

        <p className="mt-6 text-center text-sm text-slate-500">
          Remembered it?{' '}
          <Link
            to="/login"
            className="font-medium text-primary-600 hover:underline"
          >
            Back to log in
          </Link>
        </p>
      </div>
    </div>
  )
}
