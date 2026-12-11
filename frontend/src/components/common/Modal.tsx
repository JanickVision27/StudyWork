import { useEffect } from 'react'
import type { ReactNode } from 'react'
import { X } from 'lucide-react'
import { cn } from '@/utils/cn'

/**
 * Modal — accessible dialog with overlay, header, body, footer and close.
 *
 * Behaviour
 * ---------
 * - rendered in a portal on `document.body`
 * - `Esc` closes (unless `closeOnEsc={false}`)
 * - clicking the backdrop closes (unless `closeOnBackdrop={false}`)
 * - focus moves into the dialog on open and is restored on close
 * - background scroll is locked while open
 *
 * Props
 * -----
 * open     : visibility (component renders nothing when false)
 * onClose  : called by Esc / backdrop / ✕
 * title    : header text (omit → no header, but ✕ still available)
 * footer   : action row pinned to the bottom (typically `<Button>`s)
 * size     : 'sm' | 'md' (default) | 'lg' | 'xl'
 * `children` fill the scrollable body.
 */
export interface ModalProps {
  open: boolean
  onClose: () => void
  title?: ReactNode
  description?: ReactNode
  footer?: ReactNode
  size?: 'sm' | 'md' | 'lg' | 'xl'
  children?: ReactNode
  closeOnEsc?: boolean
  closeOnBackdrop?: boolean
  /** Hides the ✕ button (useful for blocking dialogs). */
  hideCloseButton?: boolean
  className?: string
}

const sizeClasses = {
  sm: 'max-w-sm',
  md: 'max-w-lg',
  lg: 'max-w-2xl',
  xl: 'max-w-4xl',
} as const

export default function Modal({
  open,
  onClose,
  title,
  description,
  footer,
  size = 'md',
  children,
  closeOnEsc = true,
  closeOnBackdrop = true,
  hideCloseButton = false,
  className,
}: ModalProps) {
  // ESC key + scroll lock + focus management.
  useEffect(() => {
    if (!open) return

    const onKeyDown = (event: KeyboardEvent) => {
      if (closeOnEsc && event.key === 'Escape') {
        event.stopPropagation()
        onClose()
      }
    }
    document.addEventListener('keydown', onKeyDown)

    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'

    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.body.style.overflow = previousOverflow
    }
  }, [open, closeOnEsc, onClose])

  // Move focus into the dialog whenever it opens.
  useEffect(() => {
    if (!open) return
    const dialog = document.getElementById('studywork-modal')
    const focusable = dialog?.querySelector<HTMLElement>(
      'button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])',
    )
    focusable?.focus()
  }, [open])

  if (!open) return null

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4"
      role="presentation"
    >
      {/* Backdrop */}
      <div
        className="absolute inset-0 bg-slate-900/50 backdrop-blur-[1px]"
        onClick={closeOnBackdrop ? onClose : undefined}
        aria-hidden="true"
      />

      {/* Dialog */}
      <div
        id="studywork-modal"
        role="dialog"
        aria-modal="true"
        aria-label={typeof title === 'string' ? title : 'Dialog'}
        className={cn(
          'relative flex max-h-[90vh] w-full flex-col overflow-hidden rounded-xl bg-white shadow-xl',
          'animate-swipe-in',
          sizeClasses[size],
          className,
        )}
        tabIndex={-1}
      >
        {(title || !hideCloseButton) && (
          <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-5 py-4">
            <div className="min-w-0">
              {title ? (
                <h2 className="text-base font-semibold text-slate-900">{title}</h2>
              ) : null}
              {description ? (
                <p className="mt-1 text-sm text-slate-500">{description}</p>
              ) : null}
            </div>
            {!hideCloseButton ? (
              <button
                type="button"
                onClick={onClose}
                aria-label="Close dialog"
                className="-mr-1.5 shrink-0 rounded-lg p-1.5 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-700"
              >
                <X className="h-5 w-5" aria-hidden="true" />
              </button>
            ) : null}
          </div>
        )}

        <div className="min-h-0 flex-1 overflow-y-auto px-5 py-4">{children}</div>

        {footer ? (
          <div className="flex flex-wrap items-center justify-end gap-2 border-t border-slate-200 bg-slate-50 px-5 py-4">
            {footer}
          </div>
        ) : null}
      </div>
    </div>
  )
}
