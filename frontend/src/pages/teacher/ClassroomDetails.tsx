import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  ArrowLeft,
  Check,
  ClipboardList,
  Copy,
  Pencil,
  Plus,
  Power,
  Trash2,
  Users,
} from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import Badge from '@/components/common/Badge'
import Button from '@/components/common/Button'
import ConfirmDialog from '@/components/common/ConfirmDialog'
import EmptyState from '@/components/common/EmptyState'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import Modal from '@/components/common/Modal'
import Skeleton from '@/components/common/Skeleton'
import Textarea from '@/components/common/Textarea'
import { useToast } from '@/components/common/Toast'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { getErrorMessage } from '@/services/api'
import { classroomService } from '@/services/classroomService'
import type { ClassMemberResponse } from '@/types/classroom'
import { formatDate } from '@/utils/dates'

/**
 * Teacher classroom details — `/teacher/classrooms/:id`.
 *
 * Owner-only views (`docs/api-integration.md` §7.2): the classroom itself
 * (GET /classrooms/{id}), its members (GET /classrooms/{id}/members) and
 * its assignments (GET /assignments/classroom/{id}). Editing and
 * deactivating go through PUT /classrooms/{id}; removing a student is
 * DELETE /classrooms/{id}/members/{studentId} and is always confirmed —
 * it only detaches the student, it does not delete their submissions.
 *
 * There is no join-code regeneration endpoint, so the code is copied only.
 */
const editSchema = z.object({
  className: z
    .string()
    .min(1, 'Classroom name is required')
    .max(255, 'Max 255 characters'),
  description: z.string().max(1000, 'Max 1000 characters').optional(),
  isActive: z.boolean(),
})
type EditValues = z.infer<typeof editSchema>

type ConfirmState =
  | { kind: 'remove'; member: ClassMemberResponse }
  | { kind: 'deactivate' }

export default function ClassroomDetails() {
  const { id = '' } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const toast = useToast()
  const queryClient = useQueryClient()
  useDocumentTitle('Classroom')

  const [editOpen, setEditOpen] = useState(false)
  const [confirm, setConfirm] = useState<ConfirmState | null>(null)
  const [copied, setCopied] = useState(false)

  const classroomQuery = useQuery({
    queryKey: ['classrooms', id],
    queryFn: () => classroomService.getById(id),
    enabled: id !== '',
    retry: false,
  })

  const membersQuery = useQuery({
    queryKey: ['classrooms', id, 'members'],
    queryFn: () => classroomService.getMembers(id),
    enabled: id !== '',
    retry: false,
  })

  const assignmentsQuery = useQuery({
    queryKey: ['classrooms', id, 'assignments', 'teacher'],
    queryFn: () => assignmentService.getByClassroom(id, 0, 100),
    enabled: id !== '',
    retry: false,
  })

  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: ['classrooms'] })
    await queryClient.invalidateQueries({ queryKey: ['assignments'] })
    await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  const actionMutation = useMutation({
    mutationFn: async (state: ConfirmState): Promise<void> => {
      if (state.kind === 'remove') {
        await classroomService.removeMember(id, state.member.studentId)
        return
      }
      await classroomService.update(id, { isActive: false })
    },
    onSuccess: async (_data, variables) => {
      await invalidate()
      toast.success(
        variables.kind === 'remove'
          ? `${variables.member.fullName} removed from the classroom`
          : 'Classroom deactivated',
      )
      setConfirm(null)
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      setConfirm(null)
    },
  })

  const copyCode = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code)
      setCopied(true)
      toast.success('Join code copied')
      window.setTimeout(() => setCopied(false), 2000)
    } catch {
      toast.error('Could not copy — select the code manually')
    }
  }

  if (classroomQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label="Loading classroom">
        <Skeleton variant="title" width="18rem" height="1.75rem" />
        <Skeleton variant="rect" height="10rem" />
        <Skeleton variant="rect" height="16rem" />
      </div>
    )
  }

  if (classroomQuery.error || !classroomQuery.data) {
    return (
      <div className="space-y-4">
        <BackButton onClick={() => navigate('/teacher/classrooms')} />
        <ErrorMessage
          size="lg"
          title="Could not open this classroom"
          message={
            classroomQuery.error instanceof Error
              ? classroomQuery.error.message
              : 'The server did not return any data.'
          }
          onRetry={() => void classroomQuery.refetch()}
        />
      </div>
    )
  }

  const classroom = classroomQuery.data
  const members = membersQuery.data ?? []
  const assignments = assignmentsQuery.data?.content ?? []

  return (
    <div className="space-y-6">
      <BackButton onClick={() => navigate('/teacher/classrooms')} />

      {/* ---------- Classroom info ---------- */}
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {classroom.className}
              </h1>
              <Badge
                status={classroom.isActive ? 'ACTIVE' : 'INACTIVE'}
                dot
              />
            </div>
            <p className="mt-1 text-sm text-slate-500">
              {classroom.description || 'No description yet.'}
            </p>
            <p className="mt-2 text-xs text-slate-400">
              {classroom.memberCount} member{classroom.memberCount === 1 ? '' : 's'} ·
              created {classroom.createdAt ? formatDate(classroom.createdAt) : '—'}
            </p>
          </div>

          <div className="flex flex-wrap gap-2">
            <Button
              variant="secondary"
              size="sm"
              leftIcon={<Pencil className="h-4 w-4" aria-hidden="true" />}
              onClick={() => setEditOpen(true)}
            >
              Edit
            </Button>
            <Button
              variant="primary"
              size="sm"
              leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
              onClick={() =>
                navigate(`/teacher/assignments/new?classroom=${classroom.id}`)
              }
            >
              Create assignment
            </Button>
          </div>
        </div>

        {/* Join code */}
        <div className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-lg bg-primary-50 px-4 py-3 ring-1 ring-primary-100">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-primary-700">
              Join code
            </p>
            <p className="mt-1 font-mono text-2xl font-bold tracking-[0.3em] text-primary-800">
              {classroom.joinCode}
            </p>
          </div>
          <div className="flex gap-2">
            <Button
              variant="secondary"
              size="sm"
              leftIcon={
                copied ? (
                  <Check className="h-4 w-4" aria-hidden="true" />
                ) : (
                  <Copy className="h-4 w-4" aria-hidden="true" />
                )
              }
              onClick={() => void copyCode(classroom.joinCode)}
            >
              {copied ? 'Copied' : 'Copy code'}
            </Button>
            {classroom.isActive ? (
              <Button
                variant="ghost"
                size="sm"
                leftIcon={<Power className="h-4 w-4" aria-hidden="true" />}
                onClick={() => setConfirm({ kind: 'deactivate' })}
              >
                Deactivate
              </Button>
            ) : null}
          </div>
        </div>
      </section>

      <div className="grid gap-4 lg:grid-cols-2">
        {/* ---------- Members ---------- */}
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <div className="flex items-center justify-between gap-2">
            <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900">
              <Users className="h-4 w-4 text-slate-400" aria-hidden="true" />
              Enrolled students
            </h2>
            <span className="text-sm text-slate-500">{members.length}</span>
          </div>

          {membersQuery.isLoading ? (
            <div className="mt-4 space-y-2" aria-busy="true">
              <Skeleton variant="text" lines={3} />
            </div>
          ) : membersQuery.error ? (
            <ErrorMessage
              size="sm"
              className="mt-4"
              title="Could not load members"
              message={
                membersQuery.error instanceof Error
                  ? membersQuery.error.message
                  : 'Unknown error'
              }
              onRetry={() => void membersQuery.refetch()}
            />
          ) : members.length === 0 ? (
            <EmptyState
              size="sm"
              className="mt-4"
              icon={<Users className="h-6 w-6" />}
              title="Nobody has joined yet"
              description="Share the join code above so students can enrol."
              action={
                <Button
                  size="sm"
                  variant="secondary"
                  onClick={() => void membersQuery.refetch()}
                >
                  Refresh
                </Button>
              }
            />
          ) : (
            <ul className="mt-4 space-y-2">
              {members.map((member) => (
                <li
                  key={member.studentId}
                  className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5"
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-slate-800">
                      {member.fullName}
                    </p>
                    <p className="truncate text-xs text-slate-500">
                      {member.email}
                      {member.joinedAt ? ` · joined ${formatDate(member.joinedAt)}` : ''}
                    </p>
                  </div>
                  <div className="flex shrink-0 items-center gap-2">
                    <Badge status={member.status} dot />
                    <Button
                      variant="ghost"
                      size="sm"
                      className="text-danger-600 hover:bg-danger-50"
                      leftIcon={<Trash2 className="h-4 w-4" aria-hidden="true" />}
                      onClick={() => setConfirm({ kind: 'remove', member })}
                    >
                      Remove
                    </Button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>

        {/* ---------- Assignments ---------- */}
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card">
          <div className="flex items-center justify-between gap-2">
            <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900">
              <ClipboardList className="h-4 w-4 text-slate-400" aria-hidden="true" />
              Assignments
            </h2>
            <span className="text-sm text-slate-500">{assignments.length}</span>
          </div>

          {assignmentsQuery.isLoading ? (
            <div className="mt-4 space-y-2" aria-busy="true">
              <Skeleton variant="text" lines={3} />
            </div>
          ) : assignmentsQuery.error ? (
            <ErrorMessage
              size="sm"
              className="mt-4"
              title="Could not load assignments"
              message={
                assignmentsQuery.error instanceof Error
                  ? assignmentsQuery.error.message
                  : 'Unknown error'
              }
              onRetry={() => void assignmentsQuery.refetch()}
            />
          ) : assignments.length === 0 ? (
            <EmptyState
              size="sm"
              className="mt-4"
              icon={<ClipboardList className="h-6 w-6" />}
              title="No assignments yet"
              description="Create the first piece of work for this classroom."
              action={
                <Button
                  size="sm"
                  leftIcon={<Plus className="h-4 w-4" aria-hidden="true" />}
                  onClick={() =>
                    navigate(`/teacher/assignments/new?classroom=${classroom.id}`)
                  }
                >
                  Create assignment
                </Button>
              }
            />
          ) : (
            <ul className="mt-4 space-y-2">
              {assignments.map((assignment) => (
                <li key={assignment.id}>
                  <button
                    type="button"
                    onClick={() =>
                      navigate(
                        `/teacher/assignments/${assignment.id}/submissions`,
                      )
                    }
                    className="flex w-full items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2.5 text-left transition hover:border-primary-200 hover:bg-primary-50"
                  >
                    <span className="min-w-0">
                      <span className="block truncate text-sm font-medium text-slate-800">
                        {assignment.title}
                      </span>
                      <span className="block text-xs text-slate-500">
                        Due {formatDate(assignment.dueDate)} ·{' '}
                        {assignment.totalMarks} marks
                      </span>
                    </span>
                    <Badge status={assignment.status} dot />
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>

      {/* ---------- Edit modal ---------- */}
      <EditClassroomModal
        open={editOpen}
        classroom={classroom}
        onClose={() => setEditOpen(false)}
        onSaved={invalidate}
      />

      {/* ---------- Confirmations ---------- */}
      <ConfirmDialog
        open={confirm !== null}
        onClose={() => setConfirm(null)}
        onConfirm={() => confirm && actionMutation.mutate(confirm)}
        title={
          confirm?.kind === 'remove'
            ? `Remove ${confirm.member.fullName}?`
            : 'Deactivate this classroom?'
        }
        message={
          confirm?.kind === 'remove'
            ? 'The student loses access to this classroom and can no longer submit work for its assignments. Their existing submissions and grades are kept.'
            : 'Students will no longer be able to join with the existing code. Members, assignments and grades are kept — reactivate from the edit dialog.'
        }
        confirmLabel={confirm?.kind === 'remove' ? 'Remove student' : 'Deactivate'}
        destructive={confirm?.kind === 'remove'}
        loading={actionMutation.isPending}
      />
    </div>
  )
}

function BackButton({ onClick }: { onClick: () => void }) {
  return (
    <Button
      variant="ghost"
      size="sm"
      leftIcon={<ArrowLeft className="h-4 w-4" aria-hidden="true" />}
      onClick={onClick}
    >
      Back to my classrooms
    </Button>
  )
}

function EditClassroomModal({
  open,
  classroom,
  onClose,
  onSaved,
}: {
  open: boolean
  classroom: { id: string; className: string; description?: string | null; isActive: boolean }
  onClose: () => void
  onSaved: () => Promise<void>
}) {
  const toast = useToast()
  const {
    register,
    handleSubmit,
    reset,
    watch,
    formState: { errors },
  } = useForm<EditValues>({
    resolver: zodResolver(editSchema),
    defaultValues: { className: '', description: '', isActive: true },
  })

  const seedKey = classroom.id
  useEffect(() => {
    if (!open) return
    reset({
      className: classroom.className,
      description: classroom.description ?? '',
      isActive: classroom.isActive,
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, seedKey])

  const mutation = useMutation({
    mutationFn: (values: EditValues) =>
      classroomService.update(classroom.id, {
        className: values.className.trim(),
        description: values.description?.trim() || undefined,
        isActive: values.isActive,
      }),
    onSuccess: async () => {
      await onSaved()
      toast.success('Classroom updated')
      onClose()
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const isActive = watch('isActive')

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Edit classroom"
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button type="submit" form="edit-classroom-form" loading={mutation.isPending}>
            Save changes
          </Button>
        </>
      }
    >
      <form
        id="edit-classroom-form"
        onSubmit={handleSubmit((values) => mutation.mutate(values))}
        noValidate
        className="space-y-4"
      >
        <Input
          label="Class name"
          error={errors.className?.message}
          required
          {...register('className')}
        />
        <Textarea
          label="Description"
          rows={3}
          error={errors.description?.message}
          {...register('description')}
        />
        <label
          className={`flex cursor-pointer items-start gap-3 rounded-lg border p-3 ${
            isActive
              ? 'border-slate-200 bg-white'
              : 'border-warning-300 bg-warning-50'
          }`}
        >
          <input
            type="checkbox"
            className="mt-1 h-4 w-4 rounded border-slate-300 text-primary-600 focus:ring-primary-500"
            {...register('isActive')}
          />
          <span>
            <span className="block text-sm font-medium text-slate-800">
              Classroom is active
            </span>
            <span className="mt-0.5 block text-xs leading-5 text-slate-500">
              Untick to stop new students joining with this code.
            </span>
          </span>
        </label>
      </form>
    </Modal>
  )
}
