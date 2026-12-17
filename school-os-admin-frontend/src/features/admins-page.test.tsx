import type { ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { adminApi } from '@/lib/api/client'
import { AdminsPage } from '@/features/admin-management/admins-page'

const state = vi.hoisted(() => ({
  permissions: new Set<string>(['ADMIN_VIEW', 'ADMIN_MANAGE']),
  calls: [] as { method: string; url: string; body?: unknown }[],
}))

vi.mock('@/lib/permissions/use-admin-permissions', () => ({
  useAdminPermissions: () => ({
    has: (code: string) => state.permissions.has(code),
    allows: () => true,
    isSuperAdmin: state.permissions.has('ADMIN_MANAGE'),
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

const admins = [
  { id: 'a1', email: 'super@example.test', firstName: 'Ada', lastName: 'Root', status: 'ACTIVE', lastLoginAt: null, roleCodes: ['SUPER_ADMIN'], createdAt: '2026-01-01T00:00:00Z', twoFactorEnabled: true },
  { id: 'a2', email: 'plain@example.test', firstName: 'Bola', lastName: 'Admin', status: 'ACTIVE', lastLoginAt: null, roleCodes: ['ADMIN'], createdAt: '2026-01-01T00:00:00Z', twoFactorEnabled: false },
]

beforeEach(() => {
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } } })
  state.permissions = new Set(['ADMIN_VIEW', 'ADMIN_MANAGE'])
  state.calls = []
  respond({ 'GET /admin/admins': admins, 'GET /admin/roles': [] })
})

describe('platform admin 2FA recovery', () => {
  it('offers reset only for an admin with 2FA enabled', async () => {
    render(<AdminsPage />, { wrapper })
    await screen.findAllByText('super@example.test')
    // DataTable renders both mobile and desktop layouts, so the action appears twice.
    expect(screen.getAllByTitle('Reset Admin 2FA')).toHaveLength(2)
  })

  it('hides the reset action without ADMIN_MANAGE', async () => {
    state.permissions = new Set(['ADMIN_VIEW'])
    render(<AdminsPage />, { wrapper })
    await screen.findAllByText('super@example.test')
    expect(screen.queryByTitle('Reset Admin 2FA')).toBeNull()
    expect(screen.queryByRole('button', { name: 'New Administrator' })).toBeNull()
    expect(screen.queryByTitle('Suspend Admin')).toBeNull()
    expect(screen.queryByTitle('Activate Admin')).toBeNull()
  })

  it('sends the admin 2FA reset request after confirmation', async () => {
    const user = userEvent.setup()
    render(<AdminsPage />, { wrapper })
    await screen.findAllByText('super@example.test')
    await user.click(screen.getAllByTitle('Reset Admin 2FA')[0])
    await user.click(await screen.findByRole('button', { name: 'Reset 2FA' }))
    await vi.waitFor(() => expect(state.calls.some((c) => c.method === 'POST' && c.url === '/admin/admins/a1/reset-2fa')).toBe(true))
  })
})
