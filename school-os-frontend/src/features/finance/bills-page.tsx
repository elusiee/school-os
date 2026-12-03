import { useEffect, useMemo, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from '@tanstack/react-router'
import { ArrowLeft, CheckCircle2, Clock3, FilePlus2, XCircle } from 'lucide-react'
import { useRun } from '@/features/shared/actions'
import { StudentPicker } from '@/features/shared/student-picker'
import { useSessionTerm } from '@/features/academics/options'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'
import { useAuth } from '@/stores/auth'
import { useToasts } from '@/stores/toast'
import { fullName } from '@/lib/format'
import { useGetStudentBills, useInitializeCheckout, useTriggerMassInvoicing } from '@/lib/api/generated/endpoints/finance-controller/finance-controller'
import { listClasses, listSections } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useGetMyChildrenCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import { getGetStudentBillsQueryKey } from '@/lib/api/generated/endpoints/finance-controller/finance-controller'
import { useRefresh } from '@/features/shared/actions'
import type { StudentBillResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Combobox, Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { getPaymentInstructions, submitManualPayment } from '@/lib/api/payment-settings'
import {
  formatFeeCategory,
  reportCardFeePolicyKeys,
  verifyStudentTransaction,
  type VerifiedTransactionResult,
} from '@/lib/api/report-card-fee-policy'

const STATUS: Record<string, { label: string; tone: 'ok' | 'warn' | 'neutral' }> = { PAID: { label: 'Paid', tone: 'ok' }, PARTIALLY_PAID: { label: 'Part paid', tone: 'warn' }, PENDING: { label: 'Unpaid', tone: 'neutral' }, UNPAID: { label: 'Unpaid', tone: 'neutral' } }

function MassInvoiceDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const st = useSessionTerm(open)
  const mass = useTriggerMassInvoicing(), run = useRun()
  const [confirm, setConfirm] = useState(false)
  const termName = st.termOptions.find((t) => t.value === st.termId)?.label
  const go = async () => {
    let message = ''
    const ok = await run(async () => { const r = await mass.mutateAsync({ data: { academicSessionId: st.sessionId, termId: st.termId } }); message = Object.values(r ?? {})[0] ?? '' }, undefined)
    if (ok) { onOpenChange(false); useToasts.getState().push(message || 'Bills are being generated.', 'ok') }
  }
  return (
    <>
      <Modal open={open && !confirm} onOpenChange={onOpenChange} size="sm" title="Generate bills for a term" description="Creates a bill for every active student from the compulsory fees of that session."
        footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button disabled={!st.sessionId || !st.termId} onClick={() => setConfirm(true)}>Continue</Button></>}>
        <div className="space-y-4">
          <Field id="mi-session" label="Session" required>{(a) => <Combobox id={a.id} value={st.sessionId} onChange={st.setSessionId} options={st.sessionOptions} loading={st.loading} />}</Field>
          <Field id="mi-term" label="Term" required>{(a) => <Combobox id={a.id} value={st.termId} onChange={st.setTermId} options={st.termOptions} loading={st.loading} placeholder="Choose a term" />}</Field>
        </div>
      </Modal>
      <ConfirmDialog open={open && confirm} onOpenChange={(o) => { if (!o) setConfirm(false) }} title={`Generate bills for ${termName ?? 'this term'}?`} confirmLabel="Generate bills" description="Students who already have a bill for a fee are not billed twice. Check the fee catalogue before you continue."
        onConfirm={async () => { setConfirm(false); await go() }} />
    </>
  )
}

export function BillsPage() {
  const { has } = usePermissions()
  const { money } = useLocale()
  const user = useAuth((s) => s.user)
  const slug = useAuth((s) => s.tenantSlug)!
  const qc = useQueryClient()
  const run = useRun(), refresh = useRefresh()
  const isParentPortal = useIsParentPortal()
  const staffView = !isParentPortal
  const urlParams = useMemo(() => new URLSearchParams(window.location.search), [])
  const initialStudentId = urlParams.get('studentId') ?? ''
  const targetBillIds = useMemo(
    () => (urlParams.get('billIds') ?? '').split(',').map((s) => s.trim()).filter(Boolean),
    [urlParams],
  )
  const returnTo = urlParams.get('returnTo') ?? ''
  const returnTermId = urlParams.get('termId') ?? ''
  const callbackReference = urlParams.get('reference') ?? urlParams.get('trxref') ?? ''
  const st = useSessionTerm(true)
  const [classId, setClassId] = useState('')
  const [sectionId, setSectionId] = useState('')
  const classesQ = useQuery({ queryKey: ['/academics/classes'], queryFn: () => listClasses(), staleTime: 60_000 })
  const sectionsQ = useQuery({ queryKey: ['/academics/class-sections'], queryFn: () => listSections(), staleTime: 60_000 })
  const sections = (sectionsQ.data ?? []).filter((s) => s.id && s.isActive !== false
    && (!st.sessionId || !s.academicSessionId || s.academicSessionId === st.sessionId))
  const classOptions = (classesQ.data ?? []).filter((c) => c.id && c.isActive !== false)
    .filter((c) => !st.sessionId || sections.some((s) => s.classId === c.id))
  const sectionOptions = sections.filter((s) => !classId || s.classId === classId)
  const children = useGetMyChildrenCrossBranch({ query: { enabled: !staffView, retry: false } })
  const [studentId, setStudentId] = useState(initialStudentId)
  const [studentName, setStudentName] = useState('')
  const bills = useGetStudentBills({ studentProfileId: studentId }, { query: { enabled: !!studentId } })
  const checkout = useInitializeCheckout()
  const [pay, setPay] = useState<Record<string, string>>({})
  const preselectedBills = useRef(false)
  const verifiedRef = useRef<string | null>(null)
  const [verificationState, setVerificationState] = useState<VerifiedTransactionResult | null>(null)
  const [invoicing, setInvoicing] = useState(false)
  const [manualOpen, setManualOpen] = useState(false)
  const [manualRef, setManualRef] = useState('')
  const [receipt, setReceipt] = useState<File | null>(null)
  const instructions = useQuery({ queryKey: ['finance', 'payment-instructions'], queryFn: getPaymentInstructions })
  const manual = useMutation({
    mutationFn: (form: FormData) => submitManualPayment(form),
    onSuccess: () => {
      setManualOpen(false)
      setManualRef('')
      setReceipt(null)
      setPay({})
      void refresh(getGetStudentBillsQueryKey({ studentProfileId: studentId }))
    },
  })

  const verifyMutation = useMutation({
    mutationFn: (reference: string) => verifyStudentTransaction(reference),
    onSuccess: async (tx) => {
      setVerificationState(tx)
      const targetStudent = tx.studentProfileId || studentId
      if (targetStudent) {
        if (!studentId) setStudentId(targetStudent)
        await refresh(getGetStudentBillsQueryKey({ studentProfileId: targetStudent }))
        if (returnTermId) {
          await qc.invalidateQueries({ queryKey: reportCardFeePolicyKeys.access(targetStudent, returnTermId) })
          await qc.invalidateQueries({ queryKey: ['report-card-render', targetStudent, returnTermId] })
        }
      }
      await qc.invalidateQueries({ queryKey: ['report-card', 'access'] })
      await qc.invalidateQueries({ queryKey: ['/parents/me/children/summary'] })
    },
  })

  useEffect(() => {
    if (callbackReference && verifiedRef.current !== callbackReference) {
      verifiedRef.current = callbackReference
      verifyMutation.mutate(callbackReference)
    }
  }, [callbackReference, verifyMutation])

  useEffect(() => {
    if (!studentName && studentId && children.data?.length) {
      const match = children.data.find((c) => c.studentProfileId === studentId)
      if (match) setStudentName(fullName(match))
    }
  }, [studentId, studentName, children.data])

  const rows = bills.data ?? []
  useEffect(() => {
    if (preselectedBills.current || !targetBillIds.length || !rows.length) return
    const next: Record<string, string> = {}
    for (const b of rows) {
      if (b.id && targetBillIds.includes(b.id) && (b.balanceDue ?? 0) > 0) {
        next[b.id] = String(b.balanceDue ?? 0)
      }
    }
    if (Object.keys(next).length > 0) {
      preselectedBills.current = true
      setPay(next)
    }
  }, [rows, targetBillIds])

  const outstanding = rows.filter((b) => (b.balanceDue ?? 0) > 0)
  const totals = useMemo(() => ({ billed: rows.reduce((s, b) => s + (b.totalAmount ?? 0), 0), paid: rows.reduce((s, b) => s + (b.amountPaid ?? 0), 0), due: rows.reduce((s, b) => s + (b.balanceDue ?? 0), 0) }), [rows])
  const selected = Object.entries(pay).filter(([, v]) => Number(v) > 0)
  const invalid = (b: StudentBillResponse) => { const v = Number(pay[b.id!] ?? 0); return v > (b.balanceDue ?? 0) || v < 0 }
  const canPay = has('PAYMENT_VIEW') && selected.length > 0 && !outstanding.some((b) => b.id && b.id in pay && invalid(b))

  const toggle = (b: StudentBillResponse, on: boolean) => setPay((p) => { const n = { ...p }; if (on) n[b.id!] = String(b.balanceDue ?? 0); else delete n[b.id!]; return n })
  const goPay = async () => {
    let url: string | undefined
    const ok = await run(async () => {
      const r = await checkout.mutateAsync({
        data: {
          parentEmail: user?.email,
          selectedPayments: selected.map(([id, v]) => ({ studentProfileId: studentId, studentBillId: id, amountToPay: Number(v) })),
          ...(returnTo ? { returnTo } : {}),
          ...(returnTermId ? { termId: returnTermId } : {}),
        },
      })
      url = r.checkoutUrl
    })
    if (ok && url) window.location.assign(url)
  }

  const goManual = async () => {
    const first = selected[0]
    if (!first || !receipt) return
    const form = new FormData()
    form.append('studentProfileId', studentId)
    form.append('studentBillId', first[0])
    form.append('amount', first[1])
    form.append('paymentReference', manualRef)
    form.append('receipt', receipt)
    await run(() => manual.mutateAsync(form), 'Manual payment submitted for verification.')
  }

  const clearSelection = () => { setStudentId(''); setStudentName(''); setPay({}) }
  const chooseSession = (id: string) => { st.setSessionId(id); setClassId(''); setSectionId(''); clearSelection() }
  const chooseClass = (id: string) => { setClassId(id); setSectionId(''); clearSelection() }
  const chooseSection = (id: string) => { setSectionId(id); clearSelection() }

  const reportCardReturnHref = returnTo === 'report-cards' && (studentId || initialStudentId)
    ? `/${slug}/report-cards?studentId=${encodeURIComponent(studentId || initialStudentId)}${returnTermId ? `&termId=${encodeURIComponent(returnTermId)}` : ''}`
    : null

  return (
    <>
      <PageHeader title="Bills" description={isParentPortal ? 'Bills for the children linked to your account.' : 'What each student owes, and what has been paid.'} actions={!isParentPortal && has('FEE_CREATE') ? <Button variant="secondary" onClick={() => setInvoicing(true)}><FilePlus2 className="h-4 w-4" aria-hidden />Generate bills</Button> : reportCardReturnHref ? <Button variant="secondary" asChild><Link to={reportCardReturnHref as never}><ArrowLeft className="h-4 w-4" aria-hidden />Back to report card</Link></Button> : undefined} />
      {(callbackReference || verificationState) && (
        <Card className="mb-5 flex flex-wrap items-center justify-between gap-3 p-4 text-sm">
          {verifyMutation.isPending ? (
            <div className="flex items-center gap-2 text-ink-2">
              <Clock3 className="h-4 w-4 text-warn" aria-hidden />
              <span>Verifying payment {callbackReference} against the payment gateway…</span>
            </div>
          ) : verificationState?.status === 'SUCCESSFUL' || verificationState?.status === 'MANUALLY_VERIFIED' ? (
            <>
              <div className="flex items-center gap-2 text-ok">
                <CheckCircle2 className="h-4 w-4 shrink-0" aria-hidden />
                <span>Payment {verificationState.paymentReference} confirmed and applied to this student&apos;s bills.</span>
              </div>
              {reportCardReturnHref && (
                <Button size="sm" asChild>
                  <Link to={reportCardReturnHref as never}>View report card</Link>
                </Button>
              )}
            </>
          ) : verificationState?.status === 'FAILED' ? (
            <div className="flex items-center gap-2 text-danger">
              <XCircle className="h-4 w-4 shrink-0" aria-hidden />
              <span>Payment {verificationState.paymentReference} was not completed. Outstanding balances remain unchanged.</span>
            </div>
          ) : (
            <>
              <div className="flex items-center gap-2 text-ink-2">
                <Clock3 className="h-4 w-4 text-warn" aria-hidden />
                <span>Payment {callbackReference} is still pending verification. Bills and report-card access update automatically once settlement completes.</span>
              </div>
              <Button size="sm" variant="secondary" onClick={() => verifyMutation.mutate(callbackReference)}>Check again</Button>
            </>
          )}
        </Card>
      )}
      {isParentPortal && instructions.data?.manualPaymentEnabled && (
        <Card className="mb-5 space-y-1 p-4 text-sm">
          <p className="font-semibold text-ink">Pay by bank transfer</p>
          {instructions.data.bankDetails ? (
            <pre className="whitespace-pre-wrap font-sans text-ink-2">{instructions.data.bankDetails}</pre>
          ) : (
            <p className="text-ink-2">{instructions.data.bankName} · {instructions.data.accountName} · {instructions.data.accountNumber}</p>
          )}
          {instructions.data.paymentInstructions && <p className="text-ink-2">{instructions.data.paymentInstructions}</p>}
          <p className="text-xs text-ink-3">After transferring, upload your receipt below. The school will confirm it.</p>
        </Card>
      )}
      {staffView && (
        <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <Field id="bills-session" label="Session">
            {(a) => <Select {...a} value={st.sessionId} onChange={(e) => chooseSession(e.target.value)}>
              {st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
            </Select>}
          </Field>
          <Field id="bills-term" label="Term">
            {(a) => <Select {...a} value={st.termId} onChange={(e) => { st.setTermId(e.target.value); clearSelection() }}>
              {st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
            </Select>}
          </Field>
          <Field id="bills-class" label="Class">
            {(a) => <Select {...a} value={classId} onChange={(e) => chooseClass(e.target.value)}>
              <option value="">All classes</option>
              {classOptions.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </Select>}
          </Field>
          <Field id="bills-section" label="Class section">
            {(a) => <Select {...a} value={sectionId} onChange={(e) => chooseSection(e.target.value)}>
              <option value="">All sections</option>
              {sectionOptions.map((s) => <option key={s.id} value={s.id}>{s.name}{s.className ? ` · ${s.className}` : ''}</option>)}
            </Select>}
          </Field>
        </div>
      )}
      <div className="mb-5 max-w-sm">
        <Field id="bills-student" label={isParentPortal ? 'Child' : 'Student'}>
          {(a) => staffView
            ? <StudentPicker key={`${classId}:${sectionId}`} id={a.id} value={studentId} classId={classId || undefined} classSectionId={sectionId || undefined} onChange={(id, label) => { setStudentId(id); setStudentName(label); setPay({}) }} />
            : <Select {...a} value={studentId} onChange={(e) => { setStudentId(e.target.value); setStudentName(fullName(children.data?.find((c) => c.studentProfileId === e.target.value))); setPay({}) }} placeholder={children.isPending ? 'Loading…' : 'Choose a child'}>{(children.data ?? []).map((c) => <option key={c.studentProfileId} value={c.studentProfileId}>{fullName(c)}{c.branchName ? ` · ${c.branchName}` : ''}</option>)}</Select>}
        </Field>
      </div>
      {!studentId ? <EmptyState title={isParentPortal ? 'Choose a child' : 'Choose a student'} description="Their bills will show here." />
        : bills.isError ? <ErrorState error={bills.error} onRetry={() => bills.refetch()} />
        : bills.isPending ? <Skeleton className="h-40 w-full" />
        : rows.length === 0 ? <EmptyState title="No bills yet" description={`${studentName || 'This student'} has not been billed. Bills appear after they are generated for a term.`} />
        : <>
            <div className="mb-4 grid gap-3 sm:grid-cols-3">
              {[['Billed', totals.billed], ['Paid', totals.paid], ['Balance due', totals.due]].map(([l, v]) => <Card key={l as string} className="p-4"><p className="text-xs text-ink-3">{l}</p><p className="mt-1 text-xl font-semibold tabular-nums text-ink">{money(v as number)}</p></Card>)}
            </div>
            <Card className="divide-y divide-line">
              {rows.map((b) => {
                const s = STATUS[b.status ?? ''] ?? { label: b.status ?? '', tone: 'neutral' as const }
                const due = (b.balanceDue ?? 0) > 0, checked = !!b.id && b.id in pay
                return (
                  <div key={b.id} className="flex flex-wrap items-center gap-3 p-4">
                    {has('PAYMENT_VIEW') && <input type="checkbox" aria-label={`Pay ${b.feeName}`} disabled={!due} checked={checked} onChange={(e) => toggle(b, e.target.checked)} className="h-4 w-4 accent-[var(--brand)]" />}
                    <div className="min-w-40 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="font-medium text-ink">{b.feeName}</p>
                        {b.feeCategory && <Badge tone={b.feeCategory === 'OTHER_FEES' ? 'neutral' : 'brand'}>{formatFeeCategory(b.feeCategory)}</Badge>}
                      </div>
                      <p className="text-xs text-ink-3">Billed {money(b.totalAmount)} · Paid {money(b.amountPaid)}</p>
                    </div>
                    <Badge tone={s.tone}>{s.label}</Badge>
                    <p className="w-28 text-right text-sm font-medium tabular-nums">{money(b.balanceDue)}</p>
                    {checked && <div className="w-36"><Input aria-label={`Amount to pay for ${b.feeName}`} aria-invalid={invalid(b)} type="number" min="0" step="0.01" value={pay[b.id!]} onChange={(e) => setPay((p) => ({ ...p, [b.id!]: e.target.value }))} /></div>}
                  </div>
                )
              })}
            </Card>
            {has('PAYMENT_VIEW') && outstanding.length > 0 && (
              <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
                <p className="text-sm text-ink-2">{selected.length ? `Paying ${money(selected.reduce((s, [, v]) => s + Number(v), 0))}` : 'Tick the bills you want to pay.'}</p>
                <div className="flex gap-2">
                  {isParentPortal && instructions.data?.manualPaymentEnabled && (
                    <Button variant="secondary" onClick={() => setManualOpen(true)} disabled={!canPay}>Pay by transfer</Button>
                  )}
                  <Button onClick={goPay} disabled={!canPay} loading={checkout.isPending}>Pay online</Button>
                </div>
              </div>
            )}
          </>}
      <Modal open={manualOpen} onOpenChange={setManualOpen} size="sm" title="Upload transfer receipt"
        description="Send the proof of your bank transfer. An accountant will confirm it and update the bill."
        footer={<><Button variant="secondary" onClick={() => setManualOpen(false)}>Cancel</Button><Button onClick={() => void goManual()} disabled={!receipt || !canPay} loading={manual.isPending}>Submit receipt</Button></>}>
        <div className="space-y-4">
          <Field id="manual-ref" label="Transfer reference" hint="Bank reference or teller number.">
            {(a) => <Input {...a} value={manualRef} onChange={(e) => setManualRef(e.target.value)} placeholder="e.g. TRF-2026-001" />}
          </Field>
          <Field id="manual-receipt" label="Receipt" hint="PDF or image, up to 5 MB.">
            {(a) => <Input {...a} id={a.id} type="file" accept=".pdf,.png,.jpg,.jpeg,.webp" onChange={(e) => setReceipt(e.target.files?.[0] ?? null)} />}
          </Field>
          {selected.length > 1 && <p className="text-xs text-ink-3">Only the first selected bill is submitted for manual payment.</p>}
        </div>
      </Modal>
      <MassInvoiceDialog open={invoicing} onOpenChange={(o) => { setInvoicing(o); if (!o && studentId) void refresh(getGetStudentBillsQueryKey({ studentProfileId: studentId })) }} />
    </>
  )
}
