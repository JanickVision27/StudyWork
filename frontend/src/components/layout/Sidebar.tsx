import StudentGuideModal from "./StudentGuideModal.jsx"
import { GraduationCap, LogOut } from 'lucide-react'
import { NavLink, useNavigate } from 'react-router-dom'
import { useAuth } from '@/context/AuthContext'
import { navForRole, type NavItem } from './navigation'
import { cn } from '@/utils/cn'

/**
 * Sidebar — persistent desktop navigation.
 *
 * Responsive contract (see `DashboardLayout`):
 *   ≥1024px (lg)  full sidebar, `w-64`, icon **and** label
 *   768–1023px   icon-only rail, `w-16`, label hidden + native `title` tooltip
 *   <768px       `hidden` — the hamburger opens `MobileNavigation` instead
 *
 * The collapse is pure CSS (no JS breakpoint listener), so it can never
 * disagree with the layout that reserves space for it.
 *
 * Props: none required — role, links and logout come from context.
 */
export function Sidebar() {
  return (
    <aside
      aria-label="Primary"
      className="fixed inset-y-0 left-0 z-30 hidden w-16 flex-col border-r border-slate-200 bg-white md:flex lg:w-64"
    >
      <SidebarBrand />
      <div className="flex-1 overflow-y-auto px-2 py-4">
        <NavLinks collapsed />
      </div>
      <div className="border-t border-slate-200 p-2">
        <LogoutButton collapsed />
      </div>
    </aside>
  )
}

/** Brand block — icon always, wordmark from `lg` up. */
export function SidebarBrand() {
  return (
    <div className="flex h-16 shrink-0 items-center justify-center gap-2 border-b border-slate-200 px-3 lg:justify-start">
      <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-primary-600 text-white">
        <GraduationCap className="h-5 w-5" aria-hidden="true" />
      </span>
      <span className="hidden truncate text-lg font-semibold tracking-tight text-slate-900 lg:block">
        StudyWork
      </span>
    </div>
  )
}

/**
 * The link list itself — shared by the desktop sidebar and the mobile drawer
 * so both always show the same role-specific entries.
 *
 * `collapsed` only affects presentation (centred icons, `title` tooltips);
 * the drawer passes `collapsed={false}` for full-width labelled rows.
 */
export function NavLinks({
  collapsed = false,
  onNavigate,
}: {
  collapsed?: boolean
  /** Called after a link is followed (the drawer closes itself). */
  onNavigate?: () => void
}) {
  const { role } = useAuth()
  const items: NavItem[] = navForRole(role)

  return (
    <ul className="space-y-1">
      {items.map((item) => {
        const Icon = item.icon
        return (
          <li key={item.to}>
            <NavLink
              to={item.to}
              end={item.end}
              onClick={onNavigate}
              title={collapsed ? item.label : undefined}
              className={({ isActive }) =>
                cn(
                  'flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors',
                  'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary-500',
                  collapsed ? 'justify-center lg:justify-start' : 'justify-start',
                  isActive
                    ? 'bg-primary-50 text-primary-700'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
                )
              }
            >
              <Icon className="h-5 w-5 shrink-0" aria-hidden="true" />
              <span
                className={cn(
                  'truncate',
                  collapsed && 'hidden lg:block',
                )}
              >
                {item.label}
              </span>
              {collapsed ? (
                <span className="sr-only">{item.label}</span>
              ) : null}
            </NavLink>
          </li>
        )
      })}
      {role === "STUDENT" && <li><StudentGuideModal collapsed={collapsed} /></li>}
    </ul>
  )
}

/** Logout control used at the bottom of the sidebar and in the drawer. */
export function LogoutButton({
  collapsed = false,
  onLogout,
  className,
}: {
  collapsed?: boolean
  onLogout?: () => void
  className?: string
}) {
  const { logout } = useAuth()
  const navigate = useNavigate()

  const handle = () => {
    // `logout()` clears storage/state and already redirects to /login.
    logout()
    navigate('/login', { replace: true })
    onLogout?.()
  }

  return (
    <button
      type="button"
      onClick={handle}
      title={collapsed ? 'Log out' : undefined}
      className={cn(
        'flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-600 transition-colors',
        'hover:bg-danger-50 hover:text-danger-700',
        'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-danger-500',
        collapsed ? 'justify-center lg:justify-start' : 'justify-start',
        className,
      )}
    >
      <LogOut className="h-5 w-5 shrink-0" aria-hidden="true" />
      <span className={cn('truncate', collapsed && 'hidden lg:block')}>
        Log out
      </span>
      {collapsed ? <span className="sr-only">Log out</span> : null}
    </button>
  )
}

export default Sidebar
