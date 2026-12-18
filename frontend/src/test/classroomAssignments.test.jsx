import React from 'react'
import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { expect, it } from 'vitest'
import { server } from './mocks/server'
import { teacher, student } from './mocks/handlers'
import { BASE, assignment, classroom, fail, ok, paged, renderApp } from './utils'

const room = `/teacher/classrooms/${classroom.id}`
const endpoint = `${BASE}/assignments/classroom/${classroom.id}`

it('keeps Assignments in student navigation', async () => {
  renderApp('/student/assignments', { user: student })
  const sidebar = await screen.findByRole('complementary', { name: 'Primary' })
  expect(within(sidebar).getByRole('link', { name: 'Assignments' })).toHaveAttribute('href', '/student/assignments')
})

it('opens classroom work from the teacher card and keeps submissions and grading accessible', async () => {
  const user = userEvent.setup()
  server.use(http.get(endpoint, () => paged([assignment, { ...assignment, id: 'a2', classroomId: 'other', title: 'Other work' }])))
  renderApp('/teacher/classrooms', { user: teacher })
  const sidebar = within(await screen.findByRole('complementary', { name: 'Primary' }))
  expect(sidebar.queryByRole('link', { name: 'Assignments' })).toBeNull()
  for (const name of ['Submissions', 'Grading']) expect(sidebar.getByRole('link', { name })).toBeVisible()
  await user.click(await screen.findByRole('button', { name: `Open ${classroom.className}` }))
  expect(await screen.findByText(assignment.title)).toBeVisible()
  expect(screen.queryByText('Other work')).toBeNull()
  await user.click(screen.getByRole('button', { name: /View assignment/ }))
  expect(await screen.findByText(assignment.instructions)).toBeVisible()
  await user.click(screen.getByRole('button', { name: 'Open grading queue' }))
  expect(await screen.findByRole('heading', { name: /grading/i })).toBeVisible()
})

it('creates work using the classroom path, without a selectable classroom', async () => {
  const user = userEvent.setup()
  let payload
  server.use(http.post(endpoint, async ({ request }) => {
    payload = await request.json()
    return ok({ ...assignment, ...payload, status: 'DRAFT' })
  }))
  renderApp(room, { user: teacher })
  await user.click(await screen.findByRole('button', { name: 'Create assignment' }))
  expect(await screen.findByText(`Classroom: ${classroom.className} · ${classroom.subject}`)).toBeVisible()
  expect(screen.queryByRole('combobox', { name: /classroom/i })).toBeNull()
  await user.type(screen.getByLabelText(/^Title/), 'Lab work')
  fireEvent.change(screen.getByLabelText(/Due date and time/), { target: { value: '2099-05-10T10:00' } })
  expect(screen.getByLabelText('Submission format')).toHaveValue('FILE_UPLOAD')
  expect(screen.queryByRole('option', { name: /Text and File/ })).toBeNull()
  await user.click(screen.getByRole('button', { name: /Save as Draft/i }))
  await waitFor(() => expect(payload).toMatchObject({ title: 'Lab work', submissionType: 'FILE_UPLOAD' }))
  expect(payload).not.toHaveProperty('classroomId')
  expect(await screen.findByRole('heading', { name: classroom.className })).toBeVisible()
})

it('blocks management when the classroom API denies ownership', async () => {
  server.use(http.get(`${BASE}/classrooms/foreign`, () => fail(403, 'Forbidden')))
  renderApp('/teacher/classrooms/foreign', { user: teacher })
  expect(await screen.findByText('Could not open this classroom')).toBeVisible()
  expect(screen.queryByRole('button', { name: 'Create assignment' })).toBeNull()
})

it('refuses an edit whose assignment belongs to a different room', async () => {
  server.use(http.get(`${BASE}/assignments/${assignment.id}`, () => ok({ ...assignment, classroomId: 'other' })))
  renderApp(`${room}/assignments/${assignment.id}/edit`, { user: teacher })
  expect(await screen.findByText('Assignment unavailable in this classroom.')).toBeVisible()
  expect(screen.queryByLabelText(/^Title/)).toBeNull()
})

it('confirms deletion and displays the archived assignment when work exists', async () => {
  const user = userEvent.setup()
  let deletes = 0
  server.use(
    http.get(endpoint, () => paged([{ ...assignment, status: deletes ? 'ARCHIVED' : 'PUBLISHED' }])),
    http.get(`${BASE}/submissions/assignment/${assignment.id}`, () => ok([{ id: 'sub1' }])),
    http.delete(`${BASE}/assignments/${assignment.id}`, () => { deletes++; return ok({ ...assignment, status: 'ARCHIVED' }) }),
  )
  renderApp(room, { user: teacher })
  const remove = await screen.findByRole('button', { name: 'Delete' })
  await user.click(remove)
  expect(screen.getByText(/keeping all submissions and grades/)).toBeVisible()
  await user.click(screen.getByRole('button', { name: 'Cancel' }))
  expect(deletes).toBe(0)
  await user.click(remove)
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }))
  expect(await screen.findByText('Archived', { selector: 'span' })).toBeVisible()
  expect(deletes).toBe(1)
  expect(screen.getByRole('button', { name: /View assignment/ })).toBeVisible()
})

it('edits assignment details without moving it to another classroom', async () => {
  const user = userEvent.setup()
  let update
  server.use(http.put(`${BASE}/assignments/${assignment.id}`, async ({ request }) => {
    update = await request.json()
    return ok({ ...assignment, ...update })
  }))
  renderApp(room, { user: teacher })
  await user.click(await screen.findByRole('button', { name: 'Edit' }))
  const input = await screen.findByDisplayValue(assignment.title)
  await user.clear(input)
  await user.type(input, 'Updated work')
  await user.click(screen.getByRole('button', { name: 'Save changes' }))
  await waitFor(() => expect(update?.title).toBe('Updated work'))
  expect(update).not.toHaveProperty('classroomId')
  expect(await screen.findByRole('heading', { name: classroom.className })).toBeVisible()
})

it('sends the classroom subject separately from its name', async () => {
  let body
  const user = userEvent.setup()
  server.use(http.post(`${BASE}/classrooms`, async ({ request }) => {
    body = await request.json()
    return ok({ ...classroom, ...body })
  }))
  renderApp('/teacher/classrooms', { user: teacher })
  await user.click(await screen.findByRole('button', { name: 'Create classroom' }))
  const dialog = within(screen.getByRole('dialog'))
  await user.type(dialog.getByLabelText(/Class name/), 'Section A')
  await user.click(dialog.getByRole('button', { name: 'Create classroom' }))
  expect(await dialog.findByText('Subject is required')).toBeVisible()
  await user.type(dialog.getByLabelText(/Subject/), 'Software Engineering')
  await user.click(dialog.getByRole('button', { name: 'Create classroom' }))
  await waitFor(() => expect(body).toMatchObject({ className: 'Section A', subject: 'Software Engineering' }))
})

it('lets students leave a breakdown preview for a preselected planner assignment', async () => {
  const user = userEvent.setup()
  server.use(
    http.post(`${BASE}/ai/assignments/${assignment.id}/breakdown`, () => ok({ suggestions: [] })),
    http.get(`${BASE}/study-plans/assignments`, () => ok([{ ...assignment, classroomName: classroom.className }])),
  )
  renderApp(`/student/assignments/${assignment.id}`, { user: student })
  await user.click(await screen.findByRole('button', { name: /Break Down Assignment/i }))
  await user.click(await screen.findByRole('button', { name: 'Open in Study Planner' }))
  await waitFor(() => expect(screen.getByLabelText(/Plan type/)).toHaveValue(assignment.id))
  await waitFor(() => expect(screen.getByLabelText(/End date/)).toHaveValue(assignment.dueDate.slice(0, 10)))
})
