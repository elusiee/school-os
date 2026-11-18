import { useState } from 'react'
import {
  History,
  Search,
  Building2,
  ShieldAlert,
  CheckCircle2,
  XCircle,
  Eye,
  Filter,
  Terminal,
} from 'lucide-react'
import {
  useGetPlatformLogs,
  useGetSchoolTenantLogs,
  useGetTenantAuditLogs,
} from '@/lib/api/generated/endpoints/platform-audit-log-controller/platform-audit-log-controller'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import type { PlatformAuditLogResponse } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'

export function AuditLogsPage() {
  const [search, setSearch] = useState('')
  const [selectedOrgId, setSelectedOrgId] = useState<string>('ALL')
  const [selectedLog, setSelectedLog] = useState<PlatformAuditLogResponse | null>(null)

  const { data: orgs } = useGetAll()
  const orgMap = new Map((orgs ?? []).map((o) => [o.id, o.name]))

  const isFiltered = selectedOrgId !== 'ALL'

  // Queries
  const platformLogsQuery = useGetPlatformLogs(undefined, {
    query: { enabled: !isFiltered },
  })
  const schoolLogsQuery = useGetSchoolTenantLogs(selectedOrgId, {
    query: { enabled: isFiltered },
  })

  const logs = isFiltered ? schoolLogsQuery.data : platformLogsQuery.data
  const isLoading = isFiltered ? schoolLogsQuery.isLoading : platformLogsQuery.isLoading
  const error = isFiltered ? schoolLogsQuery.error : platformLogsQuery.error
  const refetch = isFiltered ? schoolLogsQuery.refetch : platformLogsQuery.refetch

  const filteredLogs = (logs ?? []).filter((log) => {
    return (
      !search ||
      log.action?.toLowerCase().includes(search.toLowerCase()) ||
      log.adminEmail?.toLowerCase().includes(search.toLowerCase()) ||
      log.resourceType?.toLowerCase().includes(search.toLowerCase()) ||
      log.description?.toLowerCase().includes(search.toLowerCase()) ||
      log.ipAddress?.includes(search)
    )
  })

  const columns: Column<PlatformAuditLogResponse>[] = [
    {
      header: 'Timestamp',
      primary: true,
      cell: (row) => (
        <div>
          <button
            type="button"
            onClick={() => setSelectedLog(row)}
            className="text-left font-semibold text-ink hover:text-brand hover:underline font-mono text-xs"
          >
            {row.createdAt ? new Date(row.createdAt).toLocaleString() : '-'}
          </button>
          <p className="text-xs text-ink-3">actor: {row.adminEmail || 'System / Batch'}</p>
        </div>
      ),
    },
    {
      header: 'Action & Resource',
      cell: (row) => (
        <div>
          <span className="font-medium text-ink">{row.action}</span>
          <p className="text-xs text-ink-3">
            {row.resourceType} {row.resourceId ? `#${row.resourceId.slice(0, 8)}` : ''}
          </p>
        </div>
      ),
    },
    {
      header: 'Tenant Scope',
      cell: (row) => (
        <span className="text-xs text-ink-2">
          {row.organizationId ? orgMap.get(row.organizationId) ?? row.organizationId : 'Platform Global'}
        </span>
      ),
    },
    {
      header: 'IP Address',
      cell: (row) => (
        <span className="text-xs font-mono text-ink-3">
          {row.ipAddress || '-'}
        </span>
      ),
    },
    {
      header: 'Outcome',
      cell: (row) => (
        <Badge tone={row.success === false ? 'danger' : 'ok'}>
          {row.success === false ? 'Failed' : 'Success'}
        </Badge>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <Button
          variant="ghost"
          size="sm"
          onClick={() => setSelectedLog(row)}
          title="Inspect Payload"
        >
          <Eye className="h-4 w-4" />
        </Button>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Audit Logs & Compliance Trail"
        description="Immutable system-wide operational activity ledger. Search by actor, IP address, resource entity, and school tenant."
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      <Card className="p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search by action, administrator email, IP, or resource..."
              className="pl-9"
            />
          </div>

          <div className="flex items-center gap-2">
            <span className="text-xs font-medium text-ink-3">Filter Tenant:</span>
            <Select
              value={selectedOrgId}
              onChange={(e) => setSelectedOrgId(e.target.value)}
              className="w-56"
            >
              <option value="ALL">All Events (Platform & Tenants)</option>
              {(orgs ?? []).map((o) => (
                <option key={o.id} value={o.id}>
                  {o.name}
                </option>
              ))}
            </Select>
          </div>
        </div>
      </Card>

      {filteredLogs.length === 0 && !isLoading ? (
        <EmptyState
          title="No audit events found"
          description="Administrative and system mutations are recorded automatically."
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredLogs}
          loading={isLoading}
          rowKey={(r) => r.id ?? Math.random().toString()}
        />
      )}

      {/* Audit Event Detail Modal */}
      <Modal
        open={!!selectedLog}
        onOpenChange={(open) => !open && setSelectedLog(null)}
        title="Audit Event Details"
        description={`Record ID: ${selectedLog?.id ?? '-'}`}
        size="lg"
        footer={
          <Button variant="secondary" onClick={() => setSelectedLog(null)}>
            Close
          </Button>
        }
      >
        <div className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Action Executed</span>
              <p className="font-semibold text-ink">{selectedLog?.action}</p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Actor / Admin</span>
              <p className="font-semibold text-ink">{selectedLog?.adminEmail || 'Automated Engine'}</p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Target Entity</span>
              <p className="font-mono text-xs text-ink">
                {selectedLog?.resourceType} ({selectedLog?.resourceId || 'N/A'})
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">IP & Client</span>
              <p className="font-mono text-xs text-ink">
                {selectedLog?.ipAddress || 'Internal'} {selectedLog?.userAgent ? `• ${selectedLog.userAgent}` : ''}
              </p>
            </div>
          </div>

          {selectedLog?.description && (
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Description</span>
              <p className="text-sm text-ink">{selectedLog.description}</p>
            </div>
          )}

          {selectedLog?.metadata && (
            <div>
              <span className="text-xs font-semibold uppercase tracking-wider text-ink-3">
                Event Metadata / Delta Payload
              </span>
              <pre className="mt-1 max-h-48 overflow-auto rounded-lg border border-line bg-surface-2 p-3 text-xs font-mono text-ink">
                {typeof selectedLog.metadata === 'string'
                  ? selectedLog.metadata
                  : JSON.stringify(selectedLog.metadata, null, 2)}
              </pre>
            </div>
          )}
        </div>
      </Modal>
    </div>
  )
}

