import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AdminAuthGate } from './admin-auth-gate'

type AuthStatus = 'idle' | 'restoring' | 'authenticated' | 'anonymous' | 'error'

const mocks = vi.hoisted(() => ({
  state: {
    status: 'idle' as AuthStatus,
    error: null as Error | null,
    assignments: [] as unknown[],
    restore: vi.fn(async () => {}),
    expire: vi.fn(),
  },
  navigations: [] as { to: string; redirect?: string }[],
}))

// The gate only reads these slices from the Zustand store; a tiny selector-compatible
// stand-in keeps the test independent of token storage and the axios client.
vi.mock('@/stores/auth', () => ({
  useAdminAuth: Object.assign(
    (selector: (state: typeof mocks.state) => unknown) => selector(mocks.state),
    { getState: () => mocks.state },
  ),
}))

vi.mock('@tanstack/react-router', () => ({
  Navigate: ({ to, search }: { to: string; search?: { redirect?: string } }) => {
    mocks.navigations.push({ to, redirect: search?.redirect })
    return <div data-testid="navigate">{`${to}:${search?.redirect ?? ''}`}</div>
  },
  useRouterState: ({ select }: { select?: (state: { location: { pathname: string } }) => unknown }) =>
    select ? select({ location: { pathname: '/organizations' } }) : { location: { pathname: '/organizations' } },
}))

describe('AdminAuthGate', () => {
  beforeEach(() => {
    mocks.state.status = 'anonymous'
    mocks.state.error = null
    mocks.state.assignments = []
    mocks.state.restore.mockClear()
    mocks.navigations.length = 0
  })

  it('redirects an anonymous administrator to login with the current path as redirect', () => {
    render(
      <AdminAuthGate>
        <div>Private platform area</div>
      </AdminAuthGate>,
    )

    const navigate = screen.getByTestId('navigate')
    expect(navigate).toHaveTextContent('/login:/organizations')
    expect(mocks.navigations).toEqual([{ to: '/login', redirect: '/organizations' }])
    expect(screen.queryByText('Private platform area')).not.toBeInTheDocument()
    expect(mocks.state.restore).not.toHaveBeenCalled()
  })

  it('renders authenticated children without navigating', () => {
    mocks.state.status = 'authenticated'

    render(
      <AdminAuthGate>
        <div>Private platform area</div>
      </AdminAuthGate>,
    )

    expect(screen.getByText('Private platform area')).toBeInTheDocument()
    expect(screen.queryByTestId('navigate')).not.toBeInTheDocument()
    expect(mocks.navigations).toEqual([])
  })

  it('shows a verifying state and restores the session while idle', () => {
    mocks.state.status = 'idle'

    render(
      <AdminAuthGate>
        <div>Private platform area</div>
      </AdminAuthGate>,
    )

    expect(screen.getByText(/Verifying platform administrator session/i)).toBeInTheDocument()
    expect(screen.queryByText('Private platform area')).not.toBeInTheDocument()
    expect(mocks.state.restore).toHaveBeenCalledTimes(1)
  })
})
