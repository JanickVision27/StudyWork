import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { describe, expect, it } from 'vitest'
import { server } from './mocks/server'
import { student as studentSession } from './mocks/handlers'
import MyClassrooms from '@/pages/student/MyClassrooms'
import StudentAssignments from '@/pages/student/StudentAssignments'
import StudyTasks from '@/pages/student/StudyTasks'
import {
  BASE,
  assignment,
  classroom,
  ok,
  renderApp,
  renderWithProviders,
  task,
} from './utils'

/** Student suite — assignment list/details, study-task CRUD, join a classroom. */
const student = studentSession

describe('assignment list', () => {
  it('renders the published assignments for the student', async () => {
    renderWithProviders(<StudentAssignments />, {
      route: '/student/assignments',
      user: student,
    })

    expect(await screen.findByText(assignment.title)).toBeInTheDocument()
    // The classroom filter is built from `GET /classrooms`.
    expect(
      await screen.findByRole('option', { name: classroom.className }),
    ).toBeInTheDocument()
    // Submission state per row comes from `GET /submissions/my/assignment/{id}`.
    expect(await screen.findByText('Submitted')).toBeInTheDocument()
  })

  it('shows the assignment details page for a single assignment', async () => {
    renderApp('/student/assignments/a-1', { user: student })

    expect(
      await screen.findByRole('heading', { name: assignment.title }),
    ).toBeInTheDocument()
    expect(await screen.findByText(assignment.description)).toBeInTheDocument()
  })
})

describe('study task CRUD', () => {
  it('lists the student study tasks', async () => {
    renderWithProviders(<StudyTasks />, { route: '/student/tasks', user: student })

    expect(await screen.findByText(task.title)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /new task/i })).toBeInTheDocument()
  })

  it('validates the create-task form before sending anything', async () => {
    const user = userEvent.setup()
    renderWithProviders(<StudyTasks />, { route: '/student/tasks', user: student })

    await user.click(await screen.findByRole('button', { name: /new task/i }))
    await user.click(
      within(screen.getByRole('dialog')).getByRole('button', { name: /create task/i }),
    )

    expect(await screen.findByText('Title is required')).toBeInTheDocument()
    // The dialog stays open — nothing was posted.
    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })

  it('creates a task and then deletes it behind a confirm dialog', async () => {
    const user = userEvent.setup()
    let created: unknown = null
    let deleted = 0
    server.use(
      http.post(`${BASE}/study-tasks`, async ({ request }) => {
        created = await request.json()
        return ok({ ...task, id: 't-new', title: 'Revise waves' }, 'Task created')
      }),
      http.delete(`${BASE}/study-tasks/t-1`, () => {
        deleted += 1
        return ok(null, 'Task deleted')
      }),
    )

    renderWithProviders(<StudyTasks />, { route: '/student/tasks', user: student })
    await screen.findByText(task.title)

    // --- Create -------------------------------------------------------
    await user.click(screen.getByRole('button', { name: /new task/i }))
    const dialog = screen.getByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^title/i), 'Revise waves')
    await user.click(within(dialog).getByRole('button', { name: /create task/i }))

    expect(await screen.findByText('Task created')).toBeInTheDocument()
    await waitFor(() => expect(created).toMatchObject({ title: 'Revise waves' }))

    // --- Delete (confirm dialog required) -----------------------------
    await user.click(screen.getByRole('button', { name: /^delete$/i }))
    expect(await screen.findByText('Delete this task?')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /delete task/i }))
    expect(await screen.findByText('Task deleted')).toBeInTheDocument()
    await waitFor(() => expect(deleted).toBe(1))
  })
})

describe('join a classroom', () => {
  it('accepts a subject-based code and preserves its dash', async () => {
    const user = userEvent.setup()
    let joined: unknown = null
    server.use(
      http.post(`${BASE}/classrooms/join`, async ({ request }) => {
        joined = await request.json()
        return ok(classroom, 'Joined successfully')
      }),
    )

    renderWithProviders(<MyClassrooms />, { route: '/student/classrooms', user: student })
    await user.click(await screen.findByRole('button', { name: /join classroom/i }))
    const dialog = await screen.findByRole('dialog')
    const submit = within(dialog).getByRole('button', { name: /join classroom/i })
    const input = within(dialog).getByLabelText(/^join code/i)

    await user.type(input, 'maths-7k2p9x')
    expect(input).toHaveValue('MATHS-7K2P9X')
    expect(submit).toBeEnabled()
    await user.click(submit)

    expect(await screen.findByText('Joined successfully')).toBeInTheDocument()
    await waitFor(() => expect(joined).toEqual({ joinCode: 'MATHS-7K2P9X' }))
  })

  it('continues to accept a legacy six-character code', async () => {
    const user = userEvent.setup()
    let joined: unknown = null
    server.use(
      http.post(`${BASE}/classrooms/join`, async ({ request }) => {
        joined = await request.json()
        return ok(classroom, 'Joined successfully')
      }),
    )

    renderWithProviders(<MyClassrooms />, { route: '/student/classrooms', user: student })
    await user.click(await screen.findByRole('button', { name: /join classroom/i }))
    const dialog = await screen.findByRole('dialog')
    const submit = within(dialog).getByRole('button', { name: /join classroom/i })
    const input = within(dialog).getByLabelText(/^join code/i)

    await user.type(input, 'abc')
    expect(submit).toBeDisabled()
    await user.type(input, 'def')
    expect(submit).toBeEnabled()
    await user.click(submit)

    expect(await screen.findByText('Joined successfully')).toBeInTheDocument()
    await waitFor(() => expect(joined).toEqual({ joinCode: 'ABCDEF' }))
  })
})
