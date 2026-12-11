import { useEffect } from 'react'
import { X } from 'lucide-react'
import { LogoutButton, NavLinks, SidebarBrand } from './Sidebar'
import { cn } from '@/utils/cn'

/**
 * MobileNavigation — slide-out drawer for <768px screens.
 *
 * Behaviour
 * ---------
 * - `md:hidden`: never rendered on tablet/desktop (the rail takes over)
 * - always mounted but `invisible` when closed, so the slide transition
 *   plays on open *and* close while the closed panel stays out of the
 *   tab order and the accessibility tree
 * - backdrop click, ✕ and any link follow all call `onClose`
 * - body scroll is locked while open (no background scroll-through)
 *
 * Content is identical to the desktop sidebar: same `NavLinks` + logout.
 */
export interface MobileNavigationProps {
  open: boolean
  onClose: () => void
}

export default function MobileNavigation({ open, onClose }: MobileNavigationProps) {
  // Close on route change is handled by DashboardLayout; here we only lock
  // scrolling and wire Escape.
  useEffect(() => {
    if (!open) return

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKeyDown)

    const previous = document.body.style.overflow
    document.body.style.overflow = 'hidden'

    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.body.style.overflow = previous
    }
  }, [open, onClose])

  return (
    <div
      className={cn(
        'fixed inset-0 z-40 md:hidden',
        open ? 'visible' : 'invisible',
      )}
      aria-hidden={!open}
    >
      {/* Backdrop */}
      <div
        onClick={onClose}
        className={cn(
          'absolute inset-0 bg-slate-900/50 transition-opacity',
          open ? 'opacity-100' : 'opacity-0',
        )}
      />

      {/* Panel */}
      <div
        role="dialog"
        aria-modal={open ? true : undefined}
        aria-label="Navigation menu"
        className={cn(
          'absolute inset-y-0 left-0 flex w-72 max-w-[85vw] flex-col border-r border-slate-200 bg-white shadow-xl transition-transform duration-200 ease-out',
          open ? 'translate-x-0' : '-translate-x-full',
        )}
      >
        <div className="relative">
          <SidebarBrand />
          <button
            type="button"
            onClick={onClose}
            aria-label="Close menu"
            className="absolute right-3 top-3 rounded-lg p-2 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
          >
            <X className="h-5 w-5" aria-hidden="true" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto px-3 py-4">
          <NavLinks onNavigate={onClose} />
        </div>

        <div className="border-t border-slate-200 p-3">
          <LogoutButton onLogout={onClose} />
        </div>
      </div>
    </div>
  )
}
