import type { ReactNode } from 'react'
import { cn } from '@/utils/cn'
import Card from '@/components/common/Card'

/**
 * StatCard — single KPI tile for the dashboards.
 *
 * Props
 * -----
 * label   : metric name (e.g. "Pending grading")
 * value   : formatted number/string (the caller formats, e.g. `87%`)
 * icon    : lucide icon rendered in a tinted square
 * hint    : secondary line under the value
 * tone    : accent colour of the icon tile — 'indigo' (default),
 *           'success', 'warning', 'danger', 'info'
 * loading : renders skeleton bars instead of the value
 *
 * Structural shape (not a backend DTO): the dashboard responses provide the
 * raw numbers, the caller converts them to display strings.
 */
export interface StatCardProps {
  label: string
  value: ReactNode
  icon?: ReactNode
  hint?: ReactNode
  tone?: 'indigo' | 'success' | 'warning' | 'danger' | 'info'
  loading?: boolean
  className?: string
}

const toneClasses = {
  indigo: 'bg-primary-50 text-primary-600',
  success: 'bg-success-50 text-success-600',
  warning: 'bg-warning-50 text-warning-600',
  danger: 'bg-danger-50 text-danger-600',
  info: 'bg-sky-50 text-sky-600',
} as const

export default function StatCard({
  label,
  value,
  icon,
  hint,
  tone = 'indigo',
  loading = false,
  className,
}: StatCardProps) {
  return (
    <Card className={cn('flex items-start gap-4', className)}>
      {icon ? (
        <span
          className={cn(
            'flex h-11 w-11 shrink-0 items-center justify-center rounded-xl',
            toneClasses[tone],
          )}
          aria-hidden="true"
        >
          {icon}
        </span>
      ) : null}

      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium text-slate-500">{label}</p>
        {loading ? (
          <div className="mt-1.5 h-7 w-16 animate-pulse rounded bg-slate-200" />
        ) : (
          <p className="mt-0.5 truncate text-2xl font-semibold tabular-nums text-slate-900">
            {value}
          </p>
        )}
        {hint ? (
          <p className="mt-1 truncate text-xs text-slate-500">{hint}</p>
        ) : null}
      </div>
    </Card>
  )
}
