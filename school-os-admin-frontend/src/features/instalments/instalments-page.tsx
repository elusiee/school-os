import { useState } from 'react'
import { Search, CalendarClock, AlertTriangle } from 'lucide-react'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import {
  useInstalments,
  useInstalment,
  type InstalmentFilters,
  type PlatformInstalmentResponse,
} from '@/lib/api/commercial'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { ForbiddenPage } from '@/components/layout/forbidden'
import { useCurrency } from '@/stores/currency'

const STATUSES = ['PENDING', 'PAID', 'FAILED', 'SKIPPED']

function isOverdue(row: PlatformInstalmentResponse) {
  return Boolean(row.overdue) || (row.status === 'PENDING' && !!row.dueDate && new Date(row.dueDate).getTime() < Date.now())
}

export function InstalmentsPage() {
  const { has } = useAdminPermissions()
  const formatCurrency = useCurrency((s) => s.format)
  const [search, setSearch] = useState('')
  const [orgFilter, setOrgFilter] = useState('')
  const [statusFilter, setStatusFilter] = useState('ALL')
  const [overdueOnly, setOverdueOnly] = useState(false)
  const [dueFrom, setDueFrom] = useState('')
  const [dueTo, setDueTo] = useState('')
  const [detailId, setDetailId] = useState<string | null>(null)

  const canView = has('SUBSCRIPTION_VIEW')
  const { data: orgs } = useGetAll({ query: { enabled: canView } })
  const orgMap = new Map((orgs ?? []).map((o) => [o.id, o.name]))

  const filters: InstalmentFilters = {
    ...(orgFilter ? { organizationId: orgFilter } : {}),
    ...(statusFilter !== 'ALL' ? { status: statusFilter } : {}),
    ...(dueFrom ? { dueFrom: new Date(dueFrom).toISOString() } : {}),
    ...(dueTo ? { dueTo: new Date(dueTo).toISOString() } : {}),
  }
  const query = useInstalments(filters, { enabled: canView })
  const detailQuery = useInstalment(detailId ?? '', canView && !!detailId)

  const rows = (query.data ?? []).filter((row) => {
    if (overdueOnly && !isOverdue(row)) return false
    if (!search) return true
    const haystack = [
      orgMap.get(row.organizationId ?? '') ?? row.organizationId ?? '',
      row.subscriptionId ?? '',
      row.paymentReference ?? '',
      String(row.sequence ?? ''),
    ].join(' ').toLowerCase()
    return haystack.includes(search.toLowerCase())
  })

  const columns: Column<PlatformInstalmentResponse>[] = [
    {
      header: 'Organisation / Subscription',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">{row.organizationId ? orgMap.get(row.organizationId) ?? row.organizationId : '-'}</span>
          <p className="text-xs text-ink-3">subscription {row.subscriptionId?.slice(0, 8) ?? '-'}</p>
        </div>
      ),
    },
    { header: 'Sequence', cell: (row) => <span className="font-mono text-xs text-ink-2">#{row.sequence ?? '-'}</span> },
    {
      header: 'Due date',
      cell: (row) => (
        <span className={isOverdue(row) ? 'text-danger' : 'text-ink-2'}>
          {row.dueDate ? new Date(row.dueDate).toLocaleDateString() : '-'}
        </span>
      ),
    },
    {
      header: 'Amount',
      cell: (row) => (row.amount !== undefined ? formatCurrency(row.amount, row.currency ?? 'NGN') : '-'),
    },
    {
      header: 'Status',
      cell: (row) => {
        const tone = row.status === 'PAID' ? 'ok' : row.status === 'FAILED' ? 'danger' : isOverdue(row) ? 'warn' : 'neutral'
        return (
          <div className="flex items-center gap-1">
            <Badge tone={tone}>{row.status ?? '-'}</Badge>
            {isOverdue(row) && <AlertTriangle className="h-3.5 w-3.5 text-warn" aria-label="Overdue" />}
          </div>
        )
      },
    },
    {
      header: 'Payment',
      cell: (row) => (
        <button type="button" onClick={() => row.id && setDetailId(row.id)} className="text-left text-xs text-brand hover:underline">
          {row.paymentReference ?? (row.paymentId ? row.paymentId.slice(0, 8) : 'No linked payment')}
        </button>
      ),
    },
    {
      header: '',
      className: 'text-right',
      cell: (row) => (
        <Button variant="ghost" size="sm" onClick={() => setDetailId(row.id ?? null)} title="View instalment">
          <CalendarClock className="h-4 w-4" />
        </Button>
      ),
    },
  ]

  if (!canView) return <ForbiddenPage />

  return (
    <div className="space-y-6">
      <PageHeader
        title="Subscription instalments"
        description="Instalments represent payment towards a defined academic-session commitment. Only verified settlement marks an instalment as paid."
      />

      {query.isError && <ErrorState error={query.error} onRetry={() => query.refetch()} />}

      <Card className="p-4">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search organisation, subscription or payment..." className="pl-9" />
          </div>
          <div className="flex flex-wrap gap-2">
            <Select value={orgFilter} onChange={(e) => setOrgFilter(e.target.value)} className="w-44">
              <option value="">All organisations</option>
              {(orgs ?? []).map((o) => <option key={o.id} value={o.id}>{o.name}</option>)}
            </Select>
            <Select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="w-36">
              <option value="ALL">All statuses</option>
              {STATUSES.map((s) => <option key={s} value={s}>{s}</option>)}
            </Select>
            <label className="flex items-center gap-2 rounded-lg border border-line px-3 text-sm text-ink-2">
              <input type="checkbox" checked={overdueOnly} onChange={(e) => setOverdueOnly(e.target.checked)} />
              Overdue only
            </label>
            <Field id="dueFrom" label="From">
              {(a) => <Input {...a} type="date" value={dueFrom} onChange={(e) => setDueFrom(e.target.value)} />}
            </Field>
            <Field id="dueTo" label="To">
              {(a) => <Input {...a} type="date" value={dueTo} onChange={(e) => setDueTo(e.target.value)} />}
            </Field>
          </div>
        </div>
      </Card>

      {rows.length === 0 && !query.isLoading ? (
        <EmptyState
          title="No instalments found"
          description="Instalments appear here when a school subscribes with a monthly-instalment billing arrangement."
        />
      ) : (
        <DataTable columns={columns} rows={rows} loading={query.isLoading} rowKey={(r) => r.id ?? Math.random().toString()} />
      )}

      <Modal
        open={!!detailId}
        onOpenChange={(open) => !open && setDetailId(null)}
        title="Instalment details"
        description={`Instalment ID: ${detailId}`}
        footer={<Button variant="secondary" onClick={() => setDetailId(null)}>Close</Button>}
      >
        {detailQuery.isError ? (
          <ErrorState error={detailQuery.error} onRetry={() => detailQuery.refetch()} />
        ) : (
          <dl className="grid gap-3 sm:grid-cols-2">
            <div><dt className="text-xs text-ink-3">Organisation</dt><dd className="text-sm text-ink">{detailQuery.data?.organizationId ? orgMap.get(detailQuery.data.organizationId) ?? detailQuery.data.organizationId : '-'}</dd></div>
            <div><dt className="text-xs text-ink-3">Subscription</dt><dd className="font-mono text-xs text-ink">{detailQuery.data?.subscriptionId ?? '-'}</dd></div>
            <div><dt className="text-xs text-ink-3">Sequence</dt><dd className="text-sm text-ink">#{detailQuery.data?.sequence ?? '-'}</dd></div>
            <div><dt className="text-xs text-ink-3">Due date</dt><dd className="text-sm text-ink">{detailQuery.data?.dueDate ? new Date(detailQuery.data.dueDate).toLocaleString() : '-'}</dd></div>
            <div><dt className="text-xs text-ink-3">Amount</dt><dd className="text-sm text-ink">{detailQuery.data?.amount !== undefined ? formatCurrency(detailQuery.data.amount, detailQuery.data.currency ?? 'NGN') : '-'}</dd></div>
            <div><dt className="text-xs text-ink-3">Status</dt><dd className="text-sm text-ink">{detailQuery.data?.status ?? '-'}</dd></div>
            <div><dt className="text-xs text-ink-3">Paid at</dt><dd className="text-sm text-ink">{detailQuery.data?.paidAt ? new Date(detailQuery.data.paidAt).toLocaleString() : '-'}</dd></div>
            <div><dt className="text-xs text-ink-3">Payment</dt><dd className="text-sm text-ink">{detailQuery.data?.paymentReference ?? detailQuery.data?.paymentStatus ?? 'No linked payment'}</dd></div>
          </dl>
        )}
      </Modal>
    </div>
  )
}
