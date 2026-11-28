import { useQuery } from '@tanstack/react-query'
import { apiRequest } from './mutator'
import type { EntitlementCode } from '@/lib/permissions/entitlements'
import { useWorkspace } from '@/stores/workspace'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'

export interface TenantSubscription {
  id: string
  status: string
  planId?: string
  planName?: string
  planCode?: string
  startDate?: string
  endDate?: string
  active: boolean
  trialStartedAt?: string | null
  trialEndsAt?: string | null
}

export interface TenantPlan {
  id: string
  name: string
  code: string
  description?: string
  price: string
  currency: string
  billingInterval: string
}

export interface TenantPlanResource {
  code: string
  name: string
  type: 'LIMIT' | 'FLAG'
  limit: number | null
  used: number
  remaining: number | null
  allowed: boolean
}

export interface TenantPayment {
  id: string
  reference: string
  provider: string
  status: string
  amount: string
  currency: string
  checkoutUrl?: string | null
  createdAt?: string
  paidAt?: string
}

export interface TenantCheckoutRequest {
  planId: string
  durationMonths: number
  providerCode?: string
  billingEmail?: string
}

export interface TenantCheckoutResponse {
  paymentId: string
  reference: string
  provider: string
  status: string
  checkoutUrl?: string | null
  amount: string
  currency: string
}

export const subscriptionKeys = {
  all: ['/subscription'] as const,
  current: ['/subscription', 'current'] as const,
  plans: ['/subscription', 'plans'] as const,
  resources: ['/subscription', 'resources'] as const,
  payments: ['/subscription', 'payments'] as const,
  providers: ['/subscription', 'providers'] as const,
}

export const getSubscription = (branchId?: string) =>
  apiRequest<TenantSubscription | null>({
    url: '/subscription/current',
    method: 'GET',
    headers: branchId ? { 'X-Active-Branch': branchId } : undefined,
  })

export const listSubscriptionPlans = () =>
  apiRequest<TenantPlan[]>({ url: '/subscription/plans', method: 'GET' })

export const listPlanResources = (branchId?: string) =>
  apiRequest<TenantPlanResource[]>({
    url: '/subscription/resources',
    method: 'GET',
    headers: branchId ? { 'X-Active-Branch': branchId } : undefined,
  })

export const listSubscriptionPayments = () =>
  apiRequest<TenantPayment[]>({ url: '/subscription/payments', method: 'GET' })

export const listSubscriptionProviders = () =>
  apiRequest<Record<string, string>>({ url: '/subscription/providers', method: 'GET' })

/**
 * Server-side fallback settlement: the backend re-checks the reference with the
 * payment provider and settles it if the webhook was missed. Never called from
 * a public route; the school is resolved from the authenticated session.
 */
export const verifySubscriptionPayment = (reference: string) =>
  apiRequest<void>({
    url: `/subscription/payments/${encodeURIComponent(reference)}/verify`,
    method: 'POST',
  })

export const startTenantCheckout = (data: TenantCheckoutRequest) =>
  apiRequest<TenantCheckoutResponse>({ url: '/subscription/checkout', method: 'POST', data })

/** Resource values for the current school. Missing or failed data never grants a feature. */
export function usePlan() {
  const branchId = useWorkspace((s) => s.activeBranchId)
  const isParentPortal = useIsParentPortal()
  const query = useQuery({
    // Branch is part of the key: switching campus must refetch entitlements.
    queryKey: [...subscriptionKeys.resources, branchId ?? 'none'] as const,
    queryFn: () => listPlanResources(branchId ?? undefined),
    // Parent identities are organization-wide; the backend does not require a
    // branch context for them. Branch-scoped users still wait for resolution.
    enabled: !!branchId || isParentPortal,
    staleTime: 30_000,
    refetchOnWindowFocus: false,
  })

  const loaded = query.isSuccess && Array.isArray(query.data)
  const find = (code: string | EntitlementCode) => query.data?.find((item) => item.code === code)

  return {
    ...query,
    loaded,
    resource: find,
    allows: (code: string | EntitlementCode) => loaded && find(code)?.allowed === true,
    atLimit: (code: string | EntitlementCode) => {
      const item = find(code)
      return loaded && !!item && item.remaining !== null && item.remaining <= 0
    },
    remaining: (code: string | EntitlementCode) => (loaded ? find(code)?.remaining ?? null : null),
    used: (code: string | EntitlementCode) => (loaded ? find(code)?.used ?? null : null),
    limit: (code: string | EntitlementCode) => (loaded ? find(code)?.limit ?? null : null),
  }
}

const SUBSCRIPTION_LABELS: Record<string, string> = {
  TRIAL: 'Trial',
  ACTIVE: 'Active',
  PAST_DUE: 'Payment due',
  SUSPENDED: 'Suspended',
  CANCELLED: 'Cancelled',
  EXPIRED: 'Expired',
}

/** Subscription lifecycle from the backend contract. No status is invented here. */
export function useSubscription() {
  const branchId = useWorkspace((s) => s.activeBranchId)
  const isParentPortal = useIsParentPortal()
  const query = useQuery({
    queryKey: [...subscriptionKeys.current, branchId ?? 'none'] as const,
    queryFn: () => getSubscription(branchId ?? undefined),
    enabled: !!branchId || isParentPortal,
    staleTime: 30_000,
    refetchOnWindowFocus: false,
  })

  const subscription = query.data ?? null
  const now = Date.now()
  const endDateExpired = !!subscription?.endDate && new Date(subscription.endDate).getTime() < now
  // A trial is valid only while its own stored expiry is in the future.
  const isTrial = subscription?.status?.toUpperCase() === 'TRIAL'
  const trialExpired = isTrial && !!subscription?.trialEndsAt && new Date(subscription.trialEndsAt).getTime() < now
  const isActive = query.isSuccess && !!subscription?.active && !endDateExpired && !trialExpired
  const status = subscription?.status ?? 'NONE'

  // Remaining time is derived from the actual trial expiry, never from a hardcoded duration.
  const trialRemainingMs = isTrial && subscription?.trialEndsAt
    ? Math.max(0, new Date(subscription.trialEndsAt).getTime() - now)
    : null

  return {
    ...query,
    subscription,
    status,
    statusLabel: SUBSCRIPTION_LABELS[status] ?? status,
    isActive,
    isTrial,
    trialExpired,
    isExpired: status === 'EXPIRED' || endDateExpired || trialExpired,
    isInactive: query.isSuccess && !isActive,
    trialRemainingMs,
    trialStartDate: subscription?.trialStartedAt ?? null,
    trialEndDate: subscription?.trialEndsAt ?? null,
  }
}

/**
 * The single entry point for frontend feature gating. The organization's
 * subscription covers every user of that organization, parents included: while
 * it is active no per-resource filter is applied. RBAC is a separate check and
 * is never replaced by this hook.
 */
export function useSchoolEntitlements() {
  const plan = usePlan()
  const subscription = useSubscription()
  const ready = plan.loaded && subscription.isSuccess

  return {
    plan,
    subscription,
    ready,
    isLoading: plan.isLoading || subscription.isLoading,
    hasError: plan.isError || subscription.isError,
    allows: (_code: EntitlementCode) => ready && subscription.isActive,
    atLimit: (code: EntitlementCode) => ready && plan.atLimit(code),
    remaining: (code: EntitlementCode) => plan.remaining(code),
    used: (code: EntitlementCode) => plan.used(code),
    limit: (code: EntitlementCode) => plan.limit(code),
  }
}
