import { useMemo, useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { CalendarDays, Copy, GraduationCap, MapPin, UserRound } from 'lucide-react'
import { ASSESSMENT_TYPES, DAYS, clock, isoDate, label, prettyDate } from './model'
import { ApiError } from '@/lib/api/errors'
import {
  useGetPublicAssessments, useGetPublicTimetable,
} from '@/lib/api/generated/endpoints/public-schedule-controller/public-schedule-controller'
import type { PublicScheduleOption, PublicTimetableEntry, PublicTimetablePeriod } from '@/lib/api/generated/model'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'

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

function uniqueSessions(options: PublicScheduleOption[]) {
  const seen = new Set<string>()
  return options.filter((o) => {
    if (!o.sessionId || seen.has(o.sessionId)) return false
    seen.add(o.sessionId)
    return true
  })
}

function termsForSession(options: PublicScheduleOption[], sessionId?: string) {
  return options.filter((o) => !sessionId || o.sessionId === sessionId)
}

async function copyCurrentLink(toast: (m: string, t?: 'ok' | 'danger' | 'neutral') => void) {
  const url = window.location.href
  try { await navigator.clipboard.writeText(url); toast('Link copied.', 'ok'); return } catch {}
  window.prompt('Copy link', url)
}

function Filters({ options, sessionId, termId, onSession, onTerm, onCopy }: {
  options: PublicScheduleOption[]
  sessionId?: string
  termId?: string
  onSession: (v: string) => void
  onTerm: (v: string) => void
  onCopy: () => void
}) {
  const sessions = uniqueSessions(options)
  const terms = termsForSession(options, sessionId)
  if (sessions.length === 0 && !termId && !sessionId) return (
    <div className="mb-5 flex justify-end"><button type="button" onClick={onCopy} className="inline-flex items-center gap-1.5 rounded-lg border border-line px-3 py-2 text-sm font-medium text-ink-2 hover:bg-surface-2"><Copy className="h-4 w-4" aria-hidden />Copy link</button></div>
  )
  return (
    <div className="mb-5 flex flex-wrap items-end gap-3">
      <div className="w-56">
        <label htmlFor="pub-session" className="mb-1 block text-xs font-medium text-ink-2">Session</label>
        <Select id="pub-session" value={sessionId ?? ''} onChange={(e) => onSession(e.target.value)}>
          <option value="">All sessions</option>
          {sessions.map((o) => <option key={o.sessionId} value={o.sessionId ?? ''}>{o.sessionName ?? 'Session'}</option>)}
        </Select>
      </div>
      <div className="w-48">
        <label htmlFor="pub-term" className="mb-1 block text-xs font-medium text-ink-2">Term</label>
        <Select id="pub-term" value={termId ?? ''} onChange={(e) => onTerm(e.target.value)}>
          <option value="">All terms</option>
          {terms.map((o) => <option key={o.termId} value={o.termId ?? ''}>{o.termName ?? 'Term'}</option>)}
        </Select>
      </div>
      <button type="button" onClick={onCopy} className="inline-flex items-center gap-1.5 rounded-lg border border-line px-3 py-2 text-sm font-medium text-ink-2 hover:bg-surface-2"><Copy className="h-4 w-4" aria-hidden />Copy link</button>
    </div>
  )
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
                  <span className="block text-xs font-normal tabular-nums text-ink-3">{clock(period.startTime)}-{clock(period.endTime)}</span>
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

export function PublicTimetablePage({ slug, branchId, sessionId, termId }: { slug: string; branchId?: string; sessionId?: string; termId?: string }) {
  const navigate = useNavigate()
  const toast = useToasts((s) => s.push)
  const timetable = useGetPublicTimetable({ ...(branchId ? { branchId } : {}), ...(sessionId ? { sessionId } : {}), ...(termId ? { termId } : {}) }, { query: { retry: false, staleTime: 0 } })
  const data = timetable.data
  if (timetable.isError) return <PublicShell slug={slug} title="Timetable" active="timetable"><EmptyState title="Timetable not available" description={errorMessage(timetable.error)} /></PublicShell>
  if (timetable.isPending || !data) return <PublicShell slug={slug} title="Timetable" active="timetable"><Skeleton className="h-72 w-full" /></PublicShell>

  const entries = data.entries ?? []
  const options = data.availableOptions ?? []
  const selectedSessionId = sessionId ?? data.academicSessionId
  const selectedTermId = termId ?? data.termId
  const classSections = [...new Set(entries.map((e) => e.classSectionName).filter((v): v is string => !!v))]
  const days = DAYS.filter((d) => entries.some((e) => e.dayOfWeek === d))

  const go = (next: { sessionId?: string; termId?: string }) => {
    const search: Record<string, string> = {}
    if (branchId) search.branchId = branchId
    if (next.sessionId) search.sessionId = next.sessionId
    if (next.termId) search.termId = next.termId
    void navigate({ to: `/${slug}/public/timetable` as never, search: search as never })
  }

  return (
    <PublicShell slug={slug} title={data.schoolName ?? 'School timetable'} subtitle={[data.branchName, data.academicSessionName, data.termName].filter(Boolean).join(' · ')} active="timetable">
      <div className="mb-2 flex flex-wrap items-end justify-between gap-2">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-ink">Weekly timetable</h1>
          <p className="mt-1 text-sm text-ink-2">{data.termName ? `${data.termName} · ` : ''}Published schedule</p>
        </div>
        <Badge tone={data.searchEngineIndexing ? 'ok' : 'neutral'}>{data.searchEngineIndexing ? 'Indexable' : 'Not indexed'}</Badge>
      </div>
      <Filters
        options={options}
        sessionId={selectedSessionId}
        termId={selectedTermId}
        onSession={(v) => go({ sessionId: v || undefined, termId: undefined })}
        onTerm={(v) => {
          const opt = options.find((o) => o.termId === v)
          go({ sessionId: opt?.sessionId || selectedSessionId, termId: v || undefined })
        }}
        onCopy={() => void copyCurrentLink(toast)}
      />
      {entries.length === 0 ? <EmptyState title="No published timetable" description="No published timetable is available for the selected session and term yet." />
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

export function PublicAssessmentsPage({ slug, branchId, sessionId, termId, assessmentId }: { slug: string; branchId?: string; sessionId?: string; termId?: string; assessmentId?: string }) {
  const navigate = useNavigate()
  const toast = useToasts((s) => s.push)
  const [type, setType] = useState('')
  const [classSection, setClassSection] = useState('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [search, setSearch] = useState('')
  const assessments = useGetPublicAssessments({ ...(branchId ? { branchId } : {}), ...(sessionId ? { sessionId } : {}), ...(termId ? { termId } : {}), ...(assessmentId ? { assessmentId } : {}) }, { query: { retry: false, staleTime: 0 } })
  const data = assessments.data
  if (assessments.isError) return <PublicShell slug={slug} title="Assessments" active="assessments"><EmptyState title="Assessment schedule not available" description={errorMessage(assessments.error)} /></PublicShell>
  if (assessments.isPending || !data) return <PublicShell slug={slug} title="Assessments" active="assessments"><Skeleton className="h-72 w-full" /></PublicShell>

  const events = data.assessments ?? []
  const options = data.availableOptions ?? []
  const selectedSessionId = sessionId ?? data.academicSessionId
  const selectedTermId = termId ?? data.termId
  const allSessions = events.flatMap((event) => (event.sessions ?? []).map((session) => ({ event, session })))
  const typeOptions = [...ASSESSMENT_TYPES]
  const classOptions = [...new Set(allSessions.flatMap((s) => s.session.classSectionNames ?? []).filter((v): v is string => !!v))].sort()
  const sessions = allSessions
    .filter(({ event, session }) => !type || event.assessmentType === type)
    .filter(({ session }) => !classSection || (session.classSectionNames ?? []).includes(classSection))
    .filter(({ session }) => !from || isoDate(session.date) >= from)
    .filter(({ session }) => !to || isoDate(session.date) <= to)
    .filter(({ event, session }) => {
      if (!search.trim()) return true
      const q = search.trim().toLowerCase()
      return (event.name ?? '').toLowerCase().includes(q)
        || (session.subjectName ?? '').toLowerCase().includes(q)
        || (session.subjectCode ?? '').toLowerCase().includes(q)
        || (session.venueName ?? '').toLowerCase().includes(q)
        || (session.classSectionNames ?? []).some((n) => n.toLowerCase().includes(q))
    })
    .sort((a, b) => isoDate(a.session.date).localeCompare(isoDate(b.session.date)) || (a.session.startTime ?? '').localeCompare(b.session.startTime ?? ''))
  const groups = new Map<string, typeof sessions>()
  for (const item of sessions) {
    const key = isoDate(item.session.date)
    groups.set(key, [...(groups.get(key) ?? []), item])
  }

  const go = (next: { sessionId?: string; termId?: string }) => {
    const searchParams: Record<string, string> = {}
    if (branchId) searchParams.branchId = branchId
    if (next.sessionId) searchParams.sessionId = next.sessionId
    if (next.termId) searchParams.termId = next.termId
    void navigate({ to: `/${slug}/public/assessments` as never, search: searchParams as never })
  }

  return (
    <PublicShell slug={slug} title={data.schoolName ?? 'Assessment schedule'} subtitle={[data.branchName, data.academicSessionName, data.termName].filter(Boolean).join(' · ')} active="assessments">
      <div className="mb-2">
        <h1 className="text-2xl font-semibold tracking-tight text-ink">Assessment & examination schedule</h1>
        <p className="mt-1 text-sm text-ink-2">Published dates, times and venues. Candidate names are never shown.</p>
      </div>
      <div className="mb-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <div>
          <label htmlFor="pub-as-session" className="mb-1 block text-xs font-medium text-ink-2">Session</label>
          <Select id="pub-as-session" value={selectedSessionId ?? ''} onChange={(e) => go({ sessionId: e.target.value || undefined, termId: undefined })}>
            <option value="">All sessions</option>
            {uniqueSessions(options).map((o) => <option key={o.sessionId} value={o.sessionId ?? ''}>{o.sessionName ?? 'Session'}</option>)}
          </Select>
        </div>
        <div>
          <label htmlFor="pub-as-term" className="mb-1 block text-xs font-medium text-ink-2">Term</label>
          <Select id="pub-as-term" value={selectedTermId ?? ''} onChange={(e) => { const opt = options.find((o) => o.termId === e.target.value); go({ sessionId: opt?.sessionId || selectedSessionId, termId: e.target.value || undefined }) }}>
            <option value="">All terms</option>
            {termsForSession(options, selectedSessionId).map((o) => <option key={o.termId} value={o.termId ?? ''}>{o.termName ?? 'Term'}</option>)}
          </Select>
        </div>
        <div>
          <label htmlFor="pub-as-type" className="mb-1 block text-xs font-medium text-ink-2">Type</label>
          <Select id="pub-as-type" value={type} onChange={(e) => setType(e.target.value)}>
            <option value="">Any type</option>
            {typeOptions.map((t) => <option key={t} value={t}>{label(t)}</option>)}
          </Select>
        </div>
        <div>
          <label htmlFor="pub-as-class" className="mb-1 block text-xs font-medium text-ink-2">Class section</label>
          <Select id="pub-as-class" value={classSection} onChange={(e) => setClassSection(e.target.value)}>
            <option value="">All classes</option>
            {classOptions.map((c) => <option key={c} value={c}>{c}</option>)}
          </Select>
        </div>
        <div>
          <label htmlFor="pub-as-from" className="mb-1 block text-xs font-medium text-ink-2">On or after</label>
          <input id="pub-as-from" type="date" value={from} onChange={(e) => setFrom(e.target.value)} className="h-10 w-full rounded-xl border border-line bg-surface px-3 text-sm text-ink" />
        </div>
        <div>
          <label htmlFor="pub-as-to" className="mb-1 block text-xs font-medium text-ink-2">On or before</label>
          <input id="pub-as-to" type="date" value={to} onChange={(e) => setTo(e.target.value)} className="h-10 w-full rounded-xl border border-line bg-surface px-3 text-sm text-ink" />
        </div>
        <div>
          <label htmlFor="pub-as-search" className="mb-1 block text-xs font-medium text-ink-2">Search</label>
          <input id="pub-as-search" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Assessment, subject, venue" className="h-10 w-full rounded-xl border border-line bg-surface px-3 text-sm text-ink" />
        </div>
        <div className="flex items-end">
          <button type="button" onClick={() => void copyCurrentLink(toast)} className="inline-flex h-10 items-center gap-1.5 rounded-lg border border-line px-3 text-sm font-medium text-ink-2 hover:bg-surface-2"><Copy className="h-4 w-4" aria-hidden />Copy link</button>
        </div>
      </div>
      {sessions.length === 0 ? <EmptyState title="No published assessments" description="No published assessment schedule matches the selected filters." />
        : (
          <div className="space-y-6">
            {[...groups.entries()].map(([date, items]) => (
              <section key={date} aria-label={prettyDate(date)}>
                <h2 className="mb-2 flex items-center gap-2 text-sm font-semibold text-ink"><CalendarDays className="h-4 w-4 text-ink-3" aria-hidden />{prettyDate(date)}</h2>
                <Card className="divide-y divide-line">
                  {items.map(({ event, session }, index) => (
                    <div key={`${date}-${index}`} className="flex flex-wrap items-start gap-3 px-4 py-3">
                      <div className="w-24 shrink-0 text-sm font-medium tabular-nums text-ink">{clock(session.startTime)}-{clock(session.endTime)}</div>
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
