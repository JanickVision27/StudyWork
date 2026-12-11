import { Loader2 } from 'lucide-react'
import { cn } from '@/utils/cn'

/**
 * Loader — indeterminate spinner.
 *
 * Props
 * -----
 * size : 'sm' (16px) | 'md' (24px, default) | 'lg' (40px)
 * label: accessible text; rendered centred underneath when `showLabel`
 * full : centres the spinner in the remaining viewport space (page loader)
 */
export interface LoaderProps {
  size?: 'sm' | 'md' | 'lg'
  label?: string
  showLabel?: boolean
  full?: boolean
  className?: string
}

const sizeClasses = {
  sm: 'h-4 w-4',
  md: 'h-6 w-6',
  lg: 'h-10 w-10',
} as const

export default function Loader({
  size = 'md',
  label = 'Loading',
  showLabel = false,
  full = false,
  className,
}: LoaderProps) {
  const spinner = (
    <Loader2
      className={cn('animate-spin text-primary-600', sizeClasses[size])}
      aria-hidden="true"
    />
  )

  if (!showLabel && !full) {
    return (
      <span className={cn('inline-flex items-center', className)} role="status">
        <span className="sr-only">{label}</span>
        {spinner}
      </span>
    )
  }

  return (
    <div
      role="status"
      className={cn(
        'flex flex-col items-center justify-center gap-3 text-slate-500',
        full && 'min-h-[50vh] w-full',
        className,
      )}
    >
      <span className="sr-only">{label}</span>
      {spinner}
      {showLabel ? <p className="text-sm">{label}…</p> : null}
    </div>
  )
}
