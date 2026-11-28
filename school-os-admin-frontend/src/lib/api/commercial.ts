import { useQuery } from '@tanstack/react-query'
import { adminApiRequest } from './mutator'
import { queryClient } from './query-client'
import type { PlatformSubscriptionResponse, PlatformPaymentResponse } from './generated/model'

/** Lifecycle fields exposed by the platform subscription API. */
export type AdminSubscription = PlatformSubscriptionResponse & {
  trialStartedAt?: string | null
  trialEndsAt?: string | null
  billingArrangement?: string | null
  instalmentCount?: number | null
}

export interface PlatformInstalmentResponse {
  id?: string
  subscriptionId?: string
  organizationId?: string
  sequence?: number
  dueDate?: string
  amount?: number
  currency?: string
  status?: string
  paidAt?: string | null
  paymentId?: string | null
  paymentReference?: string | null
  paymentStatus?: string | null
  overdue?: boolean
}

export interface PlatformPaymentEventResponse {
  id?: string
  provider?: string
  providerReference?: string
  status?: string
  processedAt?: string | null
  createdAt?: string
  processingInfo?: string | null
  safePayload?: Record<string, unknown> | null
}

export interface PlatformPaymentReconciliationResponse {
  paymentId?: string
  organizationId?: string
  subscriptionId?: string | null
  paymentStatus?: string
  provider?: string | null
  providerReference?: string | null
  amount?: number
  currency?: string
  paymentCreatedAt?: string
  latestEventStatus?: string | null
  reason?: string | null
}

export interface PlatformSubscriptionAnalyticsResponse {
  totalActive?: number
  activeTrials?: number
  trialsEndingSoon?: number
  expired?: number
  suspended?: number
  pastDue?: number
  pendingPayments?: number
  overdueInstalments?: number
  subscriptionsByPlan?: { planId?: string; planName?: string; count?: number }[]
  revenueByCurrency?: { currency?: string; amount?: number }[]
}

export interface EntitlementOverrideResponse {
  id?: string
  organizationId?: string
  resourceCode?: string
  value?: string
  reason?: string
  actorAdminId?: string | null
  expiresAt?: string | null
  active?: boolean
  createdAt?: string
}

export interface EntitlementOverrideRequest {
  organizationId: string
  resourceCode: string
  value: string
  reason: string
  expiresAt: string
}

export interface CommercialAuditFilters {
  organizationId?: string
  adminId?: string
  action?: string
  resourceType?: string
  resourceId?: string
  success?: boolean
  from?: string
  to?: string
}

export interface CommercialAuditLog {
  id?: string
  adminId?: string | null
  adminEmail?: string | null
  organizationId?: string | null
  targetUserId?: string | null
  action?: string
  resourceType?: string | null
  resourceId?: string | null
  description?: string | null
  ipAddress?: string | null
  userAgent?: string | null
  success?: boolean
  metadata?: Record<string, unknown> | null
  createdAt?: string
}

export interface SubscriptionFilters {
  organizationId?: string
  planId?: string
  status?: string
}

export interface InstalmentFilters {
  organizationId?: string
  subscriptionId?: string
  status?: string
  dueFrom?: string
  dueTo?: string
}

export interface PaymentEventFilters {
  provider?: string
  providerReference?: string
  status?: string
  organizationId?: string
  processed?: boolean
}

export const commercialKeys = {
  subscriptions: (filters?: SubscriptionFilters) => ['admin', 'commercial', 'subscriptions', filters ?? {}] as const,
  instalments: (filters?: InstalmentFilters) => ['admin', 'commercial', 'instalments', filters ?? {}] as const,
  instalment: (id: string) => ['admin', 'commercial', 'instalment', id] as const,
  paymentEvents: (filters?: PaymentEventFilters) => ['admin', 'commercial', 'payment-events', filters ?? {}] as const,
  paymentEvent: (id: string) => ['admin', 'commercial', 'payment-event', id] as const,
  reconciliation: ['admin', 'commercial', 'reconciliation'] as const,
  analytics: ['admin', 'commercial', 'analytics'] as const,
  overrides: (organizationId?: string) => ['admin', 'commercial', 'overrides', organizationId ?? 'all'] as const,
  audit: (filters?: CommercialAuditFilters) => ['admin', 'commercial', 'audit', filters ?? {}] as const,
}

export const listAdminSubscriptions = (filters: SubscriptionFilters = {}) =>
  adminApiRequest<AdminSubscription[]>({ url: '/subscriptions', method: 'GET', params: filters })

export const listInstalments = (filters: InstalmentFilters = {}) =>
  adminApiRequest<PlatformInstalmentResponse[]>({ url: '/subscription-instalments', method: 'GET', params: filters })

export const getInstalment = (id: string) =>
  adminApiRequest<PlatformInstalmentResponse>({ url: `/subscription-instalments/${encodeURIComponent(id)}`, method: 'GET' })

export const listPaymentEvents = (filters: PaymentEventFilters = {}) =>
  adminApiRequest<PlatformPaymentEventResponse[]>({ url: '/payment-events', method: 'GET', params: filters })

export const getPaymentEvent = (id: string) =>
  adminApiRequest<PlatformPaymentEventResponse>({ url: `/payment-events/${encodeURIComponent(id)}`, method: 'GET' })

export const listReconciliation = () =>
  adminApiRequest<PlatformPaymentReconciliationResponse[]>({ url: '/payments/reconciliation', method: 'GET' })

export const getSubscriptionAnalytics = () =>
  adminApiRequest<PlatformSubscriptionAnalyticsResponse>({ url: '/subscription-analytics', method: 'GET' })

type QueryOptions = { enabled?: boolean; staleTime?: number }

export function useAdminSubscriptions(filters: SubscriptionFilters = {}, options?: QueryOptions) {
  return useQuery({
    queryKey: commercialKeys.subscriptions(filters),
    queryFn: () => listAdminSubscriptions(filters),
    staleTime: 30_000,
    ...options,
  })
}

export function useInstalments(filters: InstalmentFilters = {}, options?: QueryOptions) {
  return useQuery({
    queryKey: commercialKeys.instalments(filters),
    queryFn: () => listInstalments(filters),
    staleTime: 30_000,
    ...options,
  })
}

export function useInstalment(id: string, enabled = true) {
  return useQuery({
    queryKey: commercialKeys.instalment(id),
    queryFn: () => getInstalment(id),
    enabled: enabled && !!id,
  })
}

export function usePaymentEvents(filters: PaymentEventFilters = {}, options?: QueryOptions) {
  return useQuery({
    queryKey: commercialKeys.paymentEvents(filters),
    queryFn: () => listPaymentEvents(filters),
    staleTime: 30_000,
    ...options,
  })
}

export function usePaymentEvent(id: string, enabled = true) {
  return useQuery({
    queryKey: commercialKeys.paymentEvent(id),
    queryFn: () => getPaymentEvent(id),
    enabled: enabled && !!id,
  })
}

export function useReconciliation(enabled = true) {
  return useQuery({
    queryKey: commercialKeys.reconciliation,
    queryFn: listReconciliation,
    enabled,
  })
}

export function useSubscriptionAnalytics(enabled = true) {
  return useQuery({
    queryKey: commercialKeys.analytics,
    queryFn: getSubscriptionAnalytics,
    enabled,
  })
}

export const listOverrides = (organizationId?: string) =>
  adminApiRequest<EntitlementOverrideResponse[]>({
    url: '/entitlement-overrides',
    method: 'GET',
    params: organizationId ? { organizationId } : undefined,
  })

/**
 * `<input type="datetime-local">` yields a browser-local wall-clock value with no offset.
 * Convert it explicitly to UTC ISO-8601 before sending it to a backend `OffsetDateTime`.
 */
export function toUtcIso(localDateTime: string): string {
  const parsed = new Date(localDateTime)
  if (Number.isNaN(parsed.getTime())) throw new Error('Invalid expiry date/time.')
  return parsed.toISOString()
}

export const createOverride = (data: EntitlementOverrideRequest) =>
  adminApiRequest<EntitlementOverrideResponse>({
    url: '/entitlement-overrides',
    method: 'POST',
    data: { ...data, expiresAt: toUtcIso(data.expiresAt) },
  })

export const rejectPayment = (paymentId: string, reason: string) =>
  adminApiRequest<PlatformPaymentResponse>({
    url: `/payments/${encodeURIComponent(paymentId)}/reject`,
    method: 'POST',
    data: { reason },
  })

export const revokeOverride = (id: string) =>
  adminApiRequest<void>({ url: `/entitlement-overrides/${encodeURIComponent(id)}`, method: 'DELETE' })

export function useOverrides(organizationId?: string, enabled = true) {
  return useQuery({
    queryKey: commercialKeys.overrides(organizationId),
    queryFn: () => listOverrides(organizationId),
    enabled,
    staleTime: 30_000,
  })
}

export const listCommercialAudit = (filters: CommercialAuditFilters = {}) =>
  adminApiRequest<CommercialAuditLog[]>({ url: '/audit-logs', method: 'GET', params: filters })

export function useCommercialAudit(filters: CommercialAuditFilters = {}, enabled = true) {
  return useQuery({
    queryKey: commercialKeys.audit(filters),
    queryFn: () => listCommercialAudit(filters),
    enabled,
    staleTime: 30_000,
  })
}

export function invalidateCommercial() {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: ['admin', 'commercial'] }),
    queryClient.invalidateQueries({ queryKey: ['/subscriptions'] }),
    queryClient.invalidateQueries({ queryKey: ['/payments'] }),
    queryClient.invalidateQueries({ queryKey: ['/audit-logs'] }),
  ])
}
