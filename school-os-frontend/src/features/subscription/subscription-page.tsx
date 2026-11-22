import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CreditCard, ExternalLink, Lock, Sparkles } from 'lucide-react'
import {
  getSubscription,
  listPlanResources,
  listSubscriptionPayments,
  listSubscriptionPlans,
  listSubscriptionProviders,
  startTenantCheckout,
  subscriptionKeys,
} from '@/lib/api/subscription'
import { Card, Badge, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { PageHeader, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'

export function SubscriptionPage() {
  const queryClient = useQueryClient()
  const { push: toast } = useToasts()
  const [planId, setPlanId] = useState('')
  const [durationMonths, setDurationMonths] = useState('12')
  const [providerCode, setProviderCode] = useState('')
  const [billingEmail, setBillingEmail] = useState('')

  const currentQuery = useQuery({ queryKey: subscriptionKeys.current, queryFn: getSubscription, retry: false })
  const plansQuery = useQuery({ queryKey: subscriptionKeys.plans, queryFn: listSubscriptionPlans })
  const resourcesQuery = useQuery({ queryKey: subscriptionKeys.resources, queryFn: listPlanResources })
  const paymentsQuery = useQuery({ queryKey: subscriptionKeys.payments, queryFn: listSubscriptionPayments })
  const providersQuery = useQuery({ queryKey: subscriptionKeys.providers, queryFn: listSubscriptionProviders })

  const checkoutMutation = useMutation({
    mutationFn: () => startTenantCheckout({
      planId,
      durationMonths: Number(durationMonths) || 1,
      providerCode: providerCode || undefined,
      billingEmail: billingEmail.trim() || undefined,
    }),
    onSuccess: (result) => {
      toast('Checkout initialized', 'ok')
      queryClient.invalidateQueries({ queryKey: subscriptionKeys.payments })
      if (result.checkoutUrl) {
        window.location.assign(result.checkoutUrl)
      } else {
        toast('No redirect URL returned. Your payment is pending verification.', 'neutral')
      }
    },
    onError: () => toast('Could not start checkout', 'danger'),
  })

  const subscription = currentQuery.data
  const currentErrorKind = (currentQuery.error as { kind?: string } | null)?.kind
  const noSubscription = !subscription && (currentQuery.isError ? currentErrorKind === 'not_found' : !currentQuery.isLoading)
  const resources = resourcesQuery.data ?? []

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
          <p className="mt-1 text-sm text-ink-2">Choose a plan below to unlock the full workspace.</p>
        </Card>
      )}
      {subscription && (
        <Card className="mb-4 flex flex-wrap items-center justify-between gap-3 p-5">
          <div>
            <div className="flex items-center gap-2">
              <h2 className="text-lg font-semibold text-ink">{subscription.planName ?? 'No plan'}</h2>
              <Badge tone={subscription.active ? 'ok' : 'warn'}>{subscription.status}</Badge>
            </div>
            <p className="mt-1 text-sm text-ink-2">
              {subscription.endDate
                ? `Valid until ${new Date(subscription.endDate).toLocaleDateString()}`
                : 'No end date recorded'}
            </p>
          </div>
          {!subscription.active && <Badge tone="warn"><Lock className="mr-1 h-3 w-3" /> Some features may be limited</Badge>}
        </Card>
      )}

      <div className="grid gap-4 lg:grid-cols-2">
        <Card className="space-y-4 p-5">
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
        </Card>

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

      <Card className="mt-4 p-5">
        <h2 className="mb-3 text-base font-semibold text-ink">Payment history</h2>
        {(paymentsQuery.data ?? []).length === 0 && <p className="text-sm text-ink-2">No payments yet.</p>}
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
      </Card>
    </div>
  )
}
