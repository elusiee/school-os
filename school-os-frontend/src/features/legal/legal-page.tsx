import { useState } from 'react'
import { ShieldCheck } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useLocale } from '@/features/settings/brand-context'
import { useHistory, useRequirements } from '@/lib/api/generated/endpoints/legal-controller/legal-controller'
import type { AcceptanceResponse, RequirementResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Badge } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { RowMenu } from '@/features/shared/actions'
import { AcceptDialog } from './accept-dialog'
import { OwnDataRequestForm } from './data-request-form'

type LegalTab = 'agreements' | 'history'
const PAGE = 20
const SCOPE: Record<string, string> = { USER: 'Each person', ORGANIZATION: 'The school', NONE: 'Not required' }

function Agreements() {
  const { date } = useLocale()
  const list = useRequirements({ query: { retry: false } })
  const [open, setOpen] = useState<RequirementResponse | null>(null)
  const rows = list.data ?? []
  const columns: Column<RequirementResponse>[] = [
    { header: 'Agreement', primary: true, cell: (r) => <span className="font-medium text-ink">{r.title}</span> },
    { header: 'Version', cell: (r) => r.versionLabel || '-' },
    { header: 'Effective', cell: (r) => date(r.effectiveDate) },
    { header: 'Accepted by', cell: (r) => SCOPE[r.scope ?? 'NONE'] ?? '-' },
    { header: 'Status', cell: (r) => r.accepted ? <Badge tone="ok">Accepted {date(r.acceptedAt)}</Badge> : r.canAccept ? <Badge tone="warn">Waiting for you</Badge> : r.scope === 'NONE' ? <Badge>Not required</Badge> : <Badge>Needs an owner or administrator</Badge> },
    { header: '', className: 'w-10 text-right', cell: (r) => <RowMenu label={r.title ?? 'agreement'} actions={[{ label: r.canAccept && !r.accepted ? 'Read and accept' : 'Read', onSelect: () => setOpen(r) }]} /> },
  ]
  return (
    <>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="Nothing to review" description="There are no agreements for your school right now." />
        : <DataTable columns={columns} rows={rows} rowKey={(r) => r.versionId ?? r.documentKey ?? ''} loading={list.isPending} onRowClick={setOpen} rowLabel={(r) => `Open ${r.title}`} />}
      <AcceptDialog req={open} open={!!open} onOpenChange={(o) => !o && setOpen(null)} />
    </>
  )
}

function History() {
  const { dateTime } = useLocale()
  const [page, setPage] = useState(0)
  const q = useHistory({ pageable: { page, size: PAGE, sort: ['acceptedAt,desc'] } } as never, { query: { retry: false, placeholderData: (p) => p } })
  const rows = q.data?.content ?? []
  const columns: Column<AcceptanceResponse>[] = [
    { header: 'Agreement', primary: true, cell: (r) => <span className="font-medium text-ink">{r.title}</span> },
    { header: 'Version', cell: (r) => r.versionLabel || '-' },
    { header: 'Accepted by', cell: (r) => r.userEmail || r.organizationName || '-' },
    { header: 'When', cell: (r) => dateTime(r.acceptedAt) },
    { header: 'From', cell: (r) => r.ipAddress || '-' },
  ]
  return q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
    : !q.isPending && rows.length === 0 ? <EmptyState title="No acceptances yet" description="Agreements that you or your school accept will be listed here." />
    : (
      <div className="space-y-3">
        <DataTable columns={columns} rows={rows} rowKey={(r) => r.id ?? ''} loading={q.isPending} />
        <Pagination page={page} meta={q.data?.page} size={PAGE} onPage={setPage} />
      </div>
    )
}

export function LegalPage() {
  const { has } = usePermissions()
  const [tab, setTab] = useState<LegalTab>('agreements')
  const [request, setRequest] = useState(false)
  const tabs: { value: LegalTab; label: string }[] = [{ value: 'agreements', label: 'Agreements' }, ...(has('LEGAL_VIEW') ? [{ value: 'history' as const, label: 'Acceptance history' }] : [])]
  return (
    <>
      <PageHeader title="Legal agreements" description="The terms and policies that apply to your school, and a record of who accepted them."
        actions={<Button variant="secondary" onClick={() => setRequest(true)}><ShieldCheck className="h-4 w-4" aria-hidden />Data request</Button>} />
      <Tabs label="Legal" value={tab} onChange={setTab} tabs={tabs} />
      {tab === 'agreements' ? <Agreements /> : <History />}
      <Modal open={request} onOpenChange={setRequest} size="sm" title="Data and privacy request" description="Ask to see, correct, move or delete the personal data held about you.">
        <OwnDataRequestForm onDone={() => setRequest(false)} />
      </Modal>
    </>
  )
}
