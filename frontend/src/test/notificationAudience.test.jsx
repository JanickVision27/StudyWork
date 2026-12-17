import React from 'react'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { http } from 'msw'
import { it, expect, vi } from 'vitest'
import { BASE, ok, student, teacher } from './mocks/handlers'
import { server } from './mocks/server'
import NotificationBell from '@/components/layout/NotificationBell'
import { useAuth } from '@/context/AuthContext'

vi.mock('@/context/AuthContext', () => ({ useAuth: vi.fn() }))

it('never reuses a fresh notification list or count across accounts', async () => {
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 30000 } } })
  const user = userEvent.setup()
  let account = student
  useAuth.mockImplementation(() => ({ user: account, role: account.role }))
  server.use(
    http.get(`${BASE}/notifications/unread-count`, () => ok({ unreadCount: account === student ? 2 : 1 })),
    http.get(`${BASE}/notifications`, () => ok([{ id: 'notice', title: account === student ? 'Private reminder' : 'New submission', createdAt: '2026-01-01T10:00:00' }])),
  )
  function bell() {
    return <QueryClientProvider client={client}><MemoryRouter><NotificationBell key={account.id}/></MemoryRouter></QueryClientProvider>
  }
  const view = render(bell())
  await user.click(await screen.findByRole('button', { name: 'Notifications, 2 unread' }))
  expect(await screen.findByText('Private reminder')).toBeVisible()
  account = teacher
  view.rerender(bell())
  expect(screen.queryByRole('button', { name: 'Notifications, 2 unread' })).toBeNull()
  await user.click(await screen.findByRole('button', { name: 'Notifications, 1 unread' }))
  expect(await screen.findByText('New submission')).toBeVisible()
  expect(screen.queryByText('Private reminder')).toBeNull()
})

it('chimes only on unread increases after interaction, not initial load, reads or account switches', async () => {
  const { renderHook, fireEvent } = await import('@testing-library/react')
  const { useNotificationChime } = await import('@/components/layout/useNotificationChime')
  const start = vi.fn()
  const close = vi.fn(async () => {})
  vi.stubGlobal('AudioContext', class {
    state = 'running'
    currentTime = 0
    close = close
    createOscillator() { return { frequency: {}, start, stop() {}, connect: node => node } }
    createGain() { return { connect() {}, gain: { setValueAtTime() {}, linearRampToValueAtTime() {}, exponentialRampToValueAtTime() {} } } }
  })
  try {
    const { rerender, unmount } = renderHook(([id, n]) => useNotificationChime(id, n), { initialProps: ['a', undefined] })
    fireEvent.click(document.body)
    rerender(['a', 3])
    rerender(['a', 2])
    rerender(['a', 2])
    rerender(['b', 8])
    expect(start).not.toHaveBeenCalled()
    rerender(['b', 9])
    rerender(['b', 9])
    expect(start).toHaveBeenCalledTimes(2) // two harmonics, one chime
    unmount()
    expect(close).toHaveBeenCalledOnce()
  } finally { vi.unstubAllGlobals() }
})
