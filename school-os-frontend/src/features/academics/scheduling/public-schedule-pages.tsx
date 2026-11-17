import { useMemo } from 'react'
import { Link } from '@tanstack/react-router'
import { CalendarDays, GraduationCap, MapPin, UserRound } from 'lucide-react'
import { DAYS, clock, isoDate, label, prettyDate } from './model'
import { ApiError } from '@/lib/api/errors'
import {
  useGetPublicAssessments, useGetPublicTimetable,
} from '@/lib/api/generated/endpoints/public-schedule-controller/public-schedule-controller'
import type { PublicTimetableEntry, PublicTimetablePeriod } from '@/lib/api/generated/model'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { EmptyState } from '@/components/ui/states'

function PublicShell({ slug, title, subtitle, children, active }: {
  slug: string
  title: string
  subtitle?: string
  children: React.ReactNode
  active: 'timetable' | 'assessments'
}) {
  return (
    <div className="min-h-full bg-bg">
      <header className="border-b border-line bg-surface">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center gap-3 px-4 py-3">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-brand text-brand-ink"><GraduationCap className="h-5 w-5" aria-hidden /></div>
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-semibold text-ink">{title}</p>
            {subtitle && <p className="truncate text-xs text-ink-3">{subtitle}</p>}
          </div>
          <nav aria-label="Public schedule" className="flex gap-2 text-sm">
            <Link to={`/${slug}/public/timetable` as never} className={`rounded-lg px-3 py-1.5 ${active === 'timetable' ? 'bg-brand-soft font-medium text-brand' : 'text-ink-2 hover:bg-surface-2'}`}>Timetable</Link>
            <Link to={`/${slug}/public/assessments` as never} className={`rounded-lg px-3 py-1.5 ${active === 'assessments' ? 'bg-brand-soft font-medium text-brand' : 'text-ink-2 hover:bg-surface-2'}`}>Assessments</Link>
            <Link to={`/${slug}/login` as never} className="rounded-lg px-3 py-1.5 text-ink-2 hover:bg-surface-2">Sign in</Link>
          </nav>
        </div>
      </header>
      <main className="mx-auto max-w-5xl px-4 py-8">{children}</main>
      <footer className="border-t border-line py-6 text-center text-xs text-ink-3">Published schedule. Contact the school office if something looks wrong.</footer>
    </div>
  )
}

function errorMessage(error: unknown) {
  if (error instanceof ApiError && error.kind === 'not_found') return 'The school has not made this schedule public, or no published version is available yet.'
  if (error instanceof ApiError) return error.message
  return 'The schedule could not be loaded.'
}

function PublicTimetableGrid({ periods, entries, days }: { periods: PublicTimetablePeriod[]; entries: PublicTimetableEntry[]; days: string[] }) {
  const rows = useMemo(() => {
    const source: PublicTimetablePeriod[] = periods.length > 0 ? periods : [...new Map(entries.map((e) => [e.periodName ?? `${e.startTime}-${e.endTime}`, { name: e.periodName, startTime: e.startTime, endTime: e.endTime, isBreak: false }])).values()]
    return [...source].sort((a, b) => (a.sequence ?? 0) - (b.sequence ?? 0) || (a.startTime ?? '').localeCompare(b.startTime ?? ''))
  }, [periods, entries])
  const cells = useMemo(() => {
    const map = new Map<string, PublicTimetableEntry[]>()
    for (const entry of entries) {
      const key = `${entry.dayOfWeek}:${entry.periodName ?? `${entry.startTime}-${entry.endTime}`}`
      map.set(key, [...(map.get(key) ?? []), entry])
    }
    return map
  }, [entries])
  return (
    <Card className="overflow-x-auto">
      <table className="w-full min-w-[680px] border-collapse text-left text-sm">
        <thead>
          <tr className="border-b border-line bg-surface-2 text-xs uppercase tracking-wide text-ink-3">
            <th scope="col" className="sticky left-0 z-10 bg-surface-2 px-3 py-3 font-medium">Period</th>
            {days.map((day) => <th key={day} scope="col" className="px-3 py-3 font-medium">{label(day)}</th>)}
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {rows.map((period) => {
            const key = period.name ?? `${period.startTime}-${period.endTime}`
            return (
              <tr key={key} className="align-top">
                <th scope="row" className="sticky left-0 z-10 bg-surface px-3 py-3 text-left">
                  <span className="block text-xs font-semibold text-ink-2">{period.name ?? 'Period'}</span>
                  <span className="block text-xs font-normal tabular-nums text-ink-3">{clock(period.startTime)}–{clock(period.endTime)}</span>
                </th>
                {days.map((day) => {
                  const items = cells.get(`${day}:${key}`) ?? []
                  return (
                    <td key={`${day}-${key}`} className={`h-20 border-l border-line px-2 py-2 ${period.isBreak ? 'bg-surface-2/40' : ''}`}>
                      {items.length === 0 ? <span className="text-xs text-ink-3">{period.isBreak ? 'Break' : ''}</span> : (
                        <div className="space-y-1">
                          {items.map((entry, i) => (
                            <div key={`${entry.subjectName}-${i}`} className="rounded-lg border border-line bg-surface px-2 py-1.5 text-xs leading-snug">
                              <p className="font-semibold text-ink">{entry.subjectName ?? 'Lesson'}</p>
                              {entry.teacherName && <p className="truncate text-ink-2">{entry.teacherName}</p>}
                              {entry.venueName && <p className="truncate text-ink-3">{entry.venueName}</p>}
                            </div>
                          ))}
                        </div>
                      )}
                    </td>
                  )
                })}
              </tr>
            )
          })}
        </tbody>
      </table>
    </Card>
  )
}

export function PublicTimetablePage({ slug }: { slug: string }) {
  const timetable = useGetPublicTimetable({}, { query: { retry: false, staleTime: 0 } })
  const data = timetable.data
  if (timetable.isError) return <PublicShell slug={slug} title="Timetable" active="timetable"><EmptyState title="Timetable not available" description={errorMessage(timetable.error)} /></PublicShell>
  if (timetable.isPending || !data) return <PublicShell slug={slug} title="Timetable" active="timetable"><Skeleton className="h-72 w-full" /></PublicShell>

  const entries = data.entries ?? []
  const classSections = [...new Set(entries.map((e) => e.classSectionName).filter((v): v is string => !!v))]
  const days = DAYS.filter((d) => entries.some((e) => e.dayOfWeek === d))

  return (
    <PublicShell slug={slug} title={data.schoolName ?? 'School timetable'} subtitle={[data.branchName, data.academicSessionName, data.termName].filter(Boolean).join(' · ')} active="timetable">
      <div className="mb-5 flex flex-wrap items-end justify-between gap-2">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-ink">Weekly timetable</h1>
          <p className="mt-1 text-sm text-ink-2">{data.termName ? `${data.termName} · ` : ''}Published schedule</p>
        </div>
        <Badge tone={data.searchEngineIndexing ? 'ok' : 'neutral'}>{data.searchEngineIndexing ? 'Indexable' : 'Not indexed'}</Badge>
      </div>
      {entries.length === 0 ? <EmptyState title="No published timetable" description="The school has not published a timetable for this term yet." />
        : classSections.length === 0 ? <PublicTimetableGrid periods={data.periods ?? []} entries={entries} days={days.length ? days : ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY']} />
        : (
          <div className="space-y-8">
            {classSections.map((section) => (
              <section key={section} aria-label={section}>
                <h2 className="mb-2 text-lg font-semibold text-ink">{section}</h2>
                <PublicTimetableGrid periods={data.periods ?? []} entries={entries.filter((e) => e.classSectionName === section)} days={days.length ? days : ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY']} />
              </section>
            ))}
          </div>
        )}
      <p className="mt-6 text-xs text-ink-3">Generated {data.generatedAt ? prettyDate(data.generatedAt) : 'from the latest published version'}.</p>
    </PublicShell>
  )
}

export function PublicAssessmentsPage({ slug }: { slug: string }) {
  const assessments = useGetPublicAssessments({}, { query: { retry: false, staleTime: 0 } })
  const data = assessments.data
  if (assessments.isError) return <PublicShell slug={slug} title="Assessments" active="assessments"><EmptyState title="Assessment schedule not available" description={errorMessage(assessments.error)} /></PublicShell>
  if (assessments.isPending || !data) return <PublicShell slug={slug} title="Assessments" active="assessments"><Skeleton className="h-72 w-full" /></PublicShell>

  const events = data.assessments ?? []
  const sessions = events.flatMap((event) => (event.sessions ?? []).map((session) => ({ event, session })))
    .sort((a, b) => isoDate(a.session.date).localeCompare(isoDate(b.session.date)) || (a.session.startTime ?? '').localeCompare(b.session.startTime ?? ''))
  const groups = new Map<string, typeof sessions>()
  for (const item of sessions) {
    const key = isoDate(item.session.date)
    groups.set(key, [...(groups.get(key) ?? []), item])
  }

  return (
    <PublicShell slug={slug} title={data.schoolName ?? 'Assessment schedule'} subtitle={[data.branchName, data.academicSessionName, data.termName].filter(Boolean).join(' · ')} active="assessments">
      <div className="mb-5">
        <h1 className="text-2xl font-semibold tracking-tight text-ink">Assessment & examination schedule</h1>
        <p className="mt-1 text-sm text-ink-2">Published dates, times and venues. Candidate names are never shown.</p>
      </div>
      {sessions.length === 0 ? <EmptyState title="No published assessments" description="The school has not published an assessment schedule for this term yet." />
        : (
          <div className="space-y-6">
            {[...groups.entries()].map(([date, items]) => (
              <section key={date} aria-label={prettyDate(date)}>
                <h2 className="mb-2 flex items-center gap-2 text-sm font-semibold text-ink"><CalendarDays className="h-4 w-4 text-ink-3" aria-hidden />{prettyDate(date)}</h2>
                <Card className="divide-y divide-line">
                  {items.map(({ event, session }, index) => (
                    <div key={`${date}-${index}`} className="flex flex-wrap items-start gap-3 px-4 py-3">
                      <div className="w-24 shrink-0 text-sm font-medium tabular-nums text-ink">{clock(session.startTime)}–{clock(session.endTime)}</div>
                      <div className="min-w-0 flex-1">
                        <p className="text-sm font-medium text-ink">{session.subjectName ?? 'Assessment'}{session.subjectCode ? ` · ${session.subjectCode}` : ''}</p>
                        <p className="text-xs text-ink-2">{event.name}{event.assessmentType ? ` · ${label(event.assessmentType)}` : ''}</p>
                        <p className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-ink-3">
                          {session.venueName && <span className="inline-flex items-center gap-1"><MapPin className="h-3 w-3" aria-hidden />{session.venueName}</span>}
                          {(session.classSectionNames ?? []).length > 0 && <span>{(session.classSectionNames ?? []).join(', ')}</span>}
                          {(session.invigilatorNames ?? []).length > 0 && <span className="inline-flex items-center gap-1"><UserRound className="h-3 w-3" aria-hidden />{(session.invigilatorNames ?? []).join(', ')}</span>}
                        </p>
                      </div>
                    </div>
                  ))}
                </Card>
              </section>
            ))}
          </div>
        )}
      <p className="mt-6 text-xs text-ink-3">Generated {data.generatedAt ? prettyDate(data.generatedAt) : 'from the latest published version'}.</p>
    </PublicShell>
  )
}
