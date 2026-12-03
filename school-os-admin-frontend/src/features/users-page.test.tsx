import type { ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { adminApi } from '@/lib/api/client'
import { UsersPage } from '@/features/users/users-page'

const state = vi.hoisted(() => ({
  permissions: new Set<string>(['USER_VIEW', 'USER_MANAGE']),
  calls: [] as { method: string; url: string; body?: unknown }[],
}))

vi.mock('@/lib/permissions/use-admin-permissions', () => ({
  useAdminPermissions: () => ({
    has: (code: string) => state.permissions.has(code),
    allows: () => true,
    isSuperAdmin: false,
  }),
  Can: ({ children }: { children: ReactNode }) => <>{children}</>,
}))

let client: QueryClient
function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

function respond(routes: Record<string, unknown>) {
  adminApi.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const method = (cfg.method ?? 'get').toUpperCase()
    state.calls.push({ method, url: cfg.url ?? '', body: typeof cfg.data === 'string' ? JSON.parse(cfg.data) : cfg.data })
    const key = `${method} ${cfg.url}`
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (key in routes) return ok(routes[key])
    throw new AxiosError(`unmocked ${key}`, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
  }
}

const users = [
  { id: 'u1', organizationId: 'o1', firstName: 'Ada', lastName: 'Obi', email: 'ada@example.test', phone: '1', isActive: true, emailVerified: false, twoFactorEnabled: true },
  { id: 'u2', organizationId: 'o1', firstName: 'Bola', lastName: 'Eze', email: 'bola@example.test', phone: '2', isActive: true, emailVerified: true, twoFactorEnabled: false },
]

beforeEach(() => {
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } } })
  state.permissions = new Set(['USER_VIEW', 'USER_MANAGE'])
  state.calls = []
  respond({ 'GET /users': users, 'GET /organizations': [] })
})

describe('platform admin access recovery', () => {
  it('offers email verification and 2FA reset only for the affected user', async () => {
    render(<UsersPage />, { wrapper })
    await screen.findAllByText('ada@example.test')

    // DataTable renders both mobile and desktop layouts, so each action appears twice.
    expect(screen.getAllByTitle('Verify Email')).toHaveLength(2)
    expect(screen.getAllByTitle('Reset 2FA')).toHaveLength(2)
  })

  it('hides recovery actions without USER_MANAGE', async () => {
    state.permissions = new Set(['USER_VIEW'])
    render(<UsersPage />, { wrapper })
    await screen.findAllByText('ada@example.test')
    expect(screen.queryByTitle('Verify Email')).toBeNull()
    expect(screen.queryByTitle('Reset 2FA')).toBeNull()
  })

  it('sends the manual email verification request after confirmation', async () => {
    const user = userEvent.setup()
    render(<UsersPage />, { wrapper })
    await screen.findAllByText('ada@example.test')
    await user.click(screen.getAllByTitle('Verify Email')[0])
    await user.click(await screen.findByRole('button', { name: 'Verify email' }))
    await vi.waitFor(() => expect(state.calls.some((c) => c.method === 'POST' && c.url === '/users/u1/verify-email')).toBe(true))
  })

  it('sends the manual unverify request after confirmation', async () => {
    const user = userEvent.setup()
    render(<UsersPage />, { wrapper })
    await screen.findAllByText('ada@example.test')
    await user.click(screen.getAllByTitle('Unverify Email')[0])
    await user.click(await screen.findByRole('button', { name: 'Unverify email' }))
    await vi.waitFor(() => expect(state.calls.some((c) => c.method === 'POST' && c.url === '/users/u2/unverify-email')).toBe(true))
  })

  it('sends the 2FA reset request after confirmation', async () => {
    const user = userEvent.setup()
    render(<UsersPage />, { wrapper })
    await screen.findAllByText('ada@example.test')
    await user.click(screen.getAllByTitle('Reset 2FA')[0])
    await user.click(await screen.findByRole('button', { name: 'Reset 2FA' }))
    await vi.waitFor(() => expect(state.calls.some((c) => c.method === 'POST' && c.url === '/users/u1/reset-2fa')).toBe(true))
  })
})
