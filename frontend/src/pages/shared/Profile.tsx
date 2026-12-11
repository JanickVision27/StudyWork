import { useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Check, Mail, Save, Shield, User as UserIcon } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import Card from '@/components/common/Card'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import Skeleton from '@/components/common/Skeleton'
import { useToast } from '@/components/common/Toast'
import { useAuth } from '@/context/AuthContext'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { authService } from '@/services/authService'
import { getErrorMessage } from '@/services/api'
import { formatDate } from '@/utils/dates'

/**
 * Profile — `/student/profile` and `/teacher/profile` (same component, the
 * surrounding `RoleBasedRoute` decides who may open it).
 *
 * Reads `GET /auth/me` (kept fresh, independent of the cached auth session)
 * and allows the one edit the backend supports: **name** via
 * `PUT /auth/profile`. Email, password and role are read-only here —
 * `UpdateProfileRequest` has no other fields (see `docs/api-integration.md` §7.1).
 */
const schema = z.object({
  name: z
    .string()
    .min(1, 'Full name is required')
    .max(255, 'Name must be at most 255 characters'),
})
type FormValues = z.infer<typeof schema>

export default function Profile() {
  useDocumentTitle('Profile')
  const { updateProfile } = useAuth()
  const toast = useToast()

  const meQuery = useQuery({
    queryKey: ['auth', 'me'],
    queryFn: () => authService.getCurrentUser(),
  })

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting, isDirty },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { name: '' },
  })

  // Re-seed the form whenever fresh profile data arrives.
  useEffect(() => {
    if (meQuery.data) reset({ name: meQuery.data.name })
  }, [meQuery.data, reset])

  const [saved, setSaved] = useState(false)

  const onSubmit = async (values: FormValues) => {
    try {
      await updateProfile({ name: values.name.trim() })
      await meQuery.refetch()
      setSaved(true)
      toast.success('Profile updated')
      window.setTimeout(() => setSaved(false), 2500)
    } catch (error) {
      toast.error(getErrorMessage(error))
    }
  }

  if (meQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label="Loading profile">
        <Skeleton variant="title" width="10rem" height="1.75rem" />
        <div className="grid gap-4 lg:grid-cols-3">
          <Skeleton variant="rect" height="16rem" />
          <Skeleton variant="rect" height="16rem" className="lg:col-span-2" />
        </div>
      </div>
    )
  }

  if (meQuery.error || !meQuery.data) {
    return (
      <ErrorMessage
        size="lg"
        title="Could not load your profile"
        message={
          meQuery.error instanceof Error ? meQuery.error.message : 'Unknown error'
        }
        onRetry={() => void meQuery.refetch()}
      />
    )
  }

  const me = meQuery.data

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">
          Profile
        </h1>
        <p className="mt-1 text-sm text-slate-500">
          Your account details and display name.
        </p>
      </div>

      <div className="grid gap-4 lg:grid-cols-3">
        {/* Identity card */}
        <Card>
          <div className="flex items-center gap-3">
            <span className="flex h-12 w-12 items-center justify-center rounded-full bg-primary-600 text-base font-semibold text-white">
              {me.name
                .split(/\s+/)
                .filter(Boolean)
                .slice(0, 2)
                .map((part) => part[0]?.toUpperCase())
                .join('') || '?'}
            </span>
            <div className="min-w-0">
              <p className="truncate text-base font-semibold text-slate-900">
                {me.name}
              </p>
              <Badge status={me.role} />
            </div>
          </div>

          <dl className="mt-5 space-y-3 border-t border-slate-100 pt-4 text-sm">
            <div className="flex items-start gap-2">
              <Mail className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
              <div className="min-w-0">
                <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
                  Email
                </dt>
                <dd className="truncate text-slate-700">{me.email}</dd>
              </div>
            </div>
            <div className="flex items-start gap-2">
              <Shield className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
              <div>
                <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
                  Role
                </dt>
                <dd className="text-slate-700">{me.role}</dd>
              </div>
            </div>
            <div className="flex items-start gap-2">
              <UserIcon className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
              <div>
                <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">
                  Member since
                </dt>
                <dd className="text-slate-700">
                  {me.createdAt ? formatDate(me.createdAt) : '—'}
                </dd>
              </div>
            </div>
          </dl>
        </Card>

        {/* Edit name */}
        <Card className="lg:col-span-2">
          <h2 className="text-base font-semibold text-slate-900">
            Display name
          </h2>
          <p className="mt-1 text-sm text-slate-500">
            This is the name your teachers and classmates see. Email and
            password cannot be changed from here.
          </p>

          <form
            onSubmit={handleSubmit(onSubmit)}
            noValidate
            className="mt-4 max-w-md space-y-4"
          >
            <Input
              label="Full name"
              leftIcon={<UserIcon className="h-4 w-4" aria-hidden="true" />}
              error={errors.name?.message}
              required
              {...register('name')}
            />

            <div className="flex items-center gap-3">
              <Button
                type="submit"
                loading={isSubmitting}
                disabled={!isDirty || isSubmitting}
                leftIcon={
                  saved ? (
                    <Check className="h-4 w-4" aria-hidden="true" />
                  ) : (
                    <Save className="h-4 w-4" aria-hidden="true" />
                  )
                }
              >
                {isSubmitting ? 'Saving…' : saved ? 'Saved' : 'Save changes'}
              </Button>
              {!isDirty ? (
                <span className="text-xs text-slate-400">No changes yet</span>
              ) : null}
            </div>
          </form>
        </Card>
      </div>
    </div>
  )
}
