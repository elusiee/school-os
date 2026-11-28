import type { ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { adminApi } from '@/lib/api/client'
import { OverridesPage } from '@/features/overrides/overrides-page'
import { InstalmentsPage } from '@/features/instalments/instalments-page'
import { SubscriptionsPage } from '@/features/subscriptions/subscriptions-page'
import { PaymentsPage } from '@/features/payments/payments-page'
import { AuditLogsPage } from '@/features/audit-logs/audit-logs-page'

const state = vi.hoisted(() => ({
  permissions: new Set<string>(['SUBSCRIPTION_VIEW', 'SUBSCRIPTION_MANAGE', 'PAYMENT_VIEW', 'PAYMENT_MANAGE', 'PLAN_VIEW', 'PLAN_MANAGE']),
  calls: [] as { method: string; url: string; params?: unknown; body?: unknown }[],
}))

vi.mock('@/lib/permissions/use-admin-permissions', () => ({
  useAdminPermissions: () => ({
    has: (code: string) => state.permissions.has(code),
    allows: () => true,
    isSuperAdmin: false,
  }),
  Can: ({ children }: { children: ReactNode }) => <>{children}</>,
}))

vi.mock('@tanstack/react-router', () => ({
  useNavigate: () => vi.fn(),
  Link: ({ children }: { children: ReactNode }) => <>{children}</>,
}))

let client: QueryClient
function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

type RouteHandler = (cfg: InternalAxiosRequestConfig) => unknown

/**
 * Contract-aware mock: routes can inspect query params and request bodies, so
 * tests cannot accidentally hide a parameter mismatch behind a loose URL match.
 */
function respond(routes: Record<string, unknown | RouteHandler>) {
  adminApi.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const method = (cfg.method ?? 'get').toUpperCase()
    state.calls.push({
      method,
      url: cfg.url ?? '',
      params: cfg.params,
      body: typeof cfg.data === 'string' ? JSON.parse(cfg.data) : cfg.data,
    })
    const key = `${method} ${cfg.url}`
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (key in routes) {
      const route = routes[key]
      return ok(typeof route === 'function' ? (route as RouteHandler)(cfg) : route)
    }
    throw new AxiosError(`unmocked ${key}`, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
  }
}

const orgs = [{ id: 'o1', name: 'Greenfield Academy', slug: 'greenfield-academy', subscriptionStatus: 'TRIAL', activePlanName: 'Trial Plan' }]
const override = { id: 'ov1', organizationId: 'o1', resourceCode: 'reports', value: 'true', reason: 'Exam term', expiresAt: '2099-12-31T00:00:00Z', active: true, createdAt: '2026-11-01T00:00:00Z', actorAdminId: 'a1' }
const catalog = [{ id: 'r1', code: 'reports', name: 'Reports', type: 'FLAG', active: true, defaultValue: 'true' }]

beforeEach(() => {
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } } })
  state.permissions = new Set(['SUBSCRIPTION_VIEW', 'SUBSCRIPTION_MANAGE', 'PAYMENT_VIEW', 'PAYMENT_MANAGE', 'PLAN_VIEW', 'PLAN_MANAGE'])
  state.calls = []
})

describe('override management contract', () => {
  function mockOverrides() {
    respond({
      'GET /organizations': orgs,
      'GET /plan-resources': catalog,
      'GET /entitlement-overrides': (cfg: InternalAxiosRequestConfig) => {
        const orgId = cfg.params?.organizationId
        return orgId ? [override] : [override, { ...override, id: 'ov2', organizationId: 'o2', reason: 'Other school' }]
      },
      'POST /entitlement-overrides': override,
      'DELETE /entitlement-overrides/ov1': null,
    })
  }

  it('lists all overrides when the organisation filter is ALL (no query param)', async () => {
    mockOverrides()
    render(<OverridesPage />, { wrapper })
    expect((await screen.findAllByText('reports · Reports')).length).toBeGreaterThan(0)
    const call = state.calls.find((c) => c.url === '/entitlement-overrides')!
    expect(call.params).toBeUndefined()
  })

  it('scopes the request to one organisation when selected', async () => {
    mockOverrides()
    render(<OverridesPage />, { wrapper })
    await screen.findAllByText('reports · Reports')
    await userEvent.selectOptions(screen.getAllByRole('combobox')[0], 'o1')
    await vi.waitFor(() => {
      const calls = state.calls.filter((c) => c.url === '/entitlement-overrides')
      expect(calls.some((c) => (c.params as { organizationId?: string } | undefined)?.organizationId === 'o1')).toBe(true)
    })
  })

  it('sends an ISO-8601 expiry with an explicit UTC offset', async () => {
    mockOverrides()
    render(<OverridesPage />, { wrapper })
    await screen.findAllByText('reports · Reports')
    await userEvent.click(screen.getByRole('button', { name: /new override/i }))
    const dialog = screen.getByRole('dialog')
    await userEvent.selectOptions(within(dialog).getByLabelText(/Organisation/i), 'o1')
    await userEvent.selectOptions(within(dialog).getByLabelText(/Entitlement/i), 'reports')
    await userEvent.type(within(dialog).getByLabelText(/Override value/i), 'true')
    await userEvent.type(within(dialog).getByLabelText(/Reason/i), 'Term capacity')
    const expiry = within(dialog).getByLabelText(/Expires at/i) as HTMLInputElement
    await userEvent.type(expiry, '2099-12-31T14:30')
    await userEvent.click(screen.getByRole('button', { name: /create override/i }))

    await vi.waitFor(() => {
      const post = state.calls.find((c) => c.method === 'POST' && c.url === '/entitlement-overrides')
      expect(post).toBeDefined()
      const body = post!.body as { expiresAt?: string }
      expect(String(body.expiresAt)).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$/)
    })
  })

  it('renders an error state when the API rejects the request', async () => {
    respond({
      'GET /organizations': orgs,
      'GET /plan-resources': catalog,
      'GET /entitlement-overrides': () => { throw new AxiosError('server', undefined, {} as InternalAxiosRequestConfig, null, { data: { message: 'server error' }, status: 500, statusText: '', headers: {}, config: {} as InternalAxiosRequestConfig }) },
    })
    render(<OverridesPage />, { wrapper })
    expect(await screen.findByText(/server error/i)).toBeInTheDocument()
  })

  it('hides the page from users without SUBSCRIPTION_VIEW', () => {
    state.permissions = new Set()
    respond({})
    render(<OverridesPage />, { wrapper })
    expect(screen.getByText(/Access Denied/i)).toBeInTheDocument()
  })
})

describe('subscription manage-action visibility', () => {
  it('shows only view actions to read-only administrators', async () => {
    state.permissions = new Set(['SUBSCRIPTION_VIEW'])
    respond({
      'GET /subscriptions': [{ id: 's1', organizationId: 'o1', planId: 'p1', planName: 'Trial Plan', status: 'TRIAL', startDate: '2026-11-01T00:00:00Z', endDate: '2026-12-01T00:00:00Z' }],
      'GET /organizations': orgs,
      'GET /plans': [{ id: 'p1', name: 'Trial Plan' }],
      'GET /subscription-instalments': [],
      'GET /payments': [],
      'GET /entitlement-overrides': [],
      'GET /audit-logs': [],
    })
    render(<SubscriptionsPage />, { wrapper })
    expect((await screen.findAllByText('Greenfield Academy')).length).toBeGreaterThan(0)
    expect(screen.queryByText(/Provision license/i)).toBeNull()
    expect(screen.getAllByTitle('View details').length).toBeGreaterThan(0)
    expect(screen.queryByTitle('Suspend')).toBeNull()
    expect(screen.queryByTitle('Cancel')).toBeNull()
  })
})

describe('instalment and payment rendering', () => {
  it('renders overdue instalments and payment event fields', async () => {
    respond({
      'GET /organizations': orgs,
      'GET /subscription-instalments': [{ id: 'i1', organizationId: 'o1', subscriptionId: 's1', sequence: 1, dueDate: '2020-01-01T00:00:00Z', amount: 100, currency: 'NGN', status: 'PENDING', overdue: true }],
      'GET /payments': [],
      'GET /payments/statistics': {},
      'GET /payment-events': [{ id: 'e1', provider: 'MANUAL', providerReference: 'REF-1', status: 'FAILED', processingInfo: 'mismatch', safePayload: { message: 'rejected' } }],
      'GET /payments/reconciliation': [{ paymentId: 'pay1', organizationId: 'o1', providerReference: 'REF-1', amount: 100, currency: 'NGN', paymentStatus: 'PENDING', latestEventStatus: 'FAILED', reason: 'mismatch' }],
    })
    render(<PaymentsPage />, { wrapper })
    expect(await screen.findByText('MANUAL · REF-1')).toBeInTheDocument()
    expect(screen.getByText(/mismatch/)).toBeInTheDocument()
  })

  it('renders instalment status and overdue marker', async () => {
    respond({
      'GET /organizations': orgs,
      'GET /subscription-instalments': [{ id: 'i1', organizationId: 'o1', subscriptionId: 's1', sequence: 1, dueDate: '2020-01-01T00:00:00Z', amount: 100, currency: 'NGN', status: 'PENDING', overdue: true }],
    })
    render(<InstalmentsPage />, { wrapper })
    expect((await screen.findAllByText('#1')).length).toBeGreaterThan(0)
    expect(screen.getAllByLabelText('Overdue').length).toBeGreaterThan(0)
  })
})

describe('audit filtering', () => {
  it('hides platform filters in the selected-organisation view', async () => {
    respond({
      'GET /audit-logs': [{ id: 'log1', action: 'PAYMENT_VERIFY', adminEmail: 'ops@platform.test', success: true, createdAt: '2026-11-01T00:00:00Z' }],
      'GET /organizations': orgs,
      'GET /audit-logs/school/o1': [{ id: 'log2', action: 'SCHOOL_VIEW', success: true, createdAt: '2026-11-02T00:00:00Z' }],
    })
    render(<AuditLogsPage />, { wrapper })
    expect(await screen.findByRole('option', { name: /Greenfield Academy/ })).toBeInTheDocument()
    await userEvent.selectOptions(screen.getAllByRole('combobox')[0], 'o1')
    expect(await screen.findByText(/Platform commercial filters apply only/i)).toBeInTheDocument()
    expect(screen.queryByLabelText('Administrator ID')).toBeNull()
    expect(screen.queryByLabelText('Resource ID')).toBeNull()
  })
})
