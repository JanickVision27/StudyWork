import type { ReactNode, Ref, SelectHTMLAttributes } from 'react'
import { AlertCircle, ChevronDown } from 'lucide-react'
import { cn } from '@/utils/cn'

/** Option shape accepted by `Select`. */
export interface SelectOption {
  value: string
  label: string
  disabled?: boolean
}

/**
 * Select — styled native <select> dropdown.
 *
 * Props
 * -----
 * label / error / hint : same contract as `Input`
 * options              : declarative list; ignored when `children` are given
 * placeholder          : adds a disabled first option (`value=""`)
 * `rest`               : forwarded to <select> (React Hook Form compatible)
 */
export interface SelectProps extends SelectHTMLAttributes<HTMLSelectElement> {
  label?: string
  error?: string
  hint?: string
  options?: SelectOption[]
  placeholder?: string
  containerClassName?: string
  leadingIcon?: ReactNode
  ref?: Ref<HTMLSelectElement>
}

export default function Select({
  label,
  error,
  hint,
  options,
  placeholder,
  containerClassName,
  className,
  id,
  required,
  children,
  ref,
  'aria-describedby': ariaDescribedBy,
  ...rest
}: SelectProps) {
  const fieldId = id ?? rest.name
  const describedBy =
    error || hint
      ? [
          ariaDescribedBy,
          error ? `${fieldId}-error` : null,
          !error && hint ? `${fieldId}-hint` : null,
        ]
          .filter(Boolean)
          .join(' ')
      : ariaDescribedBy

  return (
    <div className={cn('w-full', containerClassName)}>
      {label ? (
        <label htmlFor={fieldId} className="mb-1.5 block text-sm font-medium text-slate-700">
          {label}
          {required ? (
            <span className="ml-0.5 text-danger-500" aria-hidden="true">
              *
            </span>
          ) : null}
        </label>
      ) : null}

      <div className="relative">
        <select
          id={fieldId}
          ref={ref}
          required={required}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
          className={cn(
            'block h-10 w-full appearance-none rounded-lg border bg-white px-3 pr-9 text-sm text-slate-900',
            'focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100',
            'disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500',
            error
              ? 'border-danger-500 focus:border-danger-500 focus:ring-danger-100'
              : 'border-slate-300',
            className,
          )}
          {...rest}
        >
          {placeholder ? (
            <option value="" disabled>
              {placeholder}
            </option>
          ) : null}
          {options?.map((option) => (
            <option key={option.value} value={option.value} disabled={option.disabled}>
              {option.label}
            </option>
          ))}
          {children}
        </select>
        <ChevronDown
          className="pointer-events-none absolute inset-y-0 right-3 my-auto h-4 w-4 text-slate-400"
          aria-hidden="true"
        />
      </div>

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
