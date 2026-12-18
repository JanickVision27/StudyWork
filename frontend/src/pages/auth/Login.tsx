import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Eye, EyeOff, GraduationCap, Lock, Mail, ShieldCheck } from 'lucide-react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import Button from '@/components/common/Button'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import { useAuth } from '@/context/AuthContext'
import { roleHomePath } from '@/routes/RoleBasedRoute'
import { loginErrorMessage } from '@/utils/errors'
import { approvalNavigationState } from '@/utils/approval'
import useDocumentTitle from '@/hooks/useDocumentTitle'

/**
 * Login page (public).
 *
 * Validation (React Hook Form + Zod, client side):
 *   email    — required + valid format
 *   password — required + minimum 8 characters (mirrors the backend's
 *              `@Size(min = 8)` on registration; the login endpoint itself
 *              only requires a value)
 *
 * Server-side mapping: 401 → "Invalid email or password", transport failure →
 * "Unable to connect to server" (see `utils/errors.ts`).
 *
 * Redirects: portal login honors `location.state.from` before the caller's
 * own dashboard; admin login always continues to `/admin`.
 */
const loginSchema = z.object({
  email: z.string().min(1, 'Email is required').email('Enter a valid email address'),
  password: z
    .string()
    .min(1, 'Password is required')
    .min(8, 'Password must be at least 8 characters'),
  remember: z.boolean(),
})

type LoginFormValues = z.infer<typeof loginSchema>

interface LocationState {
  from?: { pathname?: string; search?: string; hash?: string }
}

interface LoginProps {
  /** Use the dedicated administrator endpoint and presentation. */
  adminOnly?: boolean
}

export default function Login({ adminOnly = false }: LoginProps) {
  useDocumentTitle(adminOnly ? 'Administrator login' : 'Log in')
  const { login, isAuthenticated, role, sessionExpired, dismissSessionExpired } =
    useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [showPassword, setShowPassword] = useState(false)
  const [submitError, setSubmitError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '', remember: true },
  })

  // Already signed in → leave the auth screen immediately.
  useEffect(() => {
    if (isAuthenticated) {
      navigate(roleHomePath(role), { replace: true })
    }
  }, [isAuthenticated, role, navigate])

  const onSubmit = async (values: LoginFormValues) => {
    setSubmitError(null)
    try {
      const user = await login({
        email: values.email.trim(),
        password: values.password,
      }, { remember: values.remember, adminOnly })
      dismissSessionExpired()
      const approval = approvalNavigationState(user)
      if (approval) {
        navigate('/approval-pending', { replace: true, state: approval })
        return
      }

      const state = location.state as LocationState | null
      const from = state?.from?.pathname
      const target = adminOnly
        ? '/admin'
        : from && from.startsWith('/')
          ? from
          : roleHomePath(user.role)
      navigate(target, { replace: true })
    } catch (error) {
      const failure = error as {
        requiresVerification?: boolean
        requiresApproval?: boolean
        accountStatus?: 'PENDING' | 'REJECTED'
        email?: string
        rejectionReason?: string
      }
      if (failure?.requiresApproval) {
        navigate('/approval-pending', {
          state: {
            email: failure.email ?? values.email.trim(),
            status: failure.accountStatus ?? 'PENDING',
            rejectionReason: failure.rejectionReason,
          },
        })
        return
      }
      if (failure?.requiresVerification) {
        navigate('/verify-otp', { state: { email: failure.email ?? values.email.trim() } })
        return
      }
      setSubmitError(loginErrorMessage(error))
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-surface px-4 py-12">
      <div className="w-full max-w-md">
        <div className="mb-6 text-center">
          <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-primary-600 text-white">
            {adminOnly ? (
              <ShieldCheck className="h-6 w-6" aria-hidden="true" />
            ) : (
              <GraduationCap className="h-6 w-6" aria-hidden="true" />
            )}
          </span>
          <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">
            {adminOnly ? 'Administrator login' : 'Welcome back'}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {adminOnly
              ? 'Restricted to verified, approved StudyWork administrators'
              : 'Log in to continue to StudyWork'}
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-card">
          {sessionExpired ? (
            <div className="mb-4">
              <ErrorMessage
                tone="warning"
                message="Session expired, please log in again"
              />
            </div>
          ) : null}

          {submitError ? (
            <div className="mb-4">
              <ErrorMessage message={submitError} />
            </div>
          ) : null}

          <form
            onSubmit={handleSubmit(onSubmit)}
            noValidate
            className="space-y-4"
          >
            <Input
              label="Email"
              type="email"
              autoComplete="email"
              placeholder="you@example.com"
              leftIcon={<Mail className="h-4 w-4" aria-hidden="true" />}
              error={errors.email?.message}
              required
              {...register('email')}
            />

            <Input
              label="Password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="current-password"
              placeholder="••••••••"
              leftIcon={<Lock className="h-4 w-4" aria-hidden="true" />}
              error={errors.password?.message}
              required
              rightIcon={
                <button
                  type="button"
                  onClick={() => setShowPassword((visible) => !visible)}
                  tabIndex={0}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="rounded p-1 text-slate-400 hover:text-slate-600"
                >
                  {showPassword ? (
                    <EyeOff className="h-4 w-4" aria-hidden="true" />
                  ) : (
                    <Eye className="h-4 w-4" aria-hidden="true" />
                  )}
                </button>
              }
              {...register('password')}
            />

            <div className="-mt-2 text-right">
              <Link
                to="/forgot-password"
                className="text-sm font-medium text-primary-600 hover:underline"
              >
                Forgot Password?
              </Link>
            </div>

            <div className="flex items-center justify-between">
              <label className="flex cursor-pointer items-center gap-2 text-sm text-slate-600">
                <input
                  type="checkbox"
                  className="h-4 w-4 rounded border-slate-300 text-primary-600 focus:ring-primary-500"
                  {...register('remember')}
                />
                Remember me
              </label>
            </div>

            <Button
              type="submit"
              className="w-full"
              size="lg"
              loading={isSubmitting}
            >
              {isSubmitting ? 'Logging in…' : adminOnly ? 'Admin log in' : 'Log in'}
            </Button>
          </form>
        </div>

        <p className="mt-6 text-center text-sm text-slate-500">
          {adminOnly ? (
            <>
              Student or teacher?{' '}
              <Link to="/login" className="font-medium text-primary-600 hover:underline">
                Portal login
              </Link>
            </>
          ) : (
            <>
              Don&apos;t have an account?{' '}
              <Link
                to="/register"
                className="font-medium text-primary-600 hover:underline"
              >
                Create one
              </Link>
            </>
          )}
        </p>
      </div>
    </div>
  )
}
