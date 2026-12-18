import { beforeEach, describe, expect, it } from 'vitest'
import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import AdminDashboard from '@/pages/admin/AdminDashboard'
import ApprovalPending from '@/pages/auth/ApprovalPending'
import { navForRole } from '@/components/layout/navigation'
import { roleHomePath } from '@/routes/RoleBasedRoute'
import type { AdminUser } from '@/types/admin'
import { server } from './mocks/server'
import { admin, fail, student } from './mocks/handlers'
import { BASE, ok, renderApp, renderWithProviders } from './utils'

let accounts: AdminUser[]
let lastDecision: unknown

beforeEach(() => {
  accounts = [
    {
      id: 'student-pending',
      name: 'Pending Student',
      email: 'pending@example.com',
      role: 'STUDENT',
      accountStatus: 'PENDING',
      emailVerified: true,
      createdAt: '2026-12-18T10:00:00',
    },
    {
      id: 'teacher-unverified',
      name: 'Unverified Teacher',
      email: 'unverified@example.com',
      role: 'TEACHER',
      accountStatus: 'PENDING',
      emailVerified: false,
      createdAt: null,
    },
  ]
  lastDecision = null
  server.use(
    http.get(`${BASE}/admin/users`, () => ok(accounts)),
    http.patch(`${BASE}/admin/users/:id/approval`, async ({ request, params }) => {
      const body = await request.json() as {
        status: 'APPROVED' | 'REJECTED'
        reason?: string
      }
      lastDecision = { id: params.id, ...body }
      accounts = accounts.map((user) => user.id === params.id
        ? {
            ...user,
            accountStatus: body.status,
            rejectionReason: body.status === 'REJECTED' ? body.reason ?? null : null,
          }
        : user)
      return ok(accounts.find((user) => user.id === params.id))
    }),
  )
})

describe('dedicated admin login', () => {
  it('redirects an anonymous admin route and signs in through the admin endpoint', async () => {
    const user = userEvent.setup()
    renderApp('/admin')

    expect(
      await screen.findByRole('heading', { name: 'Administrator login' }),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Portal login' })).toHaveAttribute('href', '/login')
    expect(screen.queryByRole('link', { name: /create one/i })).not.toBeInTheDocument()

    await user.type(screen.getByLabelText(/^email/i), admin.email)
    await user.type(screen.getByLabelText(/^password/i), 'secret123')
    await user.click(screen.getByRole('button', { name: /^admin log in$/i }))

    expect(await screen.findByRole('heading', { name: 'Administration' })).toBeInTheDocument()
    const session = JSON.parse(window.localStorage.getItem('studywork.session') ?? 'null')
    expect(session.user.role).toBe('ADMIN')
  })

  it('does not retain a session for an unexpected non-admin login response', async () => {
    const user = userEvent.setup()
    server.use(
      http.post(`${BASE}/auth/admin/login`, () =>
        ok({ token: 'student-jwt-token', tokenType: 'Bearer', expiresIn: 3600, user: student }),
      ),
    )
    renderApp('/admin/login')

    await user.type(await screen.findByLabelText(/^email/i), student.email)
    await user.type(screen.getByLabelText(/^password/i), 'secret123')
    await user.click(screen.getByRole('button', { name: /^admin log in$/i }))

    expect(await screen.findByText('Administrator access required')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Administrator login' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Administration' })).not.toBeInTheDocument()
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
    expect(window.sessionStorage.getItem('studywork.session')).toBeNull()
  })
})

describe('admin account approvals', () => {
  it('confirms approval for a verified user and separates unverified pending accounts', async () => {
    const user = userEvent.setup()
    renderWithProviders(<AdminDashboard />, { user: admin })

    const pendingRow = (await screen.findByText('Pending Student')).closest('li') as HTMLElement
    const unverifiedRow = screen.getByText('Unverified Teacher').closest('li') as HTMLElement
    expect(within(unverifiedRow).getByRole('button', { name: 'Approve' })).toBeDisabled()
    expect(within(unverifiedRow).getByText('Joined —')).toBeInTheDocument()
    expect(screen.getByText('Ready for review').previousElementSibling).toHaveTextContent('1')
    expect(screen.getByText('Awaiting verification').previousElementSibling).toHaveTextContent('1')

    await user.click(within(pendingRow).getByRole('button', { name: 'Approve' }))
    const dialog = screen.getByRole('dialog')
    expect(lastDecision).toBeNull()
    expect(within(dialog).getByText(/will be able to log in/i)).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Approve account' }))

    await waitFor(() => expect(lastDecision).toEqual({
      id: 'student-pending',
      status: 'APPROVED',
    }))
    expect(await screen.findByText('Pending Student can now log in')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByText('Pending Student')).not.toBeInTheDocument())
  })

  it('requires confirmation and a trimmed reason before rejecting portal access', async () => {
    const user = userEvent.setup()
    renderWithProviders(<AdminDashboard />, { user: admin })

    const row = (await screen.findByText('Pending Student')).closest('li') as HTMLElement
    await user.click(within(row).getByRole('button', { name: 'Reject' }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText(/existing session token will also stop working/i)).toBeInTheDocument()

    await user.click(within(dialog).getByRole('button', { name: 'Reject account' }))
    expect(await within(dialog).findByText('Rejection reason is required')).toBeInTheDocument()
    expect(lastDecision).toBeNull()

    await user.type(within(dialog).getByLabelText(/rejection reason/i), '  Duplicate registration  ')
    await user.click(within(dialog).getByRole('button', { name: 'Reject account' }))

    await waitFor(() => expect(lastDecision).toEqual({
      id: 'student-pending',
      status: 'REJECTED',
      reason: 'Duplicate registration',
    }))
    expect(await screen.findByText("Pending Student's portal access was rejected")).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())

    await user.click(screen.getByRole('button', { name: /^Rejected \(/ }))
    const rejectedRow = (await screen.findByText('Pending Student')).closest('li') as HTMLElement
    expect(within(rejectedRow).getByText('Duplicate registration')).toBeInTheDocument()
    expect(within(rejectedRow).queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument()
    expect(within(rejectedRow).queryByRole('button', { name: 'Reject' })).not.toBeInTheDocument()
  })

  it('does not send a rejection reason longer than 1000 characters', async () => {
    const user = userEvent.setup()
    renderWithProviders(<AdminDashboard />, { user: admin })

    const row = (await screen.findByText('Pending Student')).closest('li') as HTMLElement
    await user.click(within(row).getByRole('button', { name: 'Reject' }))
    const dialog = screen.getByRole('dialog')
    fireEvent.change(within(dialog).getByLabelText(/rejection reason/i), {
      target: { value: 'x'.repeat(1001) },
    })
    await user.click(within(dialog).getByRole('button', { name: 'Reject account' }))

    expect(await within(dialog).findByText('Rejection reason must be at most 1000 characters')).toBeInTheDocument()
    expect(lastDecision).toBeNull()
  })

  it('disables and guards the confirmation against double submission', async () => {
    const user = userEvent.setup()
    let requestCount = 0
    let releaseRequest = () => {}
    const gate = new Promise<void>((resolve) => { releaseRequest = resolve })
    server.use(
      http.patch(`${BASE}/admin/users/:id/approval`, async ({ params }) => {
        requestCount += 1
        await gate
        accounts = accounts.map((account) => account.id === params.id
          ? { ...account, accountStatus: 'APPROVED' as const, rejectionReason: null }
          : account)
        return ok(accounts.find((account) => account.id === params.id))
      }),
    )
    renderWithProviders(<AdminDashboard />, { user: admin })

    const row = (await screen.findByText('Pending Student')).closest('li') as HTMLElement
    await user.click(within(row).getByRole('button', { name: 'Approve' }))
    const confirm = within(screen.getByRole('dialog')).getByRole('button', { name: 'Approve account' })
    await user.click(confirm)
    await waitFor(() => expect(requestCount).toBe(1))
    expect(confirm).toBeDisabled()
    await user.click(confirm)
    expect(requestCount).toBe(1)

    releaseRequest()
    expect(await screen.findByText('Pending Student can now log in')).toBeInTheDocument()
    expect(requestCount).toBe(1)
  })

  it('refreshes the queue and explains a conflicting decision', async () => {
    const user = userEvent.setup()
    server.use(
      http.patch(`${BASE}/admin/users/:id/approval`, async ({ params }) => {
        accounts = accounts.map((account) => account.id === params.id
          ? { ...account, accountStatus: 'APPROVED' as const, rejectionReason: null }
          : account)
        return fail(409, 'Registration has already been reviewed', [
          'Registration has already been reviewed',
        ])
      }),
    )
    renderWithProviders(<AdminDashboard />, { user: admin })

    const row = (await screen.findByText('Pending Student')).closest('li') as HTMLElement
    await user.click(within(row).getByRole('button', { name: 'Approve' }))
    const dialog = screen.getByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Approve account' }))

    expect(await screen.findByText(/already reviewed\. Refreshing the account list/i)).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    await waitFor(() => expect(screen.queryByText('Pending Student')).not.toBeInTheDocument())
  })

  it('routes admins to their own dashboard and navigation', async () => {
    expect(roleHomePath('ADMIN')).toBe('/admin')
    expect(navForRole('ADMIN').map((item) => item.to)).toEqual(['/admin', '/admin/profile'])
    expect(roleHomePath(student.role)).toBe('/student')

    renderApp('/admin', { user: admin })
    expect(await screen.findByRole('heading', { name: 'Administration' })).toBeInTheDocument()
    expect(await screen.findAllByRole('link', { name: 'Account Approvals' })).not.toHaveLength(0)
  })

  it('does not show teacher fields or assignment reminders on the admin profile', async () => {
    renderApp('/admin/profile', { user: admin })

    expect(await screen.findByRole('heading', { name: 'Profile details' })).toBeInTheDocument()
    expect(screen.queryByLabelText(/employee id/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/due date reminders/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /grading/i })).not.toBeInTheDocument()
  })
})

describe('approval status page', () => {
  it('explains pending and rejected states without creating a session', () => {
    const pending = renderWithProviders(<ApprovalPending />, { route: '/approval-pending' })
    expect(screen.getByRole('heading', { name: 'Waiting for admin approval' })).toBeInTheDocument()
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
    pending.unmount()

    renderWithProviders(<ApprovalPending />, {
      route: '/approval-pending',
      routeState: {
        email: 'rejected@example.com',
        status: 'REJECTED',
        rejectionReason: 'Please complete the registration details',
      },
    })
    expect(screen.getByRole('heading', { name: 'Account not approved' })).toBeInTheDocument()
    expect(screen.getByText('Administrator’s reason')).toBeInTheDocument()
    expect(screen.getByText('Please complete the registration details')).toBeInTheDocument()
    expect(window.localStorage.getItem('studywork.session')).toBeNull()
  })
})
