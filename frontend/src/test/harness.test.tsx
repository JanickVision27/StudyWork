import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { renderApp, renderWithProviders } from './utils'
import StudentAssignments from '@/pages/student/StudentAssignments'
import Login from '@/pages/auth/Login'

/**
 * Harness smoke test — proves the Vitest + RTL + MSW stack works before the
 * feature suites run (jsdom, `@/` alias, jest-dom matchers, Axios→MSW).
 */
describe('test harness', () => {
  it('renders a public page', () => {
    renderWithProviders(<Login />, { route: '/login' })
    expect(screen.getByRole('heading', { name: /welcome back/i })).toBeInTheDocument()
  })

  it('intercepts Axios through MSW', async () => {
    renderWithProviders(<StudentAssignments />, { route: '/student/assignments' })
    expect(
      await screen.findByText('Photosynthesis lab report'),
    ).toBeInTheDocument()
  })

  it('redirects an anonymous visitor to /login', async () => {
    renderApp('/student')
    expect(await screen.findByRole('heading', { name: /welcome back/i })).toBeInTheDocument()
  })
})
