import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import Home from '@/pages/shared/Home'

describe('public home admin access', () => {
  it('shows a visible admin portal link to the existing admin login route', () => {
    render(<MemoryRouter><Home /></MemoryRouter>)

    const links = screen.getAllByRole('link', { name: /admin portal/i })
    expect(links.length).toBeGreaterThan(0)
    for (const link of links) {
      expect(link).toHaveAttribute('href', '/admin/login')
      expect(link).toBeVisible()
    }
  })
})
