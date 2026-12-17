import type { ReactNode } from 'react'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { api } from '@/lib/api/client'
import { useWorkspace } from '@/stores/workspace'
import { useAuth } from '@/stores/auth'
import { scope } from '@/lib/tenant/scope'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { activeSubscription, entitledResources, expiredTrialSubscription, inactiveSubscription, trialSubscription } from '@/testing/subscription-fixtures'
import type { TenantSubscription } from '@/lib/api/subscription'
import type { AuthorizationAssignment } from '@/lib/api/generated/model'
import { SubscriptionPage } from './subscription-page'

let subscription: TenantSubscription | null = activeSubscription
let resourcesError = false
let paymentRequests = 0

let client: QueryClient

function setOrganizationPermissions(permissions: string[]) {
  const assignment: AuthorizationAssignment = {
    assignmentId: 'org',
    role: { name: 'SCHOOL_OWNER' },
    scope: { type: 'ORGANIZATION' },
    permissions,
  }
  useAuth.setState({ assignments: [assignment] })
}

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

beforeEach(() => {
  useWorkspace.setState({ activeBranchId: 'b1', activeAssignmentId: null })
  scope.setSlug('test-school')
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  subscription = activeSubscription
  resourcesError = false
  paymentRequests = 0
  setOrganizationPermissions(['SCHOOL_SETTINGS_UPDATE', 'SCHOOL_SETTINGS_VIEW'])
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    const fail = () => { throw new AxiosError('failed', undefined, cfg, null, { data: {}, status: 500, statusText: '', headers: {}, config: cfg }) }
    switch (cfg.url) {
      case '/subscription/current': return ok(subscription)
      case '/subscription/plans': return ok([])
      case '/subscription/resources':
        if (resourcesError) return fail()
        return ok(entitledResources([
          { code: ENTITLEMENTS.MAX_STUDENTS, name: 'Students', type: 'LIMIT', limit: 10, used: 7, remaining: 3, allowed: true },
        ]))
      case '/subscription/payments': paymentRequests++; return ok([])
      case '/subscription/providers': return ok({})
      default: throw new Error(`unmocked ${cfg.url}`)
    }
  }
})

describe('subscription presentation', () => {
  it('shows the backend plan, dates and status', async () => {
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText('School Plan')).toBeInTheDocument()
    expect(screen.getByText('Active')).toBeInTheDocument()
    expect(screen.getByText(/Plan code SCHOOL/)).toBeInTheDocument()
    expect(screen.getByText(/Valid until/)).toBeInTheDocument()
  })

  it('shows backend usage and remaining capacity instead of inventing figures', async () => {
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText('7 / 10')).toBeInTheDocument()
    expect(screen.getByText('3 remaining')).toBeInTheDocument()
  })

  it('explains an expired subscription clearly', async () => {
    subscription = inactiveSubscription
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText(/This subscription is expired/i)).toBeInTheDocument()
    expect(screen.getByText(/has expired. Existing records remain available/i)).toBeInTheDocument()
    expect(screen.getByText('Features limited')).toBeInTheDocument()
  })

  it('shows trial status, actual trial dates and remaining time', async () => {
    subscription = {
      ...trialSubscription,
      trialEndsAt: new Date(Date.now() + 2 * 86_400_000).toISOString(),
    }
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText('Trial')).toBeInTheDocument()
    expect(screen.getByText('Trial Plan')).toBeInTheDocument()
    expect(screen.getByText(/Trial started/)).toBeInTheDocument()
    expect(screen.getByText(/Trial ends/)).toBeInTheDocument()
    expect(screen.getByText(/days left in your trial/)).toBeInTheDocument()
  })

  it('shows an expired trial clearly without remaining time', async () => {
    subscription = expiredTrialSubscription
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText('Your trial has ended')).toBeInTheDocument()
    expect(screen.getByText('Trial ended')).toBeInTheDocument()
    expect(screen.queryByText(/days left in your trial/)).toBeNull()
  })

  it('handles a missing subscription safely', async () => {
    subscription = null
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText('No active subscription yet')).toBeInTheDocument()
  })

  it('handles unavailable usage data safely', async () => {
    resourcesError = true
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText('No plan restrictions are configured.')).toBeInTheDocument()
  })

  it('keeps plan updates available without requesting restricted payment history', async () => {
    setOrganizationPermissions(['SCHOOL_SETTINGS_UPDATE'])
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText('School Plan')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Change plan' })).toBeInTheDocument()
    expect(screen.queryByText('Payment history')).toBeNull()
    expect(paymentRequests).toBe(0)
  })

  it('loads payment history only for an organization-scoped viewer', async () => {
    setOrganizationPermissions(['SCHOOL_SETTINGS_UPDATE', 'SCHOOL_SETTINGS_VIEW'])
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText('Payment history')).toBeInTheDocument()
    expect(paymentRequests).toBeGreaterThan(0)
  })

  it('lets a view-only organization role read payment history without exposing checkout', async () => {
    setOrganizationPermissions(['SCHOOL_SETTINGS_VIEW'])
    render(<SubscriptionPage />, { wrapper })
    expect(await screen.findByText('Payment history')).toBeInTheDocument()
    expect(screen.queryByText('Choose a plan')).toBeNull()
    expect(paymentRequests).toBeGreaterThan(0)
  })
})
