import { createContext, useContext, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import type { Crumb } from '@/components/layout/navigation'

/**
 * Header breadcrumb state.
 *
 * `DashboardLayout` owns the provider; any page can declare its trail with
 * `usePageCrumbs([{ label: 'Assignments', to: '/student/assignments' },
 * { label: 'Details' }])`. Pages that stay silent get the automatic
 * nav-derived crumb from `resolveCrumbs`.
 *
 * The context has a safe default so hooks never crash when a component is
 * rendered outside the layout (e.g. in isolation during development).
 */
export interface LayoutContextValue {
  crumbs: Crumb[]
  setCrumbs: (crumbs: Crumb[]) => void
}

const LayoutContext = createContext<LayoutContextValue>({
  crumbs: [],
  setCrumbs: () => {},
})

export function LayoutProvider({ children }: { children: ReactNode }) {
  const [crumbs, setCrumbs] = useState<Crumb[]>([])
  const value = useMemo(() => ({ crumbs, setCrumbs }), [crumbs])
  return (
    <LayoutContext.Provider value={value}>{children}</LayoutContext.Provider>
  )
}

export function useLayout(): LayoutContextValue {
  return useContext(LayoutContext)
}

/**
 * Publish a breadcrumb trail for as long as the calling component is mounted.
 *
 * The array identity changes every render, so the effect is keyed on the
 * serialised labels/targets instead — otherwise this would loop forever.
 */
export function usePageCrumbs(crumbs: Crumb[]): void {
  const { setCrumbs } = useLayout()
  const key = crumbs.map((crumb) => `${crumb.label}>${crumb.to ?? ''}`).join('|')

  useEffect(() => {
    setCrumbs(
      key.split('|').map((entry) => {
        const [label, to] = entry.split('>')
        return to ? { label, to } : { label }
      }),
    )
    return () => setCrumbs([])
    // `key` is the stable representation of `crumbs`; re-running on every
    // render would reset the header constantly.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, setCrumbs])
}
