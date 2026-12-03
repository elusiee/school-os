import type { TenantPlanResource, TenantSubscription } from '@/lib/api/subscription'
import { ENTITLEMENTS, ENTITLEMENT_LABELS, type EntitlementCode } from '@/lib/permissions/entitlements'

/** A subscription in the only state that entitles a school to plan features. */
export const activeSubscription: TenantSubscription = {
  id: 'sub-1',
  status: 'ACTIVE',
  planId: 'plan-1',
  planName: 'School Plan',
  planCode: 'SCHOOL',
  startDate: '2026-01-01',
  endDate: '2099-12-31',
  active: true,
}

export const inactiveSubscription: TenantSubscription = {
  ...activeSubscription,
  status: 'EXPIRED',
  endDate: '2020-01-01',
  active: false,
}

/** A valid trial, as returned by the corrected GET /subscription/current contract. */
export const trialSubscription: TenantSubscription = {
  ...activeSubscription,
  id: 'sub-trial-1',
  status: 'TRIAL',
  planName: 'Trial Plan',
  planCode: 'TRIAL',
  startDate: new Date(Date.now() - 7 * 86_400_000).toISOString(),
  endDate: new Date(Date.now() + 30 * 86_400_000).toISOString(),
  trialStartedAt: new Date(Date.now() - 7 * 86_400_000).toISOString(),
  trialEndsAt: new Date(Date.now() + 30 * 86_400_000).toISOString(),
  active: true,
}

export const expiredTrialSubscription: TenantSubscription = {
  ...trialSubscription,
  status: 'TRIAL',
  endDate: '2020-01-01T00:00:00Z',
  trialStartedAt: '2019-12-02T00:00:00Z',
  trialEndsAt: '2020-01-01T00:00:00Z',
}

const LIMIT_CODES = new Set<EntitlementCode>([
  ENTITLEMENTS.MAX_USERS,
  ENTITLEMENTS.MAX_STUDENTS,
  ENTITLEMENTS.MAX_BRANCHES,
  ENTITLEMENTS.STORAGE_LIMIT_MB,
])

const flagResources: TenantPlanResource[] = Object.values(ENTITLEMENTS)
  .filter((code) => !LIMIT_CODES.has(code))
  .map((code) => ({
    code,
    name: ENTITLEMENT_LABELS[code],
    type: 'FLAG',
    limit: null,
    used: 0,
    remaining: null,
    allowed: true,
  }))

const limitResources: TenantPlanResource[] = [
  { code: ENTITLEMENTS.MAX_USERS, name: ENTITLEMENT_LABELS[ENTITLEMENTS.MAX_USERS], type: 'LIMIT', limit: 100, used: 2, remaining: 98, allowed: true },
  { code: ENTITLEMENTS.MAX_STUDENTS, name: ENTITLEMENT_LABELS[ENTITLEMENTS.MAX_STUDENTS], type: 'LIMIT', limit: 500, used: 10, remaining: 490, allowed: true },
  { code: ENTITLEMENTS.MAX_BRANCHES, name: ENTITLEMENT_LABELS[ENTITLEMENTS.MAX_BRANCHES], type: 'LIMIT', limit: 5, used: 1, remaining: 4, allowed: true },
  { code: ENTITLEMENTS.STORAGE_LIMIT_MB, name: ENTITLEMENT_LABELS[ENTITLEMENTS.STORAGE_LIMIT_MB], type: 'LIMIT', limit: 1024, used: 50, remaining: 974, allowed: true },
]

/**
 * All catalogue resources are enabled by default so navigation stays visible in
 * existing flows. Per-test overrides replace individual codes by name.
 */
export function entitledResources(overrides: TenantPlanResource[] = []): TenantPlanResource[] {
  const byCode = new Map([...flagResources, ...limitResources].map((r) => [r.code, r]))
  for (const resource of overrides) byCode.set(resource.code, resource)
  return [...byCode.values()]
}
