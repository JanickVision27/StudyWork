import type { InputHTMLAttributes, ReactNode, Ref } from 'react'
import { AlertCircle } from 'lucide-react'
import { cn } from '@/utils/cn'

/**
 * Input — labelled text field with error state and optional icons.
 *
 * Props
 * -----
 * label      : visible field label (omitted → screen-only label via `srOnlyLabel`)
 * error      : error message; when set the border turns red and the message
 *              is rendered underneath (and linked via `aria-describedby`)
 * hint       : helper text shown when there is no error
 * leftIcon   / rightIcon : decorative icons inside the field
 * required   : shows the mandatory asterisk
 * `rest`     : forwarded to <input> (name, onChange, ref, …) so this component
 *              plugs straight into React Hook Form's `register()`.
 */
export interface InputProps extends InputHTMLAttributes<HTMLInputElement> {
  label?: string
  srOnlyLabel?: string
  error?: string
  hint?: string
  leftIcon?: ReactNode
  rightIcon?: ReactNode
  containerClassName?: string
  ref?: Ref<HTMLInputElement>
}

export default function Input({
  label,
  srOnlyLabel,
  error,
  hint,
  leftIcon,
  rightIcon,
  containerClassName,
  className,
  id,
  required,
  ref,
  'aria-describedby': ariaDescribedBy,
  ...rest
}: InputProps) {
  const inputId = id ?? rest.name
  const describedBy =
    error || hint
      ? [ariaDescribedBy, error ? `${inputId}-error` : null, !error && hint ? `${inputId}-hint` : null]
          .filter(Boolean)
          .join(' ')
      : ariaDescribedBy

  return (
    <div className={cn('w-full', containerClassName)}>
      {label ? (
        <label
          htmlFor={inputId}
          className="mb-1.5 block text-sm font-medium text-slate-700"
        >
          {label}
          {required ? (
            <span className="ml-0.5 text-danger-500" aria-hidden="true">
              *
            </span>
          ) : null}
        </label>
      ) : null}
      {srOnlyLabel ? (
        <label htmlFor={inputId} className="sr-only">
          {srOnlyLabel}
        </label>
      ) : null}

      <div className="relative">
        {leftIcon ? (
          <span className="pointer-events-none absolute inset-y-0 left-0 flex items-center pl-3 text-slate-400">
            {leftIcon}
          </span>
        ) : null}
        <input
          id={inputId}
          ref={ref}
          required={required}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
          className={cn(
            'block h-10 w-full rounded-lg border bg-white px-3 text-sm text-slate-900',
            'placeholder:text-slate-400',
            'focus:border-primary-500 focus:outline-none focus:ring-2 focus:ring-primary-100',
            'disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500',
            error
              ? 'border-danger-500 focus:border-danger-500 focus:ring-danger-100'
              : 'border-slate-300',
            leftIcon ? 'pl-9' : null,
            rightIcon ? 'pr-9' : null,
            className,
          )}
          {...rest}
        />
        {rightIcon ? (
          <span className="absolute inset-y-0 right-0 flex items-center pr-3 text-slate-400">
            {rightIcon}
          </span>
        ) : null}
      </div>

      {error ? (
        <p
          id={`${inputId}-error`}
          className="mt-1.5 flex items-start gap-1 text-sm text-danger-600"
        >
          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </p>
      ) : hint ? (
        <p id={`${inputId}-hint`} className="mt-1.5 text-sm text-slate-500">
          {hint}
        </p>
      ) : null}
    </div>
  )
}
