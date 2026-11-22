import { useState } from 'react'
import { Link, useParams } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, RotateCcw, Send } from 'lucide-react'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useRefresh, useRun } from '@/features/shared/actions'
import { getGetSupportTicketQueryKey, getListSupportTicketQueryKey, useGetSupportTicket, useReopen, useReply } from '@/lib/api/generated/endpoints/support-ticket-controller/support-ticket-controller'
import type { TicketDetailResponse } from '@/lib/api/generated/model'
import { Badge, Card, Skeleton, Textarea } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { ErrorState } from '@/components/ui/states'
import { AttachmentList, FilePicker, useAttachFiles } from './attachments'
import { attachmentsOf, canReopenTicket, canReplyTo, categoryLabel, describeHistory, newMessageId, priorityInfo, statusInfo, visibleMessages } from './support-model'

const REPLY_MAX = 10000
const REOPEN_MAX = 1000

function Fact({ label, children }: { label: string; children: React.ReactNode }) {
  return <div><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</dt><dd className="mt-0.5 text-sm text-ink">{children}</dd></div>
}

function ReplyBox({ ticket }: { ticket: TicketDetailResponse }) {
  const reply = useReply(), run = useRun(), refresh = useRefresh(), attach = useAttachFiles(), qc = useQueryClient()
  const [text, setText] = useState(''), [files, setFiles] = useState<File[]>([]), [busy, setBusy] = useState(false)
  const id = ticket.id!
  const tooLong = text.length > REPLY_MAX
  const send = async () => {
    const message = text.trim()
    if (!message || tooLong) return
    setBusy(true)
    try {
      const before = qc.getQueryData<TicketDetailResponse>(getGetSupportTicketQueryKey(id)) ?? ticket
      const got: { after?: TicketDetailResponse } = {}
      const ok = await run(async () => { got.after = await reply.mutateAsync({ ticketId: id, data: { message } }) }, 'Reply sent.')
      if (!ok) return
      const pending = files
      setText(''); setFiles([])
      // Attach to the new message when it can be told apart for certain; otherwise to the ticket.
      if (pending.length) await attach(id, pending, newMessageId(before, got.after))
      await refresh(getGetSupportTicketQueryKey(id), getListSupportTicketQueryKey())
    } finally { setBusy(false) }
  }
  return (
    <Card className="space-y-3 p-4">
      <label htmlFor="ticket-reply" className="text-sm font-medium text-ink">Reply</label>
      <Textarea id="ticket-reply" rows={4} value={text} maxLength={REPLY_MAX + 1} onChange={(e) => setText(e.target.value)} aria-invalid={tooLong || undefined} />
      {tooLong && <p role="alert" className="text-sm text-danger">Use {REPLY_MAX.toLocaleString()} characters or fewer.</p>}
      <FilePicker files={files} onChange={setFiles} disabled={busy} />
      <Button onClick={send} loading={busy} disabled={!text.trim() || tooLong}><Send className="h-4 w-4" aria-hidden />Send reply</Button>
    </Card>
  )
}

function ReopenBox({ ticket }: { ticket: TicketDetailResponse }) {
  const reopen = useReopen(), run = useRun(), refresh = useRefresh()
  const [open, setOpen] = useState(false), [reason, setReason] = useState(''), [busy, setBusy] = useState(false)
  const trimmed = reason.trim()
  const tooLong = reason.length > REOPEN_MAX
  const submit = async () => {
    setBusy(true)
    const ok = await run(async () => { await reopen.mutateAsync({ ticketId: ticket.id!, data: { reason: trimmed } }); await refresh(getGetSupportTicketQueryKey(ticket.id!), getListSupportTicketQueryKey()) }, 'Ticket reopened.')
    setBusy(false)
    if (ok) setOpen(false)
  }
  return (
    <Card className="flex flex-wrap items-center justify-between gap-3 p-4">
      <p className="text-sm text-ink-2">{ticket.status === 'CLOSED' ? 'This ticket is closed.' : 'This ticket is marked as resolved.'} Still need help? Reopen it and say why.</p>
      <Button variant="secondary" onClick={() => { setReason(''); setOpen(true) }}><RotateCcw className="h-4 w-4" aria-hidden />Reopen ticket</Button>
      <Modal open={open} onOpenChange={(o) => !busy && setOpen(o)} size="sm" title="Reopen this ticket?" description="Support will see your reason and pick the ticket up again."
        footer={<><Button variant="secondary" onClick={() => setOpen(false)} disabled={busy}>Cancel</Button><Button onClick={submit} loading={busy} disabled={!trimmed || tooLong}>Confirm reopen</Button></>}>
        <label htmlFor="reopen-reason" className="text-sm font-medium text-ink">Why are you reopening it?</label>
        <Textarea id="reopen-reason" rows={3} className="mt-1" value={reason} onChange={(e) => setReason(e.target.value)} />
        {tooLong && <p role="alert" className="mt-1 text-sm text-danger">Use {REOPEN_MAX.toLocaleString()} characters or fewer.</p>}
      </Modal>
    </Card>
  )
}

export function TicketDetailPage() {
  const { ticketId } = useParams({ strict: false }) as { ticketId: string }
  const slug = useAuth((s) => s.tenantSlug)
  const { has } = usePermissions()
  const { dateTime } = useLocale()
  const q = useGetSupportTicket(ticketId, { query: { retry: false } })
  const t = q.data
  const back = <Link to={`/${slug}/support` as never} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-ink"><ArrowLeft className="h-4 w-4" aria-hidden />All tickets</Link>
  if (q.isError) return <>{back}<ErrorState error={q.error} onRetry={() => q.refetch()} /></>
  if (q.isPending || !t) return <>{back}<Skeleton className="h-40 w-full" /></>
  const s = statusInfo(t.status), p = priorityInfo(t.priority)
  const messages = visibleMessages(t)
  const history = [...(t.history ?? [])].sort((a, b) => (a.createdAt ?? '').localeCompare(b.createdAt ?? ''))
  const ticketFiles = attachmentsOf(t, null)
  return (
    <>
      {back}
      <header className="mb-5">
        <p className="font-mono text-xs text-ink-3">{t.ticketNumber}</p>
        <h1 className="mt-0.5 text-2xl font-semibold tracking-tight text-ink">{t.subject}</h1>
        <div className="mt-2 flex flex-wrap items-center gap-2"><Badge tone={s.tone}>{s.label}</Badge><Badge tone={p.tone}>{p.label} priority</Badge><Badge>{categoryLabel(t.category)}</Badge></div>
      </header>
      <div className="grid gap-5 lg:grid-cols-3">
        <div className="space-y-5 lg:col-span-2">
          <Card className="p-4">
            <p className="text-xs text-ink-3">{t.createdBy?.name ?? 'You'} opened this on {dateTime(t.createdAt)}</p>
            <p className="mt-2 whitespace-pre-line text-sm text-ink">{t.description}</p>
            {ticketFiles.length > 0 && <AttachmentList ticketId={t.id!} items={ticketFiles} />}
          </Card>
          <section aria-label="Conversation" className="space-y-3">
            {messages.length === 0 && <p className="text-sm text-ink-3">No replies yet.</p>}
            {messages.map((m) => {
              const staff = m.senderType === 'PLATFORM_ADMIN'
              return (
                <Card key={m.id} className={staff ? 'border-brand/30 p-4' : 'p-4'}>
                  <p className="text-xs text-ink-3"><span className="font-medium text-ink">{staff ? 'School OS support' : (m.sender?.name ?? 'You')}</span> · {dateTime(m.createdAt)}</p>
                  <p className="mt-1.5 whitespace-pre-line text-sm text-ink">{m.message}</p>
                  <AttachmentList ticketId={t.id!} items={attachmentsOf(t, m.id ?? '')} />
                </Card>
              )
            })}
          </section>
          {canReplyTo(t.status) ? (has('SUPPORT_TICKET_REPLY') ? <ReplyBox ticket={t} /> : <p className="text-sm text-ink-3">You can read this ticket but not reply to it.</p>)
            : canReopenTicket(t.status) && (has('SUPPORT_TICKET_REOPEN') ? <ReopenBox ticket={t} /> : <p className="text-sm text-ink-3">{t.status === 'CLOSED' ? 'This ticket is closed.' : 'This ticket is resolved.'}</p>)}
        </div>
        <aside className="space-y-5">
          <Card className="p-4"><dl className="space-y-3">
            <Fact label="Opened by">{t.createdBy?.name ?? '-'}</Fact>
            <Fact label="Campus">{t.branch?.name ?? 'Whole school'}</Fact>
            <Fact label="Handled by">{t.assignedTo?.name ?? 'Not assigned yet'}</Fact>
            <Fact label="Last updated">{dateTime(t.updatedAt)}</Fact>
            {t.resolvedAt && <Fact label="Resolved">{dateTime(t.resolvedAt)}</Fact>}
            {t.closedAt && <Fact label="Closed">{dateTime(t.closedAt)}</Fact>}
          </dl></Card>
          {history.length > 0 && (
            <Card className="p-4">
              <h2 className="text-sm font-semibold text-ink">Activity</h2>
              <ol className="mt-2 space-y-2.5">
                {history.map((h) => (
                  <li key={h.id} className="text-sm text-ink-2">
                    <p>{describeHistory(h)}</p>
                    {h.note && <p className="text-xs text-ink-2">“{h.note}”</p>}
                    <p className="text-xs text-ink-3">{dateTime(h.createdAt)}</p>
                  </li>
                ))}
              </ol>
            </Card>
          )}
        </aside>
      </div>
    </>
  )
}
