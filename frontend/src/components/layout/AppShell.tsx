import { useState } from 'react'
import { GraduationCap, LogOut, Menu, X } from 'lucide-react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import Badge from '@/components/common/Badge'
import { useAuth } from '@/context/AuthContext'
import { cn } from '@/utils/cn'

/**
 * AppShell — authenticated chrome: brand, role navigation, account menu.
 *
 * Rendered as the layout route for `/student/*` and `/teacher/*`
 * (see `routes/AppRoutes.tsx`), so every protected screen inherits it.
 *
 * `NAV_ITEMS` is the single place where routes are declared for the sidebar;
 * a later step adds an entry here when it ships the matching page.
 */
export interface NavItem {
  to: string
  label: string
  /** Exact-match highlighting (used for the index route). */
  end?: boolean
}

/** Navigation entries per role — only paths that exist in AppRoutes. */
export const NAV_ITEMS: Record<'STUDENT' | 'TEACHER', NavItem[]> = {
  STUDENT: [{ to: '/student', label: 'Dashboard', end: true }],
  TEACHER: [{ to: '/teacher', label: 'Dashboard', end: true }],
}

export default function AppShell() {
  const { user, role, logout } = useAuth()
  const navigate = useNavigate()
  const [mobileOpen, setMobileOpen] = useState(false)

  const items: NavItem[] = NAV_ITEMS[role ?? 'STUDENT']

  const handleLogout = () => {
    // `logout()` clears storage + state and redirects to /login.
    logout()
    navigate('/login', { replace: true })
  }

  const nav = (
    <nav className="flex flex-col gap-1" aria-label="Main">
      {items.map((item) => (
        <NavLink
          key={item.to}
          to={item.to}
          end={item.end}
          onClick={() => setMobileOpen(false)}
          className={({ isActive }) =>
            cn(
              'rounded-lg px-3 py-2 text-sm font-medium transition-colors',
              isActive
                ? 'bg-primary-50 text-primary-700'
                : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
            )
          }
        >
          {item.label}
        </NavLink>
      ))}
    </nav>
  )

  return (
    <div className="flex min-h-screen flex-col bg-surface">
      <header className="sticky top-0 z-40 border-b border-slate-200 bg-white">
        <div className="mx-auto flex h-16 w-full max-w-7xl items-center justify-between gap-4 px-4 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 lg:hidden"
              onClick={() => setMobileOpen((open) => !open)}
              aria-label={mobileOpen ? 'Close menu' : 'Open menu'}
              aria-expanded={mobileOpen}
            >
              {mobileOpen ? (
                <X className="h-5 w-5" aria-hidden="true" />
              ) : (
                <Menu className="h-5 w-5" aria-hidden="true" />
              )}
            </button>

            <span className="flex items-center gap-2">
              <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-primary-600 text-white">
                <GraduationCap className="h-5 w-5" aria-hidden="true" />
              </span>
              <span className="text-lg font-semibold tracking-tight text-slate-900">
                StudyWork
              </span>
            </span>

            <span className="hidden sm:block">
              <Badge status={role ?? 'STUDENT'} />
            </span>
          </div>

          <div className="flex items-center gap-3">
            <div className="hidden text-right sm:block">
              <p className="text-sm font-medium leading-4 text-slate-900">
                {user?.name}
              </p>
              <p className="text-xs leading-4 text-slate-500">{user?.email}</p>
            </div>
            <button
              type="button"
              onClick={handleLogout}
              className="inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-700 shadow-sm hover:bg-slate-50"
            >
              <LogOut className="h-4 w-4" aria-hidden="true" />
              <span className="hidden sm:inline">Log out</span>
            </button>
          </div>
        </div>

        {mobileOpen ? (
          <div className="border-t border-slate-200 px-4 py-3 lg:hidden">{nav}</div>
        ) : null}
      </header>

      <div className="mx-auto flex w-full max-w-7xl flex-1 gap-6 px-4 py-6 sm:px-6">
        <aside className="hidden w-52 shrink-0 lg:block">
          <div className="sticky top-24">{nav}</div>
        </aside>

        <main className="min-w-0 flex-1">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
