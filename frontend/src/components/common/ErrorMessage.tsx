import type { ReactNode } from 'react'
import { AlertCircle, RefreshCw } from 'lucide-react'
import { cn } from '@/utils/cn'

/**
 * ErrorMessage — inline error display.
 *
 * Variants
 * --------
 * tone : 'danger' (default) | 'warning' | 'info'
 * size : 'sm' (inline, default) | 'lg` (full block with retry action)
 *
 * Props
 * -----
 * message : the human-readable error text (already extracted from the API
 *           envelope's `errors[0]` / `message` by `services/api.ts`)
 * onRetry : optional → renders a "Try again" button
 * title   : optional heading for the large variant
 */
export interface ErrorMessageProps {
  message?: ReactNode
  title?: string
  tone?: 'danger' | 'warning' | 'info'
  size?: 'sm' | 'lg'
  onRetry?: () => void
  retryLabel?: string
  className?: string
}

const toneClasses = {
  danger: 'border-danger-200 bg-danger-50 text-danger-700',
  warning: 'border-warning-200 bg-warning-50 text-warning-700',
  info: 'border-primary-200 bg-primary-50 text-primary-700',
} as const

export default function ErrorMessage({
  message,
  title,
  tone = 'danger',
  size = 'sm',
  onRetry,
  retryLabel = 'Try again',
  className,
}: ErrorMessageProps) {
  if (!message && !title) return null

  const icon =
    tone === 'danger' ? (
      <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
    ) : tone === 'warning' ? (
      <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
    ) : (
      <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
    )

  if (size === 'lg') {
    return (
      <div
        role="alert"
        className={cn(
          'flex flex-col items-start gap-3 rounded-xl border px-4 py-4',
          toneClasses[tone],
          className,
        )}
      >
        <div className="flex items-start gap-2">
          {icon}
          <div>
            {title ? (
              <p className="text-sm font-semibold">{title}</p>
            ) : null}
            {message ? <p className="mt-0.5 text-sm">{message}</p> : null}
          </div>
        </div>
        {onRetry ? (
          <button
            type="button"
            onClick={onRetry}
            className="ml-6 inline-flex items-center gap-1.5 rounded-lg border border-current px-3 py-1.5 text-sm font-medium hover:bg-white/60"
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            {retryLabel}
          </button>
        ) : null}
      </div>
    )
  }

  return (
    <p
      role="alert"
      className={cn(
        'flex items-start gap-1.5 rounded-lg border px-3 py-2 text-sm',
        toneClasses[tone],
        className,
      )}
    >
      {icon}
      <span className="min-w-0 flex-1">
        {title ? <strong className="font-semibold">{title} </strong> : null}
        {message}
      </span>
      {onRetry ? (
        <button
          type="button"
          onClick={onRetry}
          className="shrink-0 font-medium underline underline-offset-2 hover:no-underline"
        >
          {retryLabel}
        </button>
      ) : null}
    </p>
  )
}
