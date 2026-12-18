import { useEffect, useState } from 'react'
import { Hash, Loader2, School } from 'lucide-react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import Button from '@/components/common/Button'
import ErrorMessage from '@/components/common/ErrorMessage'
import Input from '@/components/common/Input'
import Modal from '@/components/common/Modal'
import { useToast } from '@/components/common/Toast'
import { classroomService } from '@/services/classroomService'
import { getStatus, isNetworkError } from '@/services/api'

/**
 * JoinClassroomModal — student enrolment by subject-based or legacy join code.
 *
 * Behaviour
 * ---------
 * - input is auto-uppercased and stripped of whitespace, but preserves the dash
 *   in new codes such as MATHS-7K2P9X
 * - submit accepts 6–40 characters; older codes without a dash remain valid
 * - success → toast "Joined successfully" and the classrooms query is
 *   invalidated so the list refreshes immediately
 *
 * Error copy is mapped from the backend envelope (see
 * `docs/api-integration.md` §7.2):
 *   404 → "Invalid join code"
 *   409 → "You are already a member"
 *   422 → "This classroom is no longer active"
 *   transport → "Unable to connect"
 */
export interface JoinClassroomModalProps {
  open: boolean
  onClose: () => void
}

/** Normalise whatever the user typed into a valid join code shape. */
function normalise(value: string): string {
  return value.replace(/\s/g, '').toUpperCase().slice(0, 40)
}

export function mapJoinError(error: unknown): string {
  if (isNetworkError(error)) return 'Unable to connect'
  const status = getStatus(error)
  if (status === 404) return 'Invalid join code'
  if (status === 409) return 'You are already a member'
  if (status === 422) return 'This classroom is no longer active'
  return error instanceof Error && error.message
    ? error.message
    : 'Unable to join the classroom'
}

export default function JoinClassroomModal({
  open,
  onClose,
}: JoinClassroomModalProps) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)

  // Reset the form each time the dialog opens.
  useEffect(() => {
    if (open) {
      setCode('')
      setError(null)
    }
  }, [open])

  const mutation = useMutation({
    mutationFn: (joinCode: string) => classroomService.join({ joinCode }),
    onSuccess: async () => {
      toast.success('Joined successfully')
      // Refresh every classroom-derived list (dashboard counts too).
      await queryClient.invalidateQueries({ queryKey: ['classrooms'] })
      await queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      onClose()
    },
    onError: (mutationError) => setError(mapJoinError(mutationError)),
  })

  const trimmed = code.trim()
  const valid = trimmed.length >= 6 && trimmed.length <= 40 &&
    /^[A-Z0-9]+(?:-[A-Z0-9]+)?$/.test(trimmed)

  const submit = (event: React.FormEvent) => {
    event.preventDefault()
    if (!valid) {
      setError('Enter the complete join code from your teacher, including its dash if shown')
      return
    }
    setError(null)
    mutation.mutate(trimmed)
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Join a classroom"
      description="Enter the join code your teacher shared with you."
      size="sm"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button
            type="submit"
            form="join-classroom-form"
            loading={mutation.isPending}
            disabled={!valid}
          >
            {mutation.isPending ? 'Joining…' : 'Join classroom'}
          </Button>
        </>
      }
    >
      <form id="join-classroom-form" onSubmit={submit} noValidate>
        <Input
          label="Join code"
          name="joinCode"
          value={code}
          onChange={(event) => {
            setCode(normalise(event.target.value))
            if (error) setError(null)
          }}
          placeholder="MATHS-7K2P9X"
          autoComplete="off"
          autoCapitalize="characters"
          spellCheck={false}
          maxLength={40}
          containerClassName="[&_input]:font-mono [&_input]:tracking-[0.12em]"
          leftIcon={<Hash className="h-4 w-4" aria-hidden="true" />}
          error={error ?? undefined}
          hint={
            error
              ? undefined
              : 'Include the subject prefix and dash, for example MATHS-7K2P9X. Older codes without a dash still work.'
          }
          required
        />

        {mutation.isPending ? (
          <p className="mt-3 flex items-center gap-2 text-sm text-slate-500">
            <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
            Checking the code…
          </p>
        ) : null}

        {mutation.isError && !error ? (
          <div className="mt-3">
            <ErrorMessage message={mapJoinError(mutation.error)} />
          </div>
        ) : null}
      </form>

      <p className="mt-4 flex items-start gap-2 rounded-lg bg-slate-50 px-3 py-2.5 text-xs leading-5 text-slate-500">
        <School className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
        Ask your teacher for the code — it is shown on their classroom card.
      </p>
    </Modal>
  )
}
