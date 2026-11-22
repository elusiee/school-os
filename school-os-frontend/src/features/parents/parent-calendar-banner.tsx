import { CalendarClock, CalendarDays } from 'lucide-react'
import { useSessionTerm } from '@/features/academics/options'
import { useLocale } from '@/features/settings/brand-context'
import { Card, Skeleton } from '@/components/ui/primitives'

function daysRemaining(end?: string): number | undefined {
  if (!end) return undefined
  const endDay = Date.parse(`${end.slice(0, 10)}T00:00:00Z`)
  if (Number.isNaN(endDay)) return undefined
  const now = new Date()
  const today = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate())
  return Math.round((endDay - today) / 86_400_000)
}

/** Current session and term are reference data, so parents can plan without opening a picker. */
export function ParentCalendarBanner() {
  const st = useSessionTerm()
  const { date } = useLocale()
  const session = st.currentSession
  const term = st.currentTerm
  const left = daysRemaining(term?.endDate)

  if (st.error) {
    return (
      <Card className="mb-6 p-4 text-sm text-ink-2">
        The school calendar could not be loaded. Other child information below is still up to date.
      </Card>
    )
  }

  return (
    <Card className="mb-6 border-brand/30 bg-brand-soft/30 p-5">
      <div className="mb-3 flex items-center gap-2">
        <CalendarClock className="h-5 w-5 text-brand" aria-hidden />
        <h2 className="text-sm font-semibold text-ink">Current school calendar</h2>
      </div>
      {st.loading ? (
        <div className="grid gap-3 sm:grid-cols-2"><Skeleton className="h-20 w-full" /><Skeleton className="h-20 w-full" /></div>
      ) : (
        <div className="grid gap-3 sm:grid-cols-2">
          <div className="rounded-xl border border-line bg-surface p-4">
            <p className="flex items-center gap-1.5 text-xs font-medium uppercase tracking-wide text-ink-3"><CalendarDays className="h-3.5 w-3.5" aria-hidden />Session</p>
            <p className="mt-1 text-lg font-semibold text-ink">{session?.name ?? 'Not available'}</p>
            <p className="mt-1 text-sm text-ink-2">{session?.startDate || session?.endDate ? `${date(session?.startDate)} – ${date(session?.endDate)}` : 'Dates not published'}</p>
          </div>
          <div className="rounded-xl border border-line bg-surface p-4">
            <p className="flex items-center gap-1.5 text-xs font-medium uppercase tracking-wide text-ink-3"><CalendarDays className="h-3.5 w-3.5" aria-hidden />Term</p>
            <p className="mt-1 text-lg font-semibold text-ink">{term?.name ?? 'Not available'}</p>
            <p className="mt-1 text-sm text-ink-2">{term?.startDate || term?.endDate ? `${date(term?.startDate)} – ${date(term?.endDate)}` : 'Dates not published'}</p>
            {left !== undefined && <p className="mt-1 text-xs text-brand">{left > 0 ? `${left} day${left === 1 ? '' : 's'} left in this term` : left === 0 ? 'Term ends today' : 'This term has ended'}</p>}
          </div>
        </div>
      )}
    </Card>
  )
}
