import { useEffect, useState } from 'react'
import { RefreshCw, ClipboardList as ClipboardListIcon } from 'lucide-react'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { Card, Badge } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { DataTable } from '@/components/ui/data-table'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import {
  listAuditLog,
  type CmsAuditLog,
} from '@/lib/api/cms'

export function CmsAuditLogPage() {
  const { has } = useAdminPermissions()
  const canView = has('CMS_PAGE_VIEW')

  const [logs, setLogs] = useState<CmsAuditLog[]>([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)

  const load = async () => {
    setLoading(true)
    try {
      const loaded = await listAuditLog(200)
      setLogs(loaded)
    } catch (e) {
      setLogs([])
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }

  useEffect(() => { if (canView) void load() }, [canView])

  const reload = () => { setRefreshing(true); void load() }

  if (!canView) return <ErrorState error="CMS_PAGE_VIEW is required to view the audit log." />

  return (
    <>
      <PageHeader
        title="Website CMS Audit Log"
        description="Who changed what in the website CMS and when. Most recent entries first."
        actions={(
          <div className="flex flex-wrap gap-2">
            <Button onClick={reload} loading={refreshing}><RefreshCw className="h-4 w-4" />Refresh</Button>
          </div>
        )}
      />

      <Card>
        <DataTable
          columns={[
            {
              header: 'Time',
              cell: (l: CmsAuditLog) => <span className="text-sm text-ink-2">{l.createdAt ?? '—'}</span>,
              className: 'w-48',
            },
            {
              header: 'Admin',
              cell: (l: CmsAuditLog) => <span className="text-sm text-ink">{l.adminEmail}</span>,
              primary: true,
            },
            {
              header: 'Action',
              cell: (l: CmsAuditLog) => <Badge tone="neutral">{l.action}</Badge>,
              className: 'w-40',
            },
            {
              header: 'Entity',
              cell: (l: CmsAuditLog) => <span className="text-sm text-ink-2">{l.entityType}</span>,
              className: 'w-32',
            },
            {
              header: 'Entity ID',
              cell: (l: CmsAuditLog) => <span className="text-sm text-ink-3 truncate max-w-xs">{l.entityId}</span>,
            },
            {
              header: 'Details',
              cell: (l: CmsAuditLog) => <span className="text-xs text-ink-2 truncate max-w-xs">{l.details ?? '—'}</span>,
            },
          ]}
          rows={logs}
          rowKey={(l) => l.id}
          loading={loading}
        />
      </Card>

      {logs.length === 0 && !loading && (
        <EmptyState
          title="No audit entries yet"
          description="CMS actions (create, edit, publish, archive, media upload, etc.) appear here."
        />
      )}
    </>
  )
}
