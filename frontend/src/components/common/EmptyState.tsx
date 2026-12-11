import type { ReactNode } from 'react'
import { cn } from '@/utils/cn'

/**
 * EmptyState — shown when a list/query returns zero items (or a section has
 * no content yet).
 *
 * Props
 * -----
 * icon       : lucide icon element (rendered in a soft indigo circle)
 * title      : headline
 * description: supporting sentence
 * action     : primary call-to-action (usually a `<Button>`)
 * size       : 'md' (default) | 'sm' for inline/nested empties
 */
export interface EmptyStateProps {
  icon?: ReactNode
  title: string
  description?: ReactNode
  action?: ReactNode
  size?: 'sm' | 'md'
  className?: string
}

export default function EmptyState({
  icon,
  title,
  description,
  action,
  size = 'md',
  className,
}: EmptyStateProps) {
  const isSmall = size === 'sm'

  return (
    <div
      className={cn(
        'flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-300 bg-white text-center',
        isSmall ? 'px-4 py-8' : 'px-6 py-14',
        className,
      )}
    >
      {icon ? (
        <span
          className={cn(
            'flex items-center justify-center rounded-full bg-primary-50 text-primary-600',
            isSmall ? 'h-10 w-10' : 'h-14 w-14',
          )}
          aria-hidden="true"
        >
          {icon}
        </span>
      ) : null}

      <h3
        className={cn(
          'mt-4 font-semibold text-slate-900',
          isSmall ? 'text-sm' : 'text-base',
        )}
      >
        {title}
      </h3>
      {description ? (
        <p
          className={cn(
            'mt-1 max-w-md text-slate-500',
            isSmall ? 'text-xs' : 'text-sm leading-6',
          )}
        >
          {description}
        </p>
      ) : null}
      {action ? <div className="mt-5">{action}</div> : null}
    </div>
  )
}
