import { useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { useNavigate } from '@tanstack/react-router'
import { Plus, Search } from 'lucide-react'
import { useDebounced } from '@/hooks/use-debounced'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useLocale } from '@/features/settings/brand-context'
import { useListSupportTicket } from '@/lib/api/generated/endpoints/support-ticket-controller/support-ticket-controller'
import type { ListSupportTicketCategory, ListSupportTicketParams, ListSupportTicketPriority, ListSupportTicketStatus, TicketSummaryResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { Badge, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { NewTicketDialog } from './new-ticket-dialog'
import { CATEGORIES, CATEGORY_LABEL, PRIORITIES, PRIORITY_INFO, STATUSES, STATUS_INFO, categoryLabel, dayBoundary, priorityInfo, statusInfo } from './support-model'

const PAGE = 20

export function SupportPage() {
  const { has } = usePermissions()
  const { dateTime } = useLocale()
  const slug = useAuth((s) => s.tenantSlug)
  const navigate = useNavigate()
  const [page, setPage] = useState(0)
  const [search, setSearch] = useState(''), [status, setStatus] = useState(''), [category, setCategory] = useState(''), [priority, setPriority] = useState('')
  const [from, setFrom] = useState(''), [to, setTo] = useState('')
  const [creating, setCreating] = useState(false)
  const q = useDebounced(search.trim())
  const canCreate = has('SUPPORT_TICKET_CREATE')
  const canSee = has('SUPPORT_TICKET_VIEW') || has('SUPPORT_TICKET_VIEW_OWN')

  const params: ListSupportTicketParams = {
    ...(q ? { q } : {}),
    ...(status ? { status: status as ListSupportTicketStatus } : {}),
    ...(category ? { category: category as ListSupportTicketCategory } : {}),
    ...(priority ? { priority: priority as ListSupportTicketPriority } : {}),
    ...(dayBoundary(from, 'start') ? { createdFrom: dayBoundary(from, 'start') } : {}),
    ...(dayBoundary(to, 'end') ? { createdTo: dayBoundary(to, 'end') } : {}),
    pageable: { page, size: PAGE, sort: ['createdAt,desc'] },
  }
  const list = useListSupportTicket(params, { query: { enabled: canSee, placeholderData: keepPreviousData, retry: false } })
  const rows = list.data?.content ?? []
  const filtered = !!(q || status || category || priority || from || to)
  const change = <T,>(set: (v: T) => void) => (v: T) => { set(v); setPage(0) }
  const open = (id?: string) => { if (id) navigate({ to: `/${slug}/support/${id}` as never }) }

  const columns: Column<TicketSummaryResponse>[] = [
    { header: 'Ticket', primary: true, cell: (t) => <span><span className="font-mono text-xs text-ink-3">{t.ticketNumber}</span> <span className="font-medium text-ink">{t.subject}</span></span> },
    { header: 'About', cell: (t) => categoryLabel(t.category) },
    { header: 'Priority', cell: (t) => { const p = priorityInfo(t.priority); return <Badge tone={p.tone}>{p.label}</Badge> } },
    { header: 'Status', cell: (t) => { const s = statusInfo(t.status); return <Badge tone={s.tone}>{s.label}</Badge> } },
    { header: 'Replies', cell: (t) => String(t.messageCount ?? 0) },
    { header: 'Opened', cell: (t) => dateTime(t.createdAt) },
  ]
  return (
    <>
      <PageHeader title="Support" description="Ask the School OS support team for help and follow your requests."
        actions={canCreate ? <Button onClick={() => setCreating(true)}><Plus className="h-4 w-4" aria-hidden />New ticket</Button> : undefined} />
      {!canSee ? <EmptyState title="You can open tickets, but not list them" description="Ask a school administrator for permission to view support tickets." />
        : (
          <>
            <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
              <div className="relative sm:col-span-2 lg:col-span-3">
                <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-ink-3" aria-hidden />
                <Input aria-label="Search tickets" placeholder="Search by subject or ticket number" className="pl-9" value={search} onChange={(e) => change(setSearch)(e.target.value)} />
              </div>
              <Select aria-label="Status" value={status} onChange={(e) => change(setStatus)(e.target.value)} placeholder="Any status">{STATUSES.map((s) => <option key={s} value={s}>{STATUS_INFO[s].label}</option>)}</Select>
              <Select aria-label="About" value={category} onChange={(e) => change(setCategory)(e.target.value)} placeholder="Any subject">{CATEGORIES.map((c) => <option key={c} value={c}>{CATEGORY_LABEL[c]}</option>)}</Select>
              <Select aria-label="Priority" value={priority} onChange={(e) => change(setPriority)(e.target.value)} placeholder="Any priority">{PRIORITIES.map((p) => <option key={p} value={p}>{PRIORITY_INFO[p].label}</option>)}</Select>
              <label className="flex items-center gap-2 text-sm text-ink-2">Opened from<Input type="date" aria-label="Opened from" value={from} max={to || undefined} onChange={(e) => change(setFrom)(e.target.value)} /></label>
              <label className="flex items-center gap-2 text-sm text-ink-2">to<Input type="date" aria-label="Opened to" value={to} min={from || undefined} onChange={(e) => change(setTo)(e.target.value)} /></label>
            </div>
            {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
              : !list.isPending && rows.length === 0 ? <EmptyState title={filtered ? 'No tickets match' : 'No tickets yet'} description={filtered ? 'Try a different search or clear a filter.' : 'When you ask support for help, your tickets show up here.'} />
              : (
                <div className={list.isPlaceholderData ? 'opacity-60' : undefined}>
                  <DataTable columns={columns} rows={rows} rowKey={(t) => t.id ?? ''} loading={list.isPending} onRowClick={(t) => open(t.id)} rowLabel={(t) => `Open ticket ${t.ticketNumber}`} />
                  <Pagination page={page} meta={list.data?.page} size={PAGE} onPage={setPage} />
                </div>
              )}
          </>
        )}
      <NewTicketDialog open={creating} onOpenChange={setCreating} onCreated={(t) => { if (canSee) open(t.id) }} />
    </>
  )
}
