import type { ReactNode } from 'react'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { api } from './client'
import { scope } from '@/lib/tenant/scope'
import { useWorkspace } from '@/stores/workspace'
import { usePlan, useSchoolEntitlements, useSubscription, type TenantPlanResource, type TenantSubscription } from './subscription'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { activeSubscription, entitledResources, expiredTrialSubscription, inactiveSubscription, trialSubscription } from '@/testing/subscription-fixtures'

let subscription: TenantSubscription | null = activeSubscription
let resources: TenantPlanResource[] = entitledResources()
let subscriptionError = false
let resourcesError = false
let holdResources = false

let client: QueryClient

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

beforeEach(() => {
  scope.setSlug('test-school')
  useWorkspace.setState({ activeBranchId: 'b1' })
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  subscription = activeSubscription
  resources = entitledResources()
  subscriptionError = false
  resourcesError = false
  holdResources = false
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    const fail = () => {
      throw new AxiosError('failed', undefined, cfg, null, { data: {}, status: 500, statusText: '', headers: {}, config: cfg })
    }
    if (cfg.url === '/subscription/current') return subscriptionError ? fail() : ok(subscription)
    if (cfg.url === '/subscription/resources') {
      if (resourcesError) return fail()
      if (holdResources) return await new Promise(() => { /* never resolves while the test checks loading */ })
      return ok(resources)
    }
    throw new Error(`unmocked ${cfg.url}`)
  }
})

describe('usePlan', () => {
  it('allows a flagged feature from the backend catalogue', async () => {
    const { result } = renderHook(() => usePlan(), { wrapper })
    await waitFor(() => expect(result.current.loaded).toBe(true))
    expect(result.current.allows(ENTITLEMENTS.REPORT_EXPORT)).toBe(true)
  })

  it('does not allow a disabled flag', async () => {
    resources = entitledResources([{ code: ENTITLEMENTS.REPORT_EXPORT, name: 'Report export', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: false }])
    const { result } = renderHook(() => usePlan(), { wrapper })
    await waitFor(() => expect(result.current.loaded).toBe(true))
    expect(result.current.allows(ENTITLEMENTS.REPORT_EXPORT)).toBe(false)
  })

  it('fails closed when entitlement data is empty or missing', async () => {
    resources = []
    const { result } = renderHook(() => usePlan(), { wrapper })
    await waitFor(() => expect(result.current.loaded).toBe(true))
    expect(result.current.allows(ENTITLEMENTS.REPORT_EXPORT)).toBe(false)
    expect(result.current.atLimit(ENTITLEMENTS.MAX_STUDENTS)).toBe(false)
    expect(result.current.remaining(ENTITLEMENTS.MAX_STUDENTS)).toBeNull()
  })

  it('fails closed when the entitlement request fails', async () => {
    resourcesError = true
    const { result } = renderHook(() => usePlan(), { wrapper })
    await waitFor(() => expect(result.current.isError).toBe(true))
    expect(result.current.loaded).toBe(false)
    expect(result.current.allows(ENTITLEMENTS.REPORT_EXPORT)).toBe(false)
  })

  it('reports backend usage and remaining capacity', async () => {
    resources = entitledResources([{ code: ENTITLEMENTS.MAX_STUDENTS, name: 'Students', type: 'LIMIT', limit: 10, used: 10, remaining: 0, allowed: false }])
    const { result } = renderHook(() => usePlan(), { wrapper })
    await waitFor(() => expect(result.current.loaded).toBe(true))
    expect(result.current.used(ENTITLEMENTS.MAX_STUDENTS)).toBe(10)
    expect(result.current.limit(ENTITLEMENTS.MAX_STUDENTS)).toBe(10)
    expect(result.current.remaining(ENTITLEMENTS.MAX_STUDENTS)).toBe(0)
    expect(result.current.atLimit(ENTITLEMENTS.MAX_STUDENTS)).toBe(true)
  })
})

describe('useSubscription', () => {
  it('recognises an active subscription', async () => {
    const { result } = renderHook(() => useSubscription(), { wrapper })
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.isActive).toBe(true)
    expect(result.current.isInactive).toBe(false)
    expect(result.current.statusLabel).toBe('Active')
  })

  it('treats an expired subscription as inactive', async () => {
    subscription = inactiveSubscription
    const { result } = renderHook(() => useSubscription(), { wrapper })
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.isActive).toBe(false)
    expect(result.current.isInactive).toBe(true)
    expect(result.current.isExpired).toBe(true)
  })

  it('treats an expired end date as inactive even if the flag says active', async () => {
    subscription = { ...activeSubscription, endDate: '2020-01-01' }
    const { result } = renderHook(() => useSubscription(), { wrapper })
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.isActive).toBe(false)
    expect(result.current.isExpired).toBe(true)
  })

  it('fails closed when the subscription request fails', async () => {
    subscriptionError = true
    const { result } = renderHook(() => useSubscription(), { wrapper })
    await waitFor(() => expect(result.current.isError).toBe(true))
    expect(result.current.isActive).toBe(false)
  })
})

describe('trial subscriptions', () => {
  it('treats a valid TRIAL as active without relabelling it', async () => {
    subscription = trialSubscription
    const { result } = renderHook(() => useSubscription(), { wrapper })
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.status).toBe('TRIAL')
    expect(result.current.statusLabel).toBe('Trial')
    expect(result.current.isTrial).toBe(true)
    expect(result.current.isActive).toBe(true)
    expect(result.current.isInactive).toBe(false)
  })

  it('exposes actual trial dates and derives remaining time from the expiry', async () => {
    subscription = {
      ...trialSubscription,
      trialEndsAt: new Date(Date.now() + 2 * 86_400_000).toISOString(),
    }
    const { result } = renderHook(() => useSubscription(), { wrapper })
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.trialStartDate).toBe(trialSubscription.trialStartedAt)
    expect(result.current.trialEndDate).toBe(subscription.trialEndsAt)
    expect(result.current.trialRemainingMs).toBeGreaterThan(0)
    expect(result.current.trialRemainingMs).toBeLessThanOrEqual(2 * 86_400_000)
  })

  it('treats an expired trial as inactive with no remaining time', async () => {
    subscription = expiredTrialSubscription
    const { result } = renderHook(() => useSubscription(), { wrapper })
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.isTrial).toBe(true)
    expect(result.current.isActive).toBe(false)
    expect(result.current.trialExpired).toBe(true)
    expect(result.current.isExpired).toBe(true)
    expect(result.current.trialRemainingMs).toBe(0)
  })

  it('does not invent trial dates for an ACTIVE subscription', async () => {
    const { result } = renderHook(() => useSubscription(), { wrapper })
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.isTrial).toBe(false)
    expect(result.current.trialStartDate).toBeNull()
    expect(result.current.trialEndDate).toBeNull()
    expect(result.current.trialRemainingMs).toBeNull()
  })

  it('entitles features for a valid trial and restricts an expired trial', async () => {
    subscription = trialSubscription
    const trialHook = renderHook(() => useSchoolEntitlements(), { wrapper })
    await waitFor(() => expect(trialHook.result.current.ready).toBe(true))
    expect(trialHook.result.current.allows(ENTITLEMENTS.REPORTS)).toBe(true)
    trialHook.unmount()

    subscription = expiredTrialSubscription
    client.clear()
    const expiredHook = renderHook(() => useSchoolEntitlements(), { wrapper })
    await waitFor(() => expect(expiredHook.result.current.ready).toBe(true))
    expect(expiredHook.result.current.allows(ENTITLEMENTS.REPORTS)).toBe(false)
  })
})

describe('useSchoolEntitlements', () => {
  it('allows a feature only when both the subscription and the plan permit it', async () => {
    const { result } = renderHook(() => useSchoolEntitlements(), { wrapper })
    await waitFor(() => expect(result.current.ready).toBe(true))
    expect(result.current.allows(ENTITLEMENTS.REPORTS)).toBe(true)
  })

  it('denies an entitled flag when the subscription is inactive', async () => {
    subscription = inactiveSubscription
    const { result } = renderHook(() => useSchoolEntitlements(), { wrapper })
    await waitFor(() => expect(result.current.ready).toBe(true))
    expect(result.current.allows(ENTITLEMENTS.REPORTS)).toBe(false)
  })

  it('denies when the plan flag is off even though the subscription is active', async () => {
    resources = entitledResources([{ code: ENTITLEMENTS.REPORTS, name: 'Reports', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: false }])
    const { result } = renderHook(() => useSchoolEntitlements(), { wrapper })
    await waitFor(() => expect(result.current.ready).toBe(true))
    expect(result.current.allows(ENTITLEMENTS.REPORTS)).toBe(false)
  })

  it('denies when the tenant has no subscription at all', async () => {
    subscription = null
    const { result } = renderHook(() => useSchoolEntitlements(), { wrapper })
    await waitFor(() => expect(result.current.ready).toBe(true))
    expect(result.current.allows(ENTITLEMENTS.REPORTS)).toBe(false)
  })

  it('does not expose a restricted feature while entitlement data is still loading', () => {
    holdResources = true
    const { result } = renderHook(() => useSchoolEntitlements(), { wrapper })
    expect(result.current.ready).toBe(false)
    expect(result.current.isLoading).toBe(true)
    expect(result.current.allows(ENTITLEMENTS.REPORTS)).toBe(false)
  })
})
