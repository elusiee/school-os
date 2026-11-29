import { useEffect, useMemo, useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus, Printer, Search } from 'lucide-react'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { StudentPicker } from '@/features/shared/student-picker'
import { useBrand, useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useDebounced } from '@/hooks/use-debounced'
import { getSearchTransactionsQueryKey, useGenerateReceipt, useGenerateReceiptDocument, useVerifyManualPayment } from '@/lib/api/generated/endpoints/finance-controller/finance-controller'
import { useRecord, useRefund, useReverse } from '@/lib/api/generated/endpoints/finance-operations-controller/finance-operations-controller'
import { api } from '@/lib/api/client'
import type { PaymentRecordRequestPaymentMethod, PagedModelTransactionResponse, TransactionResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Badge, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const PAGE_SIZE = 20
const METHODS = [['CASH', 'Cash'], ['BANK_TRANSFER', 'Bank transfer'], ['CARD', 'Card'], ['USSD', 'USSD'], ['ONLINE', 'Online']] as const
const methodLabel = (m?: string) => METHODS.find(([v]) => v === m)?.[1] ?? m ?? ''
const STATUS: Record<string, { label: string; tone: 'ok' | 'warn' | 'danger' | 'neutral' }> = {
  SUCCESSFUL: { label: 'Paid', tone: 'ok' }, MANUALLY_VERIFIED: { label: 'Verified by staff', tone: 'ok' }, PENDING: { label: 'Waiting', tone: 'warn' }, FAILED: { label: 'Failed', tone: 'danger' },
}

const recordSchema = z.object({
  amount: z.coerce.number({ error: 'Enter an amount' }).min(0.01, 'The amount must be at least 0.01'),
  paymentMethod: z.enum(['CASH', 'BANK_TRANSFER', 'CARD', 'USSD', 'ONLINE']), paymentReference: z.string().trim().optional(), note: z.string().trim().optional(),
})
type RecordValues = z.infer<typeof recordSchema>

function RecordDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const record = useRecord(), run = useRun(), refresh = useRefresh()
  const [studentId, setStudentId] = useState('')
  const [touched, setTouched] = useState(false)
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<RecordValues>({ resolver: zodResolver(recordSchema) as never, defaultValues: { amount: '' as unknown as number, paymentMethod: 'CASH', paymentReference: '', note: '' } })
  useEffect(() => { if (open) { reset(); setStudentId(''); setTouched(false) } }, [open, reset])
  const submit = handleSubmit(async (v) => {
    setTouched(true)
    if (!studentId) return
    const ok = await run(async () => { await record.mutateAsync({ data: { studentProfileId: studentId, amount: v.amount, paymentMethod: v.paymentMethod as PaymentRecordRequestPaymentMethod, paymentReference: v.paymentReference || undefined, note: v.note || undefined } }); await refresh(getSearchTransactionsQueryKey()) }, 'Payment recorded.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title="Record a payment" description="For money received at the school, such as cash or a bank transfer."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="pay-form" type="submit" loading={isSubmitting}>Record payment</Button></>}>
      <form id="pay-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="rp-student" label="Student" required error={touched && !studentId ? 'Choose a student' : undefined}>{(a) => <StudentPicker id={a.id} invalid={a['aria-invalid']} value={studentId} onChange={(id) => setStudentId(id)} enabled={open} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="rp-amount" label="Amount" required error={errors.amount?.message}>{(a) => <Input {...a} type="number" step="0.01" min="0" inputMode="decimal" {...register('amount')} />}</Field>
          <Field id="rp-method" label="Paid by" required>{(a) => <Select {...a} {...register('paymentMethod')}>{METHODS.filter(([v]) => v !== 'ONLINE').map(([v, l]) => <option key={v} value={v}>{l}</option>)}</Select>}</Field>
        </div>
        <Field id="rp-ref" label="Reference" hint="Teller number or transfer reference, if there is one.">{(a) => <Input {...a} {...register('paymentReference')} />}</Field>
        <Field id="rp-note" label="Note">{(a) => <Input {...a} {...register('note')} />}</Field>
      </form>
    </Modal>
  )
}

function AdjustDialog({ tx, kind, onClose }: { tx: TransactionResponse | null; kind: 'reverse' | 'refund' | null; onClose: () => void }) {
  const reverse = useReverse(), refund = useRefund(), run = useRun(), refresh = useRefresh(), { money } = useLocale()
  const [amount, setAmount] = useState(''), [reason, setReason] = useState(''), [touched, setTouched] = useState(false), [busy, setBusy] = useState(false)
  useEffect(() => { if (tx) { setAmount(String(tx.amount ?? '')); setReason(''); setTouched(false) } }, [tx])
  const n = Number(amount), badAmount = !(n > 0) || n > (tx?.amount ?? 0), badReason = !reason.trim()
  const go = async () => {
    setTouched(true)
    if (!tx?.id || badAmount || badReason) return
    setBusy(true)
    const ok = await run(async () => { await (kind === 'reverse' ? reverse : refund).mutateAsync({ id: tx.id!, data: { amount: n, reason: reason.trim() } }); await refresh(getSearchTransactionsQueryKey()) }, kind === 'reverse' ? 'Payment reversed.' : 'Refund recorded.')
    setBusy(false)
    if (ok) onClose()
  }
  const title = kind === 'reverse' ? 'Reverse this payment' : 'Refund this payment'
  return (
    <Modal open={!!tx && !!kind} onOpenChange={(o) => !o && onClose()} size="sm" title={title} description={kind === 'reverse' ? 'Use this when a payment was recorded by mistake.' : 'Use this to give money back to the payer.'}
      footer={<><Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button><Button variant="danger" onClick={go} loading={busy}>{kind === 'reverse' ? 'Reverse payment' : 'Refund'}</Button></>}>
      <div className="space-y-4">
        <Field id="adj-amount" label="Amount" required hint={`The payment was ${money(tx?.amount)}.`} error={touched && badAmount ? `Enter an amount up to ${money(tx?.amount)}` : undefined}>{(a) => <Input {...a} type="number" step="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} />}</Field>
        <Field id="adj-reason" label="Reason" required hint="This is kept in the audit history." error={touched && badReason ? 'Say why' : undefined}>{(a) => <Input {...a} value={reason} onChange={(e) => setReason(e.target.value)} />}</Field>
      </div>
    </Modal>
  )
}

function VerifyDialog({ tx, onClose }: { tx: TransactionResponse | null; onClose: () => void }) {
  const verify = useVerifyManualPayment(), run = useRun(), refresh = useRefresh()
  const [note, setNote] = useState(''), [touched, setTouched] = useState(false), [busy, setBusy] = useState(false)
  useEffect(() => { if (tx) { setNote(''); setTouched(false) } }, [tx])
  const go = async () => {
    setTouched(true)
    if (!tx?.id || !note.trim()) return
    setBusy(true)
    const ok = await run(async () => { await verify.mutateAsync({ transactionId: tx.id!, data: { note: note.trim() } }); await refresh(getSearchTransactionsQueryKey()) }, 'Payment marked as verified.')
    setBusy(false)
    if (ok) onClose()
  }
  return (
    <Modal open={!!tx} onOpenChange={(o) => !o && onClose()} size="sm" title="Verify this payment" description="Use this when you have confirmed the money arrived, for example from a bank statement."
      footer={<><Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button><Button onClick={go} loading={busy}>Mark as verified</Button></>}>
      <Field id="vf-note" label="How did you confirm it?" required error={touched && !note.trim() ? 'Add a short note' : undefined}>{(a) => <Input {...a} value={note} onChange={(e) => setNote(e.target.value)} />}</Field>
    </Modal>
  )
}

function RejectDialog({ tx, onClose }: { tx: TransactionResponse | null; onClose: () => void }) {
  const run = useRun(), refresh = useRefresh()
  const [note, setNote] = useState(''), [touched, setTouched] = useState(false), [busy, setBusy] = useState(false)
  useEffect(() => { if (tx) { setNote(''); setTouched(false) } }, [tx])
  const go = async () => {
    setTouched(true)
    if (!tx?.id || !note.trim()) return
    setBusy(true)
    const ok = await run(async () => {
      await api.post(`/finance/transactions/${tx.id}/reject-manual`, { note: note.trim() })
      await refresh(getSearchTransactionsQueryKey())
    }, 'Payment rejected.')
    setBusy(false)
    if (ok) onClose()
  }
  return (
    <Modal open={!!tx} onOpenChange={(o) => !o && onClose()} size="sm" title="Reject this payment"
      description="The payment stays recorded but will not count towards the bill."
      footer={<><Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button><Button variant="danger" onClick={() => void go()} loading={busy}>Reject payment</Button></>}>
      <Field id="reject-note" label="Reason" required error={touched && !note.trim() ? 'Say why this payment was rejected' : undefined}>
        {(a) => <Input {...a} value={note} onChange={(e) => setNote(e.target.value)} placeholder="e.g. Receipt does not match the bank statement" />}
      </Field>
    </Modal>
  )
}

function ReceiptDialog({ tx, onClose }: { tx: TransactionResponse | null; onClose: () => void }) {
  const { has } = usePermissions()
  const { brand } = useBrand()
  const { money, dateTime } = useLocale()
  const run = useRun()
  const receipt = useGenerateReceipt(tx?.id ?? '', { query: { enabled: !!tx?.id, retry: false } })
  const save = useGenerateReceiptDocument()
  const r = receipt.data
  const print = async () => {
    // The print endpoint checks RECEIPT_PRINT on the server. Only open the browser's print dialog once it agrees.
    const ok = await run(async () => { await api.get(`/finance/transactions/${tx!.id}/receipt/print`) })
    if (ok) window.print()
  }
  return (
    <Modal open={!!tx} onOpenChange={(o) => !o && onClose()} title="Receipt"
      footer={<>{has('RECEIPT_GENERATE') && <Button variant="secondary" loading={save.isPending} onClick={() => run(async () => { await save.mutateAsync({ transactionId: tx!.id! }); await receipt.refetch() }, 'Receipt saved.')}>Save receipt</Button>}{has('RECEIPT_PRINT') && <Button variant="secondary" onClick={print}><Printer className="h-4 w-4" aria-hidden />Print</Button>}<Button onClick={onClose}>Done</Button></>}>
      {receipt.isError ? <ErrorState error={receipt.error} onRetry={() => receipt.refetch()} /> : receipt.isPending ? <Skeleton className="h-48 w-full" /> : (
        <div id="receipt-print" className="rounded-lg border border-line p-5">
          <p className="text-lg font-semibold text-ink">{brand.school.name || 'Receipt'}</p>
          <p className="text-xs text-ink-3">Receipt for payment {r?.paymentReference}</p>
          <dl className="mt-4 grid grid-cols-2 gap-y-2 text-sm">
            {r?.studentName && <><dt className="text-ink-3">Student</dt><dd className="text-right text-ink">{r.studentName}</dd></>}
            <dt className="text-ink-3">Paid by</dt><dd className="text-right text-ink">{methodLabel(r?.paymentMethod)}</dd>
            <dt className="text-ink-3">Date</dt><dd className="text-right text-ink">{dateTime(r?.issuedAt)}</dd>
            <dt className="text-ink-3">Status</dt><dd className="text-right text-ink">{STATUS[r?.status ?? '']?.label ?? r?.status}</dd>
          </dl>
          <div className="mt-4 divide-y divide-line border-t border-line">
            {(r?.items ?? []).map((i, k) => <div key={k} className="flex justify-between py-2 text-sm"><span className="text-ink-2">{i.feeName}</span><span className="tabular-nums text-ink">{money(i.amountAllocated)}</span></div>)}
            <div className="flex justify-between pt-3 text-sm font-semibold"><span>Total</span><span className="tabular-nums">{money(r?.amount)}</span></div>
          </div>
        </div>
      )}
    </Modal>
  )
}

export function PaymentsPage() {
  const { has } = usePermissions()
  const run = useRun()
  const { money, dateTime } = useLocale()
  const [ref, setRef] = useState(''), [page, setPage] = useState(0)
  const [studentId, setStudentId] = useState('')
  const [status, setStatus] = useState('')
  const [sortBy, setSortBy] = useState('createdAt')
  const [direction, setDirection] = useState('desc')
  const reference = useDebounced(ref)
  useEffect(() => setPage(0), [reference, studentId, status, sortBy, direction])
  const list = useQuery({
    queryKey: ['/finance/transactions', {
      reference: reference.trim() || undefined,
      studentProfileId: studentId || undefined,
      status: status || undefined,
      page, size: PAGE_SIZE, sortBy, direction,
    }] as const,
    queryFn: () => api.get<PagedModelTransactionResponse>('/finance/transactions', {
      params: {
        reference: reference.trim() || undefined,
        studentProfileId: studentId || undefined,
        status: status || undefined,
        page, size: PAGE_SIZE, sortBy, direction,
      },
    }).then((r) => r.data),
    placeholderData: keepPreviousData,
  })
  const rows = list.data?.content ?? []
  const [recording, setRecording] = useState(false)
  const [receipt, setReceipt] = useState<TransactionResponse | null>(null)
  const [verify, setVerify] = useState<TransactionResponse | null>(null)
  const [reject, setReject] = useState<TransactionResponse | null>(null)
  const [adjust, setAdjust] = useState<{ tx: TransactionResponse; kind: 'reverse' | 'refund' } | null>(null)
  const canPick = has('STUDENT_VIEW')
  const viewProof = (t: TransactionResponse) => void run(async () => {
    const res = await api.get(`/finance/manual-payments/${t.id}/receipt`, { responseType: 'blob' })
    const ext = (t.receiptUrl ?? '').split('.').pop()?.toLowerCase() ?? 'pdf'
    const type = ext === 'png' ? 'image/png'
      : ext === 'jpg' || ext === 'jpeg' ? 'image/jpeg'
        : ext === 'webp' ? 'image/webp' : 'application/pdf'
    const blob = new Blob([res.data as Blob], { type })
    const url = URL.createObjectURL(blob)
    window.open(url, '_blank', 'noopener,noreferrer')
  })

  const columns: Column<TransactionResponse>[] = useMemo(() => [
    { header: 'Reference', primary: true, cell: (t) => <div><p className="font-mono text-xs font-medium text-ink">{t.paymentReference}</p><p className="text-xs text-ink-3">{dateTime(t.createdAt)}</p></div> },
    { header: 'Amount', cell: (t) => <span className="font-medium tabular-nums">{money(t.amount)}</span> },
    { header: 'Paid by', cell: (t) => methodLabel(t.paymentMethod) },
    { header: 'Status', cell: (t) => { const s = STATUS[t.status ?? ''] ?? { label: t.status ?? '', tone: 'neutral' as const }; return <Badge tone={s.tone}>{s.label}</Badge> } },
    { header: '', className: 'w-10 text-right', cell: (t) => <RowMenu label={t.paymentReference ?? 'payment'} actions={[
      { label: 'View receipt', hidden: !has('RECEIPT_VIEW'), onSelect: () => setReceipt(t) },
      { label: 'View uploaded proof', hidden: !t.receiptUrl, onSelect: () => viewProof(t) },
      { label: 'Verify payment', hidden: !has('PAYMENT_UPDATE') || t.status !== 'PENDING', onSelect: () => setVerify(t) },
      { label: 'Reject payment', hidden: !has('PAYMENT_UPDATE') || t.status !== 'PENDING', onSelect: () => setReject(t) },
      { label: 'Reverse payment', danger: true, separatorBefore: true, hidden: !has('PAYMENT_REVERSE') || !['SUCCESSFUL', 'MANUALLY_VERIFIED'].includes(t.status ?? ''), onSelect: () => setAdjust({ tx: t, kind: 'reverse' }) },
      { label: 'Refund', danger: true, hidden: !has('PAYMENT_REFUND') || !['SUCCESSFUL', 'MANUALLY_VERIFIED'].includes(t.status ?? ''), onSelect: () => setAdjust({ tx: t, kind: 'refund' }) },
    ]} /> },
  ], [has, money, dateTime])

  return (
    <>
      <PageHeader title="Payments & receipts" description="Every payment, with its receipt." actions={has('PAYMENT_RECORD') ? <Button onClick={() => setRecording(true)}><Plus className="h-4 w-4" aria-hidden />Record payment</Button> : undefined} />
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <div className="relative min-w-56 flex-1"><Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-ink-3" aria-hidden /><Input aria-label="Search by reference" placeholder="Search by payment reference" className="pl-9" value={ref} onChange={(e) => setRef(e.target.value)} /></div>
        {canPick && <div className="w-64"><StudentPicker value={studentId} onChange={(id) => setStudentId(id)} /></div>}
        <div className="w-44">
          <Select aria-label="Filter by status" value={status} onChange={(e) => setStatus(e.target.value)}>
            <option value="">All statuses</option>
            {Object.entries(STATUS).map(([code, s]) => <option key={code} value={code}>{s.label}</option>)}
          </Select>
        </div>
        <div className="w-44">
          <Select
            aria-label="Sort payments"
            value={`${sortBy}:${direction}`}
            onChange={(e) => {
              const [by, dir] = e.target.value.split(':')
              setSortBy(by)
              setDirection(dir)
            }}
          >
            <option value="createdAt:desc">Newest first</option>
            <option value="createdAt:asc">Oldest first</option>
            <option value="amount:desc">Highest amount</option>
            <option value="amount:asc">Lowest amount</option>
            <option value="status:asc">Status A–Z</option>
          </Select>
        </div>
      </div>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title={reference || studentId ? 'No payments match' : 'No payments yet'} description={reference || studentId ? 'Try a different reference or student.' : 'Payments appear here as they are made or recorded.'} />
        : <>
            <div className={list.isPlaceholderData ? 'opacity-60 transition-opacity' : ''}><DataTable columns={columns} rows={rows} rowKey={(t) => t.id ?? ''} loading={list.isPending} /></div>
            <Pagination page={page} meta={list.data?.page} size={PAGE_SIZE} onPage={setPage} />
          </>}
      <RecordDialog open={recording} onOpenChange={setRecording} />
      <ReceiptDialog tx={receipt} onClose={() => setReceipt(null)} />
      <VerifyDialog tx={verify} onClose={() => setVerify(null)} />
      <RejectDialog tx={reject} onClose={() => setReject(null)} />
      <AdjustDialog tx={adjust?.tx ?? null} kind={adjust?.kind ?? null} onClose={() => setAdjust(null)} />
    </>
  )
}
