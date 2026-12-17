import { useEffect } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, Check, Save, Send } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import Button from '@/components/common/Button'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import Skeleton from '@/components/common/Skeleton'
import Textarea from '@/components/common/Textarea'
import { useToast } from '@/components/common/Toast'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { assignmentService } from '@/services/assignmentService'
import { classroomService } from '@/services/classroomService'
import { getErrorMessage } from '@/services/api'
import { toDateTimeLocal } from '@/utils/dates'

/**
 * CreateAssignment — classroom-scoped create and edit forms.
 *
 * `POST /assignments/classroom/{classroomId}` always creates a **draft**
 * (`docs/api-integration.md` §7.3 #13), so "Save and publish" chains that with
 * `POST /assignments/{id}/publish`. Editing uses `PUT /assignments/{id}`.
 *
 * `dueDate` must be a **future** ISO local date-time — the backend rejects
 * the past with 400, so the form checks it up front as well.
 */
const assignmentSchema = z
  .object({
    title: z.string().min(1, 'Title is required').max(255, 'Max 255 characters'),
    description: z.string().max(4000, 'Max 4000 characters').optional(),
    instructions: z.string().max(8000, 'Max 8000 characters').optional(),
    totalMarks: z
      .string()
      .min(1, 'Maximum marks are required')
      .refine((value) => Number(value) > 0, 'Maximum marks must be greater than 0'),
    dueDate: z.string().min(1, 'Due date and time are required'),
    submissionType: z.enum(['TEXT', 'FILE_UPLOAD', 'BOTH']),
  })
  .superRefine((values, ctx) => {
    if (values.dueDate && new Date(values.dueDate).getTime() <= Date.now()) {
      ctx.addIssue({
        code: 'custom',
        path: ['dueDate'],
        message: 'Due date must be in the future',
      })
    }
  })
type FormValues = z.infer<typeof assignmentSchema>

export default function CreateAssignment() {
  const { assignmentId, classroomId = '' } = useParams()
  const classroomPath = `/teacher/classrooms/${classroomId}`
  const isEdit = Boolean(assignmentId)
  useDocumentTitle(isEdit ? 'Edit assignment' : 'New assignment')

  const navigate = useNavigate()
  const toast = useToast()
  const queryClient = useQueryClient()

  const classroomQuery = useQuery({
    queryKey: ['classrooms', classroomId],
    queryFn: () => classroomService.getById(classroomId),
    enabled: !!classroomId,
    retry: false,
  })

  const assignmentQuery = useQuery({
    queryKey: ['assignments', assignmentId],
    queryFn: () => assignmentService.getById(assignmentId!),
    enabled: isEdit,
    retry: false,
  })

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(assignmentSchema),
    defaultValues: {
      title: '',
      description: '',
      instructions: '',
      totalMarks: '100',
      dueDate: '',
      submissionType: 'FILE_UPLOAD',
    },
  })

  // Reseed when editing.
  const seedKey = assignmentId ?? 'new'
  useEffect(() => {
    if (!isEdit || !assignmentQuery.data) return
    const assignment = assignmentQuery.data
    reset({
      title: assignment.title,
      description: assignment.description ?? '',
      instructions: assignment.instructions ?? '',
      totalMarks: String(assignment.totalMarks),
      dueDate: toDateTimeLocal(assignment.dueDate),
      submissionType: assignment.submissionType ?? 'TEXT',
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isEdit, seedKey, assignmentQuery.data])


  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: ['assignments'] })
    await queryClient.invalidateQueries({ queryKey: ['classrooms'] })
    await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  const mutation = useMutation({
    mutationFn: async (values: FormValues & { publish: boolean }) => {
      const payload = {
        title: values.title.trim(),
        description: values.description?.trim() || undefined,
        instructions: values.instructions?.trim() || undefined,
        totalMarks: Number(values.totalMarks),
        dueDate: `${values.dueDate}:00`,
        submissionType: values.submissionType,
      }

      if (isEdit) {
        return assignmentService.update(assignmentId!, payload)
      }

      const created = await assignmentService.create(classroomId, payload)
      return values.publish
        ? assignmentService.publish(created.id)
        : created
    },
    onSuccess: async (_data, variables) => {
      await invalidate()
      toast.success(
        isEdit
          ? 'Assignment updated'
          : variables.publish
            ? 'Assignment published — students can see it now'
            : 'Assignment saved as draft',
      )
      navigate(classroomPath)
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  if (assignmentQuery.isLoading || classroomQuery.isLoading) {
    return (
      <div className="space-y-4" aria-busy="true">
        <Skeleton variant="title" width="14rem" height="1.75rem" />
        <Skeleton variant="rect" height="22rem" />
      </div>
    )
  }

  if (assignmentQuery.error) {
    return (
      <div className="space-y-4">
        <BackButton onClick={() => navigate(classroomPath)} />
        <ErrorMessage
          size="lg"
          title="Could not load this assignment"
          message={
            assignmentQuery.error instanceof Error
              ? assignmentQuery.error.message
              : 'Unknown error'
          }
          onRetry={() => void assignmentQuery.refetch()}
        />
      </div>
    )
  }

  if (classroomQuery.error) {
    return (
      <ErrorMessage
        size="lg"
        title="Could not load this classroom"
        message={
          classroomQuery.error instanceof Error
            ? classroomQuery.error.message
            : 'Unknown error'
        }
        onRetry={() => void classroomQuery.refetch()}
      />
    )
  }

  if (!classroomId || classroomQuery.data?.id !== classroomId ||
      (isEdit && assignmentQuery.data?.classroomId !== classroomId)) {
    return <ErrorMessage message="Assignment unavailable in this classroom." />
  }

  const submit = (publish: boolean) =>
    handleSubmit((values) => mutation.mutate({ ...values, publish }))()


  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <BackButton onClick={() => navigate(classroomPath)} />
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-slate-900">
            {isEdit ? 'Edit assignment' : 'New assignment'}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {isEdit
              ? 'Update the work your students see. Publishing state does not change here.'
              : 'New assignments start as drafts — publish when you are ready for students to see them.'}
          </p>
        </div>
      </div>

      <form
        noValidate
        onSubmit={(event) => event.preventDefault()}
        className="max-w-3xl space-y-4 rounded-xl border border-slate-200 bg-white p-5 shadow-card"
      >
        {mutation.isError ? (
          <ErrorMessage message={getErrorMessage(mutation.error)} />
        ) : null}


        <p className="rounded-lg bg-primary-50 px-4 py-3 text-sm font-medium text-primary-800">
          Classroom: {classroomQuery.data.className}{classroomQuery.data.subject && ` · ${classroomQuery.data.subject}`}
        </p>
        <Input
          label="Title"
          placeholder="Photosynthesis lab report"
          error={errors.title?.message}
          required
          {...register('title')}
        />

        <Textarea
          label="Description"
          rows={3}
          placeholder="What students must do and how it will be marked."
          error={errors.description?.message}
          {...register('description')}
        />

        <Textarea
          label="Instructions"
          rows={5}
          placeholder="Step-by-step requirements, resources and submission format."
          error={errors.instructions?.message}
          {...register('instructions')}
        />

        <div className="grid gap-4 sm:grid-cols-2">
          <Input
            label="Total marks"
            type="number"
            min="1"
            step="1"
            error={errors.totalMarks?.message}
            required
            {...register('totalMarks')}
          />
          <Input
            label="Due date and time"
            type="datetime-local"
            hint="Must be in the future"
            error={errors.dueDate?.message}
            required
            {...register('dueDate')}
          />
        </div>

        <label className="block text-sm font-medium text-slate-700">Submission format
          <select className="mt-1.5 h-11 w-full rounded-lg border border-slate-300 bg-white px-3" {...register('submissionType')}>
            <option value="TEXT">Code / Written Text</option>
            <option value="FILE_UPLOAD">File Upload</option>
            {assignmentQuery.data?.submissionType === 'BOTH' && <option value="BOTH">Existing mixed submission</option>}
          </select>
        </label>

        <div className="flex flex-wrap gap-3 border-t border-slate-100 pt-4">
          {isEdit ? (
            <Button
              type="button"
              onClick={() => submit(false)}
              loading={mutation.isPending}
              leftIcon={<Save className="h-4 w-4" aria-hidden="true" />}
            >
              Save changes
            </Button>
          ) : (
            <>
              <Button
                type="button"
                variant="secondary"
                onClick={() => submit(false)}
                loading={mutation.isPending}
                leftIcon={<Save className="h-4 w-4" aria-hidden="true" />}
              >
                Save as Draft
              </Button>
              <Button
                type="button"
                onClick={() => submit(true)}
                loading={mutation.isPending}
                leftIcon={<Send className="h-4 w-4" aria-hidden="true" />}
              >
                Save and Publish
              </Button>
            </>
          )}
        </div>

      </form>

      {mutation.isSuccess ? (
        <p className="flex items-center gap-2 text-sm text-success-600">
          <Check className="h-4 w-4" aria-hidden="true" />
          Saved
        </p>
      ) : null}
    </div>
  )
}

function BackButton({ onClick }: { onClick: () => void }) {
  return (
    <Button
      variant="ghost"
      size="sm"
      className="-ml-2"
      leftIcon={<ArrowLeft className="h-4 w-4" aria-hidden="true" />}
      onClick={onClick}
    >
      Back to classroom
    </Button>
  )
}
