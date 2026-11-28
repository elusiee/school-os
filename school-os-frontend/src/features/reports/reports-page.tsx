import { useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { usePlan } from '@/lib/api/subscription'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { useLocale } from '@/features/settings/brand-context'
import { RowMenu } from '@/features/shared/actions'
import { useListReportJob } from '@/lib/api/generated/endpoints/report-job-controller/report-job-controller'
import type { ReportJobResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Badge } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { NewReportDialog } from './new-report-dialog'
import { ReportDetailDialog } from './report-detail-dialog'
import { useReportFiles } from './report-files'
import { hasQueued, isFileReady, statusLabel, statusTone } from './reports-model'

const PAGE = 20

export function ReportsPage() {
  const { has } = usePermissions()
  const plan = usePlan()
  const { dateTime } = useLocale()
  const files = useReportFiles()
  const [page, setPage] = useState(0), [adding, setAdding] = useState(false), [viewing, setViewing] = useState<string | null>(null)
  const list = useListReportJob({ page, size: PAGE }, { query: { placeholderData: keepPreviousData, retry: false, refetchInterval: (query) => (hasQueued(query.state.data?.content) ? 5000 : false) } })
  const rows = list.data?.content ?? []
  const canPrint = has('REPORT_PRINT'), canGenerate = has('REPORT_GENERATE')
  // Both checks are required: RBAC for the user, entitlement for the organisation's plan.
  const canExport = has('REPORT_EXPORT') && plan.allows(ENTITLEMENTS.REPORT_EXPORT)

  const columns: Column<ReportJobResponse>[] = [
    { header: 'Report', primary: true, cell: (j) => <span className="font-medium text-ink">{j.reportType}</span> },
    { header: 'Status', cell: (j) => <Badge tone={statusTone(j.status)}>{statusLabel(j.status)}</Badge> },
    { header: 'Requested', cell: (j) => dateTime(j.createdAt) },
    { header: 'Finished', cell: (j) => (j.completedAt ? dateTime(j.completedAt) : '-') },
    {
      header: '', className: 'w-10 text-right', cell: (j) => (
        <RowMenu label={j.reportType ?? 'report'} actions={[
          { label: 'View details', onSelect: () => setViewing(j.id ?? null) },
          { label: 'Print', onSelect: () => void files.print(j), hidden: !(canPrint && isFileReady(j)) },
          { label: 'Export', onSelect: () => void files.exportFile(j), hidden: !(canExport && isFileReady(j)) },
        ]} />
      ),
    },
  ]

  return (
    <>
      <PageHeader title="Reports" description="Ask for a report, then print it or save it as a file once it is ready."
        actions={<>
          <Button variant="secondary" onClick={() => list.refetch()} loading={list.isFetching && !list.isPending}>Refresh</Button>
          {canGenerate && plan.allows(ENTITLEMENTS.REPORT_GENERATION) && <Button onClick={() => setAdding(true)}><Plus className="h-4 w-4" aria-hidden />Request report</Button>}
        </>} />
      {canGenerate && !plan.allows(ENTITLEMENTS.REPORT_GENERATION) && (
        <p className="mb-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">Report generation is not included in your plan. Upgrade to unlock it.</p>
      )}
      {has('REPORT_EXPORT') && !plan.allows(ENTITLEMENTS.REPORT_EXPORT) && (
        <p className="mb-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">Report export is not included in your plan. Upgrade to unlock it.</p>
      )}
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="No reports yet" description={canGenerate ? 'Request a report and it will be listed here.' : 'Reports that are requested will be listed here.'} />
        : (
          <div className={list.isPlaceholderData ? 'opacity-60' : undefined}>
            <DataTable columns={columns} rows={rows} rowKey={(j) => j.id ?? ''} loading={list.isPending} onRowClick={(j) => setViewing(j.id ?? null)} rowLabel={(j) => `Open ${j.reportType}`} />
            <Pagination page={page} meta={list.data?.page} size={PAGE} onPage={setPage} />
          </div>
        )}
      <NewReportDialog open={adding} onOpenChange={setAdding} />
      <ReportDetailDialog jobId={viewing} onClose={() => setViewing(null)} canPrint={canPrint} canExport={canExport} />
    </>
  )
}
