import { useEffect, useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ExternalLink, FileText, Send } from 'lucide-react'
import Button from '@/components/common/Button'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import Modal from '@/components/common/Modal'
import Textarea from '@/components/common/Textarea'
import { useToast } from '@/components/common/Toast'
import { getStatus, getErrorMessage, isNetworkError } from '@/services/api'
import { submissionService } from '@/services/submissionService'
import type { SubmissionResponse } from '@/types/submission'

/**
 * SubmitAssignmentModal — first submission **and** resubmission.
 *
 * The backend requires at least one of `textResponse` / `fileUrl` /
 * `externalLink` (enforced server-side too), so the submit button stays
 * disabled until one field has content.
 *
 * Mode is derived from `submission`:
 *   null → `POST /submissions/assignment/{assignmentId}`  (attempt #1)
 *   set  → `POST /submissions/{id}/resubmit`              (attempt N+1)
 *
 * Error copy (see `docs/api-integration.md` §7.4):
 *   422 graded / archived → the backend message, verbatim and specific
 *   409 already submitted  → "You have already submitted this assignment"
 *   400 empty form         → "Provide at least one response"
 *   transport              → "Unable to connect"
 */
export interface SubmitAssignmentModalProps {
  open: boolean
  onClose: () => void
  assignmentId: string
  submissionType?: 'TEXT' | 'FILE_UPLOAD' | 'BOTH'
  /** Existing submission → the modal switches to resubmit mode. */
  submission?: SubmissionResponse | null
  /** Called after a successful submit so the page can refetch. */
  onSaved: () => void
}

interface FormState {
  textResponse: string
  fileUrl: string
  externalLink: string
}

const EMPTY: FormState = { textResponse: '', fileUrl: '', externalLink: '' }

export default function SubmitAssignmentModal({
  open,
  onClose,
  assignmentId,
  submissionType = 'BOTH',
  submission = null,
  onSaved,
}: SubmitAssignmentModalProps) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [form, setForm] = useState<FormState>(EMPTY)
  const [error, setError] = useState<string | null>(null)
  const [file, setFile] = useState<File | null>(null)

  const isResubmit = submission !== null

  // Prefill the latest attempt when resubmitting; reset for a first attempt.
  useEffect(() => {
    if (!open) return
    setError(null)
    setFile(null)
    const attempt = submission?.latestAttempt
    setForm(
      attempt
        ? {
            textResponse: attempt.textResponse ?? '',
            fileUrl: attempt.fileUrl ?? '',
            externalLink: attempt.externalLink ?? '',
          }
        : EMPTY,
    )
  }, [open, submission])

  const mutation = useMutation({
    mutationFn: async (payload: FormState) => {
      const body = {
        textResponse: payload.textResponse.trim() || undefined,
        fileUrl: payload.fileUrl.trim() || undefined,
        externalLink: payload.externalLink.trim() || undefined,
      }
      return isResubmit
        ? submissionService.resubmit(submission.id, { ...body, file })
        : submissionService.submit(assignmentId, { ...body, file })
    },
    onSuccess: async () => {
      toast.success(
        isResubmit ? 'Resubmission recorded' : 'Submitted successfully',
      )
      await queryClient.invalidateQueries({ queryKey: ['submissions'] })
      await queryClient.invalidateQueries({ queryKey: ['planner', 'assignments'] })
      await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      await queryClient.invalidateQueries({ queryKey: ['feedback'] })
      onSaved()
      onClose()
    },
    onError: (mutationError) => setError(mapSubmitError(mutationError)),
  })

  const hasText = form.textResponse.trim().length > 0
  const hasContent = submissionType === 'TEXT' ? hasText : submissionType === 'FILE_UPLOAD' ? Boolean(file) : hasText || Boolean(file)

  const submit = (event: React.FormEvent) => {
    event.preventDefault()
    if (!hasContent) {
      setError(submissionType === 'FILE_UPLOAD' ? 'Choose a file to upload' : 'Provide text or choose a file')
      return
    }
    setError(null)
    mutation.mutate(form)
  }

  const update = (key: keyof FormState) => (event: { target: { value: string } }) => {
    setForm((current) => ({ ...current, [key]: event.target.value }))
    if (error) setError(null)
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      size="lg"
      title={isResubmit ? 'Resubmit assignment' : 'Submit assignment'}
      description={
        isResubmit
          ? `This creates attempt #${(submission?.attempts ?? 1) + 1}. Earlier attempts are kept in your history.`
          : submissionType === 'FILE_UPLOAD' ? 'Upload your project archive or document.' : submissionType === 'BOTH' ? 'Enter a response, upload a file, or provide both.' : 'Enter your code or written response.'
      }
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button
            type="submit"
            form="submit-assignment-form"
            loading={mutation.isPending}
            disabled={!hasContent}
            leftIcon={<Send className="h-4 w-4" aria-hidden="true" />}
          >
            {mutation.isPending
              ? 'Submitting…'
              : isResubmit
                ? 'Resubmit'
                : 'Submit assignment'}
          </Button>
        </>
      }
    >
      <form id="submit-assignment-form" onSubmit={submit} noValidate className="space-y-4">
        {error ? <ErrorMessage message={error} /> : null}

        {submissionType !== 'FILE_UPLOAD' ? <Textarea
          label="Text response"
          name="textResponse"
          value={form.textResponse}
          onChange={update('textResponse')}
          rows={6}
          maxLength={10_000}
          showCount
          placeholder="Write your answer here…"
          hint="Your main response — paste an essay, code or notes."
        /> : null}

        {submissionType !== 'TEXT' ? <div className="rounded-xl border-2 border-dashed border-slate-300 p-5 text-center">
          <label className="cursor-pointer text-sm font-medium text-primary-700">{file ? 'Replace file' : 'Choose a project file'}
            <input type="file" accept=".zip,.rar,.tar.gz,.pdf" className="sr-only" onChange={(event) => {
              const selected = event.target.files?.[0] ?? null
              if (selected && selected.size > 25 * 1024 * 1024) { setError('File must be 25 MB or smaller'); setFile(null); return }
              setFile(selected); setError(null)
            }} />
          </label>
          <p className="mt-1 text-xs text-slate-500">ZIP, RAR, TAR.GZ, or PDF · up to 25 MB</p>
          {file ? <p className="mt-2 text-sm text-slate-700">{file.name} · {(file.size / (1024 * 1024)).toFixed(2)} MB <button type="button" className="ml-2 text-danger-600 underline" onClick={() => setFile(null)}>Remove</button></p> : null}
        </div> : null}

        {submissionType !== 'FILE_UPLOAD' ? <Input
          label="File URL"
          name="fileUrl"
          type="url"
          value={form.fileUrl}
          onChange={update('fileUrl')}
          placeholder="https://drive.example.com/your-file"
          leftIcon={<FileText className="h-4 w-4" aria-hidden="true" />}
          maxLength={1000}
          hint="Link to a document, slide deck or repository (max 1000 characters)."
        /> : null}

        {submissionType !== 'FILE_UPLOAD' ? <Input
          label="External link"
          name="externalLink"
          type="url"
          value={form.externalLink}
          onChange={update('externalLink')}
          placeholder="https://your-portfolio.example.com/project"
          leftIcon={<ExternalLink className="h-4 w-4" aria-hidden="true" />}
          maxLength={1000}
          hint="Optional — a demo, video or write-up URL."
        /> : null}

        {!hasContent ? (
          <p className="text-xs text-slate-400">
            At least one field is required before you can submit.
          </p>
        ) : null}
      </form>
    </Modal>
  )
}

/** Backend message → user-facing copy for the submit/resubmit flow. */
export function mapSubmitError(error: unknown): string {
  if (isNetworkError(error)) return 'Unable to connect'
  const status = getStatus(error)
  if (status === 409) return 'You have already submitted this assignment'
  if (status === 400) return getErrorMessage(error)
  return getErrorMessage(error)
}
