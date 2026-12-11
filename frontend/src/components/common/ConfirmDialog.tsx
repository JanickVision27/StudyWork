import type { ReactNode } from 'react'
import { AlertTriangle } from 'lucide-react'
import Button from '@/components/common/Button'
import Modal from '@/components/common/Modal'

/**
 * ConfirmDialog — confirmation modal for destructive/irreversible actions.
 *
 * Props
 * -----
 * title        : dialog heading (e.g. "Delete classroom?")
 * message      : explains exactly what will happen
 * confirmLabel : default "Confirm"
 * cancelLabel  : default "Cancel"
 * destructive  : red confirm button + warning icon (default true)
 * loading      : disables both buttons while the action is in flight
 * onConfirm    : async-safe — the caller toggles `loading`
 *
 * Assumption (documented): the dialog does not close itself; the caller
 * closes it after the mutation settles (`onClose`), so errors can be shown
 * in place.
 */
export interface ConfirmDialogProps {
  open: boolean
  onClose: () => void
  onConfirm: () => void
  title: string
  message: ReactNode
  confirmLabel?: string
  cancelLabel?: string
  destructive?: boolean
  loading?: boolean
}

export default function ConfirmDialog({
  open,
  onClose,
  onConfirm,
  title,
  message,
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  destructive = true,
  loading = false,
}: ConfirmDialogProps) {
  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      size="sm"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={loading}>
            {cancelLabel}
          </Button>
          <Button
            variant={destructive ? 'danger' : 'primary'}
            onClick={onConfirm}
            loading={loading}
          >
            {confirmLabel}
          </Button>
        </>
      }
    >
      <div className="flex items-start gap-3">
        <span
          className={
            destructive
              ? 'flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-danger-50 text-danger-600'
              : 'flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-primary-50 text-primary-600'
          }
          aria-hidden="true"
        >
          <AlertTriangle className="h-5 w-5" />
        </span>
        <div className="text-sm leading-6 text-slate-600">{message}</div>
      </div>
    </Modal>
  )
}
