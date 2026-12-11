import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import CreateAssignment from '@/pages/teacher/CreateAssignment'
import TeacherClassrooms from '@/pages/teacher/TeacherClassrooms'
import { classroom, renderApp, renderWithProviders } from './utils'
import { teacher as teacherSession } from './mocks/handlers'

/** Teacher suite — assignment creation, grading and classroom creation forms. */
const teacher = teacherSession

describe('assignment creation form', () => {
  it('validates every required field before saving a draft', async () => {
    const user = userEvent.setup()
    renderWithProviders(<CreateAssignment />, {
      route: '/teacher/assignments/new',
      user: teacher,
    })

    // Wait for `GET /classrooms` to populate the dropdown — without it the
    // "Save as Draft" button is legitimately disabled.
    await screen.findByRole('option', { name: classroom.className })

    // The form pre-fills 100 marks, so clear it to exercise that rule too.
    await user.clear(screen.getByLabelText(/^total marks/i))
    await user.click(screen.getByRole('button', { name: /save as draft/i }))

    expect(await screen.findByText('Title is required')).toBeInTheDocument()
    // The classroom dropdown is flagged invalid too (its placeholder text is
    // identical to the error copy, so assert on `aria-invalid` instead).
    expect(screen.getByLabelText(/^classroom/i)).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByText('Maximum marks are required')).toBeInTheDocument()
    expect(screen.getByText('Due date and time are required')).toBeInTheDocument()
    // No POST left the browser.
    expect(screen.queryByText(/assignment saved|saved/i)).toBeNull()
  })
})

describe('grading form', () => {
  it('requires marks and feedback, and rejects marks outside the range', async () => {
    const user = userEvent.setup()
    // Needs the real route table: the page reads `:submissionId`.
    renderApp('/teacher/grading/s-1', { user: teacher })

    // Everything the page depends on: submission, assignment, attempts,
    // existing feedback and the classroom member list.
    const marks = await screen.findByLabelText(/^marks awarded/i)
    await screen.findByLabelText(/^feedback/i)
    const submit = screen.getByRole('button', { name: /submit grade/i })

    // Marks outside the assignment's 0…totalMarks window: shown inline, live,
    // and the submit button stays disabled so a bad grade can never be sent.
    await user.type(marks, '150')
    expect(await screen.findByText('Must be between 0 and 100')).toBeInTheDocument()
    expect(submit).toBeDisabled()

    // In range but no written feedback → the form rejects the submission.
    await user.clear(marks)
    await user.type(marks, '80')
    expect(submit).toBeEnabled()
    await user.click(submit)
    expect(await screen.findByText('Feedback is required')).toBeInTheDocument()
  })
})

describe('classroom creation form', () => {
  it('requires a classroom name', async () => {
    const user = userEvent.setup()
    renderWithProviders(<TeacherClassrooms />, {
      route: '/teacher/classrooms',
      user: teacher,
    })

    await screen.findByText(classroom.className)
    await user.click(screen.getByRole('button', { name: /^create classroom$/i }))

    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: /^create classroom$/i }))

    expect(await within(dialog).findByText('Classroom name is required')).toBeInTheDocument()
  })
})
