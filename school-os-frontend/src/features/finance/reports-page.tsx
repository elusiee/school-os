import { useLocale } from '@/features/settings/brand-context'
import { useReportFinanceOperations } from '@/lib/api/generated/endpoints/finance-operations-controller/finance-operations-controller'
import { Button } from '@/components/ui/button'
import { Card, Skeleton } from '@/components/ui/primitives'
import { ErrorState, PageHeader } from '@/components/ui/states'

export function FinancialReportsPage() {
  const { money, dateTime } = useLocale()
  const q = useReportFinanceOperations({ query: { retry: false } })
  const r = q.data
  const net = (r?.successfulAmount ?? 0) - (r?.adjustedAmount ?? 0)
  const cards: [string, string, string][] = [
    ['Money received', money(r?.successfulAmount), 'Successful and verified payments in this branch.'],
    ['Reversed or refunded', money(r?.adjustedAmount), 'Taken back through reversals and refunds.'],
    ['Net collected', money(net), 'Received minus reversed and refunded.'],
    ['Payments counted', String(r?.transactionCount ?? 0), 'Transactions in this summary.'],
  ]
  return (
    <>
      <PageHeader title="Financial reports" description="A summary of what this branch has collected." actions={<Button variant="secondary" onClick={() => q.refetch()} loading={q.isFetching && !q.isPending}>Refresh</Button>} />
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : q.isPending ? <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">{[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-28 w-full" />)}</div>
        : <>
            <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
              {cards.map(([label, value, hint]) => <Card key={label} className="p-5"><p className="text-sm text-ink-2">{label}</p><p className="mt-2 text-2xl font-semibold tabular-nums text-ink">{value}</p><p className="mt-1 text-xs text-ink-3">{hint}</p></Card>)}
            </div>
            <p className="mt-4 text-xs text-ink-3">Prepared {dateTime(r?.generatedAt)}. This summary covers all time for the active branch; it has no date filter yet.</p>
          </>}
    </>
  )
}
