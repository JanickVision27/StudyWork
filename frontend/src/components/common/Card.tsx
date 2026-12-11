import type { HTMLAttributes, ReactNode } from 'react'
import { cn } from '@/utils/cn'

/**
 * Card — the standard white surface container.
 *
 * Visual spec (per design system): white background, `rounded-xl`,
 * `shadow-card` (subtle shadow-sm), hairline `slate-200` border.
 *
 * Variants
 * --------
 * padding : 'none' | 'sm' | 'md' (default) | 'lg'
 * hover  : adds a hover lift — used by list/grid cards
 * as     : element to render (`div` default, or `article`/`li`/`section`)
 *
 * All other props are forwarded to the underlying element.
 */
export interface CardProps extends HTMLAttributes<HTMLDivElement> {
  padding?: 'none' | 'sm' | 'md' | 'lg'
  hover?: boolean
}

const paddingClasses = {
  none: '',
  sm: 'p-4',
  md: 'p-5',
  lg: 'p-6',
} as const

export default function Card({
  padding = 'md',
  hover = false,
  className,
  children,
  ...rest
}: CardProps) {
  return (
    <div
      className={cn(
        'rounded-xl border border-slate-200 bg-white shadow-card',
        hover &&
          'transition-shadow hover:-translate-y-0.5 hover:shadow-md hover:ring-1 hover:ring-primary-100',
        paddingClasses[padding],
        className,
      )}
      {...rest}
    >
      {children}
    </div>
  )
}

/** Card header helper — title + optional action, keeps spacing consistent. */
export function CardHeader({
  title,
  description,
  action,
  className,
}: {
  title: ReactNode
  description?: ReactNode
  action?: ReactNode
  className?: string
}) {
  return (
    <div className={cn('mb-4 flex items-start justify-between gap-3', className)}>
      <div className="min-w-0">
        <h3 className="truncate text-base font-semibold text-slate-900">{title}</h3>
        {description ? (
          <p className="mt-0.5 text-sm text-slate-500">{description}</p>
        ) : null}
      </div>
      {action ? <div className="shrink-0">{action}</div> : null}
    </div>
  )
}
