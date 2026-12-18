import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import Login from '@/pages/auth/Login'
import Register from '@/pages/auth/Register'
import { renderApp, renderWithProviders, seedSession } from './utils'
import { BASE, student, teacher } from './mocks/handlers'
import { server } from './mocks/server'
import { authService } from '@/services/authService'
import { api } from '@/services/api'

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

describe('registration and approval flow', () => {
  it('verifies email without creating a session and then shows the pending page', async () => {
    const user = userEvent.setup()
    const email = 'new-student@example.com'
    renderApp('/register')
    // Simulate an older cached identity without changing the already-mounted
    // provider's state; successful tokenless registration must remove it.
    seedSession(student)

    await user.type(await screen.findByLabelText(/^full name/i), 'New Student')
    await user.type(screen.getByLabelText(/^email/i), email)
    await user.type(screen.getByLabelText(/^password/i), 'secret123')
    await user.type(screen.getByLabelText(/^confirm password/i), 'secret123')
    await user.click(screen.getByRole('button', { name: /create account/i }))

    expect(await screen.findByRole('heading', { name: 'Verify your email' })).toBeInTheDocument()
    expect(screen.getByLabelText(/^email/i)).toHaveValue(email)
    expect(window.localStorage.getItem('studywork.session')).toBeNull()

    await user.type(screen.getByLabelText(/6-digit code/i), '123456')
    await user.click(screen.getByRole('button', { name: /verify email/i }))

    expect(await screen.findByRole('heading', { name: 'Waiting for admin approval' })).toBeInTheDocument()
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
    expect(window.sessionStorage.getItem('studywork.session')).toBeNull()
  })

  it('treats an invalid OTP as a form error and does not send a stale bearer token', async () => {
    const user = userEvent.setup()
    let authorization: string | null | undefined
    server.use(
      http.post(`${BASE}/auth/verify-otp`, ({ request }) => {
        authorization = request.headers.get('authorization')
        return HttpResponse.json({
          success: false,
          message: 'Invalid or expired OTP',
          errors: ['Invalid or expired OTP'],
        }, { status: 401 })
      }),
    )
    renderApp(`/verify-otp?email=${encodeURIComponent(student.email)}`, { user: student })

    await user.type(await screen.findByLabelText(/6-digit code/i), '000000')
    await user.click(screen.getByRole('button', { name: /verify email/i }))

    expect(await screen.findByText('Invalid or expired OTP')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Verify your email' })).toBeInTheDocument()
    expect(screen.queryByText(/session expired/i)).not.toBeInTheDocument()
    expect(authorization).toBeNull()
    expect(window.localStorage.getItem('studywork.session')).not.toBeNull()
  })

  it.each([
    ['PENDING', 'Waiting for admin approval'],
    ['REJECTED', 'Account not approved'],
  ] as const)('handles a %s login without creating a session', async (accountStatus, heading) => {
    const user = userEvent.setup()
    server.use(
      http.post(`${BASE}/auth/login`, () => HttpResponse.json({
        success: false,
        error: 'Account approval required',
        message: 'Account approval required',
        errors: ['Account approval required'],
        requiresApproval: true,
        accountStatus,
        email: student.email,
        rejectionReason: accountStatus === 'REJECTED' ? 'Duplicate registration' : undefined,
      }, { status: 403 })),
    )
    renderApp('/login')
    seedSession(student)

    await user.type(await screen.findByLabelText(/^email/i), student.email)
    await user.type(screen.getByLabelText(/^password/i), 'secret123')
    await user.click(screen.getByRole('button', { name: /^log in$/i }))

    expect(await screen.findByRole('heading', { name: heading })).toBeInTheDocument()
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
    expect(screen.queryByText(/session expired/i)).not.toBeInTheDocument()
    if (accountStatus === 'REJECTED') {
      expect(screen.getByText('Duplicate registration')).toBeInTheDocument()
    }
  })

  it('clears a cached session when login requires email verification', async () => {
    const user = userEvent.setup()
    server.use(
      http.post(`${BASE}/auth/login`, () => HttpResponse.json({
        success: false,
        message: 'Email not verified',
        errors: ['Email not verified'],
        requiresVerification: true,
        email: student.email,
      }, { status: 403 })),
    )
    renderApp('/login')
    seedSession(student)

    await user.type(await screen.findByLabelText(/^email/i), student.email)
    await user.type(screen.getByLabelText(/^password/i), 'secret123')
    await user.click(screen.getByRole('button', { name: /^log in$/i }))

    expect(await screen.findByRole('heading', { name: 'Verify your email' })).toBeInTheDocument()
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
  })

  it('does not authenticate a tokenless login response', async () => {
    const user = userEvent.setup()
    server.use(
      http.post(`${BASE}/auth/login`, () => HttpResponse.json({
        success: true,
        data: {
          token: null,
          tokenType: null,
          expiresIn: 0,
          requiresApproval: true,
          user: { ...student, accountStatus: 'PENDING' },
        },
      })),
    )
    renderApp('/login')
    seedSession(student)

    await user.type(await screen.findByLabelText(/^email/i), student.email)
    await user.type(screen.getByLabelText(/^password/i), 'secret123')
    await user.click(screen.getByRole('button', { name: /^log in$/i }))

    expect(await screen.findByRole('heading', { name: 'Waiting for admin approval' })).toBeInTheDocument()
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
    expect(window.sessionStorage.getItem('studywork.session')).toBeNull()
  })

  it('shows the rejection reason from a tokenless OTP response', async () => {
    const user = userEvent.setup()
    server.use(
      http.post(`${BASE}/auth/verify-otp`, () => HttpResponse.json({
        success: true,
        data: {
          token: null,
          tokenType: null,
          expiresIn: 0,
          requiresApproval: true,
          user: {
            ...student,
            accountStatus: 'REJECTED',
            rejectionReason: 'Registration details are incomplete',
          },
        },
      })),
    )
    renderApp(`/verify-otp?email=${encodeURIComponent(student.email)}`)

    await user.type(await screen.findByLabelText(/6-digit code/i), '123456')
    await user.click(screen.getByRole('button', { name: /verify email/i }))

    expect(await screen.findByRole('heading', { name: 'Account not approved' })).toBeInTheDocument()
    expect(screen.getByText('Registration details are incomplete')).toBeInTheDocument()
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
    expect(window.sessionStorage.getItem('studywork.session')).toBeNull()
  })
})

describe('route guards', () => {
  it('keeps the expired-session notice for a protected endpoint 401', async () => {
    server.use(
      http.get(`${BASE}/auth/me`, () => HttpResponse.json({
        success: false,
        message: 'Authentication required',
        errors: ['Missing or invalid authentication token'],
      }, { status: 401 })),
    )
    renderApp('/student', { user: student })

    expect(await screen.findByText(/session expired/i)).toBeInTheDocument()
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
  })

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

  it.each([
    ['PENDING', 'Waiting for admin approval', null],
    ['REJECTED', 'Account not approved', 'Cached rejection explanation'],
  ] as const)(
    'clears a cached %s session before rendering a role dashboard',
    async (accountStatus, heading, rejectionReason) => {
      renderApp('/student', {
        user: { ...student, accountStatus, rejectionReason },
      })

      expect(await screen.findByRole('heading', { name: heading })).toBeInTheDocument()
      expect(screen.queryByRole('link', { name: /my classrooms/i })).not.toBeInTheDocument()
      expect(window.localStorage.getItem('studywork.session')).toBeNull()
      expect(window.sessionStorage.getItem('studywork.session')).toBeNull()
      if (rejectionReason) {
        expect(screen.getByText(rejectionReason)).toBeInTheDocument()
      }
    },
  )
})

describe('public credential failures', () => {
  async function expectCachedSessionToSurvive(
    path: string,
    request: () => Promise<unknown>,
  ) {
    const cached = seedSession(student)
    let authorization: string | null | undefined
    server.use(
      http.post(`${BASE}${path}`, ({ request: incoming }) => {
        authorization = incoming.headers.get('authorization')
        return HttpResponse.json({
          success: false,
          message: 'Invalid or expired code',
          errors: ['Invalid or expired code'],
        }, { status: 401 })
      }),
    )

    await expect(request()).rejects.toMatchObject({ status: 401 })
    expect(authorization).toBeNull()
    expect(window.localStorage.getItem('studywork.session')).toBe(JSON.stringify(cached))
  }

  it('treats an admin-login failure as a public credential error', async () => {
    await expectCachedSessionToSurvive(
      '/auth/admin/login',
      () => authService.login(
        { email: student.email, password: 'secret123' },
        { adminOnly: true },
      ),
    )
  })

  it('keeps a cached session after a resend-OTP failure', async () => {
    await expectCachedSessionToSurvive(
      '/auth/resend-otp',
      () => authService.resendOtp(student.email),
    )
  })

  it('keeps a cached session after a forgot-password failure', async () => {
    await expectCachedSessionToSurvive(
      '/auth/forgot-password',
      () => authService.forgotPassword(student.email),
    )
  })

  it('keeps a cached session after a reset-password failure', async () => {
    await expectCachedSessionToSurvive(
      '/auth/reset-password',
      () => authService.resetPassword({
        email: student.email,
        otp: '000000',
        newPassword: 'brandNewPass1',
      }),
    )
  })
})

describe('credential endpoint matching', () => {
  it('does not confuse a protected lookalike path with the public login endpoint', async () => {
    const cached = seedSession(student)
    let authorization: string | null | undefined
    server.use(
      http.get(`${BASE}/auth/login/attempts`, ({ request }) => {
        authorization = request.headers.get('authorization')
        return HttpResponse.json({
          success: false,
          message: 'Unauthorized',
          errors: ['Unauthorized'],
        }, { status: 401 })
      }),
    )

    await expect(api.get('/auth/login/attempts')).rejects.toMatchObject({ status: 401 })
    expect(authorization).toBe(`Bearer ${cached.token}`)
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
  })

  it('recognizes an absolute public login URL with a query string', async () => {
    const cached = seedSession(student)
    let authorization: string | null | undefined
    server.use(
      http.post(`${BASE}/auth/login`, ({ request }) => {
        authorization = request.headers.get('authorization')
        return HttpResponse.json({
          success: false,
          message: 'Invalid email or password',
          errors: ['Invalid email or password'],
        }, { status: 401 })
      }),
    )

    await expect(api.post(`${BASE}/auth/login?source=test`, {
      email: student.email,
      password: 'wrong-password',
    })).rejects.toMatchObject({ status: 401 })
    expect(authorization).toBeNull()
    expect(window.localStorage.getItem('studywork.session')).toBe(JSON.stringify(cached))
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
    seedSession(student)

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
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
    expect(window.sessionStorage.getItem('studywork.session')).toBeNull()
  })
})
