import { Baby, Building2, CalendarCheck2, Wallet } from 'lucide-react'
import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'
import { useLocale } from '@/features/settings/brand-context'
import { Card, Skeleton } from '@/components/ui/primitives'
import { attendanceRate } from './parent-summary-model'

/** Aggregate values are calculated only from the signed-in parent's verified children. */
export function ParentFamilySnapshot({ children, loading }: {
  children: ParentChildSummaryResponse[]
  loading: boolean
}) {
  const { money } = useLocale()
  const campuses = new Set(children.map((c) => c.branchId ?? c.branchName).filter(Boolean)).size
  const due = children.reduce((sum, c) => sum + Math.max(0, c.feeBalanceDue ?? 0), 0)
  const rates = children.map(attendanceRate).filter((v): v is number => v !== undefined)
  const average = rates.length ? Math.round((rates.reduce((a, b) => a + b, 0) / rates.length) * 10) / 10 : undefined

  const tiles = [
    { label: 'Linked children', value: String(children.length), hint: 'Across every campus', icon: Baby },
    { label: 'Campuses', value: String(campuses), hint: campuses === 1 ? 'One school location' : 'This school', icon: Building2 },
    { label: 'Fees outstanding', value: money(due), hint: due > 0 ? 'Across all children' : 'Nothing outstanding', icon: Wallet },
    { label: 'Average attendance', value: average === undefined ? '-' : `${average}%`, hint: 'This term, where recorded', icon: CalendarCheck2 },
  ]

  return (
    <Card className="mb-6 p-5">
      <h2 className="mb-3 text-sm font-semibold text-ink">Family at a glance</h2>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {tiles.map(({ label, value, hint, icon: Icon }) => (
          <div key={label} className="rounded-xl bg-surface-2 p-3.5">
            <p className="flex items-center gap-1.5 text-xs text-ink-3"><Icon className="h-3.5 w-3.5" aria-hidden />{label}</p>
            {loading ? <Skeleton className="mt-2 h-6 w-16" /> : <p className="mt-1 text-xl font-semibold tabular-nums text-ink">{value}</p>}
            <p className="text-xs text-ink-3">{hint}</p>
          </div>
        ))}
      </div>
    </Card>
  )
}
