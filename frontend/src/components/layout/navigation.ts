import type { LucideIcon } from 'lucide-react'
import {
  ClipboardList,
  CalendarDays,
  FileCheck2,
  LayoutDashboard,
  PenLine,
  School,
  ShieldCheck,
  Sparkles,
  User,
} from 'lucide-react'
import type { Role } from '@/types/common'

/**
 * Single source of truth for role navigation.
 *
 * Consumed by `Sidebar` (desktop), `MobileNavigation` (drawer) and `Header`
 * (breadcrumb fallback), so the three can never drift apart. Adding a page =
 * adding an entry here plus a `<Route>` in `routes/AppRoutes.tsx`.
 *
 * `end: true` marks index routes so `/student/classrooms` does not light up
 * the Dashboard link.
 */
export interface NavItem {
  to: string
  label: string
  icon: LucideIcon
  /** Exact-path matching (index routes only). */
  end?: boolean
}

/** One crumb in the Header breadcrumb trail. */
export interface Crumb {
  label: string
  /** Omitted → the crumb is not a link (current page). */
  to?: string
}

/** Student sidebar: Dashboard, My Classrooms, Assignments, Planner, Calendar,
 *  My Submissions, Profile. */
export const STUDENT_NAV: NavItem[] = [
  { to: '/student', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/student/classrooms', label: 'My Classrooms', icon: School },
  { to: '/student/assignments', label: 'Assignments', icon: ClipboardList },
  { to: '/student/plans', label: 'AI Study Planner', icon: Sparkles },
  { to: '/student/calendar', label: 'Study Calendar', icon: CalendarDays },
  { to: '/student/submissions', label: 'My Submissions', icon: FileCheck2 },
  { to: '/student/profile', label: 'Profile', icon: User },
]

/** Teacher sidebar: Dashboard, My Classrooms, Assignments, Submissions,
 *  Grading, Profile. */
export const TEACHER_NAV: NavItem[] = [
  { to: '/teacher', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/teacher/classrooms', label: 'My Classrooms', icon: School },
  { to: '/teacher/submissions', label: 'Submissions', icon: FileCheck2 },
  { to: '/teacher/grading', label: 'Grading', icon: PenLine },
  { to: '/teacher/profile', label: 'Profile', icon: User },
]

/** Administrator sidebar: account approvals and profile. */
export const ADMIN_NAV: NavItem[] = [
  { to: '/admin', label: 'Account Approvals', icon: ShieldCheck, end: true },
  { to: '/admin/profile', label: 'Profile', icon: User },
]

/** Nav list for a role; each role only sees its own links. */
export function navForRole(role: Role | null | undefined): NavItem[] {
  if (role === 'ADMIN') return ADMIN_NAV
  return role === 'TEACHER' ? TEACHER_NAV : STUDENT_NAV
}

/**
 * Breadcrumb fallback for pages that do not call `usePageCrumbs`:
 * the deepest nav item whose `to` prefixes the current pathname.
 */
export function resolveCrumbs(pathname: string, nav: NavItem[]): Crumb[] {
  const matches = nav.filter(
    (item) => pathname === item.to || pathname.startsWith(`${item.to}/`),
  )
  if (matches.length === 0) return []
  const active = matches.reduce((best, item) =>
    item.to.length > best.to.length ? item : best,
  )
  return [{ label: active.label, to: active.to }]
}
