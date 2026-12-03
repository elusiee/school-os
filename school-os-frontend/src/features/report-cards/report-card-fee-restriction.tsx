import { Link } from '@tanstack/react-router'
import { CreditCard, Lock, Receipt } from 'lucide-react'
import { useAuth } from '@/stores/auth'
import { useLocale } from '@/features/settings/brand-context'
import {
  formatClearanceStatus,
  formatFeeCategory,
  type StudentFeeClearanceDecision,
} from '@/lib/api/report-card-fee-policy'
import { Badge, Card } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'

export function ReportCardFeeRestriction({ decision }: { decision: StudentFeeClearanceDecision }) {
  const slug = useAuth((s) => s.tenantSlug)!
  const { money } = useLocale()
  const billIds = decision.blockingObligations.map((b) => b.billId).filter(Boolean).join(',')
  const categoryLabels = decision.applicableFeeCategories.map(formatFeeCategory)

  const payHref = `/${slug}/finance/bills?studentId=${encodeURIComponent(decision.studentProfileId)}${
    billIds ? `&billIds=${encodeURIComponent(billIds)}` : ''
  }&returnTo=report-cards${decision.termId ? `&termId=${encodeURIComponent(decision.termId)}` : ''}`

  return (
    <Card className="mx-auto max-w-3xl space-y-5 p-6">
      <div className="flex flex-wrap items-start gap-4">
        <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-warn-soft text-warn">
          <Lock className="h-5 w-5" aria-hidden />
        </div>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-lg font-semibold text-ink">Report Card Temporarily Unavailable</h2>
            <Badge tone="warn">{formatClearanceStatus(decision.paymentStatus)}</Badge>
          </div>
          <p className="mt-1 text-sm text-ink-2">
            {decision.restrictionReason || "Your child's academic report is ready, but access is currently restricted because there are outstanding fees associated with this student."}
          </p>
        </div>
      </div>

      <dl className="grid gap-3 rounded-xl border border-line bg-surface-2 p-4 text-sm sm:grid-cols-2 lg:grid-cols-4">
        <div>
          <dt className="text-xs text-ink-3">Student</dt>
          <dd className="font-semibold text-ink">{decision.studentName}</dd>
          {decision.admissionNumber && <dd className="font-mono text-xs text-ink-3">{decision.admissionNumber}</dd>}
        </div>
        <div>
          <dt className="text-xs text-ink-3">Academic Period</dt>
          <dd className="font-semibold text-ink">{decision.termName || 'Current term'}</dd>
          {decision.academicSessionName && <dd className="text-xs text-ink-3">{decision.academicSessionName}</dd>}
        </div>
        <div>
          <dt className="text-xs text-ink-3">Applicable Fee Category</dt>
          <dd className="font-semibold text-ink">{categoryLabels.length ? categoryLabels.join(' & ') : 'School fees'}</dd>
          <dd className="text-xs text-ink-3">Total applicable {money(decision.totalApplicableFee)}</dd>
        </div>
        <div>
          <dt className="text-xs text-ink-3">Outstanding Balance</dt>
          <dd className="text-base font-semibold tabular-nums text-danger">{money(decision.outstandingBalance)}</dd>
          <dd className="text-xs tabular-nums text-ink-3">Paid {money(decision.amountPaid)}</dd>
        </div>
      </dl>

      {decision.blockingObligations.length > 0 && (
        <div className="space-y-2">
          <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-ink-3">
            <Receipt className="h-3.5 w-3.5" aria-hidden />
            Outstanding obligations requiring settlement
          </p>
          <div className="divide-y divide-line rounded-xl border border-line">
            {decision.blockingObligations.map((item) => (
              <div key={item.billId} className="flex flex-wrap items-center justify-between gap-3 p-3.5 text-sm">
                <div className="min-w-44 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <p className="font-medium text-ink">{item.feeName}</p>
                    <Badge tone={item.feeCategory === 'OTHER_FEES' ? 'neutral' : 'brand'}>
                      {formatFeeCategory(item.feeCategory)}
                    </Badge>
                  </div>
                  <p className="mt-0.5 text-xs text-ink-3">
                    {[item.academicSessionName, item.termName].filter(Boolean).join(' · ') || 'Billed fee'} · Billed {money(item.totalAmount)} · Paid {money(item.amountPaid)}
                  </p>
                </div>
                <div className="text-right">
                  <p className="font-semibold tabular-nums text-ink">{money(item.balanceDue)}</p>
                  <p className="text-xs text-ink-3">{formatClearanceStatus(item.status)}</p>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      <div className="flex flex-wrap items-center justify-between gap-3 border-t border-line pt-4">
        <p className="text-xs text-ink-3">
          Access is restored automatically once payment is verified and all applicable fee restrictions are satisfied.
        </p>
        {decision.paymentActionAvailable ? (
          <Button asChild>
            <Link to={payHref as never}>
              <CreditCard className="h-4 w-4" aria-hidden />
              Pay Outstanding Fees
            </Link>
          </Button>
        ) : (
          <p className="text-xs font-medium text-warn">
            Contact the school bursary office to complete payment and unlock this report card.
          </p>
        )}
      </div>
    </Card>
  )
}
