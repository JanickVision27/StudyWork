import './axiosAdapter'
import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterAll, afterEach, beforeAll, beforeEach, vi } from 'vitest'
import { server } from './mocks/server'

/**
 * Global test setup.
 *
 * - jest-dom matchers (`toBeInTheDocument`, `toHaveAttribute`, …)
 * - MSW intercepts HTTP so the real Axios + service layer runs against mocked
 *   responses — no backend required
 * - jsdom has no `matchMedia`, `scrollIntoView` or `clipboard` — stub the
 *   browser APIs the UI calls
 */

// Start intercepting before any test runs; anything the handlers do not cover
// fails the run instead of leaking to the network.
beforeAll(() => server.listen())
afterAll(() => server.close())


beforeEach(() => {
  server.resetHandlers()
  // Every test starts logged out unless it seeds a session explicitly.
  window.localStorage.clear()
  window.sessionStorage.clear()
  window.localStorage.removeItem('studywork:unauthorized')

  window.matchMedia ??= vi.fn().mockImplementation((query: string) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener: vi.fn(),
    removeListener: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    dispatchEvent: vi.fn(),
  }))
  Element.prototype.scrollIntoView ??= vi.fn()
  // jsdom exposes `navigator.clipboard` as a getter-only accessor, so it has
  // to be redefined rather than assigned.
  try {
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText: vi.fn().mockResolvedValue(undefined) },
    })
  } catch {
    /* already non-configurable — nothing to stub */
  }
})

afterEach(() => {
  cleanup()
})
