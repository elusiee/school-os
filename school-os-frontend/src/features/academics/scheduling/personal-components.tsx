import { useMemo } from 'react'
import { CalendarDays, MapPin, UserRound } from 'lucide-react'
import { WeeklyGrid } from './components'
import { clock, isoDate, label, periodsFromSnapshot, prettyDate } from './model'
import type { AssessmentSessionResponse, PersonalTimetableResponse } from '@/lib/api/generated/model'
import { Badge, Card } from '@/components/ui/primitives'
import { EmptyState } from '@/components/ui/states'

/** One weekly grid per section a person teaches or attends. */
export function PersonalTimetables({ items, emptyTitle = 'No timetable yet', emptyDescription }: {
  items: PersonalTimetableResponse[]
  emptyTitle?: string
  emptyDescription?: string
}) {
  if (items.length === 0) return <EmptyState title={emptyTitle} description={emptyDescription} />
  return (
    <div className="space-y-6">
      {items.map((item) => (
        <section key={`${item.timetableId}-${item.classSectionId}`} aria-label={item.classSectionName ?? 'Timetable'}>
          <div className="mb-2 flex flex-wrap items-center gap-2">
            <h2 className="font-semibold text-ink">{item.classSectionName ?? item.timetableName ?? 'Timetable'}</h2>
            {item.versionNumber != null && <Badge tone="ok">Published version {item.versionNumber}</Badge>}
            {item.termName && <span className="text-sm text-ink-3">{item.termName}</span>}
          </div>
          <WeeklyGrid
            periods={periodsFromSnapshot(item.periods)}
            entries={item.entries ?? []}
            emptyText="No periods are configured for this term yet."
          />
        </section>
      ))}
    </div>
  )
}

/** Dated sessions grouped by day, with the venue, classes and invigilators. */
export function SessionList({ sessions, userId, showRole, emptyTitle = 'Nothing scheduled', emptyDescription }: {
  sessions: AssessmentSessionResponse[]
  userId?: string | null
  showRole?: boolean
  emptyTitle?: string
  emptyDescription?: string
}) {
  const groups = useMemo(() => {
    const sorted = [...sessions].sort((a, b) => {
      const d = isoDate(a.assessmentDate).localeCompare(isoDate(b.assessmentDate))
      return d !== 0 ? d : (a.startTime ?? '').localeCompare(b.startTime ?? '')
    })
    const map = new Map<string, AssessmentSessionResponse[]>()
    for (const session of sorted) {
      const key = isoDate(session.assessmentDate)
      map.set(key, [...(map.get(key) ?? []), session])
    }
    return [...map.entries()]
  }, [sessions])

  if (sessions.length === 0) return <EmptyState title={emptyTitle} description={emptyDescription} />

  return (
    <div className="space-y-5">
      {groups.map(([date, items]) => (
        <section key={date} aria-label={prettyDate(date)}>
          <h2 className="mb-2 flex items-center gap-2 text-sm font-semibold text-ink"><CalendarDays className="h-4 w-4 text-ink-3" aria-hidden />{prettyDate(date)}</h2>
          <Card className="divide-y divide-line">
            {items.map((session) => {
              const mine = (session.invigilators ?? []).find((i) => i.userId && i.userId === userId)
              return (
                <div key={session.id} className="flex flex-wrap items-start gap-3 px-4 py-3">
                  <div className="w-24 shrink-0 text-sm font-medium tabular-nums text-ink">{clock(session.startTime)}–{clock(session.endTime)}</div>
                  <div className="min-w-0 flex-1">
                    <p className="text-sm font-medium text-ink">{session.subjectName ?? 'Session'}{session.subjectCode ? ` · ${session.subjectCode}` : ''}</p>
                    <p className="text-xs text-ink-2">{[session.assessmentName, session.venueName].filter(Boolean).join(' · ') || '-'}</p>
                    <p className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-ink-3">
                      {(session.classSections ?? []).length > 0 && <span>{(session.classSections ?? []).map((c) => c.name).filter(Boolean).join(', ')}</span>}
                      {(session.invigilators ?? []).length > 0 && <span className="inline-flex items-center gap-1"><UserRound className="h-3 w-3" aria-hidden />{(session.invigilators ?? []).map((i) => i.name).filter(Boolean).join(', ')}</span>}
                      {session.venueName && <span className="inline-flex items-center gap-1"><MapPin className="h-3 w-3" aria-hidden />{session.venueName}</span>}
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Badge tone="neutral">{label(session.assessmentType)}</Badge>
                    {showRole && mine && <Badge tone={mine.role === 'CHIEF' ? 'brand' : 'ok'}>{mine.role === 'CHIEF' ? 'Chief invigilator' : label(mine.role)}</Badge>}
                  </div>
                </div>
              )
            })}
          </Card>
        </section>
      ))}
    </div>
  )
}
