import { cn } from '@/utils/cn'

/**
 * Skeleton — loading placeholder shapes.
 *
 * Props
 * -----
 * variant : 'text' (default) | 'title' | 'circle' | 'rect' | 'card'
 * width / height : any CSS length; sensible defaults per variant
 * lines    : number of text lines (variant='text' only) — last line is 60% wide
 *
 * Usage: mirror the real layout so content swap causes no layout shift.
 *   <Skeleton variant="title" width="60%" />
 *   <Skeleton variant="text" lines={3} />
 */
export interface SkeletonProps {
  variant?: 'text' | 'title' | 'circle' | 'rect' | 'card'
  width?: string | number
  height?: string | number
  lines?: number
  className?: string
}

const variantDefaults = {
  text: { height: '0.875rem', width: '100%' },
  title: { height: '1.25rem', width: '45%' },
  circle: { height: '2.5rem', width: '2.5rem' },
  rect: { height: '8rem', width: '100%' },
  card: { height: '7.5rem', width: '100%' },
} as const

export default function Skeleton({
  variant = 'text',
  width,
  height,
  lines = 1,
  className,
}: SkeletonProps) {
  const defaults = variantDefaults[variant]
  const resolvedWidth = width ?? defaults.width
  const resolvedHeight = height ?? defaults.height
  const isCircle = variant === 'circle'

  const base = cn(
    'animate-pulse bg-slate-200',
    isCircle ? 'rounded-full' : 'rounded-md',
    className,
  )

  if (variant === 'text' && lines > 1) {
    return (
      <div className="flex flex-col gap-2" aria-hidden="true">
        {Array.from({ length: lines }, (_, index) => (
          <span
            key={index}
            className={base}
            style={{
              width: index === lines - 1 ? '60%' : resolvedWidth,
              height: resolvedHeight,
            }}
          />
        ))}
      </div>
    )
  }

  return (
    <span
      className={cn(base, 'block')}
      style={{ width: resolvedWidth, height: resolvedHeight }}
      aria-hidden="true"
    />
  )
}

/** Convenience wrapper: a stack of card-shaped skeletons for grid layouts. */
export function SkeletonGrid({ count = 6 }: { count?: number }) {
  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" aria-hidden="true">
      {Array.from({ length: count }, (_, index) => (
        <div
          key={index}
          className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"
        >
          <Skeleton variant="title" width="70%" />
          <div className="mt-4">
            <Skeleton variant="text" lines={2} />
          </div>
          <div className="mt-4 flex gap-2">
            <Skeleton variant="rect" height="1.25rem" width="4.5rem" />
            <Skeleton variant="rect" height="1.25rem" width="3.5rem" />
          </div>
        </div>
      ))}
    </div>
  )
}
