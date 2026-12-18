import { useEffect, useRef, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Camera, Check, Loader2, Mail, Save, Shield, Trash2, User as UserIcon } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import Card from '@/components/common/Card'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import Textarea from '@/components/common/Textarea'
import Skeleton from '@/components/common/Skeleton'
import { useToast } from '@/components/common/Toast'
import { useAuth } from '@/context/AuthContext'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { authService } from '@/services/authService'
import { getErrorMessage } from '@/services/api'
import { formatDate } from '@/utils/dates'
import { userSettingsService } from '@/services/userSettingsService'

/**
 * Profile — `/student/profile`, `/teacher/profile`, and `/admin/profile`
 * (same component; the surrounding `RoleBasedRoute` decides who may open it).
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
  phoneNumber: z.string().optional().refine((value) => !value || /^\d{10}$/.test(value.replace(/\D/g, '')), 'Enter a 10-digit phone number'), bio: z.string().optional(), dateOfBirth: z.string().optional(),
  collegeName: z.string().optional(), department: z.string().optional(), rollNumber: z.string().optional(),
  academicYear: z.string().optional(), semester: z.string().optional(), skills: z.string().optional(),
  employeeId: z.string().optional(), designation: z.string().optional(), qualification: z.string().optional(),
  specialization: z.string().optional(), yearsOfExperience: z.string().optional(), subjectsTaught: z.string().optional(),
})
type FormValues = z.infer<typeof schema>
const phoneCountries = [
  { code: '+91', label: '🇮🇳 +91 India' }, { code: '+1', label: '🇺🇸 +1 USA / Canada' },
  { code: '+44', label: '🇬🇧 +44 UK' }, { code: '+971', label: '🇦🇪 +971 UAE' },
  { code: '+61', label: '🇦🇺 +61 Australia' }, { code: '+65', label: '🇸🇬 +65 Singapore' },
  { code: '+49', label: '🇩🇪 +49 Germany' },
]
function parsePhone(value?: string | null) {
  if (!value) return { code: '+91', number: '' }
  const code = phoneCountries.find((item) => value.startsWith(item.code))?.code ?? '+91'
  return { code, number: value.replace(/^\+\d{1,4}\s*/, '').replace(/\D/g, '').slice(-10) }
}

export default function Profile() {
  useDocumentTitle('Profile')
  const { updateProfile, refreshUser } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const avatarInput = useRef<HTMLInputElement>(null)
  const [avatarBusy, setAvatarBusy] = useState(false)
  const [reminderBusy, setReminderBusy] = useState(false)
  const [isEditing, setIsEditing] = useState(false)
  const [phoneCode, setPhoneCode] = useState('+91')
  const [avatarFailed, setAvatarFailed] = useState(false)

  const meQuery = useQuery({
    queryKey: ['auth', 'me'],
    queryFn: () => authService.getCurrentUser(),
  })
  const reminderQuery = useQuery({
    queryKey: ['users', 'reminder-preference'],
    queryFn: userSettingsService.getReminderPreference,
    enabled: meQuery.data?.role === 'STUDENT' || meQuery.data?.role === 'TEACHER',
  })

  const uploadAvatar = async (file?: File) => {
    if (!file) return
    if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) { toast.error('Choose a JPG, PNG, or WEBP image.'); return }
    if (file.size > 2 * 1024 * 1024) { toast.error('Image must be 2 MB or smaller.'); return }
    setAvatarBusy(true)
    try {
      await userSettingsService.uploadAvatar(file)
      const updated = await refreshUser()
      if (updated) { queryClient.setQueryData(['auth', 'me'], updated); setAvatarFailed(false) }
      toast.success('Profile picture updated')
    } catch (error) { toast.error(getErrorMessage(error)) }
    finally { setAvatarBusy(false); if (avatarInput.current) avatarInput.current.value = '' }
  }

  const removeAvatar = async () => {
    setAvatarBusy(true)
    try {
      await userSettingsService.removeAvatar()
      const updated = await refreshUser()
      if (updated) queryClient.setQueryData(['auth', 'me'], updated)
      toast.success('Profile picture removed')
    } catch (error) { toast.error(getErrorMessage(error)) }
    finally { setAvatarBusy(false) }
  }

  const changeReminder = async (days: number) => {
    setReminderBusy(true)
    try {
      const saved = await userSettingsService.setReminderPreference(days)
      queryClient.setQueryData(['users', 'reminder-preference'], saved)
      toast.success('Reminder preference saved')
    } catch (error) { toast.error(getErrorMessage(error)) }
    finally { setReminderBusy(false) }
  }

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting, isDirty },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { name: '', phoneNumber: '', bio: '', dateOfBirth: '', collegeName: '', department: '', rollNumber: '', academicYear: '', semester: '', skills: '', employeeId: '', designation: '', qualification: '', specialization: '', yearsOfExperience: '', subjectsTaught: '' },
  })

  // Re-seed the form whenever fresh profile data arrives.
  useEffect(() => {
    if (meQuery.data) {
      const phone = parsePhone(meQuery.data.phoneNumber)
      setPhoneCode(phone.code)
      reset({ name: meQuery.data.name, phoneNumber: phone.number, bio: meQuery.data.bio ?? '', dateOfBirth: meQuery.data.dateOfBirth ?? '', collegeName: meQuery.data.collegeName ?? '', department: meQuery.data.department ?? '', rollNumber: meQuery.data.rollNumber ?? '', academicYear: meQuery.data.academicYear ?? '', semester: meQuery.data.semester ?? '', skills: meQuery.data.skills ?? '', employeeId: meQuery.data.employeeId ?? '', designation: meQuery.data.designation ?? '', qualification: meQuery.data.qualification ?? '', specialization: meQuery.data.specialization ?? '', yearsOfExperience: meQuery.data.yearsOfExperience == null ? '' : String(meQuery.data.yearsOfExperience), subjectsTaught: meQuery.data.subjectsTaught ?? '' })
    }
  }, [meQuery.data, reset])

  const [saved, setSaved] = useState(false)

  const onSubmit = async (values: FormValues) => {
    try {
      const { yearsOfExperience, ...fields } = values
      await updateProfile({ ...fields, name: values.name.trim(), phoneNumber: values.phoneNumber ? `${phoneCode} ${values.phoneNumber.replace(/\D/g, '')}` : null, dateOfBirth: fields.dateOfBirth || null, yearsOfExperience: yearsOfExperience ? Number(yearsOfExperience) : null })
      const updated = await meQuery.refetch()
      if (updated.data) queryClient.setQueryData(['auth', 'me'], updated.data)
      await queryClient.invalidateQueries({ queryKey: ['auth', 'me'] })
      setSaved(true)
      setIsEditing(false)
      toast.success('Profile updated successfully!')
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
            <div className="group relative h-16 w-16 shrink-0">
              {me.profileImageUrl && !avatarFailed ? <img src={me.profileImageUrl} alt={`${me.name} profile`} onError={() => setAvatarFailed(true)} className="h-16 w-16 rounded-full object-cover" /> : <span className="flex h-16 w-16 items-center justify-center rounded-full bg-gradient-to-br from-primary-600 to-indigo-800 text-base font-semibold text-white">
              {me.name
                .split(/\s+/)
                .filter(Boolean)
                .slice(0, 2)
                .map((part) => part[0]?.toUpperCase())
                .join('') || '?'}</span>}
              <input ref={avatarInput} type="file" accept="image/jpeg,image/png,image/webp" className="hidden" onChange={(event) => void uploadAvatar(event.target.files?.[0])} />
              <button type="button" disabled={avatarBusy} onClick={() => avatarInput.current?.click()} aria-label="Change profile picture" className="absolute inset-0 flex items-center justify-center rounded-full bg-black/45 text-white opacity-0 transition group-hover:opacity-100 group-focus-within:opacity-100 disabled:opacity-50">{avatarBusy ? <Loader2 className="h-5 w-5 animate-spin" /> : <Camera className="h-5 w-5" />}</button>
            </div>
            <div className="min-w-0">
              <p className="truncate text-base font-semibold text-slate-900">
                {me.name}
              </p>
              <Badge status={me.role} />
            </div>
          </div>
          <p className="mt-2 text-xs text-slate-500">JPG, PNG, or WEBP · up to 2 MB</p>
          {me.profileImageUrl ? <Button variant="ghost" size="sm" loading={avatarBusy} leftIcon={<Trash2 className="h-3.5 w-3.5" />} onClick={() => void removeAvatar()}>Remove picture</Button> : null}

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
          <div className="flex items-center justify-between gap-3"><h2 className="text-base font-semibold text-slate-900">Profile details</h2>
            {!isEditing ? <Button variant="secondary" size="sm" onClick={() => setIsEditing(true)}>Edit Profile</Button> : null}
          </div>
          <p className="mt-1 text-sm text-slate-500">Update your personal and academic details. Email and role stay tied to your account.</p>

          <form
            onSubmit={handleSubmit(onSubmit)}
            noValidate
            className="mt-4 max-w-md space-y-4"
          >
            <fieldset disabled={!isEditing} className="space-y-4">
            <Input
              label="Full name"
              leftIcon={<UserIcon className="h-4 w-4" aria-hidden="true" />}
              error={errors.name?.message}
              required
              {...register('name')}
            />
            <div>
              <label htmlFor="phoneNumber" className="block text-sm font-medium text-slate-700">Phone number</label>
              <div className="mt-1.5 flex gap-2"><select aria-label="Country calling code" value={phoneCode} onChange={(event) => setPhoneCode(event.target.value)} className="h-11 rounded-lg border border-slate-300 bg-white px-2">{phoneCountries.map((country) => <option key={country.code} value={country.code}>{country.label}</option>)}</select>
                <input id="phoneNumber" inputMode="numeric" placeholder="98765 43210" maxLength={10} {...register('phoneNumber')} className="h-11 min-w-0 flex-1 rounded-lg border border-slate-300 px-3 text-sm" /></div>
              {errors.phoneNumber?.message ? <span className="mt-1 block text-xs text-danger-600">{errors.phoneNumber.message}</span> : null}
            </div>
            <Input label="Date of birth" type="date" {...register('dateOfBirth')} />
            <Input label="College / Institution" {...register('collegeName')} />
            <Input label="Department" {...register('department')} />
            <Textarea label="Bio" rows={3} {...register('bio')} />
            {me.role === 'STUDENT' ? <>
              <Input label="Roll number" {...register('rollNumber')} /><Input label="Academic year" {...register('academicYear')} />
              <Input label="Semester" {...register('semester')} /><Input label="Skills" {...register('skills')} />
            </> : null}
            {me.role === 'TEACHER' ? <>
              <Input label="Employee ID" {...register('employeeId')} /><Input label="Designation" {...register('designation')} />
              <Input label="Qualification" {...register('qualification')} /><Input label="Specialization" {...register('specialization')} />
              <Input label="Years of experience" type="number" min="0" {...register('yearsOfExperience')} /><Input label="Subjects taught" {...register('subjectsTaught')} />
            </> : null}
            </fieldset>

            <div className="flex items-center gap-3">
              {isEditing ? <Button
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
              </Button> : null}
              {isEditing ? <Button type="button" variant="ghost" onClick={() => { reset(); setIsEditing(false) }}>Cancel</Button> : null}
              {isEditing && !isDirty ? (
                <span className="text-xs text-slate-400">No changes yet</span>
              ) : null}
            </div>
          </form>
        </Card>
      </div>
      {me.role !== 'ADMIN' ? <Card>
        <h2 className="text-base font-semibold text-slate-900">Due date reminders</h2>
        <p className="mt-1 text-sm text-slate-500">Get an email reminder for published assignments you have not submitted yet.</p>
        <label className="mt-4 block max-w-sm text-sm font-medium text-slate-700">Remind me
          <select disabled={reminderBusy || reminderQuery.isLoading} value={reminderQuery.data ?? 1} onChange={(event) => void changeReminder(Number(event.target.value))} className="mt-1.5 h-11 w-full rounded-lg border border-slate-300 bg-white px-3">
            <option value={1}>1 day before</option><option value={2}>2 days before</option><option value={7}>1 week before</option><option value={0}>Off</option>
          </select>
        </label>
      </Card> : null}
    </div>
  )
}
