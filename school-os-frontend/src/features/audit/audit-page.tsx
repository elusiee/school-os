import { useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { useLocale } from '@/features/settings/brand-context'
import { useLogs } from '@/lib/api/generated/endpoints/audit-controller/audit-controller'
import type { AuditLogResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Badge, Field, Input } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { isFiltered, noFilters, oneLine, prettyDetails, rangeOk, shortId, toLogParams, type AuditFilters } from './audit-model'

const PAGE = 20

function Fact({ label, children }: { label: string; children: React.ReactNode }) {
  return <div><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</dt><dd className="mt-0.5 break-all text-sm text-ink">{children || '-'}</dd></div>
}

function EntryDialog({ entry, onClose }: { entry: AuditLogResponse | null; onClose: () => void }) {
  const { dateTime } = useLocale()
  return (
    <Modal open={!!entry} onOpenChange={(o) => !o && onClose()} size="md" title={entry?.action ?? 'Audit entry'} footer={<Button variant="secondary" onClick={onClose}>Close</Button>}>
      {entry && (
        <dl className="grid gap-4 sm:grid-cols-2">
          <Fact label="When">{dateTime(entry.createdAt)}</Fact>
          <Fact label="Action">{entry.action}</Fact>
          <Fact label="Record type">{entry.entityType}</Fact>
          <Fact label="Record ID">{entry.entityId}</Fact>
          <Fact label="Done by (user ID)">{entry.actorId}</Fact>
          <Fact label="Branch ID">{entry.branchId}</Fact>
          {entry.details && <div className="sm:col-span-2"><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">Details</dt><dd className="mt-0.5"><pre className="max-h-64 overflow-auto whitespace-pre-wrap break-words rounded-lg bg-surface-2 p-3 text-xs text-ink">{prettyDetails(entry.details)}</pre></dd></div>}
        </dl>
      )}
    </Modal>
  )
}

export function AuditPage() {
  const { dateTime } = useLocale()
  const [draft, setDraft] = useState<AuditFilters>(noFilters)
  const [applied, setApplied] = useState<AuditFilters>(noFilters)
  const [page, setPage] = useState(0), [viewing, setViewing] = useState<AuditLogResponse | null>(null)
  const valid = rangeOk(draft)
  const list = useLogs(toLogParams(applied, page, PAGE), { query: { placeholderData: keepPreviousData, retry: false } })
  const rows = list.data?.content ?? []
  const set = (k: keyof AuditFilters) => (e: React.ChangeEvent<HTMLInputElement>) => setDraft((d) => ({ ...d, [k]: e.target.value }))

  const columns: Column<AuditLogResponse>[] = [
    { header: 'When', primary: true, cell: (l) => <span className="whitespace-nowrap">{dateTime(l.createdAt)}</span> },
    { header: 'Action', cell: (l) => <Badge tone="brand">{l.action}</Badge> },
    { header: 'Record', cell: (l) => <span>{l.entityType || '-'}{l.entityId && <span className="block text-xs text-ink-3">{shortId(l.entityId)}</span>}</span> },
    { header: 'Done by', cell: (l) => <span className="text-xs text-ink-2">{shortId(l.actorId) || '-'}</span> },
    { header: 'Details', cell: (l) => <span className="block max-w-xs truncate text-ink-2">{oneLine(l.details) || '-'}</span> },
  ]

  return (
    <>
      <PageHeader title="Audit history" description="Who changed what, and when. Choose any filters, then Apply." />
      <form noValidate className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4" onSubmit={(e) => { e.preventDefault(); if (!valid) return; setApplied(draft); setPage(0) }}>
        <Field id="au-action" label="Action">{(a) => <Input {...a} value={draft.action} onChange={set('action')} />}</Field>
        <Field id="au-type" label="Record type">{(a) => <Input {...a} value={draft.entityType} onChange={set('entityType')} />}</Field>
        <Field id="au-from" label="From" error={valid ? undefined : 'The start date must not be after the end date.'}>{(a) => <Input {...a} type="date" max={draft.to || undefined} value={draft.from} onChange={set('from')} />}</Field>
        <Field id="au-to" label="To">{(a) => <Input {...a} type="date" min={draft.from || undefined} value={draft.to} onChange={set('to')} />}</Field>
        <div className="flex items-center gap-2 sm:col-span-2 lg:col-span-4">
          <Button type="submit" disabled={!valid}>Apply</Button>
          {(isFiltered(draft) || isFiltered(applied)) && <Button type="button" variant="secondary" onClick={() => { setDraft(noFilters); setApplied(noFilters); setPage(0) }}>Clear</Button>}
        </div>
      </form>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title={isFiltered(applied) ? 'Nothing matches these filters' : 'No history yet'} description={isFiltered(applied) ? 'Try a wider date range or fewer filters.' : 'Changes made in the system will be listed here.'} />
        : (
          <div className={list.isPlaceholderData ? 'opacity-60' : undefined}>
            <DataTable columns={columns} rows={rows} rowKey={(l) => l.id ?? `${l.createdAt}-${l.action}-${l.entityId}`} loading={list.isPending} onRowClick={setViewing} rowLabel={(l) => `Open ${l.action} entry`} />
            <Pagination page={page} meta={list.data?.page} size={PAGE} onPage={setPage} />
          </div>
        )}
      <EntryDialog entry={viewing} onClose={() => setViewing(null)} />
    </>
  )
}
