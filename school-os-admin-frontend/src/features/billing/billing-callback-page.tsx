import { useEffect, useRef } from 'react'
import { useMutation } from '@tanstack/react-query'
import { Link } from '@tanstack/react-router'
import { CheckCircle2, Clock3, XCircle } from 'lucide-react'
import { useGetAllPayments } from '@/lib/api/generated/endpoints/platform-payment-manager-controller/platform-payment-manager-controller'
import { adminApiRequest } from '@/lib/api/mutator'
import { Badge, Card } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { PageHeader, ErrorState } from '@/components/ui/states'

const verifyCallbackPayment = (reference: string) =>
  adminApiRequest<void>({
    url: `/payments/callback/${encodeURIComponent(reference)}/verify`,
    method: 'POST',
  })

/** Platform-admin checkout returns here. It only reports what the backend recorded. */
export function BillingCallbackPage() {
  const reference = new URLSearchParams(window.location.search).get('reference')
  const query = useGetAllPayments()
  const payment = reference ? query.data?.find((p) => p.providerReference === reference) : undefined

  // Safety net for a missed webhook. One attempt per page load; the backend
  // re-verifies the reference with Paystack and is safe to call repeatedly.
  const attempted = useRef(false)
  const verify = useMutation({
    mutationFn: () => verifyCallbackPayment(reference as string),
    onSettled: () => query.refetch(),
  })
  useEffect(() => {
    if (!reference || attempted.current || !query.data) return
    const found = query.data.find((p) => p.providerReference === reference)
    if (found?.status === 'PENDING') {
      attempted.current = true
      verify.mutate()
    }
  }, [reference, query.data, verify])

  const status = payment?.status ?? 'UNKNOWN'
  const successful = status === 'SUCCESS'
  const failed = status === 'FAILED' || status === 'CANCELLED' || status === 'REFUNDED'

  return (
    <>
      <PageHeader title="Checkout result" description="Platform-admin subscription payment verification." />
      <Card className="mx-auto max-w-xl p-6 text-center">
        {!reference ? (
          <p className="text-sm text-ink-2">No payment reference was supplied by the payment provider.</p>
        ) : query.isPending ? (
          <p className="text-sm text-ink-2">Checking payment {reference}…</p>
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : successful ? (
          <>
            <CheckCircle2 className="mx-auto mb-3 h-9 w-9 text-ok" aria-hidden />
            <h2 className="text-lg font-semibold text-ink">Payment verified</h2>
            <Badge tone="ok">{status}</Badge>
          </>
        ) : failed ? (
          <>
            <XCircle className="mx-auto mb-3 h-9 w-9 text-danger" aria-hidden />
            <h2 className="text-lg font-semibold text-ink">Payment not completed</h2>
            <Badge tone="danger">{status}</Badge>
          </>
        ) : (
          <>
            <Clock3 className="mx-auto mb-3 h-9 w-9 text-warn" aria-hidden />
            <h2 className="text-lg font-semibold text-ink">Payment awaiting settlement</h2>
            <p className="mt-2 text-sm text-ink-2">
              {verify.isPending
                ? 'Checking directly with the payment provider…'
                : 'If this does not update, the payment webhook may not be configured.'}
            </p>
            <Badge tone="warn">{status}</Badge>
          </>
        )}
        <div className="mt-5">
          <Button asChild><Link to={'/payments' as never}>Back to payments</Link></Button>
        </div>
      </Card>
    </>
  )
}
