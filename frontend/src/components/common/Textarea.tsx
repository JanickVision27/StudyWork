import type { ReactNode, Ref, TextareaHTMLAttributes } from 'react'
import { AlertCircle } from 'lucide-react'
import { cn } from '@/utils/cn'

/**
 * Textarea — multi-line input with the same label/error contract as `Input`.
 *
 * Extra props
 * -----------
 * label / error / hint : identical semantics to `Input`
 * maxLength           : renders a live `used / max` counter when provided
 * autoGrow            : grows with the content (used for submission bodies)
 * `rest`              : forwarded to <textarea> (React Hook Form compatible)
 */
export interface TextareaProps
  extends TextareaHTMLAttributes<HTMLTextAreaElement> {
  label?: string
  error?: string
  hint?: string
  leftIcon?: ReactNode
  containerClassName?: string
  /** Show a character counter driven by `value`/`defaultValue`. */
  showCount?: boolean
  ref?: Ref<HTMLTextAreaElement>
}

export default function Textarea({
  label,
  error,
  hint,
  containerClassName,
  className,
  id,
  required,
  showCount = false,
  maxLength,
  ref,
  'aria-describedby': ariaDescribedBy,
  ...rest
}: TextareaProps) {
  const fieldId = id ?? rest.name
  const currentLength =
    typeof rest.value === 'string' ? rest.value.length : undefined

  const describedBy =
    error || hint || showCount
      ? [
          ariaDescribedBy,
          error ? `${fieldId}-error` : null,
          !error && hint ? `${fieldId}-hint` : null,
          showCount ? `${fieldId}-count` : null,
        ]
          .filter(Boolean)
          .join(' ')
      : ariaDescribedBy

  return (
    <div className={cn('w-full', containerClassName)}>
      <div className="mb-1.5 flex items-baseline justify-between gap-2">
        {label ? (
          <label htmlFor={fieldId} className="text-sm font-medium text-slate-700">
            {label}
            {required ? (
              <span className="ml-0.5 text-danger-500" aria-hidden="true">
                *
              </span>
            ) : null}
          </label>
        ) : (
          <span />
        )}
        {showCount && maxLength ? (
          <span
            id={`${fieldId}-count`}
            className="text-xs tabular-nums text-slate-400"
          >
            {currentLength ?? 0} / {maxLength}
          </span>
        ) : null}
      </div>

      <textarea
        id={fieldId}
        ref={ref}
        required={required}
        maxLength={maxLength}
        rows={rest.rows ?? 4}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy}
        className={cn(
          'block w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900',
          'placeholder:text-slate-400',
          'focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100',
          'disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500',
          error
            ? 'border-danger-500 focus:border-danger-500 focus:ring-danger-100'
            : 'border-slate-300',
          className,
        )}
        {...rest}
      />

      {error ? (
        <p
          id={`${fieldId}-error`}
          className="mt-1.5 flex items-start gap-1 text-sm text-danger-600"
        >
          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </p>
      ) : hint ? (
        <p id={`${fieldId}-hint`} className="mt-1.5 text-sm text-slate-500">
          {hint}
        </p>
      ) : null}
    </div>
  )
}
