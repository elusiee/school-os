import { useQuery } from '@tanstack/react-query'
import { apiRequest } from './mutator'

export interface TenantSubscription {
  id: string
  status: string
  planId?: string
  planName?: string
  planCode?: string
  startDate?: string
  endDate?: string
  active: boolean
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
  current: ['/subscription', 'current'] as const,
  plans: ['/subscription', 'plans'] as const,
  resources: ['/subscription', 'resources'] as const,
  payments: ['/subscription', 'payments'] as const,
  providers: ['/subscription', 'providers'] as const,
}

export const getSubscription = () =>
  apiRequest<TenantSubscription | null>({ url: '/subscription/current', method: 'GET' })

export const listSubscriptionPlans = () =>
  apiRequest<TenantPlan[]>({ url: '/subscription/plans', method: 'GET' })

export const listPlanResources = () =>
  apiRequest<TenantPlanResource[]>({ url: '/subscription/resources', method: 'GET' })

export const listSubscriptionPayments = () =>
  apiRequest<TenantPayment[]>({ url: '/subscription/payments', method: 'GET' })

export const listSubscriptionProviders = () =>
  apiRequest<Record<string, string>>({ url: '/subscription/providers', method: 'GET' })

export const startTenantCheckout = (data: TenantCheckoutRequest) =>
  apiRequest<TenantCheckoutResponse>({ url: '/subscription/checkout', method: 'POST', data })

/**
 * Entitlement view for the current school.
 *
 * Missing/unknown resources fail open so schools without a subscription are not
 * locked out. A resource that exists with a reached limit, or a disabled flag,
 * returns allowed=false.
 */
export function usePlan() {
  const query = useQuery({
    queryKey: subscriptionKeys.resources,
    queryFn: listPlanResources,
    staleTime: 30_000,
    refetchOnWindowFocus: false,
  })

  const find = (code: string) => query.data?.find((item) => item.code === code)

  return {
    ...query,
    resource: find,
    allows: (code: string) => find(code)?.allowed ?? true,
    atLimit: (code: string) => {
      const item = find(code)
      return !!item && item.remaining !== null && item.remaining <= 0
    },
    remaining: (code: string) => find(code)?.remaining ?? null,
  }
}
