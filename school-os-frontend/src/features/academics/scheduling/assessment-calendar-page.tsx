import { useMemo, useState } from 'react'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import { useQueries } from '@tanstack/react-query'
import { useSessionTerm } from '../options'
import {
  clock, daysInMonth, isoDate, isoDay, label, monthStart, prettyDate,
} from './model'
import { useListAssessments } from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import {
  getListAssessmentSessionsQueryKey, listAssessmentSessions,
} from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import type { AssessmentSessionResponse } from '@/lib/api/generated/model'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Segmented, Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const WEEKDAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']

interface CalendarItem { session: AssessmentSessionResponse; assessmentName?: string; assessmentType?: string }

export function AssessmentCalendarPage() {
  const st = useSessionTerm()
  const [academicSessionId, setAcademicSessionId] = useState('')
  const [termId, setTermId] = useState('')
  const [cursor, setCursor] = useState(() => new Date())
  const [view, setView] = useState<'month' | 'list'>('month')

  const params = { ...(academicSessionId ? { academicSessionId } : {}), ...(termId ? { termId } : {}) }
  const assessments = useListAssessments(params)
  const rows = assessments.data ?? []
  const queries = useQueries({
    queries: rows.map((assessment) => ({
      queryKey: getListAssessmentSessionsQueryKey(assessment.id!, undefined),
      queryFn: () => listAssessmentSessions(assessment.id!),
      enabled: !!assessment.id,
    })),
  })

  const loading = assessments.isPending || queries.some((q) => q.isPending)
  const error = assessments.error ?? queries.find((q) => q.isError)?.error
  const items = useMemo<CalendarItem[]>(() => {
    const out: CalendarItem[] = []
    rows.forEach((assessment, index) => {
      for (const session of queries[index]?.data ?? []) {
        out.push({ session, assessmentName: assessment.name, assessmentType: assessment.assessmentType })
      }
    })
    return out.sort((a, b) => {
      const d = isoDate(a.session.assessmentDate).localeCompare(isoDate(b.session.assessmentDate))
      return d !== 0 ? d : (a.session.startTime ?? '').localeCompare(b.session.startTime ?? '')
    })
  }, [rows, queries])

  const byDate = useMemo(() => {
    const map = new Map<string, CalendarItem[]>()
    for (const item of items) {
      const key = isoDate(item.session.assessmentDate)
      if (!key) continue
      map.set(key, [...(map.get(key) ?? []), item])
    }
    return map
  }, [items])

  const monthName = cursor.toLocaleDateString(undefined, { month: 'long', year: 'numeric' })
  const first = monthStart(cursor)
  const startOffset = (first.getDay() + 6) % 7 // Monday first
  const total = daysInMonth(cursor)
  const cells: (Date | null)[] = [
    ...Array.from({ length: startOffset }, () => null),
    ...Array.from({ length: total }, (_, i) => new Date(cursor.getFullYear(), cursor.getMonth(), i + 1)),
  ]
  while (cells.length % 7 !== 0) cells.push(null)

  const thisMonth = items.filter((item) => isoDate(item.session.assessmentDate).slice(0, 7) === isoDay(cursor).slice(0, 7))

  const move = (delta: number) => setCursor(new Date(cursor.getFullYear(), cursor.getMonth() + delta, 1))

  const refresh = () => {
    void assessments.refetch()
    for (const query of queries) void query.refetch()
  }

  return (
    <>
      <PageHeader title="Assessment calendar" description="Every scheduled assessment session on its actual date, across all assessments in the branch." />

      <div className="mb-5 flex flex-wrap items-end gap-3">
        <div className="w-52">
          <label htmlFor="cal-session" className="mb-1 block text-xs font-medium text-ink-2">Session</label>
          <Select id="cal-session" value={academicSessionId} onChange={(e) => { setAcademicSessionId(e.target.value); st.setSessionId(e.target.value) }}>
            <option value="">All sessions</option>
            {st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
          </Select>
        </div>
        <div className="w-44">
          <label htmlFor="cal-term" className="mb-1 block text-xs font-medium text-ink-2">Term</label>
          <Select id="cal-term" value={termId} onChange={(e) => { setTermId(e.target.value); st.setTermId(e.target.value) }}>
            <option value="">All terms</option>
            {st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
          </Select>
        </div>
        <div className="ml-auto"><Segmented value={view} onChange={setView} label="View" options={[{ value: 'month', label: 'Month' }, { value: 'list', label: 'List' }]} /></div>
      </div>

      <div className="mb-3 flex items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <button type="button" onClick={() => move(-1)} aria-label="Previous month" className="rounded-lg border border-line p-2 text-ink-2 hover:bg-surface-2"><ChevronLeft className="h-4 w-4" /></button>
          <button type="button" onClick={() => move(1)} aria-label="Next month" className="rounded-lg border border-line p-2 text-ink-2 hover:bg-surface-2"><ChevronRight className="h-4 w-4" /></button>
          <h2 className="text-lg font-semibold text-ink">{monthName}</h2>
        </div>
        <p className="text-sm text-ink-2">{thisMonth.length} session{thisMonth.length === 1 ? '' : 's'} this month</p>
      </div>

      {error ? <ErrorState error={error} onRetry={refresh} />
        : loading ? <Skeleton className="h-96 w-full" />
        : items.length === 0 ? <EmptyState title="No sessions scheduled" description="Add sessions to an assessment to see them on the calendar." />
        : view === 'month' ? (
          <Card className="overflow-hidden">
            <div className="grid grid-cols-7 border-b border-line bg-surface-2 text-center text-xs font-medium uppercase tracking-wide text-ink-3">
              {WEEKDAYS.map((d) => <div key={d} className="px-2 py-2">{d}</div>)}
            </div>
            <div className="grid grid-cols-7">
              {cells.map((date, index) => {
                if (!date) return <div key={`empty-${index}`} className="min-h-24 border-b border-r border-line bg-surface-2/40" />
                const key = isoDay(date)
                const dayItems = byDate.get(key) ?? []
                const isToday = key === isoDay(new Date())
                return (
                  <div key={key} className={`min-h-24 border-b border-r border-line p-1.5 ${isToday ? 'bg-brand-soft/40' : ''}`}>
                    <p className={`mb-1 text-xs font-medium ${isToday ? 'text-brand' : 'text-ink-3'}`}>{date.getDate()}</p>
                    <div className="space-y-1">
                      {dayItems.slice(0, 3).map((item) => (
                        <div key={item.session.id} className="rounded-md border border-line bg-surface px-1.5 py-1 text-[11px] leading-tight">
                          <p className="truncate font-semibold text-ink">{item.session.subjectName ?? item.assessmentName}</p>
                          <p className="truncate text-ink-3">{clock(item.session.startTime)} · {item.session.venueName ?? 'No room'}</p>
                        </div>
                      ))}
                      {dayItems.length > 3 && <p className="px-1 text-[11px] font-medium text-ink-3">+{dayItems.length - 3} more</p>}
                    </div>
                  </div>
                )
              })}
            </div>
          </Card>
        ) : (
          <Card className="divide-y divide-line">
            {items.map((item) => (
              <div key={item.session.id} className="flex flex-wrap items-center gap-3 px-4 py-3">
                <div className="w-28 shrink-0">
                  <p className="text-sm font-medium text-ink">{prettyDate(item.session.assessmentDate)}</p>
                  <p className="text-xs text-ink-3">{clock(item.session.startTime)}–{clock(item.session.endTime)}</p>
                </div>
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-medium text-ink">{item.session.subjectName ?? 'Session'} <span className="font-normal text-ink-3">· {item.assessmentName}</span></p>
                  <p className="truncate text-xs text-ink-3">{[item.session.venueName, ...(item.session.classSections ?? []).map((c) => c.name)].filter(Boolean).join(' · ') || 'No venue or classes'}</p>
                </div>
                <Badge tone="neutral">{label(item.assessmentType)}</Badge>
              </div>
            ))}
          </Card>
        )}
    </>
  )
}
