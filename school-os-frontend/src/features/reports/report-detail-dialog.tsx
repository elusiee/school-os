import { Download, Printer } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Badge, Skeleton } from '@/components/ui/primitives'
import { ErrorState } from '@/components/ui/states'
import { useLocale } from '@/features/settings/brand-context'
import { useGetReportJob } from '@/lib/api/generated/endpoints/report-job-controller/report-job-controller'
import { useReportFiles } from './report-files'
import { isFileReady, prettyText, statusLabel, statusTone } from './reports-model'

function Fact({ label, children }: { label: string; children: React.ReactNode }) {
  return <div><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</dt><dd className="mt-0.5 text-sm text-ink">{children || '-'}</dd></div>
}

/** One report job, read fresh from the server (GET /reports/jobs/{id}). It checks again while the job is queued. */
export function ReportDetailDialog({ jobId, onClose, canPrint, canExport }: { jobId: string | null; onClose: () => void; canPrint: boolean; canExport: boolean }) {
  const { dateTime } = useLocale()
  const files = useReportFiles()
  const q = useGetReportJob(jobId ?? '', { query: { enabled: !!jobId, retry: false, refetchInterval: (query) => (query.state.data?.status === 'QUEUED' ? 5000 : false) } })
  const j = q.data
  const ready = !!j && isFileReady(j)
  return (
    <Modal open={!!jobId} onOpenChange={(o) => !o && onClose()} size="md" title={j?.reportType ?? 'Report'}
      footer={<>
        <Button variant="secondary" onClick={onClose}>Close</Button>
        {j && ready && canPrint && <Button variant="secondary" onClick={() => void files.print(j)}><Printer className="h-4 w-4" aria-hidden />Print</Button>}
        {j && ready && canExport && <Button onClick={() => void files.exportFile(j)}><Download className="h-4 w-4" aria-hidden />Export</Button>}
      </>}>
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : !j ? <div className="space-y-2"><Skeleton className="h-4 w-1/2" /><Skeleton className="h-4 w-full" /><Skeleton className="h-4 w-2/3" /></div>
        : (
          <dl className="grid gap-4 sm:grid-cols-2">
            <Fact label="Status"><Badge tone={statusTone(j.status)}>{statusLabel(j.status)}</Badge></Fact>
            <Fact label="Report type">{j.reportType}</Fact>
            <Fact label="Requested">{dateTime(j.createdAt)}</Fact>
            <Fact label="Finished">{j.completedAt ? dateTime(j.completedAt) : ''}</Fact>
            {j.parameters && <div className="sm:col-span-2"><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">Parameters</dt><dd className="mt-0.5"><pre className="max-h-48 overflow-auto whitespace-pre-wrap break-words rounded-lg bg-surface-2 p-3 text-xs text-ink">{prettyText(j.parameters)}</pre></dd></div>}
          </dl>
        )}
    </Modal>
  )
}
