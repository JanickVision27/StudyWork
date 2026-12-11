import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { AlertCircle, CheckCircle2, Info, X, XCircle } from 'lucide-react'
import { cn } from '@/utils/cn'

/**
 * Toast — transient notification system (success / error / info / warning).
 *
 * Usage
 * -----
 *   <ToastProvider>            // mounted once in App.tsx
 *     …
 *     const toast = useToast()
 *     toast.success('Classroom created')
 *     toast.error('Invalid join code')
 *
 * Behaviour: auto-dismiss after `duration` ms (4000 default, 5000 for
 * errors — always inside the 3-5 s window),
 * stacked top-right, dismissible with ✕, `role="status"`/`alert` for
 * screen readers, rendered through a portal so it escapes any stacking
 * context.
 */
export type ToastTone = 'success' | 'error' | 'info' | 'warning'

export interface ToastItem {
  id: string
  tone: ToastTone
  message: string
  /** Optional action rendered next to the message. */
  action?: { label: string; onClick: () => void }
}

export interface ToastApi {
  success: (message: string, action?: ToastItem['action']) => string
  error: (message: string, action?: ToastItem['action']) => string
  info: (message: string, action?: ToastItem['action']) => string
  warning: (message: string, action?: ToastItem['action']) => string
  dismiss: (id: string) => void
}

const ToastContext = createContext<ToastApi | null>(null)

const toneConfig: Record<
  ToastTone,
  { icon: ReactNode; classes: string; label: string }
> = {
  success: {
    icon: <CheckCircle2 className="h-5 w-5 text-success-600" aria-hidden="true" />,
    classes: 'border-success-100 bg-success-50',
    label: 'Success',
  },
  error: {
    icon: <XCircle className="h-5 w-5 text-danger-600" aria-hidden="true" />,
    classes: 'border-danger-100 bg-danger-50',
    label: 'Error',
  },
  warning: {
    icon: <AlertCircle className="h-5 w-5 text-warning-600" aria-hidden="true" />,
    classes: 'border-warning-100 bg-warning-50',
    label: 'Warning',
  },
  info: {
    icon: <Info className="h-5 w-5 text-primary-600" aria-hidden="true" />,
    classes: 'border-primary-100 bg-primary-50',
    label: 'Info',
  },
}

let counter = 0

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<ToastItem[]>([])
  // Keep timer handles so unmount can clear them all.
  const timers = useRef<Map<string, number>>(new Map())

  const dismiss = useCallback((id: string) => {
    setToasts((current) => current.filter((toast) => toast.id !== id))
    const timer = timers.current.get(id)
    if (timer !== undefined) {
      window.clearTimeout(timer)
      timers.current.delete(id)
    }
  }, [])

  const push = useCallback(
    (tone: ToastTone, message: string, action?: ToastItem['action']) => {
      counter += 1
      const id = `toast-${counter}`
      setToasts((current) => [...current.slice(-4), { id, tone, message, action }])
      // Brief: auto-dismiss after 3-5 seconds — errors get the full 5 s.
      const duration = tone === 'error' ? 5000 : 4000
      timers.current.set(
        id,
        window.setTimeout(() => dismiss(id), duration),
      )
      return id
    },
    [dismiss],
  )

  const api = useMemo<ToastApi>(
    () => ({
      success: (message, action) => push('success', message, action),
      error: (message, action) => push('error', message, action),
      info: (message, action) => push('info', message, action),
      warning: (message, action) => push('warning', message, action),
      dismiss,
    }),
    [push, dismiss],
  )

  // Clear all pending timers when the provider unmounts.
  useEffect(
    () => () => {
      timers.current.forEach((timer) => window.clearTimeout(timer))
      timers.current.clear()
    },
    [],
  )

  return (
    <ToastContext.Provider value={api}>
      {children}
      <ToastViewport toasts={toasts} onDismiss={dismiss} />
    </ToastContext.Provider>
  )
}

function ToastViewport({
  toasts,
  onDismiss,
}: {
  toasts: ToastItem[]
  onDismiss: (id: string) => void
}) {
  if (toasts.length === 0) return null
  if (typeof document === 'undefined') return null

  return createPortal(
    <div
      className="pointer-events-none fixed right-4 top-4 z-[100] flex w-[min(24rem,calc(100vw-2rem))] flex-col gap-2"
      aria-live="polite"
      aria-label="Notifications"
    >
      {toasts.map((toast) => {
        const config = toneConfig[toast.tone]
        return (
          <div
            key={toast.id}
            role={toast.tone === 'error' ? 'alert' : 'status'}
            className={cn(
              'pointer-events-auto flex items-start gap-3 rounded-xl border px-4 py-3 shadow-md animate-swipe-in',
              config.classes,
            )}
          >
            <span className="shrink-0">{config.icon}</span>
            <div className="min-w-0 flex-1">
              <p className="text-sm font-medium text-slate-800">{toast.message}</p>
              {toast.action ? (
                <button
                  type="button"
                  onClick={() => {
                    toast.action?.onClick()
                    onDismiss(toast.id)
                  }}
                  className="mt-1 text-sm font-semibold text-primary-600 hover:underline"
                >
                  {toast.action.label}
                </button>
              ) : null}
            </div>
            <button
              type="button"
              onClick={() => onDismiss(toast.id)}
              aria-label={`Dismiss ${config.label.toLowerCase()} notification`}
              className="-mr-1 shrink-0 rounded p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>
        )
      })}
    </div>,
    document.body,
  )
}

/** Access the toast API. Must be used inside `<ToastProvider>`. */
export function useToast(): ToastApi {
  const context = useContext(ToastContext)
  if (!context) {
    throw new Error('useToast must be used within a <ToastProvider>')
  }
  return context
}
