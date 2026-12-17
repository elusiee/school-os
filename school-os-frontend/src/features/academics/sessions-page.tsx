import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { AlertTriangle, CalendarDays, Plus } from 'lucide-react'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { api } from '@/lib/api/client'
import { getListSessionsQueryKey, getListTermsQueryKey, useActivateSession, useCreateSession, useCreateTerm, useDeleteSession, useDeleteTerm, useListSessions, useListTerms, useReactivateSession, useUpdateTermStatus } from '@/lib/api/generated/endpoints/academic-controller/academic-controller'
import type { AcademicSessionResponse as AcademicSession, TermResponse as Term } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { ArchivedToggle } from './archived-toggle'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { cn } from '@/lib/utils'

const isoDate = z.string().min(1, 'Choose a date').regex(/^\d{4}-\d{2}-\d{2}$/, 'Choose a date')
const orderedDates = <T extends { startDate: string; endDate: string }>(v: T) => !v.startDate || !v.endDate || v.endDate >= v.startDate
const sessionSchema = z.object({ name: z.string().trim().min(1, 'Enter a name, like 2026/2027'), startDate: isoDate, endDate: isoDate }).refine(orderedDates, { path: ['endDate'], message: 'The end date must be on or after the start date' })
const termSchema = z.object({ name: z.string().trim().min(1, 'Enter a name, like First Term'), sequence: z.number({ message: 'Enter a number' }).int().min(1, 'Start from 1'), startDate: isoDate, endDate: isoDate }).refine(orderedDates, { path: ['endDate'], message: 'The end date must be on or after the start date' })
type SessionValues = z.infer<typeof sessionSchema>
type TermValues = z.infer<typeof termSchema>

function SessionDialog({ session, open, onOpenChange }: { session?: AcademicSession | null; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateSession(), run = useRun(), refresh = useRefresh()
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<SessionValues>({ resolver: zodResolver(sessionSchema), defaultValues: { name: '', startDate: '', endDate: '' } })
  useEffect(() => {
    if (open) reset(session ? { name: session.name ?? '', startDate: session.startDate ?? '', endDate: session.endDate ?? '' } : { name: '', startDate: '', endDate: '' })
  }, [open, session, reset])
  const submit = handleSubmit(async (v) => {
    if (await run(async () => {
      if (session?.id) await api.patch(`/academic-sessions/${session.id}`, v)
      else await create.mutateAsync({ data: v })
      await refresh(getListSessionsQueryKey())
    }, session ? 'Session updated.' : 'Session created.')) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} size="sm" title={session ? 'Edit academic session' : 'New academic session'} description="A school year. Add its terms afterwards."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="session-form" type="submit" loading={isSubmitting}>{session ? 'Save changes' : 'Create session'}</Button></>}>
      <form id="session-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="ses-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus placeholder="2026/2027" {...register('name')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="ses-start" label="Starts" required error={errors.startDate?.message}>{(a) => <Input {...a} type="date" {...register('startDate')} />}</Field>
          <Field id="ses-end" label="Ends" required error={errors.endDate?.message}>{(a) => <Input {...a} type="date" {...register('endDate')} />}</Field>
        </div>
      </form>
    </Modal>
  )
}

function TermDialog({ session, term, nextSequence, open, onOpenChange }: { session: AcademicSession | null; term?: Term | null; nextSequence: number; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateTerm(), run = useRun(), refresh = useRefresh()
  const { date } = useLocale()
  const { register, handleSubmit, reset, watch, formState: { errors, isSubmitting } } = useForm<TermValues>({ resolver: zodResolver(termSchema), defaultValues: { name: '', sequence: nextSequence, startDate: '', endDate: '' } })
  useEffect(() => {
    if (open) reset(term
      ? { name: term.name ?? '', sequence: term.sequence ?? 1, startDate: term.startDate ?? '', endDate: term.endDate ?? '' }
      : { name: '', sequence: nextSequence, startDate: session?.startDate ?? '', endDate: '' })
  }, [open, nextSequence, session, term, reset])
  const [start, end] = [watch('startDate'), watch('endDate')]
  const outside = session?.startDate && session?.endDate && ((start && (start < session.startDate || start > session.endDate)) || (end && (end < session.startDate || end > session.endDate)))
  const submit = handleSubmit(async (v) => {
    if (!session?.id) return
    if (await run(async () => {
      if (term?.id) await api.patch(`/academic-sessions/terms/${term.id}`, v)
      else await create.mutateAsync({ sessionId: session.id!, data: v })
      await refresh(getListTermsQueryKey(session.id!))
    }, term ? 'Term updated.' : 'Term added.')) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} size="sm" title={term ? 'Edit term' : 'Add a term'} description={session ? `In ${session.name}` : undefined}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="term-form" type="submit" loading={isSubmitting}>{term ? 'Save changes' : 'Add term'}</Button></>}>
      <form id="term-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-[1fr_6rem]">
          <Field id="t-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus placeholder="First Term" {...register('name')} />}</Field>
          <Field id="t-seq" label="Order" required error={errors.sequence?.message}>{(a) => <Input {...a} type="number" min={1} step={1} inputMode="numeric" {...register('sequence', { valueAsNumber: true })} />}</Field>
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="t-start" label="Starts" required error={errors.startDate?.message}>{(a) => <Input {...a} type="date" {...register('startDate')} />}</Field>
          <Field id="t-end" label="Ends" required error={errors.endDate?.message}>{(a) => <Input {...a} type="date" {...register('endDate')} />}</Field>
        </div>
        {!term && <p className="flex items-start gap-2 rounded-lg bg-brand-soft p-2.5 text-xs text-brand"><AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden />The new term becomes the only Active term. The previous Active term is locked automatically.</p>}
        {outside && <p role="status" className="rounded-lg bg-warn-soft p-2.5 text-xs text-warn">These dates fall outside the session ({date(session?.startDate)} to {date(session?.endDate)}). You can still save, but check they're right.</p>}
      </form>
    </Modal>
  )
}

const TERM_TONE = { ACTIVE: 'ok', SOFT_LOCKED: 'warn', ARCHIVED: 'neutral' } as const
const TERM_LABEL = { ACTIVE: 'Active', SOFT_LOCKED: 'Locked', ARCHIVED: 'Archived' } as const
const NEXT_STATUS = { ACTIVE: 'SOFT_LOCKED', SOFT_LOCKED: 'ARCHIVED', ARCHIVED: null } as const

type ConfirmState =
  | { kind: 'activate'; session: AcademicSession }
  | { kind: 'archiveSession'; session: AcademicSession }
  | { kind: 'reactivateSession'; session: AcademicSession }
  | { kind: 'status'; term: Term; status: 'SOFT_LOCKED' | 'ARCHIVED' }
  | { kind: 'deleteTerm'; term: Term }
  | { kind: 'activateTerm'; term: Term }
  | { kind: 'restoreTerm'; term: Term }

export function SessionsPage() {
  const { hasSchoolWide } = usePermissions()
  const { date } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const [includeArchived, setIncludeArchived] = useState(false)
  const sessions = useListSessions({ includeArchived })
  const [selectedId, setSelectedId] = useState('')
  const [sessionOpen, setSessionOpen] = useState(false)
  const [editingSession, setEditingSession] = useState<AcademicSession | null>(null)
  const [termOpen, setTermOpen] = useState(false)
  const [editingTerm, setEditingTerm] = useState<Term | null>(null)
  const [confirm, setConfirm] = useState<ConfirmState | null>(null)
  const list = sessions.data ?? []
  useEffect(() => { if (list.length && !list.some((s) => s.id === selectedId)) setSelectedId((list.find((s) => s.isCurrent) ?? list[0]).id ?? '') }, [list, selectedId])
  const selected = list.find((s) => s.id === selectedId) ?? null
  const terms = useListTerms(selectedId, { includeArchived }, { query: { enabled: !!selectedId } })
  const termList = [...(terms.data ?? [])].sort((a, b) => (a.sequence ?? 0) - (b.sequence ?? 0))
  const activate = useActivateSession(), archiveSession = useDeleteSession(), reactivateSession = useReactivateSession(), delTerm = useDeleteTerm(), setStatus = useUpdateTermStatus()

  const go = async () => {
    if (!confirm) return
    if (confirm.kind === 'activate') await run(async () => { await activate.mutateAsync({ sessionId: confirm.session.id! }); await refresh(getListSessionsQueryKey()) }, `${confirm.session.name} is now the current session.`)
    else if (confirm.kind === 'archiveSession') await run(async () => { await archiveSession.mutateAsync({ sessionId: confirm.session.id! }); setSelectedId(''); await refresh(getListSessionsQueryKey()) }, 'Session archived.')
    else if (confirm.kind === 'reactivateSession') await run(async () => { await reactivateSession.mutateAsync({ sessionId: confirm.session.id! }); await refresh(getListSessionsQueryKey()) }, `${confirm.session.name} reactivated.`)
    else if (confirm.kind === 'deleteTerm') await run(async () => { await delTerm.mutateAsync({ termId: confirm.term.id! }); await refresh(getListTermsQueryKey(selectedId)) }, 'Term archived.')
    else if (confirm.kind === 'activateTerm') await run(async () => { await api.post(`/academic-sessions/terms/${confirm.term.id}/activate`); await refresh(getListTermsQueryKey(selectedId)) }, `${confirm.term.name} is now the active term.`)
    else if (confirm.kind === 'restoreTerm') await run(async () => { await api.post(`/academic-sessions/terms/${confirm.term.id}/restore`); await refresh(getListTermsQueryKey(selectedId)) }, `${confirm.term.name} restored.`)
    else await run(async () => { await setStatus.mutateAsync({ termId: confirm.term.id!, data: { status: confirm.status } }); await refresh(getListTermsQueryKey(selectedId)) }, `${confirm.term.name} is now ${TERM_LABEL[confirm.status].toLowerCase()}.`)
  }
  const confirmText = (() => {
    if (!confirm) return { title: '', body: '', label: '', danger: false }
    if (confirm.kind === 'activate') return { title: `Make ${confirm.session.name} current?`, body: 'It becomes the session the school is working in. The previous current session stops being current.', label: 'Make current', danger: false }
    if (confirm.kind === 'archiveSession') return { title: `Archive ${confirm.session.name}?`, body: 'The session is kept for the record but marked as archived. Its terms and everything recorded in it stay as they are.', label: 'Archive session', danger: true }
    if (confirm.kind === 'reactivateSession') return { title: `Reactivate ${confirm.session.name}?`, body: 'The session will be unarchived and restored to active sessions.', label: 'Reactivate session', danger: false }
    if (confirm.kind === 'deleteTerm') return { title: `Archive ${confirm.term.name}?`, body: 'The term is kept for records and hidden from active lists.', label: 'Archive term', danger: true }
    if (confirm.kind === 'activateTerm') return { title: `Make ${confirm.term.name} active?`, body: 'The current Active term in this session will be locked automatically. Only one term can be Active at a time.', label: 'Make active', danger: false }
    if (confirm.kind === 'restoreTerm') return { title: `Restore ${confirm.term.name}?`, body: 'It returns as Locked. You can then edit it or make it active.', label: 'Restore term', danger: false }
    if (confirm.status === 'SOFT_LOCKED') return { title: `Lock ${confirm.term.name}?`, body: 'A locked term cannot be re-opened through the status menu. Use “Make active” to switch terms safely.', label: 'Lock term', danger: true }
    return { title: `Archive ${confirm.term.name}?`, body: 'Archived terms can be restored later.', label: 'Archive term', danger: true }
  })()

  return (
    <>
      <PageHeader title="Sessions & terms" description="Your school years and the terms inside them. The current session and the single Active term decide where new records go."
        actions={hasSchoolWide('ACADEMIC_SESSION_CREATE') ? <Button onClick={() => { setEditingSession(null); setSessionOpen(true) }}><Plus className="h-4 w-4" aria-hidden />New session</Button> : undefined} />
      <div className="flex justify-end mb-4"><ArchivedToggle checked={includeArchived} onChange={setIncludeArchived} id="sessions-show-archived" /></div>
      {sessions.isError ? <ErrorState error={sessions.error} onRetry={() => sessions.refetch()} />
        : !sessions.isPending && list.length === 0 ? <EmptyState title="No sessions yet" description="Create your first academic session, then add its terms." action={hasSchoolWide('ACADEMIC_SESSION_CREATE') ? <Button onClick={() => { setEditingSession(null); setSessionOpen(true) }}><Plus className="h-4 w-4" aria-hidden />New session</Button> : undefined} />
        : (
          <div className="grid gap-6 lg:grid-cols-[320px_1fr]">
            <section aria-label="Sessions" className="space-y-2">
              {sessions.isPending && Array.from({ length: 3 }, (_, i) => <Skeleton key={i} className="h-20 w-full" />)}
              {list.map((s) => (
                <div key={s.id} className={cn('flex items-start gap-1 rounded-card border bg-surface pr-2 transition-colors', s.id === selectedId ? 'border-brand ring-1 ring-brand' : 'border-line hover:border-ink-3')}>
                  <button type="button" onClick={() => setSelectedId(s.id ?? '')} aria-pressed={s.id === selectedId} className="min-w-0 flex-1 p-4 text-left">
                    <div className="flex items-center gap-2"><p className="truncate font-medium text-ink">{s.name}</p>{s.isCurrent && <Badge tone="ok">Current</Badge>}{s.isArchived && <Badge>Archived</Badge>}</div>
                    <p className="mt-1 text-xs text-ink-3">{date(s.startDate)} to {date(s.endDate)}</p>
                  </button>
                  <div className="pt-3"><RowMenu label={s.name ?? 'session'} actions={[
                    { label: 'Edit session', hidden: !hasSchoolWide('ACADEMIC_SESSION_UPDATE') || !!s.isArchived, onSelect: () => { setEditingSession(s); setSessionOpen(true) } },
                    { label: 'Make current', hidden: !hasSchoolWide('ACADEMIC_SESSION_UPDATE') || !!s.isCurrent || !!s.isArchived, onSelect: () => setConfirm({ kind: 'activate', session: s }) },
                    { label: 'Reactivate session', hidden: !hasSchoolWide('ACADEMIC_SESSION_UPDATE') || !s.isArchived, onSelect: () => setConfirm({ kind: 'reactivateSession', session: s }) },
                    { label: 'Archive session', danger: true, hidden: !hasSchoolWide('ACADEMIC_SESSION_DELETE') || !!s.isCurrent || !!s.isArchived, separatorBefore: true, onSelect: () => setConfirm({ kind: 'archiveSession', session: s }) },
                  ]} /></div>
                </div>
              ))}
            </section>
            <section aria-label={`Terms in ${selected?.name ?? 'the session'}`}>
              <div className="mb-3 flex items-center justify-between gap-3">
                <h2 className="flex items-center gap-2 text-sm font-semibold text-ink"><CalendarDays className="h-4 w-4 text-brand" aria-hidden />Terms in {selected?.name}</h2>
                {hasSchoolWide('TERM_CREATE') && selected && <Button size="sm" onClick={() => { setEditingTerm(null); setTermOpen(true) }}><Plus className="h-4 w-4" aria-hidden />Add term</Button>}
              </div>
              {terms.isError ? <ErrorState error={terms.error} onRetry={() => terms.refetch()} />
                : terms.isPending ? <Skeleton className="h-32 w-full" />
                : termList.length === 0 ? <EmptyState title="No terms yet" description="Add the terms for this session, such as First Term." />
                : <Card className="divide-y divide-line">{termList.map((t) => {
                    const status = (t.status ?? 'ACTIVE') as keyof typeof TERM_LABEL
                    const next = NEXT_STATUS[status]
                    return (
                      <div key={t.id} className="flex items-center gap-3 p-4">
                        <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-surface-2 text-sm font-semibold text-ink-2" aria-hidden>{t.sequence}</span>
                        <div className="min-w-0 flex-1"><p className="font-medium text-ink">{t.name}</p><p className="text-xs text-ink-3">{date(t.startDate)} to {date(t.endDate)}</p></div>
                        <Badge tone={TERM_TONE[status]}>{TERM_LABEL[status]}</Badge>
                        <RowMenu label={t.name ?? 'term'} actions={[
                          { label: 'Edit term', hidden: !hasSchoolWide('TERM_UPDATE') || status === 'ARCHIVED', onSelect: () => { setEditingTerm(t); setTermOpen(true) } },
                          { label: 'Make active', hidden: !hasSchoolWide('TERM_UPDATE') || status === 'ACTIVE' || status === 'ARCHIVED', onSelect: () => setConfirm({ kind: 'activateTerm', term: t }) },
                          { label: 'Restore term', hidden: !hasSchoolWide('TERM_UPDATE') || status !== 'ARCHIVED', onSelect: () => setConfirm({ kind: 'restoreTerm', term: t }) },
                          { label: next === 'SOFT_LOCKED' ? 'Lock term' : 'Archive term', hidden: !next || !hasSchoolWide('TERM_UPDATE'), separatorBefore: true, onSelect: () => next && setConfirm({ kind: 'status', term: t, status: next }) },
                          { label: 'Delete term', danger: true, hidden: !hasSchoolWide('TERM_DELETE'), onSelect: () => setConfirm({ kind: 'deleteTerm', term: t }) },
                        ]} />
                      </div>
                    )
                  })}</Card>}
            </section>
          </div>
        )}
      <SessionDialog session={editingSession} open={sessionOpen} onOpenChange={setSessionOpen} />
      <TermDialog session={selected} term={editingTerm} nextSequence={(termList.at(-1)?.sequence ?? 0) + 1} open={termOpen} onOpenChange={setTermOpen} />
      <ConfirmDialog open={!!confirm} onOpenChange={(o) => !o && setConfirm(null)} danger={confirmText.danger} title={confirmText.title} confirmLabel={confirmText.label} description={confirmText.body} onConfirm={go} />
    </>
  )
}
