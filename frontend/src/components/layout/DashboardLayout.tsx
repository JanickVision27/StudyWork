import { useEffect, useState } from 'react'
import { Outlet, useLocation } from 'react-router-dom'
import { LayoutProvider } from '@/context/LayoutContext'
import Header from './Header'
import MobileNavigation from './MobileNavigation'
import Sidebar from './Sidebar'

/**
 * DashboardLayout — the authenticated shell wrapping every student and
 * teacher route (`/student/*`, `/teacher/*` in `routes/AppRoutes.tsx`).
 *
 * Composition: `Sidebar` (rail) + `Header` (sticky) + `<main>` outlet, with
 * `MobileNavigation` layered on top for small screens.
 *
 * Responsive matrix
 * -----------------
 * | Breakpoint        | Sidebar            | Navigation            |
 * |-------------------|--------------------|-----------------------|
 * | ≥1024px (lg)      | full `w-64`        | always visible        |
 * | 768–1023px (md)   | icon-only `w-16`   | always visible        |
 * | <768px            | hidden             | hamburger → drawer    |
 *
 * The `md:pl-16 lg:pl-64` gutter mirrors the rail exactly, so the header
 * and content never sit underneath it — and `overflow-x-hidden` on the root
 * guarantees no horizontal scrollbar from the off-canvas drawer.
 *
 * `LayoutProvider` lives here so pages can declare breadcrumbs, and the
 * drawer closes itself on every route change.
 */
export default function DashboardLayout() {
  const [mobileOpen, setMobileOpen] = useState(false)
  const location = useLocation()

  // Any navigation dismisses the drawer.
  useEffect(() => {
    setMobileOpen(false)
  }, [location.pathname])

  return (
    <LayoutProvider>
      <div className="min-h-screen overflow-x-hidden bg-surface">
        <Sidebar />
        <MobileNavigation open={mobileOpen} onClose={() => setMobileOpen(false)} />

        <div className="flex min-h-screen flex-col md:pl-16 lg:pl-64">
          <Header onMenuClick={() => setMobileOpen(true)} />

          <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6">
            <Outlet />
          </main>
        </div>
      </div>
    </LayoutProvider>
  )
}
