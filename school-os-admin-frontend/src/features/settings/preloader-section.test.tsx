import type { ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { adminApi } from '@/lib/api/client'
import { PreloaderSection } from './preloader-section'

const permissionState = vi.hoisted(() => ({
  permissions: new Set<string>(['SYSTEM_MANAGE']),
}))

vi.mock('@/lib/permissions/use-admin-permissions', () => ({
  useAdminPermissions: () => ({ has: (code: string) => permissionState.permissions.has(code) }),
}))

let client: QueryClient
const calls: { method: string; url: string; body?: unknown }[] = []

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

function respond(routes: Record<string, unknown>) {
  adminApi.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const method = (cfg.method ?? 'get').toUpperCase()
    const body = typeof cfg.data === 'string' ? JSON.parse(cfg.data) : cfg.data
    calls.push({ method, url: cfg.url ?? '', body })
    const key = `${method} ${cfg.url}`
    if (key in routes) return { data: routes[key], status: 200, statusText: 'OK', headers: {}, config: cfg }
    throw new AxiosError(`unmocked ${key}`, undefined, cfg, null, {
      data: {},
      status: 404,
      statusText: '',
      headers: {},
      config: cfg,
    })
  }
}

beforeEach(() => {
  permissionState.permissions = new Set(['SYSTEM_MANAGE'])
  calls.length = 0
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})

describe('PreloaderSection', () => {
  it('loads platform pre-loader defaults, allows toggling off and renaming', async () => {
    const user = userEvent.setup()
    respond({
      'GET /settings/preloader': {
        enabled: true,
        name: 'School OS',
        tagline: 'Preparing your workspace...',
        variant: 'RING',
        showProgressBar: true,
        transitionOnRouteChange: true,
        accentColor: null,
      },
      'PUT /settings/preloader': {
        enabled: false,
        name: 'Campus Cloud',
        tagline: 'Preparing your workspace...',
        variant: 'RING',
        showProgressBar: true,
        transitionOnRouteChange: true,
        accentColor: null,
      },
    })

    render(<PreloaderSection />, { wrapper })

    await waitFor(() => expect(calls.some((c) => c.method === 'GET' && c.url === '/settings/preloader')).toBe(true))
    const nameInput = await screen.findByLabelText(/Pre-loader display name/i)
    expect(nameInput).toHaveValue('School OS')
    expect(screen.getByText('Enabled Platform-Wide')).toBeInTheDocument()

    await user.clear(nameInput)
    await user.type(nameInput, 'Campus Cloud')
    await user.click(screen.getByRole('switch', { name: 'Enable platform pre-loader' }))
    expect(screen.getByText('Disabled Platform-Wide')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Save pre-loader settings/i }))

    await waitFor(() => {
      const put = calls.find((c) => c.method === 'PUT' && c.url === '/settings/preloader')
      expect(put).toBeDefined()
      expect(put?.body).toMatchObject({
        enabled: false,
        name: 'Campus Cloud',
      })
    })
  })

  it('keeps global pre-loader settings read-only without SYSTEM_MANAGE', async () => {
    permissionState.permissions = new Set(['SYSTEM_VIEW'])
    respond({
      'GET /settings/preloader': {
        enabled: true,
        name: 'School OS',
        tagline: 'Preparing your workspace...',
        variant: 'RING',
        showProgressBar: true,
        transitionOnRouteChange: true,
        accentColor: null,
      },
    })

    render(<PreloaderSection />, { wrapper })

    const nameInput = await screen.findByLabelText(/Pre-loader display name/i)
    expect(nameInput).toBeDisabled()
    expect(screen.queryByRole('button', { name: /Save pre-loader settings/i })).toBeNull()
  })
})
