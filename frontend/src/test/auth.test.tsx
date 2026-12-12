import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { waitFor } from '@testing-library/react'
import Login from '@/pages/auth/Login'
import Register from '@/pages/auth/Register'
import { renderApp, renderWithProviders } from './utils'
import { student, teacher } from './mocks/handlers'

/**
 * Auth suite — form validation, submission and the two route guards.
 *
 * Field labels render a trailing `*` for required inputs, so label queries are
 * anchored regexes (`/^password/i`) that also dodge the "Show password"
 * toggle button.
 */
describe('login validation', () => {
  it('rejects empty fields', async () => {
    const user = userEvent.setup()
    renderWithProviders(<Login />, { route: '/login' })

    await user.click(screen.getByRole('button', { name: /^log in$/i }))

    expect(await screen.findByText('Email is required')).toBeInTheDocument()
    expect(await screen.findByText('Password is required')).toBeInTheDocument()
  })

  it('rejects an invalid email address', async () => {
    const user = userEvent.setup()
    renderWithProviders(<Login />, { route: '/login' })

    await user.type(screen.getByLabelText(/^email/i), 'not-an-email')
    await user.type(screen.getByLabelText(/^password/i), 'secret123')
    await user.click(screen.getByRole('button', { name: /^log in$/i }))

    expect(await screen.findByText('Enter a valid email address')).toBeInTheDocument()
    // The form never reached the API — the dashboard never appeared.
    expect(screen.queryByRole('link', { name: /study tasks/i })).toBeNull()
  })

  it('rejects a password shorter than 8 characters', async () => {
    const user = userEvent.setup()
    renderWithProviders(<Login />, { route: '/login' })

    await user.type(screen.getByLabelText(/^email/i), student.email)
    await user.type(screen.getByLabelText(/^password/i), 'short')
    await user.click(screen.getByRole('button', { name: /^log in$/i }))

    expect(
      await screen.findByText('Password must be at least 8 characters'),
    ).toBeInTheDocument()
  })
})

describe('login submission', () => {
  it('signs a student in and lands on their own dashboard', async () => {
    const user = userEvent.setup()
    // Rendered through the route table so `navigate()` can swap the page.
    renderApp('/login')

    // Login is a lazy chunk — wait for the Suspense fallback to resolve.
    await user.type(await screen.findByLabelText(/^email/i), student.email)
    await user.type(screen.getByLabelText(/^password/i), 'secret123')
    await user.click(screen.getByRole('button', { name: /^log in$/i }))

    // The login form is gone and the student shell is on screen.
    expect(await screen.findAllByRole('link', { name: /my classrooms/i })).not.toHaveLength(0)
    expect(screen.queryByLabelText(/^email/i)).toBeNull()
    await waitFor(() => expect(document.title).toBe('Student dashboard · StudyWork'))
  })
})

describe('register validation', () => {
  it('requires the mandatory fields', async () => {
    const user = userEvent.setup()
    renderWithProviders(<Register />, { route: '/register' })

    await user.click(screen.getByRole('button', { name: /create account/i }))

    expect(await screen.findByText('Full name is required')).toBeInTheDocument()
    expect(await screen.findByText('Email is required')).toBeInTheDocument()
    expect(await screen.findByText('Password is required')).toBeInTheDocument()
    expect(await screen.findByText('Please confirm your password')).toBeInTheDocument()
  })

  it('rejects a weak password (too short)', async () => {
    const user = userEvent.setup()
    renderWithProviders(<Register />, { route: '/register' })

    await user.type(screen.getByLabelText(/^full name/i), 'Ada Lovelace')
    await user.type(screen.getByLabelText(/^email/i), 'ada@example.com')
    await user.type(screen.getByLabelText(/^password/i), 'short')
    await user.type(screen.getByLabelText(/^confirm password/i), 'short')
    await user.click(screen.getByRole('button', { name: /create account/i }))

    expect(
      await screen.findByText('Password must be at least 8 characters'),
    ).toBeInTheDocument()
  })

  it('rejects a weak password (no number)', async () => {
    const user = userEvent.setup()
    renderWithProviders(<Register />, { route: '/register' })

    await user.type(screen.getByLabelText(/^full name/i), 'Ada Lovelace')
    await user.type(screen.getByLabelText(/^email/i), 'ada@example.com')
    await user.type(screen.getByLabelText(/^password/i), 'abcdefgh')
    await user.type(screen.getByLabelText(/^confirm password/i), 'abcdefgh')
    await user.click(screen.getByRole('button', { name: /create account/i }))

    expect(
      await screen.findByText('Password must contain at least one number'),
    ).toBeInTheDocument()
  })

  it('rejects mismatched password confirmation', async () => {
    const user = userEvent.setup()
    renderWithProviders(<Register />, { route: '/register' })

    await user.type(screen.getByLabelText(/^full name/i), 'Ada Lovelace')
    await user.type(screen.getByLabelText(/^email/i), 'ada@example.com')
    await user.type(screen.getByLabelText(/^password/i), 'secret123')
    await user.type(screen.getByLabelText(/^confirm password/i), 'secret124')
    await user.click(screen.getByRole('button', { name: /create account/i }))

    expect(await screen.findByText('Passwords do not match')).toBeInTheDocument()
  })
})

describe('route guards', () => {
  it('redirects an anonymous visitor to /login', async () => {
    renderApp('/student/assignments')

    expect(
      await screen.findByRole('heading', { name: /welcome back/i }),
    ).toBeInTheDocument()
  })

  it('sends a student who opens a teacher route back to their dashboard', async () => {
    renderApp('/teacher', { user: student })

    await waitFor(() => expect(document.title).toBe('Student dashboard · StudyWork'))
    expect(screen.queryByRole('heading', { name: /teacher dashboard/i })).toBeNull()
  })

  it('sends a teacher who opens a student route back to their dashboard', async () => {
    renderApp('/student', { user: teacher })

    await waitFor(() => expect(document.title).toBe('Teacher dashboard · StudyWork'))
    expect(screen.queryByRole('link', { name: /study tasks/i })).toBeNull()
  })
})

describe('forgot password flow', () => {
  it('offers a "Forgot Password?" link on the login page', async () => {
    renderApp('/login')

    expect(
      await screen.findByRole('link', { name: /forgot password/i }),
    ).toBeInTheDocument()
  })

  it('walks email → reset code → new password → back to log in', async () => {
    const user = userEvent.setup()
    renderApp('/forgot-password')

    // Step 1 — request the Brevo OTP (page is code-split → await the label).
    await user.type(await screen.findByLabelText(/^email/i), student.email)
    await user.click(await screen.findByRole('button', { name: /send reset code/i }))

    // Step 2 — OTP + new password + confirmation.
    expect(
      await screen.findByLabelText(/6-digit reset code/i),
    ).toBeInTheDocument()
    await user.type(screen.getByLabelText(/6-digit reset code/i), '123456')
    await user.type(screen.getByLabelText(/^new password/i), 'brandNewPass1')
    await user.type(
      screen.getByLabelText(/^confirm password/i),
      'brandNewPass1',
    )
    await user.click(screen.getByRole('button', { name: /reset password/i }))

    // Success → navigates back to the login screen.
    expect(
      await screen.findByRole('heading', { name: /welcome back/i }),
    ).toBeInTheDocument()
  })
})
