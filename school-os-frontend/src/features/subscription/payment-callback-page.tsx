import { useEffect, useRef } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Link } from '@tanstack/react-router'
import { CheckCircle2, Clock3, XCircle } from 'lucide-react'
import {
  listSubscriptionPayments,
  subscriptionKeys,
  verifySubscriptionPayment,
} from '@/lib/api/subscription'
import { useAuth } from '@/stores/auth'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { PageHeader, ErrorState } from '@/components/ui/states'
import { usePermissions } from '@/lib/permissions/use-permissions'

/** Paystack redirects the browser here. The backend remains the source of truth. */
export function PaymentCallbackPage() {
  const slug = useAuth((s) => s.tenantSlug)
  const { hasSchoolWide } = usePermissions()
  const canViewPaymentHistory = hasSchoolWide('SCHOOL_SETTINGS_VIEW')
  const canUpdateSubscription = hasSchoolWide('SCHOOL_SETTINGS_UPDATE')
  const reference = new URLSearchParams(window.location.search).get('reference')
  const query = useQuery({
    queryKey: [...subscriptionKeys.payments, reference ?? 'none'] as const,
    queryFn: listSubscriptionPayments,
    enabled: !!reference && canViewPaymentHistory,
    retry: false,
    refetchInterval: (q) => (q.state.data?.some((p) => p.reference === reference && p.status === 'PENDING') ? 3000 : false),
  })

  // Safety net for a missed webhook: ask the backend to verify with the provider.
  // One attempt per page load; the backend is idempotent and the webhook may win.
  const attempted = useRef(false)
  const verify = useMutation({
    mutationFn: () => verifySubscriptionPayment(reference as string),
    onSettled: () => {
      if (canViewPaymentHistory) void query.refetch()
    },
  })
  useEffect(() => {
    if (!reference || attempted.current || !canUpdateSubscription) return
    if (!canViewPaymentHistory) {
      attempted.current = true
      verify.mutate()
      return
    }
    if (!query.data) return
    const found = query.data.find((p) => p.reference === reference)
    if (found?.status === 'PENDING') {
      attempted.current = true
      verify.mutate()
    }
  }, [reference, query.data, canViewPaymentHistory, canUpdateSubscription, verify])

  const payment = reference ? query.data?.find((p) => p.reference === reference) : undefined
  const status = payment?.status ?? 'UNKNOWN'
  const successful = status === 'SUCCESS'
  const failed = status === 'FAILED' || status === 'CANCELLED' || status === 'REFUNDED'

  return (
    <>
      <PageHeader
        title="Payment result"
        description={canViewPaymentHistory
          ? "We checked this payment against the school's billing records."
          : 'Payment verification is available, but payment details are restricted to organization viewers.'}
      />
      <Card className="mx-auto max-w-xl p-6 text-center">
        {!reference ? (
          <p className="text-sm text-ink-2">No payment reference was supplied by the payment provider.</p>
        ) : !canViewPaymentHistory ? (
          <>
            <Clock3 className="mx-auto mb-3 h-9 w-9 text-warn" aria-hidden />
            <h2 className="text-lg font-semibold text-ink">Payment details are restricted</h2>
            <p className="mt-2 text-sm text-ink-2">
              {canUpdateSubscription
                ? verify.isError
                  ? 'We could not request payment verification. Ask an organization admin with payment-history access to check the result.'
                  : verify.isSuccess
                    ? 'Verification was requested. Payment status is not available with your access; ask an organization admin to confirm settlement.'
                    : 'Requesting provider verification. Payment status is not available with your access; ask an organization admin to confirm settlement.'
                : 'An organization admin with School Settings View permission can check this payment.'}
            </p>
            {verify.isError && <ErrorState error={verify.error} />}
          </>
        ) : query.isPending ? (
          <div className="space-y-3"><Skeleton className="mx-auto h-6 w-40" /><p className="text-sm text-ink-2">Checking payment {reference}…</p></div>
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : !payment ? (
          <>
            <Clock3 className="mx-auto mb-3 h-9 w-9 text-warn" aria-hidden />
            <h2 className="text-lg font-semibold text-ink">We could not find that payment yet</h2>
            <p className="mt-2 text-sm text-ink-2">It may still be processing. Your plan will update automatically once settlement completes.</p>
          </>
        ) : successful ? (
          <>
            <CheckCircle2 className="mx-auto mb-3 h-9 w-9 text-ok" aria-hidden />
            <h2 className="text-lg font-semibold text-ink">Payment successful</h2>
            <p className="mt-2 text-sm text-ink-2">Your subscription is now active. Entitlements have been refreshed.</p>
            <Badge tone="ok">{status}</Badge>
          </>
        ) : failed ? (
          <>
            <XCircle className="mx-auto mb-3 h-9 w-9 text-danger" aria-hidden />
            <h2 className="text-lg font-semibold text-ink">Payment was not completed</h2>
            <p className="mt-2 text-sm text-ink-2">No subscription was activated. You can review your plan and try again.</p>
            <Badge tone="danger">{status}</Badge>
          </>
        ) : (
          <>
            <Clock3 className="mx-auto mb-3 h-9 w-9 text-warn" aria-hidden />
            <h2 className="text-lg font-semibold text-ink">Payment is still being confirmed</h2>
            <p className="mt-2 text-sm text-ink-2">
              {verify.isPending
                ? 'Checking directly with the payment provider…'
                : 'This page will keep checking. You can safely leave it open.'}
            </p>
            <Badge tone="warn">{status}</Badge>
          </>
        )}
        <div className="mt-5">
          <Button asChild><Link to={`/${slug}/subscription` as never}>Back to subscription</Link></Button>
        </div>
      </Card>
    </>
  )
}
