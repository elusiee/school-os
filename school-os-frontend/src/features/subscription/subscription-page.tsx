import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CreditCard, ExternalLink, Lock, Sparkles } from 'lucide-react'
import {
  listSubscriptionPayments,
  listSubscriptionPlans,
  listSubscriptionProviders,
  startTenantCheckout,
  subscriptionKeys,
  useSubscription,
  usePlan,
} from '@/lib/api/subscription'
import { normalizeError } from '@/lib/api/errors'
import { Card, Badge, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { PageHeader, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { usePermissions } from '@/lib/permissions/use-permissions'

export function SubscriptionPage() {
  const { hasSchoolWide } = usePermissions()
  const canUpdateSubscription = hasSchoolWide('SCHOOL_SETTINGS_UPDATE')
  const canViewPaymentHistory = hasSchoolWide('SCHOOL_SETTINGS_VIEW')
  const queryClient = useQueryClient()
  const { push: toast } = useToasts()
  const [planId, setPlanId] = useState('')
  const [durationMonths, setDurationMonths] = useState('12')
  const [providerCode, setProviderCode] = useState('')
  const [billingEmail, setBillingEmail] = useState('')

  const currentQuery = useSubscription()
  const plansQuery = useQuery({ queryKey: subscriptionKeys.plans, queryFn: listSubscriptionPlans, enabled: canUpdateSubscription })
  const resourcesQuery = usePlan()
  const paymentsQuery = useQuery({
    queryKey: subscriptionKeys.payments,
    queryFn: listSubscriptionPayments,
    enabled: canViewPaymentHistory,
  })
  const providersQuery = useQuery({ queryKey: subscriptionKeys.providers, queryFn: listSubscriptionProviders, enabled: canUpdateSubscription })

  const checkoutMutation = useMutation({
    mutationFn: () => startTenantCheckout({
      planId,
      durationMonths: Number(durationMonths) || 1,
      providerCode: providerCode || undefined,
      billingEmail: billingEmail.trim() || undefined,
    }),
    onSuccess: (result) => {
      toast('Checkout initialized', 'ok')
      queryClient.invalidateQueries({ queryKey: subscriptionKeys.all })
      if (result.checkoutUrl) {
        window.location.assign(result.checkoutUrl)
      } else {
        toast('No redirect URL returned. Your payment is pending verification.', 'neutral')
      }
    },
    onError: (error) => toast(normalizeError(error).message, 'danger'),
  })

  const subscription = currentQuery.subscription
  const currentErrorKind = (currentQuery.error as { kind?: string } | null)?.kind
  const noSubscription = !subscription && (currentQuery.isError ? currentErrorKind === 'not_found' : !currentQuery.isLoading)
  const resources = resourcesQuery.data ?? []

  const daysLeft = currentQuery.trialRemainingMs === null
    ? null
    : Math.ceil(currentQuery.trialRemainingMs / 86_400_000)
  const hoursLeft = currentQuery.trialRemainingMs === null
    ? null
    : Math.ceil(currentQuery.trialRemainingMs / 3_600_000)

  return (
    <div>
      <PageHeader
        title="Subscription & limits"
        description="Choose a plan, pay online, and see exactly what your school can use."
      />

      {currentQuery.isError && currentErrorKind !== 'not_found' && <ErrorState error={currentQuery.error} />}
      {currentQuery.isLoading && <Card className="mb-4 p-5 text-sm text-ink-2">Loading your subscription…</Card>}
      {noSubscription && (
        <Card className="mb-4 p-5">
          <h2 className="text-base font-semibold text-ink">No active subscription yet</h2>
          <p className="mt-1 text-sm text-ink-2">
            {canUpdateSubscription
              ? 'Choose a plan below to unlock the full workspace.'
              : 'An organization admin with School Settings Update permission can choose a plan.'}
          </p>
        </Card>
      )}
      {subscription && currentQuery.isTrial && currentQuery.trialExpired && (
        <Card className="mb-4 border-amber-300 bg-amber-50 p-5 text-sm text-amber-900">
          <div className="flex items-center gap-2 font-semibold"><Lock className="h-4 w-4" /> Your trial has ended</div>
          <p className="mt-1">Existing records remain available, but new or changed operational work is restricted until you choose a plan.</p>
        </Card>
      )}
      {subscription && !currentQuery.isTrial && currentQuery.isInactive && (
        <Card className="mb-4 border-amber-300 bg-amber-50 p-5 text-sm text-amber-900">
          <div className="flex items-center gap-2 font-semibold"><Lock className="h-4 w-4" /> This subscription is {currentQuery.statusLabel.toLowerCase()}</div>
          <p className="mt-1">
            {currentQuery.isExpired
              ? `Your subscription has expired. Existing records remain available, but new or changed operational work is restricted until you ${canUpdateSubscription ? 'renew or change plan' : 'ask an organization admin to renew or change plan'}.`
              : canUpdateSubscription
                ? 'Some features are limited while the subscription is not active. You can review plans and payment options below.'
                : 'Some features are limited while the subscription is not active. Ask an organization admin about plan options.'}
          </p>
        </Card>
      )}
      {subscription && (
        <Card className="mb-4 flex flex-wrap items-center justify-between gap-3 p-5">
          <div>
            <div className="flex items-center gap-2">
              <h2 className="text-lg font-semibold text-ink">{subscription.planName ?? 'No plan'}</h2>
              <Badge tone={currentQuery.isInactive ? 'warn' : 'ok'}>{currentQuery.statusLabel}</Badge>
            </div>
            <p className="mt-1 text-sm text-ink-2">
              {subscription.planCode ? `Plan code ${subscription.planCode} · ` : ''}
              {subscription.startDate
                ? `Started ${new Date(subscription.startDate).toLocaleDateString()} · `
                : ''}
              {subscription.endDate
                ? `Valid until ${new Date(subscription.endDate).toLocaleDateString()}`
                : 'No end date recorded'}
            </p>
            {currentQuery.isTrial && (
              <p className="mt-1 text-sm text-ink-2">
                {currentQuery.trialStartDate
                  ? `Trial started ${new Date(currentQuery.trialStartDate).toLocaleDateString()} · `
                  : ''}
                {currentQuery.trialEndDate
                  ? `Trial ends ${new Date(currentQuery.trialEndDate).toLocaleDateString()}`
                  : 'No trial end date recorded'}
              </p>
            )}
          </div>
          {currentQuery.isTrial && !currentQuery.trialExpired && daysLeft !== null && (
            <Badge tone="brand">
              {daysLeft > 0
                ? `${daysLeft} ${daysLeft === 1 ? 'day' : 'days'} left in your trial${daysLeft === 1 ? ` · about ${hoursLeft} hours` : ''}`
                : `Less than an hour left in your trial`}
            </Badge>
          )}
          {currentQuery.isTrial && currentQuery.trialExpired && <Badge tone="warn">Trial ended</Badge>}
          {!currentQuery.isTrial && currentQuery.isInactive && <Badge tone="warn"><Lock className="mr-1 h-3 w-3" /> Features limited</Badge>}
        </Card>
      )}

      <div className={`grid gap-4 ${canUpdateSubscription ? 'lg:grid-cols-2' : ''}`}>
        {canUpdateSubscription && <Card className="space-y-4 p-5">
          <div className="flex items-center gap-2">
            <CreditCard className="h-5 w-5 text-brand" />
            <h2 className="text-base font-semibold text-ink">Choose a plan</h2>
          </div>

          <Field id="plan" label="Plan" required>
            {(a) => (
              <Select {...a} value={planId} onChange={(e) => setPlanId(e.target.value)}>
                <option value="">Select a plan</option>
                {(plansQuery.data ?? []).map((plan) => (
                  <option key={plan.id} value={plan.id}>
                    {plan.name} — {plan.currency} {plan.price} / {plan.billingInterval.toLowerCase()}
                  </option>
                ))}
              </Select>
            )}
          </Field>

          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="duration" label="Duration (months)" required>
              {(a) => <Input {...a} value={durationMonths} inputMode="numeric" onChange={(e) => setDurationMonths(e.target.value)} />}
            </Field>
            <Field id="provider" label="Payment provider" hint="Blank uses the default">
              {(a) => (
                <Select {...a} value={providerCode} onChange={(e) => setProviderCode(e.target.value)}>
                  <option value="">Default</option>
                  {Object.keys(providersQuery.data ?? {}).map((code) => <option key={code} value={code}>{code}</option>)}
                </Select>
              )}
            </Field>
          </div>

          <Field id="billingEmail" label="Billing email">
            {(a) => <Input {...a} type="email" value={billingEmail} onChange={(e) => setBillingEmail(e.target.value)} placeholder="billing@school.com" />}
          </Field>

          <Button className="w-full" loading={checkoutMutation.isPending} disabled={!planId} onClick={() => checkoutMutation.mutate()}>
            <Sparkles className="h-4 w-4" /> {subscription ? 'Change plan' : 'Subscribe now'}
          </Button>
        </Card>}

        <Card className="p-5">
          <h2 className="mb-3 text-base font-semibold text-ink">Your limits</h2>
          <div className="space-y-3">
            {resources.length === 0 && <p className="text-sm text-ink-2">No plan restrictions are configured.</p>}
            {resources.map((resource) => (
              <div key={resource.code} className="rounded-xl border border-line px-3 py-2.5">
                <div className="flex items-center justify-between gap-2 text-sm">
                  <span className="text-ink">{resource.name}</span>
                  <Badge tone={resource.allowed ? 'ok' : 'danger'}>
                    {resource.type === 'FLAG'
                      ? (resource.allowed ? 'Enabled' : 'Disabled')
                      : (resource.limit === null ? 'Unlimited' : `${resource.used} / ${resource.limit}`)}
                  </Badge>
                </div>
                {resource.type === 'LIMIT' && resource.remaining !== null && (
                  <p className="mt-1 text-xs text-ink-3">{resource.remaining} remaining</p>
                )}
                {resource.type === 'LIMIT' && resource.limit !== null && (
                  <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-surface-2">
                    <div
                      className="h-full rounded-full bg-brand"
                      style={{ width: `${Math.min(100, (resource.used / Math.max(1, resource.limit)) * 100)}%` }}
                    />
                  </div>
                )}
              </div>
            ))}
          </div>
        </Card>
      </div>

      {canViewPaymentHistory && (
        <Card className="mt-4 p-5">
          <h2 className="mb-3 text-base font-semibold text-ink">Payment history</h2>
          {paymentsQuery.isError ? <ErrorState error={paymentsQuery.error} onRetry={() => paymentsQuery.refetch()} /> : (
            <>
              {(paymentsQuery.data ?? []).length === 0 && !paymentsQuery.isPending && <p className="text-sm text-ink-2">No payments yet.</p>}
              <div className="space-y-2">
                {(paymentsQuery.data ?? []).map((payment) => (
                  <div key={payment.id} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-line px-3 py-2 text-sm">
                    <div>
                      <div className="font-mono text-xs text-ink-2">{payment.reference}</div>
                      <div className="text-ink">{payment.currency} {payment.amount} · {new Date(payment.createdAt ?? '').toLocaleDateString()}</div>
                    </div>
                    <div className="flex items-center gap-2">
                      <Badge tone={payment.status === 'SUCCESS' ? 'ok' : payment.status === 'FAILED' ? 'danger' : 'warn'}>{payment.status}</Badge>
                      {payment.checkoutUrl && (
                        <a href={payment.checkoutUrl} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 text-brand hover:underline">
                          Continue <ExternalLink className="h-3 w-3" />
                        </a>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </>
          )}
        </Card>
      )}
    </div>
  )
}
