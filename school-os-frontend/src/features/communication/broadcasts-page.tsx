import { useEffect, useMemo, useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { Mail, MessageCircle, MessageSquare, Plus, RefreshCw, Smartphone, Bell } from 'lucide-react'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useGetBroadcasts } from '@/lib/api/generated/endpoints/notification-controller/notification-controller'
import type { AnnouncementBroadcastResponse } from '@/lib/api/generated/model'
import { Pagination } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { Card, Skeleton } from '@/components/ui/primitives'
import { Segmented } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { BroadcastCompose } from './broadcast-compose'
import { BroadcastDetail, StatusChip } from './broadcast-detail'
import { channelLabel, FILTERS } from './broadcast-model'

const PAGE = 20
type View = { kind: 'list' } | { kind: 'compose'; id?: string } | { kind: 'detail'; id: string }

const channelIcon = (c?: string) => {
  const cls = 'h-4 w-4 text-ink-3'
  return c === 'EMAIL' ? <Mail className={cls} aria-hidden /> : c === 'SMS' ? <Smartphone className={cls} aria-hidden /> : c === 'WHATSAPP' ? <MessageCircle className={cls} aria-hidden /> : c === 'IN_APP' ? <Bell className={cls} aria-hidden /> : <MessageSquare className={cls} aria-hidden />
}

export function BroadcastsPage() {
  const { has } = usePermissions()
  const [view, setView] = useState<View>({ kind: 'list' })
  if (view.kind === 'compose') return <BroadcastCompose draftId={view.id} onCancel={() => setView(view.id ? { kind: 'detail', id: view.id } : { kind: 'list' })} onDone={(r) => setView(r.to === 'detail' ? { kind: 'detail', id: r.id } : { kind: 'list' })} />
  if (view.kind === 'detail') return <BroadcastDetail id={view.id} onBack={() => setView({ kind: 'list' })} onEdit={(id) => setView({ kind: 'compose', id })} onGone={() => setView({ kind: 'list' })} />
  return <BroadcastList canCreate={has('ANNOUNCEMENT_PUBLISH')} onNew={() => setView({ kind: 'compose' })} onOpen={(id) => setView({ kind: 'detail', id })} />
}

function BroadcastList({ canCreate, onNew, onOpen }: { canCreate: boolean; onNew: () => void; onOpen: (id: string) => void }) {
  const { dateTime } = useLocale()
  const [filter, setFilter] = useState('ALL'), [page, setPage] = useState(0)
  useEffect(() => setPage(0), [filter])
  const statuses = FILTERS.find((f) => f.value === filter)!.statuses
  const single = statuses.length === 1
  // Queued and Failed each cover two statuses, so they take two calls. No continuous polling: refresh on demand and on return.
  const pageable = (p: number) => ({ page: p, size: PAGE, sort: ['createdAt,desc'] })
  // Keep the old rows on screen only while paging inside one filter. Switching filter shows a loading state instead of another filter's rows.
  const keep = single && page > 0 ? keepPreviousData : undefined
  const a = useGetBroadcasts({ ...(statuses[0] ? { status: statuses[0] as never } : {}), pageable: pageable(single ? page : 0) } as never, { query: { placeholderData: keep, retry: false, refetchOnMount: 'always' } })
  const b = useGetBroadcasts({ status: statuses[1] as never, pageable: pageable(0) } as never, { query: { enabled: statuses.length > 1, retry: false, refetchOnMount: 'always' } })
  const rows = useMemo(() => {
    const byId = new Map<string, AnnouncementBroadcastResponse>()
    for (const r of [...(a.data?.content ?? []), ...(statuses.length > 1 ? b.data?.content ?? [] : [])]) if (r.id) byId.set(r.id, r)
    return [...byId.values()].sort((x, y) => (y.createdAt ?? '').localeCompare(x.createdAt ?? ''))
  }, [a.data, b.data, statuses.length])
  const error = a.error ?? (statuses.length > 1 ? b.error : null)
  const loading = a.isPending || (statuses.length > 1 && b.isPending)

  return (
    <>
      <PageHeader title="Announcements" description="Messages sent by email, SMS, WhatsApp or in the app to a group you choose. Save a draft, send now or schedule, then follow delivery here."
        actions={<><Button variant="secondary" aria-label="Refresh" onClick={() => { void a.refetch(); if (statuses.length > 1) void b.refetch() }}><RefreshCw className="h-4 w-4" aria-hidden />Refresh</Button>{canCreate && <Button onClick={onNew}><Plus className="h-4 w-4" aria-hidden />New announcement</Button>}</>} />
      <div className="mb-4 overflow-x-auto"><Segmented label="Show" value={filter} onChange={setFilter} options={FILTERS.map((f) => ({ value: f.value, label: f.label }))} /></div>
      {error ? <ErrorState error={error} onRetry={() => { void a.refetch(); void b.refetch() }} />
        : loading ? <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-20 w-full" />)}</div>
        : rows.length === 0 ? <EmptyState title={filter === 'ALL' ? 'No announcements yet' : 'Nothing here'} description={filter === 'ALL' ? 'Write the first one to reach parents and staff.' : 'No announcements with this status.'} action={filter === 'ALL' && canCreate ? <Button onClick={onNew}><Plus className="h-4 w-4" aria-hidden />New announcement</Button> : undefined} />
        : (
          <div className={a.isPlaceholderData ? 'space-y-3 opacity-60' : 'space-y-3'}>
            {rows.map((r) => <Row key={r.id} r={r} onOpen={onOpen} when={dateTime(r.dispatchedAt ?? r.createdAt)} />)}
            {single ? <Pagination page={page} meta={a.data?.page} size={PAGE} onPage={setPage} /> : <p className="text-xs text-ink-3">Showing the latest {PAGE} of each status.</p>}
          </div>
        )}
    </>
  )
}

function Row({ r, onOpen, when }: { r: AnnouncementBroadcastResponse; onOpen: (id: string) => void; when: string }) {
  const total = r.totalDeliveries ?? 0
  return (
    <Card className="p-0">
      <button type="button" onClick={() => onOpen(r.id!)} className="flex w-full flex-wrap items-center gap-x-3 gap-y-1 rounded-xl p-4 text-left hover:bg-surface-2" aria-label={`Open ${r.title}`}>
        <span className="flex min-w-0 flex-1 items-center gap-2">{channelIcon(r.channel)}<span className="truncate font-medium text-ink">{r.title}</span></span>
        <StatusChip status={r.dispatchStatus} />
        {total > 0 && <span className="text-sm tabular-nums text-ink-2">{r.sentDeliveries ?? 0}/{total}</span>}
        <span className="basis-full text-xs text-ink-3 sm:basis-auto">{channelLabel(r.channel)} · {when}</span>
      </button>
    </Card>
  )
}
