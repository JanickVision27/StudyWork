import { test, expect } from '@playwright/test'

const user = (role = 'STUDENT') => ({
  id: `e2e-${role.toLowerCase()}`,
  name: `E2E ${role}`,
  email: `e2e-${role.toLowerCase()}@example.test`,
  role,
  createdAt: '2026-01-01T00:00:00',
  profileImageUrl: null,
  phoneNumber: null,
  bio: '',
  department: '',
})

function envelope(data, message = 'OK') {
  return { success: true, message, data }
}

async function authenticate(page, currentUser) {
  await page.addInitScript((sessionUser) => localStorage.setItem('studywork.session', JSON.stringify({
    token: 'e2e-mock-token',
    expiresAt: Date.now() + 60 * 60 * 1000,
    user: {
      id: sessionUser.id,
      name: sessionUser.name,
      email: sessionUser.email,
      role: sessionUser.role,
    },
  })), currentUser)
  await page.route('**/api/v1/auth/me', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope(currentUser)),
  }))
}

function trackUnexpectedHttpErrors(page) {
  const errors = []
  page.on('response', (response) => {
    if (response.status() === 404 || response.status() >= 500) {
      errors.push(`${response.status()} ${response.url()}`)
    }
  })
  page.on('console', (message) => {
    if (message.type() === 'error' && /cors/i.test(message.text())) {
      errors.push(`CORS ${message.text()}`)
    }
  })
  page.on('requestfailed', (request) => {
    if (/cors/i.test(request.failure()?.errorText ?? '')) {
      errors.push(`CORS ${request.url()}`)
    }
  })
  return errors
}

function localDate(date = new Date()) {
  const pad = (value) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

test('registration displays the Brevo OTP verification screen after registration succeeds', async ({ page }) => {
  const errors = trackUnexpectedHttpErrors(page)
  const email = `e2e-${Date.now()}@example.test`
  await page.route('**/api/v1/auth/register', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope({ email, requiresVerification: true }, 'Registration initiated')),
  }))

  await page.goto('/register')
  await page.getByLabel('Full name').fill('StudyWork E2E')
  await page.getByLabel('Email').fill(email)
  await page.getByPlaceholder('At least 8 characters').fill('AuditPassword2026')
  await page.getByLabel('Confirm password').fill('AuditPassword2026')
  await page.getByRole('button', { name: /create account/i }).click()

  await expect(page).toHaveURL(/\/verify-otp$/)
  await expect(page.getByRole('heading', { name: /verify/i })).toBeVisible()
  expect(errors, `Unexpected HTTP errors: ${errors.join(', ')}`).toEqual([])
})

test('profile avatar loads and profile details save with the India country code', async ({ page }) => {
  const errors = trackUnexpectedHttpErrors(page)
  const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j8l8AAAAASUVORK5CYII=', 'base64')
  let currentUser = user('TEACHER')
  let savedPayload
  await authenticate(page, currentUser)
  await page.route('**/api/v1/users/reminder-preference', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope({ daysBefore: 1 })),
  }))
  await page.route('**/api/v1/users/profile/avatar', async (route) => {
    Object.assign(currentUser, { profileImageUrl: '/uploads/avatars/e2e.png' })
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(envelope({ avatarUrl: currentUser.profileImageUrl })),
    })
  })
  await page.route('**/api/v1/users/profile', async (route) => {
    expect(route.request().method()).toBe('PUT')
    savedPayload = route.request().postDataJSON()
    Object.assign(currentUser, savedPayload)
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(envelope(currentUser)),
    })
  })
  await page.route('**/uploads/avatars/e2e.png', (route) => route.fulfill({
    status: 200,
    contentType: 'image/png',
    body: png,
  }))

  await page.goto('/teacher/profile')
  await expect(page.getByLabel('Country calling code')).toHaveValue('+91')
  await page.locator('input[type=file][accept="image/jpeg,image/png,image/webp"]').setInputFiles({
    name: 'avatar.png',
    mimeType: 'image/png',
    buffer: png,
  })

  const avatar = page.locator('img[alt$=" profile"]')
  await expect(avatar).toBeVisible()
  await expect.poll(() => avatar.evaluate((image) => image.complete && image.naturalWidth > 0)).toBe(true)
  expect(new URL(await avatar.getAttribute('src'), page.url()).pathname).toMatch(/^\/uploads\//)

  await page.getByRole('button', { name: 'Edit Profile' }).click()
  await page.getByLabel('Phone number').fill('9876543210')
  await page.getByLabel('Bio').fill('Playwright profile audit')
  await page.getByLabel('Department').fill('Quality Engineering')
  const update = page.waitForResponse((response) =>
    response.url().includes('/api/v1/users/profile') && response.request().method() === 'PUT')
  await page.getByRole('button', { name: /save changes/i }).click()

  expect((await update).status()).toBe(200)
  await expect(page.getByLabel('Bio')).toHaveValue('Playwright profile audit')
  expect(savedPayload.phoneNumber).toBe('+91 9876543210')
  expect(savedPayload.bio).toBe('Playwright profile audit')
  expect(savedPayload.department).toBe('Quality Engineering')
  expect(savedPayload.dateOfBirth).toBeNull()
  expect(savedPayload.yearsOfExperience).toBeNull()
  await expect(page.getByLabel('Bio')).toBeDisabled()
  expect(errors, `Unexpected HTTP errors: ${errors.join(', ')}`).toEqual([])
})

test('teacher creates a classroom and a ZIP-format assignment', async ({ page }) => {
  const errors = trackUnexpectedHttpErrors(page)
  const teacher = user('TEACHER')
  let classrooms = []
  let assignmentPayload
  await authenticate(page, teacher)
  await page.route('**/api/v1/classrooms', async (route) => {
    if (route.request().method() === 'GET') {
      return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(envelope(classrooms)) })
    }
    if (route.request().method() === 'POST') {
      const payload = route.request().postDataJSON()
      expect(payload.className).toBe('E2E Classroom')
      classrooms = [{
        id: 'e2e-class',
        className: payload.className,
        description: payload.description,
        joinCode: 'E2E1234',
        teacherName: teacher.name,
        isActive: true,
        memberCount: 0,
        createdAt: '2026-01-01T00:00:00',
      }]
      return route.fulfill({ status: 201, contentType: 'application/json', body: JSON.stringify(envelope(classrooms[0])) })
    }
    return route.continue()
  })
  await page.route('**/api/v1/assignments**', (route) => route.request().method() === 'GET'
    ? route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(envelope({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 })) })
    : route.continue())
  await page.route('**/api/v1/assignments/classroom/e2e-class', (route) => {
    assignmentPayload = route.request().postDataJSON()
    expect(assignmentPayload.submissionType).toBe('FILE_UPLOAD')
    expect(assignmentPayload.title).toBe('E2E ZIP assignment')
    return route.fulfill({
      status: 201,
      contentType: 'application/json',
      body: JSON.stringify(envelope({
        id: 'e2e-assignment',
        ...assignmentPayload,
        classroomId: 'e2e-class',
        status: 'DRAFT',
        attachments: [],
      })),
    })
  })

  await page.goto('/teacher/classrooms')
  await page.getByRole('button', { name: 'Create classroom' }).first().click()
  const classroomDialog = page.getByRole('dialog')
  await classroomDialog.getByLabel('Class name').fill('E2E Classroom')
  await classroomDialog.getByLabel('Subject').fill('Software Engineering')
  await classroomDialog.getByLabel('Description').fill('Created by Playwright')
  await classroomDialog.getByRole('button', { name: 'Create classroom' }).click()
  await expect(classroomDialog.getByText('E2E1234')).toBeVisible()
  await classroomDialog.getByRole('button', { name: 'Done' }).click()

  await page.route('**/api/v1/classrooms/e2e-class', route => route.fulfill({ json: envelope(classrooms[0]) }))
  await page.route('**/api/v1/classrooms/e2e-class/members', route => route.fulfill({ json: envelope([]) }))
  await page.route('**/api/v1/assignments/classroom/e2e-class?*', route => route.fulfill({
    json: envelope({ content: [], totalPages: 0, totalElements: 0, page: 0, size: 100 }),
  }))
  await page.getByRole('button', { name: 'Open E2E Classroom' }).click()
  await page.getByRole('button', { name: 'Create assignment' }).click()
  await page.getByLabel('Title').fill('E2E ZIP assignment')
  await page.getByLabel('Total marks').fill('50')
  const dueDate = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString().slice(0, 16)
  await page.getByLabel('Due date and time').fill(dueDate)
  await page.getByLabel('Submission format').selectOption('FILE_UPLOAD')
  await page.getByRole('button', { name: 'Save as Draft' }).click()
  await expect(page).toHaveURL(/\/teacher\/classrooms\/e2e-class$/)
  expect(assignmentPayload.submissionType).toBe('FILE_UPLOAD')
  expect(errors, `Unexpected HTTP errors: ${errors.join(', ')}`).toEqual([])
})

test('student joins a classroom and submits a ZIP file', async ({ page }) => {
  const errors = trackUnexpectedHttpErrors(page)
  const student = user('STUDENT')
  let classrooms = []
  let submittedFile
  const assignment = {
    id: 'e2e-assignment',
    title: 'E2E ZIP assignment',
    description: 'Submit a ZIP archive.',
    instructions: 'Upload your project archive.',
    submissionType: 'FILE_UPLOAD',
    totalMarks: 50,
    dueDate: '2030-12-31T17:00:00',
    classroomId: 'e2e-class',
    status: 'PUBLISHED',
    teacherName: 'E2E TEACHER',
  }
  await authenticate(page, student)
  await page.route('**/api/v1/classrooms', async (route) => {
    if (route.request().method() === 'GET') {
      return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(envelope(classrooms)) })
    }
    return route.continue()
  })
  await page.route('**/api/v1/classrooms/join', async (route) => {
    const payload = route.request().postDataJSON()
    expect(payload.joinCode).toBe('E2E1234')
    classrooms = [{
      id: 'e2e-class',
      className: 'E2E Classroom',
      joinCode: 'E2E1234',
      teacherName: 'E2E TEACHER',
      isActive: true,
      memberCount: 1,
    }]
    await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(envelope(classrooms[0])) })
  })
  await page.route('**/api/v1/assignments/e2e-assignment', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope(assignment)),
  }))
  await page.route('**/api/v1/classrooms/e2e-class', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope(classrooms[0] ?? { className: 'E2E Classroom' })),
  }))
  await page.route('**/api/v1/submissions/my/assignment/e2e-assignment', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope(null)),
  }))
  await page.route('**/api/v1/submissions/assignment/e2e-assignment', async (route) => {
    submittedFile = route.request().postDataBuffer()?.toString('latin1')
    return route.fulfill({
      status: 201,
      contentType: 'application/json',
      body: JSON.stringify(envelope({
        id: 'e2e-submission',
        assignmentId: 'e2e-assignment',
        studentId: student.id,
        status: 'SUBMITTED',
        attempts: 1,
      })),
    })
  })

  await page.goto('/student/classrooms')
  await page.getByRole('button', { name: 'Join classroom' }).first().click()
  const joinDialog = page.getByRole('dialog')
  await joinDialog.getByLabel('Join code').fill('e2e1234')
  await joinDialog.getByRole('button', { name: 'Join classroom' }).click()
  await expect(page.getByText('Joined successfully')).toBeVisible()
  await expect(page.getByText('E2E Classroom')).toBeVisible()

  await page.goto('/student/assignments/e2e-assignment')
  await page.getByRole('button', { name: 'Submit assignment' }).click()
  const submissionDialog = page.getByRole('dialog')
  await submissionDialog.locator('input[type=file][accept=".zip,.rar,.tar.gz,.pdf"]').setInputFiles({
    name: 'project.zip',
    mimeType: 'application/zip',
    buffer: Buffer.from('PK\u0003\u0004e2e archive'),
  })
  await expect(submissionDialog.getByText(/project\.zip/)).toBeVisible()
  await submissionDialog.getByRole('button', { name: 'Submit assignment' }).click()
  await expect(page.getByText('Submitted successfully')).toBeVisible()
  expect(submittedFile).toContain('project.zip')
  expect(errors, `Unexpected HTTP errors: ${errors.join(', ')}`).toEqual([])
})

test('AI planner generates and edits a plan, syncs it to the calendar, and toggles completion', async ({ page }) => {
  const errors = trackUnexpectedHttpErrors(page)
  const student = user('STUDENT')
  const today = localDate()
  let approved = false
  let completed = false
  await authenticate(page, student)
  await page.route('**/api/v1/ai/study-plans', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope([])),
  }))
  await page.route('**/api/v1/study-tasks**', (route) => route.request().method() === 'GET'
    ? route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(envelope({ content: [], page: 0, size: 100, totalElements: 0, totalPages: 0 })) })
    : route.continue())
  await page.route('**/api/v1/study-plans/assignments', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope([])),
  }))
  await page.route('**/api/v1/study-plans/generate', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope({
      assignmentId: null,
      assignmentTitle: 'General Study Plan',
      startDate: today,
      endDate: today,
      availableHoursPerDay: 2,
      days: [{
        date: today,
        tasks: [{ title: 'Initial E2E task', description: 'Review notes', priority: 'MEDIUM', durationMinutes: 30 }],
      }],
    })),
  }))
  await page.route('**/api/v1/study-plans/approve', async (route) => {
    approved = true
    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(envelope({ id: 'e2e-plan', status: 'APPROVED' })) })
  })
  await page.route('**/api/v1/calendar/events**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(envelope(approved ? [{
      type: 'STUDY_TASK',
      id: 'e2e-task',
      title: 'Edited E2E study task',
      date: today,
      durationMinutes: 30,
      priority: 'MEDIUM',
      isCompleted: completed,
    }] : [])),
  }))
  await page.route('**/api/v1/study-tasks/e2e-task/toggle-complete', async (route) => {
    completed = !completed
    await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(envelope(null)) })
  })

  await page.goto('/student/plans')
  await page.getByLabel('Start date').fill(today)
  await page.getByLabel('End date').fill(today)
  await page.getByRole('button', { name: 'Generate Plan' }).click()
  await expect(page.getByLabel('Subtask title')).toHaveValue('Initial E2E task')
  await page.getByLabel('Subtask title').fill('Edited E2E study task')
  const approval = page.waitForResponse((response) =>
    response.url().includes('/api/v1/study-plans/approve') && response.request().method() === 'POST')
  await page.getByRole('button', { name: 'Approve & Add to Calendar' }).click()
  const approvalResponse = await approval
  expect(approvalResponse.status()).toBe(200)
  const approvedDraft = approvalResponse.request().postDataJSON()
  expect(approvedDraft.days[0].tasks[0].title).toBe('Edited E2E study task')

  await page.goto('/student/calendar')
  const calendarEvent = page.locator('button[title="Edited E2E study task"]')
  await expect(calendarEvent).toBeVisible()
  await calendarEvent.click()
  await page.getByRole('button', { name: 'Mark as completed' }).click()
  await expect(page.getByRole('button', { name: 'Mark as pending' })).toBeVisible()
  expect(errors, `Unexpected HTTP errors: ${errors.join(', ')}`).toEqual([])
})
