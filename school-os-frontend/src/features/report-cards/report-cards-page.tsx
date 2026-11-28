import { useEffect, useMemo, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Download, FileText, Loader2, Pencil, Printer, RotateCcw, ShieldCheck, Sparkles } from 'lucide-react'
import { ordinal, formatScore } from './model'
import { sectionLabel, useSectionOptions, useSessionTerm } from '@/features/academics/options'
import { useBrand } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'
import { useDebounced } from '@/hooks/use-debounced'
import { useToasts } from '@/stores/toast'
import { normalizeError } from '@/lib/api/errors'
import { usePlan } from '@/lib/api/subscription'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { fullName } from '@/lib/format'
import { saveBlob } from '@/lib/download'
import { useLoadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { useGetMyChildrenCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import { getGetStaffReportCardQueryKey, getGetStudentReportCardQueryKey, useGenerateTermResults, useGetStaffReportCard, useGetStudentReportCard } from '@/lib/api/generated/endpoints/report-card-controller/report-card-controller'
import { useFinalizeTermResults, useUpdateResultStatus } from '@/lib/api/generated/endpoints/report-card-controller/report-card-controller'
import type { ReportCardResponse } from '@/lib/api/generated/model'
import { Badge, Card, Field, Skeleton } from '@/components/ui/primitives'
import { Combobox, Select, type ComboOption } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { OverrideDialog } from './override-dialog'

type PdfState = { status: 'idle' | 'building' | 'ready' | 'error'; url?: string; blob?: Blob; error?: string }

/** Builds the PDF in the browser. The PDF library and fonts load only when a report card is opened. */
async function buildPdf(ctx: Omit<import('./report-card-document').ReportCardContext, 'fonts'>): Promise<Blob> {
  const [{ pdf }, { ReportCardDocument }, { registerPdfFonts }, { createElement }] = await Promise.all([
    import('@react-pdf/renderer'), import('./report-card-document'), import('./pdf-fonts'), import('react'),
  ])
  const fonts = registerPdfFonts()
  return pdf(createElement(ReportCardDocument, { ...ctx, fonts }) as never).toBlob()
}

export function ReportCardsPage() {
  const { has } = usePermissions()
  const plan = usePlan()
  const isParentPortal = useIsParentPortal()
  const { brand, organization } = useBrand()
  const toast = useToasts((s) => s.push)
  const qc = useQueryClient()
  const sections = useSectionOptions()
  const st = useSessionTerm()
  const [sectionId, setSectionId] = useState('')
  const [studentId, setStudentId] = useState('')
  const [studentLabel, setStudentLabel] = useState<ComboOption | null>(null)
  const [query, setQuery] = useState('')
  const [confirm, setConfirm] = useState<null | 'finalize' | 'draft' | 'generate' | 'term'>(null)
  const [correcting, setCorrecting] = useState(false)
  const [pdf, setPdf] = useState<PdfState>({ status: 'idle' })
  const lastUrl = useRef<string | undefined>(undefined)

  const canSearch = !isParentPortal && has('STUDENT_VIEW')
  const canViewStaff = !isParentPortal && has('RESULT_VIEW')
  const children = useGetMyChildrenCrossBranch({ query: { enabled: isParentPortal, retry: false } })
  const search = useDebounced(query)
  const students = useLoadDirectory({ criteria: { nameOrId: search.trim() || undefined, classSectionId: sectionId || undefined, enrollmentStatus: 'ACTIVE' }, page: 0, size: 20 }, { query: { enabled: canSearch } })
  const studentOptions = useMemo<ComboOption[]>(() => {
    const list = isParentPortal
      ? (children.data ?? []).filter((c) => c.studentProfileId).map((c) => ({ value: c.studentProfileId!, label: fullName(c), hint: c.branchName || c.admissionNumber }))
      : (students.data?.content ?? []).filter((s) => s.id).map((s) => ({ value: s.id!, label: fullName(s), hint: s.admissionNumber }))
    return studentLabel && !list.some((o) => o.value === studentLabel.value) ? [studentLabel, ...list] : list
  }, [children.data, isParentPortal, students.data, studentLabel])

  const canGenerateCard = plan.allows(ENTITLEMENTS.REPORT_CARD_GENERATION)
  const canFinalize = plan.allows(ENTITLEMENTS.RESULT_FINALIZATION)
  const ready = !!studentId && !!st.termId
  const staffQ = useGetStaffReportCard(studentId, st.termId, { query: { enabled: ready && canViewStaff, retry: false } })
  const ownQ = useGetStudentReportCard(studentId, st.termId, { query: { enabled: ready && !canViewStaff, retry: false } })
  const cardQ = canViewStaff ? staffQ : ownQ
  const card: ReportCardResponse | undefined = cardQ.data
  // The report card names its own class, term and session. The selectors only cover older responses.
  const sessionName = card?.academicSession?.name ?? st.sessionOptions.find((o) => o.value === st.sessionId)?.label
  const termName = card?.term?.name ?? st.termOptions.find((o) => o.value === st.termId)?.label
  // The backend names the class and section on the report card itself, so parents (who cannot list sections) get it too.
  const className = [card?.classSection?.className, card?.classSection?.sectionName].filter(Boolean).join(' ') || undefined
  const schoolName = brand.school.name || organization?.name || ''

  // Build the PDF whenever the data or the school's design settings change.
  useEffect(() => {
    if (!card) { setPdf({ status: 'idle' }); return }
    let cancelled = false
    setPdf({ status: 'building' })
    buildPdf({ card, brand, schoolName, className, termName, sessionName })
      .then((blob) => {
        if (cancelled) return
        if (lastUrl.current) URL.revokeObjectURL(lastUrl.current)
        lastUrl.current = URL.createObjectURL(blob)
        setPdf({ status: 'ready', url: lastUrl.current, blob })
      })
      .catch(() => !cancelled && setPdf({ status: 'error', error: "We couldn't build the PDF. Try again." }))
    return () => { cancelled = true }
  }, [card, brand, schoolName, className, termName, sessionName])
  useEffect(() => () => { if (lastUrl.current) URL.revokeObjectURL(lastUrl.current) }, [])

  const status = useUpdateResultStatus()
  const generate = useGenerateTermResults()
  const finalizeTerm = useFinalizeTermResults()
  const refresh = () => Promise.all([qc.invalidateQueries({ queryKey: getGetStaffReportCardQueryKey(studentId, st.termId) }), qc.invalidateQueries({ queryKey: getGetStudentReportCardQueryKey(studentId, st.termId) })])
  const setStatus = async (next: 'FINALIZED' | 'DRAFT') => {
    if (!card?.id) return
    try { await status.mutateAsync({ resultId: card.id, data: { status: next } }); await refresh(); toast(next === 'FINALIZED' ? 'Results finalized.' : 'Results returned to draft.', 'ok') }
    catch (e) { toast(normalizeError(e).message, 'danger') }
  }
  const generateClass = async () => {
    try { await generate.mutateAsync({ data: { classSectionId: sectionId, termId: st.termId } }); await refresh(); toast('Term results generated for the class.', 'ok') }
    catch (e) { toast(normalizeError(e).message, 'danger') }
  }

  const finalizeWholeTerm = async () => {
    try { await finalizeTerm.mutateAsync({ data: st.termId }); await refresh(); toast(`Results for ${termName ?? 'the term'} finalized.`, 'ok') }
    catch (e) { toast(normalizeError(e).message, 'danger') }
  }

  const fileName = `Report card - ${card?.studentName ?? 'student'} - ${termName ?? 'term'}.pdf`
  const print = () => { if (!pdf.url) return; const w = window.open(pdf.url, '_blank'); w?.addEventListener('load', () => w.print()) }
  const draft = card?.status !== 'FINALIZED'

  return (
    <>
      <PageHeader title="Report cards" description={isParentPortal ? 'Choose one of your children and a term to see their report card.' : 'Pick a student and a term to see their report card and download it as a PDF.'} />

      <Card className="mb-6 p-4">
        <div className="grid gap-4 md:grid-cols-4">
          <Field id="rc-session" label="Session">{(a) => <Select {...a} value={st.sessionId} onChange={(e) => st.setSessionId(e.target.value)}>{st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>
          <Field id="rc-term" label="Term">{(a) => <Select {...a} value={st.termId} onChange={(e) => st.setTermId(e.target.value)} placeholder={st.termOptions.length ? 'Choose a term' : 'No terms'}>{st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>
          {!isParentPortal && <Field id="rc-section" label="Class section" hint="Narrows the student list">{(a) => <Combobox id={a.id} value={sectionId} onChange={(v) => { setSectionId(v); setStudentId(''); setStudentLabel(null) }} options={sections.options} loading={sections.loading} clearable placeholder="All classes" />}</Field>}
          <Field id="rc-student" label={isParentPortal ? 'Child' : 'Student'}>
            {(a) => <Combobox id={a.id} value={studentId} onChange={(v) => { setStudentId(v); setStudentLabel(studentOptions.find((o) => o.value === v) ?? null) }} options={studentOptions} loading={isParentPortal ? children.isPending : students.isFetching} onQueryChange={isParentPortal ? undefined : setQuery} disabled={!isParentPortal && !canSearch} placeholder={isParentPortal ? 'Choose a child' : canSearch ? 'Search by name or number…' : 'Not available'} clearable />}
          </Field>
        </div>
        {isParentPortal && children.isError && <ErrorState error={children.error} onRetry={() => children.refetch()} />}
        {!isParentPortal && !canSearch && <p className="mt-3 text-sm text-ink-3">Your access doesn't include searching for students.</p>}
        {!isParentPortal && has('RESULT_GENERATE') && !canGenerateCard && (
          <p className="mt-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">
            Report card generation is not included in your plan. Upgrade to unlock it.
          </p>
        )}
        {!isParentPortal && has('RESULT_PUBLISH') && !canFinalize && (
          <p className="mt-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">
            Result finalization is not included in your plan. Upgrade to unlock it.
          </p>
        )}
        {!isParentPortal && has('RESULT_GENERATE') && canGenerateCard && sectionId && st.termId && (
          <div className="mt-4 flex items-center justify-between gap-3 border-t border-line pt-4">
            <p className="text-sm text-ink-2">Calculate this term's results for everyone in the selected class.</p>
            <Button variant="secondary" size="sm" onClick={() => setConfirm('generate')} loading={generate.isPending}><Sparkles className="h-4 w-4" aria-hidden />Generate class results</Button>
          </div>
        )}
        {!isParentPortal && has('RESULT_PUBLISH') && canFinalize && st.termId && (
          <div className="mt-4 flex items-center justify-between gap-3 border-t border-line pt-4">
            <p className="text-sm text-ink-2">Mark the generated results for this term as final.</p>
            <Button variant="secondary" size="sm" onClick={() => setConfirm('term')} loading={finalizeTerm.isPending}><ShieldCheck className="h-4 w-4" aria-hidden />Finalize term results</Button>
          </div>
        )}
      </Card>

      {!ready ? <EmptyState title={isParentPortal ? 'Choose a child and a term' : 'Choose a student and a term'} description="Their report card will appear here, ready to print or download." />
        : cardQ.isPending ? <Skeleton className="h-64 w-full" />
        : cardQ.isError ? (cardQ.error.kind === 'not_found'
          ? <EmptyState title="No report card yet" description="Results haven't been generated for this student in this term." />
          : <ErrorState error={cardQ.error} onRetry={() => cardQ.refetch()} />)
        : card && (
          <div className="grid gap-6 lg:grid-cols-[320px_1fr]">
            <div className="space-y-4">
              <Card className="p-5">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0"><p className="truncate font-semibold text-ink">{card.studentName}</p><p className="font-mono text-xs text-ink-3">{card.admissionNumber}</p></div>
                  <Badge tone={draft ? 'warn' : 'ok'}>{draft ? 'Draft' : 'Finalized'}</Badge>
                </div>
                <dl className="mt-4 grid grid-cols-2 gap-3 text-sm">
                  <div><dt className="text-xs text-ink-3">Total</dt><dd className="font-semibold tabular-nums">{formatScore(card.totalScore)}</dd></div>
                  <div><dt className="text-xs text-ink-3">Average</dt><dd className="font-semibold tabular-nums">{formatScore(card.averageScore)}</dd></div>
                  <div><dt className="text-xs text-ink-3">Position</dt><dd className="font-semibold">{card.position != null ? ordinal(card.position) : '-'}</dd></div>
                  <div><dt className="text-xs text-ink-3">Subjects</dt><dd className="font-semibold">{card.subjects?.length ?? 0}</dd></div>
                </dl>
                {draft && <p className="mt-4 rounded-lg bg-warn-soft p-2.5 text-xs text-warn">This is a draft. The PDF is marked "do not issue" until the results are finalized.</p>}
              </Card>

              <Card className="space-y-2 p-4">
                <Button className="w-full" disabled={pdf.status !== 'ready'} onClick={() => pdf.blob && saveBlob(pdf.blob, fileName)}><Download className="h-4 w-4" aria-hidden />Download PDF</Button>
                <Button className="w-full" variant="secondary" disabled={pdf.status !== 'ready'} onClick={print}><Printer className="h-4 w-4" aria-hidden />Print</Button>
              </Card>

              {!isParentPortal && (has('RESULT_PUBLISH') || has('RESULT_UPDATE')) && canFinalize && (
                <Card className="p-4">
                  <p className="mb-2 flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-ink-3"><ShieldCheck className="h-3.5 w-3.5" aria-hidden />Publishing</p>
                  {draft
                    ? (has('RESULT_PUBLISH') || has('RESULT_UPDATE')) && <Button className="w-full" onClick={() => setConfirm('finalize')} loading={status.isPending}>Finalize results</Button>
                    : (has('RESULT_PUBLISH') || has('RESULT_UPDATE')) && <Button className="w-full" variant="secondary" onClick={() => setConfirm('draft')} loading={status.isPending}><RotateCcw className="h-4 w-4" aria-hidden />Return to draft</Button>}
                  <p className="mt-2 text-xs text-ink-3">{draft ? 'Finalizing marks the results as complete.' : 'Returning to draft lets the results change again.'}</p>
                </Card>
              )}

              {!isParentPortal && has('RESULT_OVERRIDE') && card.id && (
                <Card className="p-4">
                  <p className="mb-2 flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-ink-3"><Pencil className="h-3.5 w-3.5" aria-hidden />Correction</p>
                  <Button className="w-full" variant="secondary" onClick={() => setCorrecting(true)}>Correct this result</Button>
                  <p className="mt-2 text-xs text-ink-3">Change the totals, position or remarks. A reason is required.</p>
                </Card>
              )}
            </div>

            <Card className="min-h-[70vh] overflow-hidden">
              {pdf.status === 'building' && <div role="status" className="flex h-full min-h-[70vh] flex-col items-center justify-center gap-3 text-ink-3"><Loader2 className="h-6 w-6 animate-spin text-brand" aria-hidden /><p className="text-sm">Preparing the report card…</p></div>}
              {pdf.status === 'error' && <div className="p-6"><ErrorState error={null} onRetry={() => setPdf({ status: 'idle' })} /><p className="mt-2 text-center text-sm text-ink-2">{pdf.error}</p></div>}
              {pdf.status === 'ready' && pdf.url && (
                <>
                  <iframe title={`Report card for ${card.studentName}`} src={`${pdf.url}#toolbar=0&navpanes=0`} className="hidden h-[78vh] w-full md:block" />
                  <div className="flex flex-col items-center gap-3 p-8 text-center md:hidden"><FileText className="h-10 w-10 text-brand" aria-hidden /><p className="font-medium text-ink">Report card ready</p><p className="text-sm text-ink-2">Previews are not shown on small screens. Download it to read it.</p></div>
                </>
              )}
            </Card>
          </div>
        )}

      <ConfirmDialog open={confirm === 'finalize'} onOpenChange={(o) => !o && setConfirm(null)} title="Finalize these results?" confirmLabel="Finalize results" description={<>This marks <b>{card?.studentName}</b>'s results for {termName} as final, and the PDF stops being marked as a draft.</>} onConfirm={() => setStatus('FINALIZED')} />
      <ConfirmDialog open={confirm === 'draft'} onOpenChange={(o) => !o && setConfirm(null)} danger title="Return to draft?" confirmLabel="Return to draft" description={<>The report card for <b>{card?.studentName}</b> will no longer count as final, and scores can change again. Anything already printed may no longer match.</>} onConfirm={() => setStatus('DRAFT')} />
      <ConfirmDialog open={confirm === 'term'} onOpenChange={(o) => !o && setConfirm(null)} title="Finalize results for the whole term?" confirmLabel="Finalize term results" description={<>This asks the server to mark the generated results for <b>{termName}</b>{sessionName ? <> ({sessionName})</> : null} as final. The class chosen above is not used. A single result can still be returned to draft afterwards.</>} onConfirm={finalizeWholeTerm} />
      {card?.id && <OverrideDialog open={correcting} onOpenChange={setCorrecting} card={card} onSaved={refresh} />}
      <ConfirmDialog open={confirm === 'generate'} onOpenChange={(o) => !o && setConfirm(null)} title="Generate results for the class?" confirmLabel="Generate results" description={<>This calculates totals, averages and positions for everyone in <b>{sections.options.find((o) => o.value === sectionId)?.label}</b> for {termName}.</>} onConfirm={generateClass} />
    </>
  )
}
