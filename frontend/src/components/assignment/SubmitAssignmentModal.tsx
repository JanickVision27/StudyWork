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
  submission = null,
  onSaved,
}: SubmitAssignmentModalProps) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [form, setForm] = useState<FormState>(EMPTY)
  const [error, setError] = useState<string | null>(null)

  const isResubmit = submission !== null

  // Prefill the latest attempt when resubmitting; reset for a first attempt.
  useEffect(() => {
    if (!open) return
    setError(null)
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
        ? submissionService.resubmit(submission.id, body)
        : submissionService.submit(assignmentId, body)
    },
    onSuccess: async () => {
      toast.success(
        isResubmit ? 'Resubmission recorded' : 'Submitted successfully',
      )
      await queryClient.invalidateQueries({ queryKey: ['submissions'] })
      await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      await queryClient.invalidateQueries({ queryKey: ['feedback'] })
      onSaved()
      onClose()
    },
    onError: (mutationError) => setError(mapSubmitError(mutationError)),
  })

  const hasContent =
    form.textResponse.trim().length > 0 ||
    form.fileUrl.trim().length > 0 ||
    form.externalLink.trim().length > 0

  const submit = (event: React.FormEvent) => {
    event.preventDefault()
    if (!hasContent) {
      setError('Provide at least one response')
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
          : 'Provide at least one of the three fields below — text, a file link or an external link.'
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

        <Textarea
          label="Text response"
          name="textResponse"
          value={form.textResponse}
          onChange={update('textResponse')}
          rows={6}
          maxLength={10_000}
          showCount
          placeholder="Write your answer here…"
          hint="Your main response — paste an essay, code or notes."
        />

        <Input
          label="File URL"
          name="fileUrl"
          type="url"
          value={form.fileUrl}
          onChange={update('fileUrl')}
          placeholder="https://drive.example.com/your-file"
          leftIcon={<FileText className="h-4 w-4" aria-hidden="true" />}
          maxLength={1000}
          hint="Link to a document, slide deck or repository (max 1000 characters)."
        />

        <Input
          label="External link"
          name="externalLink"
          type="url"
          value={form.externalLink}
          onChange={update('externalLink')}
          placeholder="https://your-portfolio.example.com/project"
          leftIcon={<ExternalLink className="h-4 w-4" aria-hidden="true" />}
          maxLength={1000}
          hint="Optional — a demo, video or write-up URL."
        />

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
