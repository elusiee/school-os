import type { ReactNode } from 'react'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { api } from '@/lib/api/client'
import { useWorkspace } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { activeSubscription, entitledResources, inactiveSubscription } from '@/testing/subscription-fixtures'
import { PlanFeatureGate } from './plan-gate'

let subscription = activeSubscription
let holdResources = false

let client: QueryClient

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

beforeEach(() => {
  useWorkspace.setState({ activeBranchId: 'b1' })
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  scope.setSlug('test-school')
  subscription = activeSubscription
  holdResources = false
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (cfg.url === '/subscription/current') return ok(subscription)
    if (cfg.url === '/subscription/resources') {
      if (holdResources) return await new Promise(() => { /* pending */ })
      return ok(entitledResources())
    }
    throw new AxiosError(`unmocked ${cfg.url}`, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
  }
})

describe('<PlanFeatureGate>', () => {
  it('shows the feature when the plan allows it', async () => {
    render(<PlanFeatureGate resource={ENTITLEMENTS.REPORTS}><button>Request report</button></PlanFeatureGate>, { wrapper })
    expect(await screen.findByRole('button', { name: 'Request report' })).toBeInTheDocument()
  })

  it('shows a subscription restriction when the plan flag is disabled', async () => {
    api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
      const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
      if (cfg.url === '/subscription/current') return ok(subscription)
      if (cfg.url === '/subscription/resources') return ok(entitledResources([
        { code: ENTITLEMENTS.REPORTS, name: 'Reports', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: false },
      ]))
      throw new Error(`unmocked ${cfg.url}`)
    }
    render(<PlanFeatureGate resource={ENTITLEMENTS.REPORTS}><button>Request report</button></PlanFeatureGate>, { wrapper })
    expect(await screen.findByText(/Reports is locked by your plan/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Request report' })).toBeNull()
    expect(screen.getByText(/subscription does not include this feature/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /view plan/i })).toBeInTheDocument()
  })

  it('distinguishes an inactive subscription from a missing user permission', async () => {
    subscription = inactiveSubscription
    render(<PlanFeatureGate resource={ENTITLEMENTS.REPORTS}><button>Request report</button></PlanFeatureGate>, { wrapper })
    expect(await screen.findByText(/locked by your plan/i)).toBeInTheDocument()
    expect(screen.getByText(/your user account may have permission/i)).toBeInTheDocument()
    expect(screen.queryByText(/no access to this/i)).toBeNull()
  })

  it('never exposes the feature while entitlement data is loading', () => {
    holdResources = true
    render(<PlanFeatureGate resource={ENTITLEMENTS.REPORTS}><button>Request report</button></PlanFeatureGate>, { wrapper })
    expect(screen.queryByRole('button', { name: 'Request report' })).toBeNull()
    expect(screen.queryByText(/subscription restriction/i)).toBeNull()
    expect(document.querySelector('[style*="shimmer"]')).toBeTruthy()
  })
})
