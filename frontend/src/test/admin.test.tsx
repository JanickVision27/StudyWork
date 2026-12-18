import { beforeEach, describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import AdminDashboard from '@/pages/admin/AdminDashboard'
import ApprovalPending from '@/pages/auth/ApprovalPending'
import { navForRole } from '@/components/layout/navigation'
import { roleHomePath } from '@/routes/RoleBasedRoute'
import type { AdminUser } from '@/types/admin'
import type { UserResponse } from '@/types/auth'
import { server } from './mocks/server'
import { student } from './mocks/handlers'
import { BASE, ok, renderApp, renderWithProviders } from './utils'

const admin: UserResponse = {
  id: 'admin-1',
  name: 'Platform Admin',
  email: 'admin@example.com',
  role: 'ADMIN',
  accountStatus: 'APPROVED',
  emailVerified: true,
}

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
      createdAt: '2026-12-18T11:00:00',
    },
  ]
  lastDecision = null
  server.use(
    http.get(`${BASE}/admin/users`, () => ok(accounts)),
    http.patch(`${BASE}/admin/users/:id/approval`, async ({ request, params }) => {
      const body = await request.json() as { status: 'APPROVED' | 'REJECTED' }
      lastDecision = { id: params.id, ...body }
      accounts = accounts.map((user) => user.id === params.id
        ? { ...user, accountStatus: body.status }
        : user)
      return ok(accounts.find((user) => user.id === params.id))
    }),
  )
})

describe('admin account approvals', () => {
  it('approves a verified user but disables approval until email verification', async () => {
    const user = userEvent.setup()
    renderWithProviders(<AdminDashboard />, { user: admin })

    const pendingRow = (await screen.findByText('Pending Student')).closest('li') as HTMLElement
    const unverifiedRow = screen.getByText('Unverified Teacher').closest('li') as HTMLElement
    expect(within(unverifiedRow).getByRole('button', { name: 'Approve' })).toBeDisabled()

    await user.click(within(pendingRow).getByRole('button', { name: 'Approve' }))

    await waitFor(() => expect(lastDecision).toEqual({
      id: 'student-pending',
      status: 'APPROVED',
    }))
    expect(await screen.findByText('Pending Student can now log in')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByText('Pending Student')).not.toBeInTheDocument())
  })

  it('requires confirmation before rejecting portal access', async () => {
    const user = userEvent.setup()
    renderWithProviders(<AdminDashboard />, { user: admin })

    const row = (await screen.findByText('Pending Student')).closest('li') as HTMLElement
    await user.click(within(row).getByRole('button', { name: 'Reject' }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText(/existing session token will also stop working/i)).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Reject account' }))

    await waitFor(() => expect(lastDecision).toEqual({
      id: 'student-pending',
      status: 'REJECTED',
    }))
    expect(await screen.findByText("Pending Student's portal access was rejected")).toBeInTheDocument()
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

    renderWithProviders(<ApprovalPending />, { route: '/approval-pending?status=REJECTED' })
    expect(screen.getByRole('heading', { name: 'Account not approved' })).toBeInTheDocument()
  })
})
