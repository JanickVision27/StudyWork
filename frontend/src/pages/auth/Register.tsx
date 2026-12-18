import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Eye, EyeOff, GraduationCap, KeyRound, Lock, Mail, User } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import Button from '@/components/common/Button'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import { useToast } from '@/components/common/Toast'
import { useAuth } from '@/context/AuthContext'
import { roleHomePath } from '@/routes/RoleBasedRoute'
import { cn } from '@/utils/cn'
import { registerErrorMessage } from '@/utils/errors'
import useDocumentTitle from '@/hooks/useDocumentTitle'

/**
 * Registration page (public).
 *
 * Client-side validation (React Hook Form + Zod):
 *   name             — required
 *   email            — required + valid format
 *   password         — required, ≥ 8 chars, ≥ 1 letter, ≥ 1 number
 *   confirmPassword  — must match `password`
 *   role             — required (STUDENT | TEACHER)
 *   invitationCode   — required only when role === TEACHER (superRefine)
 *
 * Server-side mapping (see `utils/errors.ts`):
 *   409 → "Email already registered"
 *   400 + invitation → "Invalid invitation code"
 *   transport failure → "Unable to connect to server"
 *
 * On success the user is sent to email verification before a session is created.
 */
const registerSchema = z
  .object({
    name: z.string().min(1, 'Full name is required').max(255, 'Name must be at most 255 characters'),
    email: z.string().min(1, 'Email is required').email('Enter a valid email address'),
    password: z
      .string()
      .min(1, 'Password is required')
      .min(8, 'Password must be at least 8 characters')
      .regex(/[A-Za-z]/, 'Password must contain at least one letter')
      .regex(/[0-9]/, 'Password must contain at least one number'),
    confirmPassword: z.string().min(1, 'Please confirm your password'),
    role: z.enum(['STUDENT', 'TEACHER']),
    invitationCode: z.string(),
  })
  .superRefine((values, ctx) => {
    if (values.confirmPassword !== values.password) {
      ctx.addIssue({
        code: 'custom',
        path: ['confirmPassword'],
        message: 'Passwords do not match',
      })
    }
    if (values.role === 'TEACHER' && values.invitationCode.trim() === '') {
      ctx.addIssue({
        code: 'custom',
        path: ['invitationCode'],
        message: 'Teacher invitation code is required',
      })
    }
  })

type RegisterFormValues = z.infer<typeof registerSchema>

export default function Register() {
  useDocumentTitle('Create account')
  const { register: registerUser, isAuthenticated, role } = useAuth()
  const navigate = useNavigate()
  const toast = useToast()
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirm, setShowConfirm] = useState(false)
  const [submitError, setSubmitError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    watch,
    formState: { errors, isSubmitting },
  } = useForm<RegisterFormValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: {
      name: '',
      email: '',
      password: '',
      confirmPassword: '',
      role: 'STUDENT',
      invitationCode: '',
    },
  })

  const selectedRole = watch('role')

  // Already signed in → leave the auth screen immediately.
  useEffect(() => {
    if (isAuthenticated) {
      navigate(roleHomePath(role), { replace: true })
    }
  }, [isAuthenticated, role, navigate])

  const onSubmit = async (values: RegisterFormValues) => {
    setSubmitError(null)
    try {
      const result = await registerUser({
        name: values.name.trim(),
        email: values.email.trim(),
        password: values.password,
        role: values.role,
        // Only sent for teachers — the backend rejects it when wrong.
        ...(values.role === 'TEACHER'
          ? { invitationCode: values.invitationCode.trim() }
          : {}),
      })
      toast.success('Verification code sent to your email.')
      navigate('/verify-otp', { state: { email: result.email } })
    } catch (error) {
      setSubmitError(registerErrorMessage(error))
    }
  }

  const roleOptions = [
    {
      value: 'STUDENT' as const,
      title: 'Student',
      description: 'Join classes, submit work, track tasks',
    },
    {
      value: 'TEACHER' as const,
      title: 'Teacher',
      description: 'Create classes, publish and grade work',
    },
  ]

  return (
    <div className="flex min-h-screen items-center justify-center bg-surface px-4 py-12">
      <div className="w-full max-w-md">
        <div className="mb-6 text-center">
          <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-primary-600 text-white">
            <GraduationCap className="h-6 w-6" aria-hidden="true" />
          </span>
          <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">
            Create your account
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Join StudyWork as a student or a teacher. After email verification,
            an administrator must approve your account before you can log in.
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-card">
          {submitError ? (
            <div className="mb-4">
              <ErrorMessage message={submitError} />
            </div>
          ) : null}

          <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
            <Input
              label="Full name"
              type="text"
              autoComplete="name"
              placeholder="Ada Lovelace"
              leftIcon={<User className="h-4 w-4" aria-hidden="true" />}
              error={errors.name?.message}
              required
              {...register('name')}
            />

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
              autoComplete="new-password"
              placeholder="At least 8 characters"
              hint="Minimum 8 characters with at least one letter and one number"
              leftIcon={<Lock className="h-4 w-4" aria-hidden="true" />}
              error={errors.password?.message}
              required
              rightIcon={
                <button
                  type="button"
                  onClick={() => setShowPassword((visible) => !visible)}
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

            <Input
              label="Confirm password"
              type={showConfirm ? 'text' : 'password'}
              autoComplete="new-password"
              placeholder="Repeat your password"
              leftIcon={<Lock className="h-4 w-4" aria-hidden="true" />}
              error={errors.confirmPassword?.message}
              required
              rightIcon={
                <button
                  type="button"
                  onClick={() => setShowConfirm((visible) => !visible)}
                  aria-label={showConfirm ? 'Hide password' : 'Show password'}
                  className="rounded p-1 text-slate-400 hover:text-slate-600"
                >
                  {showConfirm ? (
                    <EyeOff className="h-4 w-4" aria-hidden="true" />
                  ) : (
                    <Eye className="h-4 w-4" aria-hidden="true" />
                  )}
                </button>
              }
              {...register('confirmPassword')}
            />

            {/* Role selector */}
            <fieldset>
              <legend className="mb-1.5 block text-sm font-medium text-slate-700">
                I am a <span className="text-danger-500">*</span>
              </legend>
              <div className="grid grid-cols-2 gap-3">
                {roleOptions.map((option) => (
                  <label
                    key={option.value}
                    className={cn(
                      'cursor-pointer rounded-lg border p-3 transition-colors',
                      selectedRole === option.value
                        ? 'border-primary-500 bg-primary-50 ring-1 ring-primary-500'
                        : 'border-slate-300 bg-white hover:bg-slate-50',
                    )}
                  >
                    <input
                      type="radio"
                      value={option.value}
                      className="sr-only"
                      {...register('role')}
                    />
                    <span className="block text-sm font-semibold text-slate-900">
                      {option.title}
                    </span>
                    <span className="mt-0.5 block text-xs leading-5 text-slate-500">
                      {option.description}
                    </span>
                  </label>
                ))}
              </div>
              {errors.role ? (
                <p className="mt-1.5 text-sm text-danger-600">
                  {errors.role.message}
                </p>
              ) : null}
            </fieldset>

            {/* Teacher-only invitation code */}
            {selectedRole === 'TEACHER' ? (
              <Input
                label="Teacher invitation code"
                type="text"
                autoComplete="off"
                placeholder="Provided by your administrator"
                hint="Required to register as a teacher"
                leftIcon={<KeyRound className="h-4 w-4" aria-hidden="true" />}
                error={errors.invitationCode?.message}
                required
                {...register('invitationCode')}
              />
            ) : null}

            <Button
              type="submit"
              className="w-full"
              size="lg"
              loading={isSubmitting}
            >
              {isSubmitting ? 'Creating account…' : 'Create account'}
            </Button>
          </form>
        </div>

        <p className="mt-6 text-center text-sm text-slate-500">
          Already have an account?{' '}
          <Link to="/login" className="font-medium text-primary-600 hover:underline">
            Log in
          </Link>
        </p>
      </div>
    </div>
  )
}
