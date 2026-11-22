import { adminApiRequest } from './mutator'

export interface PlanResource {
  id: string
  code: string
  name: string
  type: 'LIMIT' | 'FLAG'
  unit?: string | null
  description?: string | null
  defaultValue?: string | null
  active: boolean
  assignedValue?: string | null
}

export interface PlanResourceCreateRequest {
  code: string
  name: string
  type: 'LIMIT' | 'FLAG'
  unit?: string | null
  description?: string | null
  defaultValue?: string | null
}

export interface SubscriptionCheckoutRequest {
  organizationId: string
  planId: string
  durationMonths: number
  providerCode?: string
  billingEmail?: string
}

export interface SubscriptionCheckoutResponse {
  paymentId: string
  reference: string
  provider: string
  status: string
  checkoutUrl?: string | null
  amount: string
  currency: string
}

export const subscriptionBillingKeys = {
  resources: (planId?: string) => ['admin', 'plan-resources', planId ?? 'catalog'] as const,
  providers: ['admin', 'subscription', 'providers'] as const,
}

export const listPlanResources = (planId?: string) =>
  adminApiRequest<PlanResource[]>({
    url: '/plan-resources',
    method: 'GET',
    params: planId ? { planId } : undefined,
  })

export const createPlanResource = (data: PlanResourceCreateRequest) =>
  adminApiRequest<PlanResource>({ url: '/plan-resources', method: 'POST', data })

export const assignPlanResource = (planId: string, code: string, value: string) =>
  adminApiRequest<PlanResource[]>({
    url: `/plan-resources/plans/${encodeURIComponent(planId)}/${encodeURIComponent(code)}`,
    method: 'PUT',
    data: { value },
  })

export const removePlanResource = (planId: string, code: string) =>
  adminApiRequest<PlanResource[]>({
    url: `/plan-resources/plans/${encodeURIComponent(planId)}/${encodeURIComponent(code)}`,
    method: 'DELETE',
  })

export const listSubscriptionProviders = () =>
  adminApiRequest<Record<string, string>>({ url: '/subscription-checkout/providers', method: 'GET' })

export const startSubscriptionCheckout = (data: SubscriptionCheckoutRequest) =>
  adminApiRequest<SubscriptionCheckoutResponse>({ url: '/subscription-checkout', method: 'POST', data })
