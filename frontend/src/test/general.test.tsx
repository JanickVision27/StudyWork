import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { describe, expect, it } from 'vitest'
import { server } from './mocks/server'
import { student as studentSession } from './mocks/handlers'
import StudentAssignments from '@/pages/student/StudentAssignments'
import {
  BASE,
  assignment,
  fail,
  paged,
  renderApp,
  renderWithProviders,
} from './utils'

/**
 * General suite — the global page states (loading / empty / error + retry)
 * and shell navigation. Every test drives the real service layer through MSW.
 */
const student = studentSession

describe('global page states', () => {
  it('shows a skeleton while the list is loading', async () => {
    server.use(
      http.get(`${BASE}/assignments`, async () => {
        await new Promise((resolve) => setTimeout(resolve, 400))
        return paged([assignment])
      }),
    )

    renderWithProviders(<StudentAssignments />, {
      route: '/student/assignments',
      user: student,
    })

    expect(await screen.findByLabelText(/loading assignments/i)).toBeInTheDocument()
    expect(await screen.findByText(assignment.title)).toBeInTheDocument()
  })

  it('shows a meaningful empty state with an action button', async () => {
    server.use(http.get(`${BASE}/assignments`, () => paged([])))

    renderWithProviders(<StudentAssignments />, {
      route: '/student/assignments',
      user: student,
    })

    expect(await screen.findByText('No assignments available')).toBeInTheDocument()
    expect(await screen.findByText(/once your teachers publish work/i)).toBeInTheDocument()
    expect(
      await screen.findByRole('button', { name: /^refresh$/i }),
    ).toBeInTheDocument()
  })

  it('shows an error with a working retry', async () => {
    const user = userEvent.setup()
    let shouldFail = true
    server.use(
      http.get(`${BASE}/assignments`, () =>
        shouldFail ? fail(500, 'The server fell over') : paged([assignment]),
      ),
    )

    renderWithProviders(<StudentAssignments />, {
      route: '/student/assignments',
      user: student,
    })

    expect(await screen.findByText('Could not load assignments')).toBeInTheDocument()
    expect(await screen.findByText('The server fell over')).toBeInTheDocument()

    shouldFail = false
    await user.click(screen.getByRole('button', { name: /try again/i }))

    expect(await screen.findByText(assignment.title)).toBeInTheDocument()
    expect(screen.queryByText('Could not load assignments')).toBeNull()
  })
})

describe('shell navigation', () => {
  it('moves between sections from the sidebar', async () => {
    const user = userEvent.setup()
    renderApp('/student', { user: student })

    const links = await screen.findAllByRole('link', { name: /assignments/i }, { timeout: 5000 })
    expect(links.length).toBeGreaterThan(0)

    await user.click(links[0])
    await waitFor(() => expect(document.title).toBe('Assignments · StudyWork'))
    expect(await screen.findByLabelText(/^search$/i)).toBeInTheDocument()
  })

  it('shows every student navigation entry', async () => {
    renderApp('/student', { user: student })

    for (const label of [
      'Dashboard',
      'My Classrooms',
      'Assignments',
      'AI Study Planner',
      'Study Calendar',
      'My Submissions',
      'Profile',
    ]) {
      expect(
        await screen.findAllByRole('link', { name: new RegExp(label, 'i') }),
      ).not.toHaveLength(0)
    }
    expect(screen.queryByRole('link', { name: 'Study Tasks' })).not.toBeInTheDocument()
  })
})
