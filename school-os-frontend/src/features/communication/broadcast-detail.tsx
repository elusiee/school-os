import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, ArrowLeft, CalendarClock, Download, Loader2, Paperclip, Pencil, RotateCcw, Send, Trash2 } from 'lucide-react'
import { useRun } from '@/features/shared/actions'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { downloadFile } from '@/lib/download'
import { normalizeError } from '@/lib/api/errors'
import { useDeleteDraft, useGetBroadcast, useGetDeliveries, useRetry, useSendDraft } from '@/lib/api/generated/endpoints/notification-controller/notification-controller'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { ErrorState } from '@/components/ui/states'
import { allowedActions, channelLabel, formatBytes, isLive, MAX_ATTEMPTS, statusMeta } from './broadcast-model'

const tones = { ok: 'ok', warn: 'warn', danger: 'danger', neutral: 'neutral', brand: 'brand' } as const

export function StatusChip({ status }: { status?: string }) {
  const m = statusMeta(status)
  return <Badge tone={tones[m.tone]}>{isLive(status) && <Loader2 className="mr-1 h-3 w-3 animate-spin" aria-hidden />}{m.label}</Badge>
}

export function BroadcastDetail({ id, onBack, onEdit, onGone }: { id: string; onBack: () => void; onEdit: (id: string) => void; onGone: () => void }) {
  const { has } = usePermissions()
  const { dateTime } = useLocale()
  const run = useRun(), qc = useQueryClient()
  const canManage = has('ANNOUNCEMENT_PUBLISH')
  // Follow a queued or sending announcement every 5 seconds. Stops on any final status. The tab being hidden pauses it too.
  const q = useGetBroadcast(id, { query: { refetchInterval: (query) => (isLive((query.state.data as { dispatchStatus?: string } | undefined)?.dispatchStatus) ? 5000 : false), retry: false } })
  const d = q.data
  const status = d?.dispatchStatus
  const deliveries = useGetDeliveries(id, { query: { enabled: !!d && status !== 'DRAFT', refetchInterval: isLive(status) ? 5000 : false, retry: false } })
  const send = useSendDraft(), retry = useRetry(), remove = useDeleteDraft()
  const [confirm, setConfirm] = useState<'send' | 'delete' | null>(null)
  const acts = allowedActions(status)

  const reload = () => qc.invalidateQueries({ predicate: (x) => typeof x.queryKey[0] === 'string' && (x.queryKey[0] as string).startsWith('/notifications/broadcasts') })
  // A 409 means it was no longer in the state the button assumed, for example someone else just sent it. Show where it stands now.
  const act = async (fn: () => Promise<unknown>, done: string) => {
    const ok = await run(async () => { try { await fn() } catch (e) { if (normalizeError(e).status === 409) await reload(); throw e } }, done)
    await reload()
    return ok
  }

  if (q.isError) {
    const err = normalizeError(q.error)
    return <><Bar onBack={onBack} /><ErrorState error={q.error} onRetry={err.status === 404 ? undefined : () => q.refetch()} /></>
  }
  if (q.isPending || !d) return <><Bar onBack={onBack} /><Skeleton className="h-64 w-full" /></>

  const total = d.totalDeliveries ?? 0, sent = d.sentDeliveries ?? 0, failed = d.failedDeliveries ?? 0, pending = d.pendingDeliveries ?? 0
  const rows = [...(deliveries.data ?? [])].sort((a, b) => Number(b.status === 'FAILED') - Number(a.status === 'FAILED') || (a.recipient ?? '').localeCompare(b.recipient ?? ''))

  return (
    <>
      <Bar onBack={onBack} />
      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_18rem]">
        <div className="space-y-5">
          <Card className="p-5">
            <div className="flex flex-wrap items-center gap-2"><h1 className="text-xl font-semibold text-ink">{d.title}</h1><StatusChip status={status} /><Badge>{channelLabel(d.channel)}</Badge></div>
            <p className="mt-3 whitespace-pre-line text-sm text-ink-2">{d.plainTextMessage ?? d.message}</p>
            {(d.attachments?.length ?? 0) > 0 && (
              <ul className="mt-4 divide-y divide-line border-t border-line">
                {d.attachments!.map((a) => <li key={a.id} className="flex items-center gap-3 py-2 text-sm"><Paperclip className="h-4 w-4 text-ink-3" aria-hidden /><span className="min-w-0 flex-1 truncate text-ink">{a.fileName}</span><span className="text-xs text-ink-3">{formatBytes(a.sizeBytes)}</span><Button variant="ghost" aria-label={`Download ${a.fileName}`} onClick={() => run(() => downloadFile(`/notifications/broadcasts/${id}/attachments/${a.id}`, a.fileName ?? 'attachment'))}><Download className="h-4 w-4" aria-hidden /></Button></li>)}
              </ul>
            )}
          </Card>

          {status === 'SCHEDULED' && d.scheduledFor && <p role="status" className="flex items-center gap-2 rounded-lg border border-line bg-surface-2 px-3 py-2 text-sm text-ink-2"><CalendarClock className="h-4 w-4" aria-hidden />Scheduled for {dateTime(d.scheduledFor)}. The server sends it then.</p>}
          {status === 'PENDING' && <p role="status" className="rounded-lg border border-line bg-surface-2 px-3 py-2 text-sm text-ink-2">Queued for sending.{d.nextAttemptAt ? ` Attempt ${Math.max(1, (d.attemptCount ?? 0) + (d.attemptCount ? 1 : 0))} of ${MAX_ATTEMPTS}, next try at ${dateTime(d.nextAttemptAt)}.` : ''}</p>}
          {status === 'PROCESSING' && <p role="status" className="rounded-lg border border-line bg-surface-2 px-3 py-2 text-sm text-ink-2">Sending now. This page updates by itself.</p>}
          {d.dispatchError && <p role="alert" className="flex items-start gap-2 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger"><AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden /><span>{d.dispatchError}</span></p>}
          {(d.attemptCount ?? 0) > 0 && !isLive(status) && status !== 'DRAFT' && <p className="text-xs text-ink-3">{d.attemptCount} of {MAX_ATTEMPTS} attempts used.</p>}

          {status !== 'DRAFT' && (
            <Card className="p-5">
              <h2 className="mb-3 font-medium text-ink">Delivery</h2>
              {deliveries.isError ? <p className="text-sm text-ink-3">The recipient list is not available right now.</p>
                : deliveries.isPending ? <Skeleton className="h-24 w-full" />
                : rows.length === 0 ? <p className="text-sm text-ink-3">{isLive(status) || status === 'SCHEDULED' ? 'Recipients appear once the server has worked out who it is for.' : 'No recipients were found for this audience.'}</p>
                : <ul className="divide-y divide-line">{rows.map((r) => (
                    <li key={r.id} className="flex flex-wrap items-center gap-x-3 gap-y-1 py-2 text-sm">
                      <span className="min-w-0 flex-1 truncate text-ink">{r.recipient}</span><Badge>{channelLabel(r.channel)}</Badge>
                      <Badge tone={r.status === 'SENT' ? 'ok' : r.status === 'FAILED' ? 'danger' : 'neutral'}>{r.status === 'SENT' ? 'Sent' : r.status === 'FAILED' ? 'Failed' : 'Waiting'}</Badge>
                      {r.lastError && <span className="basis-full text-xs text-danger">{r.lastError}</span>}
                    </li>))}</ul>}
            </Card>
          )}
        </div>

        <aside className="space-y-4 lg:sticky lg:top-4 lg:self-start">
          <Card className="space-y-3 p-5">
            {total > 0 && (
              <div>
                <div className="mb-1 flex justify-between text-sm"><span className="text-ink-2">Delivered</span><span className="tabular-nums font-medium text-ink">{sent}/{total}</span></div>
                <div className="h-2 overflow-hidden rounded-full bg-surface-2" role="progressbar" aria-label="Delivery progress" aria-valuemin={0} aria-valuemax={total} aria-valuenow={sent}><div className="h-full bg-ok transition-all" style={{ width: `${Math.round((sent / total) * 100)}%` }} /></div>
                <p className="mt-2 text-xs text-ink-3">{pending} waiting, {failed} failed</p>
              </div>
            )}
            <dl className="space-y-1 text-sm">
              <div className="flex justify-between gap-3"><dt className="text-ink-3">Created</dt><dd className="text-right text-ink">{dateTime(d.createdAt)}</dd></div>
              {d.dispatchedAt && <div className="flex justify-between gap-3"><dt className="text-ink-3">Sent</dt><dd className="text-right text-ink">{dateTime(d.dispatchedAt)}</dd></div>}
            </dl>
            <div className="flex flex-col gap-2 border-t border-line pt-3">
              {canManage && acts.send && <Button onClick={() => setConfirm('send')}><Send className="h-4 w-4" aria-hidden />Send now</Button>}
              {canManage && acts.edit && <Button variant="secondary" onClick={() => onEdit(id)}><Pencil className="h-4 w-4" aria-hidden />Edit draft</Button>}
              {canManage && acts.retry && <Button onClick={() => act(() => retry.mutateAsync({ broadcastId: id }), 'Queued for sending again. Only people who have not received it yet are retried.')} loading={retry.isPending}><RotateCcw className="h-4 w-4" aria-hidden />Retry</Button>}
              {canManage && acts.remove && <Button variant="danger" onClick={() => setConfirm('delete')}><Trash2 className="h-4 w-4" aria-hidden />Delete draft</Button>}
              {!canManage && <p className="text-xs text-ink-3">You can view announcements. Changing them needs permission to publish.</p>}
              {canManage && !Object.values(acts).some(Boolean) && <p className="text-xs text-ink-3">{isLive(status) || status === 'SCHEDULED' ? 'Nothing to do while it is queued or being sent.' : 'This announcement was delivered. It cannot be changed.'}</p>}
            </div>
          </Card>
        </aside>
      </div>

      <ConfirmDialog open={confirm === 'send'} onOpenChange={(o) => !o && setConfirm(null)} title="Send this draft now?" confirmLabel="Send now" description="It is queued straight away and cannot be recalled once it goes out."
        onConfirm={async () => { setConfirm(null); await act(() => send.mutateAsync({ broadcastId: id }), 'Queued for sending.') }} />
      <ConfirmDialog open={confirm === 'delete'} onOpenChange={(o) => !o && setConfirm(null)} danger title="Delete this draft?" confirmLabel="Delete draft" description="The draft and its attachments are removed for good."
        onConfirm={async () => { setConfirm(null); if (await act(() => remove.mutateAsync({ broadcastId: id }), 'Draft deleted.')) onGone() }} />
    </>
  )
}

function Bar({ onBack }: { onBack: () => void }) {
  return <div className="mb-5"><Button variant="ghost" onClick={onBack} aria-label="Back to announcements"><ArrowLeft className="h-4 w-4" aria-hidden />Back</Button></div>
}
