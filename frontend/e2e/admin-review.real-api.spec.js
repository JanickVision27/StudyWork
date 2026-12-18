import { test, expect } from '@playwright/test'

/**
 * Opt-in REAL API coverage. Unlike full-audit.spec.js, this file never uses
 * page.route() or mocked sessions. Each run consumes the supplied disposable
 * registrations because review decisions are intentionally immutable.
 *
 * Required common variables:
 *   E2E_REAL_API=1 E2E_ADMIN_EMAIL=... E2E_ADMIN_PASSWORD=...
 * Per-test disposable, verified PENDING accounts:
 *   E2E_APPROVE_EMAIL / E2E_APPROVE_PASSWORD
 *   E2E_REJECT_EMAIL / E2E_REJECT_PASSWORD
 */
const realApi = process.env.E2E_REAL_API === '1'
const adminEmail = process.env.E2E_ADMIN_EMAIL
const adminPassword = process.env.E2E_ADMIN_PASSWORD

async function logIn(page, email, password) {
  await page.goto('/login')
  await page.getByLabel(/^Email/).fill(email)
  await page.getByLabel(/^Password/).fill(password)
  await page.getByRole('button', { name: /^log in$/i }).click()
}

async function logOut(page) {
  await page.getByRole('button', { name: 'Account menu' }).click()
  await page.getByRole('menuitem', { name: /log out/i }).click()
  await expect(page).toHaveURL(/\/login$/)
}

async function openVerifiedPendingRow(page, email) {
  await logIn(page, adminEmail, adminPassword)
  await expect(page).toHaveURL(/\/admin$/)
  await expect(page.getByRole('heading', { name: 'Administration' })).toBeVisible()

  const row = page.locator('li').filter({ hasText: email }).first()
  await expect(row, `Expected a visible PENDING registration for ${email}`).toBeVisible()
  await expect(row.getByText('PENDING', { exact: true })).toBeVisible()
  await expect(row.getByText('Email verified', { exact: true })).toBeVisible()
  return row
}

test.describe('administrator registration review — real API', () => {
  test.skip(!realApi, 'Set E2E_REAL_API=1 only against a disposable real environment')
  test.skip(!adminEmail || !adminPassword, 'Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD')

  test('approves a verified registration and the user can establish a real session', async ({ page }) => {
    const email = process.env.E2E_APPROVE_EMAIL
    const password = process.env.E2E_APPROVE_PASSWORD
    test.skip(!email || !password, 'Set E2E_APPROVE_EMAIL and E2E_APPROVE_PASSWORD to a fresh verified PENDING user')

    const row = await openVerifiedPendingRow(page, email)
    const responsePromise = page.waitForResponse((response) =>
      response.url().includes('/api/v1/admin/users/') &&
      response.url().endsWith('/approval') &&
      response.request().method() === 'PATCH')

    await row.getByRole('button', { name: 'Approve', exact: true }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toBeVisible()
    await dialog.getByRole('button', { name: 'Approve account' }).click()
    const response = await responsePromise
    expect(response.status()).toBe(200)
    expect(response.request().postDataJSON()).toEqual({ status: 'APPROVED' })
    await expect(page.getByText(/can now log in/)).toBeVisible()
    await expect(row).toHaveCount(0)

    await logOut(page)
    await logIn(page, email, password)
    await expect(page).toHaveURL(/\/(student|teacher)$/)
    const session = await page.evaluate(() => localStorage.getItem('studywork.session'))
    expect(session).toBeTruthy()
  })

  test('rejects with a persisted reason and the user sees it after real login', async ({ page }) => {
    const email = process.env.E2E_REJECT_EMAIL
    const password = process.env.E2E_REJECT_PASSWORD
    test.skip(!email || !password, 'Set E2E_REJECT_EMAIL and E2E_REJECT_PASSWORD to a fresh verified PENDING user')

    const reason = `E2E ${Date.now()}: registration details are incomplete`
    const row = await openVerifiedPendingRow(page, email)
    const responsePromise = page.waitForResponse((response) =>
      response.url().includes('/api/v1/admin/users/') &&
      response.url().endsWith('/approval') &&
      response.request().method() === 'PATCH')

    await row.getByRole('button', { name: 'Reject', exact: true }).click()
    const dialog = page.getByRole('dialog')
    await dialog.getByLabel(/rejection reason/i).fill(reason)
    await dialog.getByRole('button', { name: 'Reject account' }).click()
    const response = await responsePromise
    expect(response.status()).toBe(200)
    expect(response.request().postDataJSON()).toEqual({ status: 'REJECTED', reason })
    const updated = (await response.json()).data
    expect(updated.accountStatus).toBe('REJECTED')
    expect(updated.rejectionReason).toBe(reason)
    await expect(page.getByText(/portal access was rejected/)).toBeVisible()
    await expect(row).toHaveCount(0)

    await logOut(page)
    await logIn(page, email, password)
    await expect(page).toHaveURL(/\/approval-pending$/)
    await expect(page.getByRole('heading', { name: 'Account not approved' })).toBeVisible()
    await expect(page.getByText('Administrator’s reason')).toBeVisible()
    await expect(page.getByText(reason)).toBeVisible()
    const sessions = await page.evaluate(() => ({
      local: localStorage.getItem('studywork.session'),
      temporary: sessionStorage.getItem('studywork.session'),
    }))
    expect(sessions).toEqual({ local: null, temporary: null })
  })
})
