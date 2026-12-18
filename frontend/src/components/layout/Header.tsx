import StudentGuideModal from "./StudentGuideModal.jsx"
import { useEffect, useRef, useState } from 'react'
import { ChevronDown, LogOut, Menu, User as UserIcon } from 'lucide-react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import Badge from '@/components/common/Badge'
import NotificationBell from '@/components/layout/NotificationBell'
import { useAuth } from '@/context/AuthContext'
import { useLayout } from '@/context/LayoutContext'
import { navForRole, resolveCrumbs } from './navigation'
import { cn } from '@/utils/cn'

/**
 * Header — sticky top bar above the main content.
 *
 * Contents (left → right)
 * -----------------------
 * - hamburger (`md:hidden`) → opens `MobileNavigation`
 * - breadcrumb trail: the page-declared `usePageCrumbs` list when present,
 *   otherwise derived from the active nav item (`resolveCrumbs`)
 * - current user name + role badge
 * - profile dropdown: **View profile** and **Log out**
 *
 * Dropdown closes on outside click, Escape, blur and route change.
 */
export interface HeaderProps {
  /** Opens the mobile drawer (wired to the hamburger). */
  onMenuClick: () => void
}

export default function Header({ onMenuClick }: HeaderProps) {
  const { user, role, logout } = useAuth()
  const { crumbs } = useLayout()
  const location = useLocation()
  const navigate = useNavigate()

  const [menuOpen, setMenuOpen] = useState(false)
  const [avatarFailed, setAvatarFailed] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)

  // Close the dropdown whenever the route changes.
  useEffect(() => setMenuOpen(false), [location.pathname])
  useEffect(() => setAvatarFailed(false), [user?.profileImageUrl])

  // Close on outside click.
  useEffect(() => {
    if (!menuOpen) return
    const onPointerDown = (event: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(event.target as Node)) {
        setMenuOpen(false)
      }
    }
    document.addEventListener('mousedown', onPointerDown)
    return () => document.removeEventListener('mousedown', onPointerDown)
  }, [menuOpen])

  // Close on Escape.
  useEffect(() => {
    if (!menuOpen) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setMenuOpen(false)
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [menuOpen])

  const trail = crumbs.length > 0 ? crumbs : resolveCrumbs(location.pathname, navForRole(role))
  const initials = (user?.name ?? '?')
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase())
    .join('')

  const handleLogout = () => {
    setMenuOpen(false)
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <header className="sticky top-0 z-20 border-b border-slate-200 bg-white/95 backdrop-blur">
      <div className="flex h-16 items-center justify-between gap-3 px-4 sm:px-6">
        {/* Left: menu trigger + breadcrumbs / page title */}
        <div className="flex min-w-0 items-center gap-3">
          <button
            type="button"
            onClick={onMenuClick}
            aria-label="Open menu"
            className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 hover:text-slate-700 md:hidden"
          >
            <Menu className="h-5 w-5" aria-hidden="true" />
          </button>

          <nav aria-label="Breadcrumb" className="min-w-0">
            <ol className="flex min-w-0 items-center gap-1.5 text-sm">
              {trail.map((crumb, index) => {
                const isLast = index === trail.length - 1
                return (
                  <li
                    key={`${crumb.label}-${index}`}
                    className="flex min-w-0 items-center gap-1.5"
                  >
                    {index > 0 ? (
                      <span className="text-slate-300" aria-hidden="true">
                        /
                      </span>
                    ) : null}
                    {crumb.to && !isLast ? (
                      <Link
                        to={crumb.to}
                        className="truncate text-slate-500 hover:text-primary-600"
                      >
                        {crumb.label}
                      </Link>
                    ) : (
                      <span
                        className={cn(
                          'truncate',
                          isLast
                            ? 'font-semibold text-slate-900'
                            : 'text-slate-500',
                        )}
                        aria-current={isLast ? 'page' : undefined}
                      >
                        {crumb.label}
                      </span>
                    )}
                  </li>
                )
              })}
              {trail.length === 0 ? (
                <li className="font-semibold text-slate-900">StudyWork</li>
              ) : null}
            </ol>
          </nav>
        </div>

        {/* Right: notifications + identity + dropdown */}
        <div className="flex shrink-0 items-center gap-3">
          {role === "STUDENT" && <StudentGuideModal />}
          <NotificationBell />
          <div className="hidden text-right sm:block">
            <p className="max-w-[14rem] truncate text-sm font-medium leading-4 text-slate-900">
              {user?.name}
            </p>
            <p className="max-w-[14rem] truncate text-xs leading-4 text-slate-500">
              {user?.email}
            </p>
          </div>

          {role ? <Badge status={role} /> : null}

          <div className="relative" ref={menuRef}>
            <button
              type="button"
              onClick={() => setMenuOpen((open) => !open)}
              aria-haspopup="menu"
              aria-expanded={menuOpen}
              aria-label="Account menu"
              className="flex items-center gap-1.5 rounded-full border border-slate-200 bg-white p-1 pr-2 text-sm hover:bg-slate-50"
            >
              {user?.profileImageUrl && !avatarFailed ? <img src={user.profileImageUrl} alt="" onError={() => setAvatarFailed(true)} className="h-8 w-8 rounded-full object-cover" /> : <span className="flex h-8 w-8 items-center justify-center rounded-full bg-gradient-to-br from-primary-600 to-indigo-800 text-xs font-semibold text-white">{initials || '?'}</span>}
              <ChevronDown
                className={cn(
                  'h-4 w-4 text-slate-400 transition-transform',
                  menuOpen && 'rotate-180',
                )}
                aria-hidden="true"
              />
            </button>

            {menuOpen ? (
              <div
                role="menu"
                className="absolute right-0 mt-2 w-56 overflow-hidden rounded-xl border border-slate-200 bg-white shadow-lg animate-swipe-in"
              >
                <div className="border-b border-slate-100 px-4 py-3">
                  <p className="truncate text-sm font-semibold text-slate-900">
                    {user?.name}
                  </p>
                  <p className="truncate text-xs text-slate-500">
                    {user?.email}
                  </p>
                </div>

                <Link
                  to={role === 'ADMIN' ? '/admin/profile' : role === 'TEACHER' ? '/teacher/profile' : '/student/profile'}
                  role="menuitem"
                  onClick={() => setMenuOpen(false)}
                  className="flex items-center gap-2 px-4 py-2.5 text-sm text-slate-700 hover:bg-slate-50"
                >
                  <UserIcon className="h-4 w-4 text-slate-400" aria-hidden="true" />
                  View profile
                </Link>

                <button
                  type="button"
                  role="menuitem"
                  onClick={handleLogout}
                  className="flex w-full items-center gap-2 border-t border-slate-100 px-4 py-2.5 text-sm text-danger-600 hover:bg-danger-50"
                >
                  <LogOut className="h-4 w-4" aria-hidden="true" />
                  Log out
                </button>
              </div>
            ) : null}
          </div>
        </div>
      </div>
    </header>
  )
}
