import SubmitAssignmentModal from '@/components/assignment/SubmitAssignmentModal'
import React from 'react'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, it } from 'vitest'
import { server } from './mocks/server'
import { student, teacher } from './mocks/handlers'
import { BASE, ok, renderWithProviders } from './utils'
import Header from '@/components/layout/Header'
import Sidebar from '@/components/layout/Sidebar'
import { LayoutProvider } from '@/context/LayoutContext'
import StudyPlanner from '@/pages/student/StudyPlanner'

function renderStudent(ui, route = '/student/plans', user = student) {
  return renderWithProviders(<LayoutProvider>{ui}</LayoutProvider>, { route, user })
}

it.each([['plans', 'AI Study Planner'], ['calendar', 'Study Calendar']])('offers route-aware help only in the header on %s', async (route, title) => {
  const user = userEvent.setup()
  renderStudent(<><Sidebar/><Header onMenuClick={() => {}}/></>, `/student/${route}`)
  // jsdom lacks the native dialog methods.
  const dialog = document.querySelector("dialog")
  dialog.showModal ??= () => { dialog.open = true }
  dialog.close ??= () => { dialog.open = false; dialog.dispatchEvent(new Event("close")) }
  const trigger = screen.getByRole('button', { name: 'Student Guide & Help' })
  expect(within(screen.getByRole('banner')).getByRole('button', { name: 'Student Guide & Help' })).toBe(trigger)
  await user.click(trigger)
  expect(screen.getByRole("searchbox")).toHaveFocus()
  expect(screen.getByRole('heading', { name: title })).toBeVisible()
  await user.click(screen.getByRole('button', { name: 'Joining classrooms' }))
  expect(screen.getByText('Get your code')).toBeVisible()
  await user.type(screen.getByRole('searchbox'), 'zip')
  expect(screen.getByText('Prepare your answer')).toBeVisible()
  expect(screen.queryByText('Get your code')).toBeNull()
  await user.click(screen.getByRole('button', { name: 'Close guide' }))
  expect(screen.queryByRole('dialog')).toBeNull()
  expect(trigger).toHaveFocus()
})

it('does not offer student help to teachers', () => {
  renderStudent(<Header onMenuClick={() => {}}/>, '/teacher', teacher)
  expect(screen.queryByLabelText('Student Guide & Help')).toBeNull()
})

const titles = ['Read', 'Practice']
const dates = { startDate: '2030-05-01', endDate: '2030-05-07', availableHoursPerDay: 2 }
const plan = { ...dates, id: 'p1', status: 'APPROVED', items: titles.map(taskTitle => ({
  taskTitle, taskId: taskTitle, reminderType: 'NONE', scheduledDate: dates.startDate, allocatedHours: 1,
})) }

it('approves independent draft reminders', async () => {
  const user = userEvent.setup()
  let body
  server.use(
    http.post(`${BASE}/study-plans/generate`, () => ok({ ...dates, assignmentTitle: 'Math', days: [{
      date: dates.startDate, tasks: titles.map(title => ({ title, priority: 'HIGH', description: 'Notes', guideSteps: ["Review"], durationMinutes: 60 })),
    }] })),
    http.post(`${BASE}/study-plans/chat-modify`, async ({ request }) => {
      const { currentDraft } = await request.json()
      for (const task of currentDraft.days[0].tasks) delete task.reminderType
      return ok({ draft: currentDraft, assistantMessage: 'Revised' })
    }),
    http.post(`${BASE}/study-plans/approve`, async ({ request }) => { body = await request.json(); return ok(plan) }),
  )
  renderStudent(<StudyPlanner/>)
  await user.selectOptions(await screen.findByLabelText(/Plan type/), 'custom')
  await user.type(screen.getByPlaceholderText(/Operating Systems/), 'Math')
  await user.click(screen.getByRole('button', { name: 'Generate AI Study Plan' }))
  await user.selectOptions(await screen.findByLabelText('Reminder for Read'), 'DAY_BEFORE')
  expect(screen.getByLabelText('Reminder for Practice')).toHaveValue('NONE')
  await user.selectOptions(screen.getByLabelText('Reminder for Practice'), 'SAME_DAY')
  await user.type(screen.getByLabelText('Ask AI to modify this plan'), 'Shorten sessions{Enter}')
  await screen.findByText(/Revised/)
  expect(screen.getByLabelText('Reminder for Read')).toHaveValue('DAY_BEFORE')
  await user.click(screen.getByRole('button', { name: /Approve Plan & Add/ }))
  await waitFor(() => expect(body?.days[0].tasks.map(t => t.reminderType)).toEqual(['DAY_BEFORE', 'SAME_DAY']))
})

it('saves just one approved task and rolls back failed edits', async () => {
  const user = userEvent.setup()
  const requests = []
  const stored = structuredClone(plan)
  let finish
  const pending = new Promise(resolve => { finish = resolve })
  server.use(
    http.get(`${BASE}/ai/study-plans`, () => ok([stored])),
    http.put(`${BASE}/study-tasks/Read`, async ({ request }) => {
      requests.push(await request.json())
      await pending
      if (requests.length !== 1) return HttpResponse.json({}, { status: 400 })
      stored.items[0].reminderType = requests[0].reminderType
      return ok({ id: 'Read', reminderType: stored.items[0].reminderType })
    }),
  )
  const view = renderStudent(<StudyPlanner/>)
  const control = await screen.findByLabelText('Reminder for Read')
  await user.selectOptions(control, 'SAME_DAY')
  expect(await screen.findByText('Saving…')).toBeVisible()
  expect(control).toBeDisabled()
  expect(screen.getByLabelText('Reminder for Practice')).toHaveValue('NONE')
  finish()
  expect(await screen.findByText('Saved')).toBeVisible()
  expect(requests).toEqual([{ reminderType: 'SAME_DAY' }])
  await user.selectOptions(control, 'DAY_BEFORE')
  expect(await screen.findByText(/Reminder not saved/)).toBeVisible()
  expect(control).toHaveValue('SAME_DAY')
  view.unmount()
  renderStudent(<StudyPlanner/>)
  expect(await screen.findByLabelText('Reminder for Read')).toHaveValue('SAME_DAY')
  expect(screen.getByLabelText('Reminder for Practice')).toHaveValue('NONE')
})

it('retries a busy provider once and recovers without restarting', async () => {
  let attempts = 0
  server.use(http.post(`${BASE}/study-plans/generate`, () => {
    if (++attempts === 1) return HttpResponse.json({}, { status: 503 })
    return ok({ ...dates, assignmentTitle: 'Recovered plan', days: [] })
  }))
  const user = userEvent.setup()
  renderStudent(<StudyPlanner/>)
  await user.selectOptions(await screen.findByLabelText(/Plan type/), 'custom')
  await user.type(screen.getByPlaceholderText(/Operating Systems/), 'Math')
  await user.click(screen.getByRole('button', { name: 'Generate AI Study Plan' }))
  expect(await screen.findByText('Recovered plan', {}, { timeout: 3500 })).toBeVisible()
  expect(attempts).toBe(2)
})

it('offers an editable non-AI plan after an outage and preserves failed tweak instructions', async () => {
  let attempts = 0
  server.use(
    http.post(`${BASE}/study-plans/generate`, () => {
      attempts++
      return HttpResponse.json({}, { status: 503 })
    }),
    http.post(`${BASE}/study-plans/chat-modify`, () => HttpResponse.json({}, { status: 502 })),
  )
  const user = userEvent.setup()
  renderStudent(<StudyPlanner/>)
  await user.selectOptions(await screen.findByLabelText(/Plan type/), 'custom')
  await user.type(screen.getByPlaceholderText(/Operating Systems/), 'Math')
  await user.click(screen.getByRole('button', { name: 'Generate AI Study Plan' }))
  await user.click(await screen.findByRole('button', { name: 'Create starter plan' }, { timeout: 3500 }))
  expect(attempts).toBe(2)
  expect(await screen.findByText(/Not AI-generated/)).toBeVisible()
  const input = screen.getByLabelText('Ask AI to modify this plan')
  await user.type(input, 'Shorter sessions{Enter}')
  expect(await screen.findByText(/instructions are intact/)).toBeVisible()
  expect(input).toHaveValue('Shorter sessions')
  expect(screen.getByText('Final review: Math')).toBeVisible()
  server.use(http.post(`${BASE}/study-plans/chat-modify`, async ({ request }) => {
    const { currentDraft, userPrompt } = await request.json()
    return ok({ draft: currentDraft, assistantMessage: `Recovered: ${userPrompt}` })
  }))
  await user.click(screen.getByRole('button', { name: 'Retry update' }))
  expect(await screen.findByText(/Recovered: Shorter sessions/)).toBeVisible()
  expect(input).toHaveValue('')
})

it('refreshes planner options after submitting and retains other assignments', async () => {
  const user = userEvent.setup()
  let submitted = false
  const options = [{ id: 'a', title: 'Essay' }, { id: 'b', title: 'Lab' }]
  server.use(
    http.get(`${BASE}/study-plans/assignments`, () => ok(submitted ? options.slice(1) : options)),
    http.post(`${BASE}/submissions/assignment/a`, () => {
      submitted = true
      return ok({ id: 'sub' })
    }),
  )
  function Flow() {
    const [open, setOpen] = React.useState(false)
    return <><StudyPlanner/><button onClick={() => setOpen(true)}>Submit essay</button>
      <SubmitAssignmentModal open={open} assignmentId="a" submissionType="TEXT" onSaved={() => {}} onClose={() => setOpen(false)}/></>
  }
  renderStudent(<Flow/>)
  await user.selectOptions(await screen.findByLabelText(/Plan type/), await screen.findByRole('option', { name: /Essay/ }))
  await user.click(screen.getByText('Submit essay'))
  const dialog = within(await screen.findByRole('dialog'))
  await user.type(dialog.getByLabelText(/Text response/), 'Work')
  await user.click(dialog.getByRole('button', { name: 'Submit assignment' }))
  await waitFor(() => expect(screen.queryByRole('option', { name: /Essay/ })).toBeNull())
  expect(screen.getByRole('option', { name: /Lab/ })).toBeInTheDocument()
  expect(screen.getByLabelText(/Plan type/)).toHaveValue('')
})

it('keeps personal Java study dates and focus separate from classroom deadlines', async () => {
  let payload
  server.use(
    http.get(`${BASE}/study-plans/assignments`, () => ok([{ id: 'db', title: 'DBMS', dueDate: '2030-05-31T12:00:00' }])),
    http.post(`${BASE}/study-plans/generate`, async ({ request }) => {
      payload = await request.json()
      return new HttpResponse(null, { status: 504 })
    }),
  )
  const user = userEvent.setup()
  renderStudent(<StudyPlanner/>)
  const mode = await screen.findByLabelText(/Plan type/)
  await screen.findByRole('option', { name: /DBMS/ })
  await user.selectOptions(mode, 'custom')
  await user.type(screen.getByPlaceholderText(/Operating Systems/), 'Java Programming')
  await user.type(screen.getByPlaceholderText(/Virtual Memory/), 'Collections and JDBC')
  const end = screen.getByLabelText(/End date/).value
  await user.selectOptions(mode, 'db')
  await waitFor(() => expect(screen.getByLabelText(/End date/)).toHaveValue('2030-05-31'))
  await user.selectOptions(mode, 'custom')
  await waitFor(() => expect(screen.getByLabelText(/End date/)).toHaveValue(end))
  await user.click(screen.getByRole('button', { name: 'Generate AI Study Plan' }))
  await user.click(await screen.findByRole('button', { name: 'Create starter plan' }))
  expect(payload).toMatchObject({ assignmentId: null, customSubject: 'Java Programming', customFocus: 'Collections and JDBC', endDate: end })
  expect(await screen.findByText('Final review: Java Programming')).toBeVisible()
})
