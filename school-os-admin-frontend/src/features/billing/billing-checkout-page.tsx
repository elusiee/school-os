import { useState } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { ExternalLink, CreditCard } from 'lucide-react'
import {
  useGetAll as useOrganizations,
} from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import { useGetAllPlans } from '@/lib/api/generated/endpoints/platform-plan-manager-controller/platform-plan-manager-controller'
import {
  listSubscriptionProviders,
  startSubscriptionCheckout,
  subscriptionBillingKeys,
  type SubscriptionCheckoutResponse,
} from '@/lib/api/subscription-billing'
import { Card, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { PageHeader } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'

export function BillingCheckoutPage() {
  const { push: toast } = useToasts()
  const organizationsQuery = useOrganizations()
  const plansQuery = useGetAllPlans()
  const providersQuery = useQuery({
    queryKey: subscriptionBillingKeys.providers,
    queryFn: listSubscriptionProviders,
  })

  const [organizationId, setOrganizationId] = useState('')
  const [planId, setPlanId] = useState('')
  const [durationMonths, setDurationMonths] = useState('12')
  const [providerCode, setProviderCode] = useState('')
  const [billingEmail, setBillingEmail] = useState('')
  const [result, setResult] = useState<SubscriptionCheckoutResponse | null>(null)

  const checkoutMutation = useMutation({
    mutationFn: () => startSubscriptionCheckout({
      organizationId,
      planId,
      durationMonths: Number(durationMonths) || 1,
      providerCode: providerCode || undefined,
      billingEmail: billingEmail.trim() || undefined,
    }),
    onSuccess: (response) => {
      setResult(response)
      toast('Checkout initialized', 'ok')
    },
    onError: () => toast('Could not initialize checkout', 'danger'),
  })

  return (
    <div>
      <PageHeader
        title="Subscription checkout"
        description="Start a subscription payment for a school. The payment provider is selected from the configured providers; no provider-specific code is involved."
      />

      <div className="grid gap-4 lg:grid-cols-2">
        <Card className="space-y-4 p-5">
          <Field id="checkoutOrganization" label="Organization" required>
            {(a) => (
              <Select {...a} value={organizationId} onChange={(e) => setOrganizationId(e.target.value)}>
                <option value="">Select a school</option>
                {(organizationsQuery.data ?? []).map((org) => (
                  <option key={org.id} value={org.id}>{org.name} ({org.slug})</option>
                ))}
              </Select>
            )}
          </Field>

          <Field id="checkoutPlan" label="Plan" required>
            {(a) => (
              <Select {...a} value={planId} onChange={(e) => setPlanId(e.target.value)}>
                <option value="">Select a plan</option>
                {(plansQuery.data ?? []).map((plan) => (
                  <option key={plan.id} value={plan.id}>{plan.name} ({plan.code})</option>
                ))}
              </Select>
            )}
          </Field>

          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="checkoutDuration" label="Duration (months)" required>
              {(a) => (
                <Input {...a} value={durationMonths} inputMode="numeric" onChange={(e) => setDurationMonths(e.target.value)} />
              )}
            </Field>
            <Field id="checkoutProvider" label="Provider" hint="Blank uses the configured default">
              {(a) => (
                <Select {...a} value={providerCode} onChange={(e) => setProviderCode(e.target.value)}>
                  <option value="">Default provider</option>
                  {Object.keys(providersQuery.data ?? {}).map((code) => (
                    <option key={code} value={code}>{code}</option>
                  ))}
                </Select>
              )}
            </Field>
          </div>

          <Field id="checkoutEmail" label="Billing email" hint="Defaults to the platform billing address when blank">
            {(a) => (
              <Input {...a} type="email" value={billingEmail} onChange={(e) => setBillingEmail(e.target.value)} placeholder="billing@school.com" />
            )}
          </Field>

          <Button
            className="w-full"
            loading={checkoutMutation.isPending}
            disabled={!organizationId || !planId}
            onClick={() => checkoutMutation.mutate()}
          >
            <CreditCard className="h-4 w-4" /> Initialize checkout
          </Button>
        </Card>

        <Card className="p-5">
          <h2 className="text-base font-semibold text-ink">Checkout result</h2>
          {!result && (
            <p className="mt-2 text-sm text-ink-2">
              No checkout started yet. Once created, the payment reference and checkout link appear here.
            </p>
          )}
          {result && (
            <div className="mt-3 space-y-3 text-sm">
              <div className="flex justify-between gap-3">
                <span className="text-ink-2">Reference</span>
                <span className="font-mono text-ink">{result.reference}</span>
              </div>
              <div className="flex justify-between gap-3">
                <span className="text-ink-2">Provider</span>
                <span className="text-ink">{result.provider}</span>
              </div>
              <div className="flex justify-between gap-3">
                <span className="text-ink-2">Amount</span>
                <span className="text-ink">{result.amount} {result.currency}</span>
              </div>
              <div className="flex justify-between gap-3">
                <span className="text-ink-2">Status</span>
                <span className="text-ink">{result.status}</span>
              </div>
              {result.checkoutUrl && (
                <a
                  href={result.checkoutUrl}
                  target="_blank"
                  rel="noreferrer"
                  className="mt-2 inline-flex items-center gap-2 rounded-lg bg-brand px-4 py-2 text-sm font-medium text-brand-ink"
                >
                  Open checkout <ExternalLink className="h-4 w-4" />
                </a>
              )}
              {!result.checkoutUrl && (
                <p className="text-ink-2">This provider has no redirect URL. Verify the pending payment from the Payments page to activate the subscription.</p>
              )}
            </div>
          )}
        </Card>
      </div>
    </div>
  )
}
