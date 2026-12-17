import { useState } from 'react'
import { Archive, RefreshCw, AlertTriangle, CheckCircle2, XCircle, Download, Trash2, FileText, Clock, Upload } from 'lucide-react'
import { useQuery } from '@tanstack/react-query'
import { listAdminTenantArchives, restoreAdminTenantArchive, importAdminTenantArchive, deleteAdminTenantArchive } from '@/lib/api/tenant-lifecycle'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'

export function ArchivesPage() {
  const { has } = useAdminPermissions()
  const canRestore = has('ORGANIZATION_RESTORE')
  const canPurge = has('ORGANIZATION_PURGE')
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'READY' | 'FAILED' | 'EXPIRED'>('ALL')
  const [importOpen, setImportOpen] = useState(false)
  const [restoreTarget, setRestoreTarget] = useState<{ id: string; name: string; slug: string } | null>(null)
  const [restoreForm, setRestoreForm] = useState<{ targetSlug: string; reason: string }>({ targetSlug: '', reason: '' })
  const [deleteTarget, setDeleteTarget] = useState<{ id: string; name: string } | null>(null)
  const [importFile, setImportFile] = useState<File | null>(null)
  const [importSlug, setImportSlug] = useState('')
  const [importPassword, setImportPassword] = useState('')
  const [importCode, setImportCode] = useState('')

  const { push: toast } = useToasts()

  const { data: archives, isLoading, error, refetch } = useQuery({
    queryKey: ['admin-tenant-lifecycle', 'archives'],
    queryFn: listAdminTenantArchives,
  })

  const filteredArchives = (archives ?? []).filter((a) => {
    const matchesSearch =
      !search ||
      (a.organizationName?.toLowerCase().includes(search.toLowerCase()) ?? false) ||
      (a.organizationSlug?.toLowerCase().includes(search.toLowerCase()) ?? false)
    const matchesStatus =
      statusFilter === 'ALL' ||
      (statusFilter === 'READY' && a.status === 'READY') ||
      (statusFilter === 'FAILED' && a.status === 'FAILED') ||
      (statusFilter === 'EXPIRED' && a.status === 'EXPIRED')
    return matchesSearch && matchesStatus
  })

  const handleRestore = async () => {
    if (!restoreTarget) return
    try {
      await restoreAdminTenantArchive(restoreTarget.id, { targetSlug: restoreForm.targetSlug || undefined, reason: restoreForm.reason || undefined })
      toast(`Organization "${restoreTarget.name}" restored.`, 'ok')
      await refetch()
      setRestoreTarget(null)
      setRestoreForm({ targetSlug: '', reason: '' })
    } catch (err: any) {
      toast(err?.message ?? 'Failed to restore archive.', 'danger')
    }
  }

  const handleDeleteArchive = async () => {
    if (!deleteTarget?.id) return
    try {
      await deleteAdminTenantArchive(deleteTarget.id)
      toast(`Archive "${deleteTarget.name}" deleted.`, 'ok')
      await refetch()
      setDeleteTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to delete archive.', 'danger')
    }
  }

  const handleImport = async () => {
    if (!importFile) return
    try {
      await importAdminTenantArchive(importFile, importSlug, importPassword, importCode || undefined)
      toast('Archive imported and organization restored.', 'ok')
      await refetch()
      setImportOpen(false)
      setImportFile(null)
      setImportSlug('')
      setImportPassword('')
      setImportCode('')
    } catch (err: any) {
      toast(err?.message ?? 'Failed to import archive.', 'danger')
    }
  }

  const columns: Column<{ id: string; organizationName: string; organizationSlug: string; status: string; sizeBytes?: number | null; createdAt?: string | null; purgedAt?: string | null; slugReservedUntil?: string | null }>[] = [
    {
      header: 'Organization',
      primary: true,
      cell: (row) => (
        <div>
          <div className="font-medium text-ink">{row.organizationName ?? 'Untitled'}</div>
          <p className="text-xs text-ink-3">slug: {row.organizationSlug ?? '-'}</p>
        </div>
      ),
    },
    {
      header: 'Status',
      cell: (row) => {
        const tone = row.status === 'READY' ? 'ok' : row.status === 'FAILED' ? 'danger' : 'warn'
        return <Badge tone={tone}>{row.status ?? 'UNKNOWN'}</Badge>
      },
    },
    {
      header: 'Created',
      cell: (row) => row.createdAt ? <span className="text-sm text-ink-2">{new Date(row.createdAt).toLocaleDateString()}</span> : <span className="text-sm text-ink-3">—</span>,
    },
    {
      header: 'Size',
      cell: (row) => row.sizeBytes ? <span className="text-sm text-ink-2">${(row.sizeBytes / 1024 / 1024).toFixed(2)} MB</span> : <span className="text-sm text-ink-3">—</span>,
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          {canRestore && row.status === 'READY' && (
            <Button variant="ghost" size="sm" onClick={() => { setRestoreTarget({ id: row.id, name: row.organizationName ?? '', slug: row.organizationSlug ?? '' }) }} title="Restore">
              <CheckCircle2 className="h-4 w-4" />
            </Button>
          )}
          {canPurge && (
            <Button variant="ghost" size="sm" onClick={() => { setDeleteTarget({ id: row.id, name: row.organizationName ?? '' }) }} title="Delete archive forever">
              <Trash2 className="h-4 w-4 text-danger" />
            </Button>
          )}
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Deleted School Archives"
        description="Restorable archives of deleted school tenants. Archives are kept for 90 days after purge, then securely deleted."
        actions={canRestore ? (
          <Button onClick={() => setImportOpen(true)}><Upload className="h-4 w-4 mr-1.5" />Import ZIP</Button>
        ) : undefined}
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      <Card className="p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1 max-w-md">
            <Archive className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search by organization name or slug..."
              className="pl-9"
            />
          </div>
          <div className="flex items-center gap-2">
            <span className="text-xs font-medium text-ink-3">Status:</span>
            <Select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as any)}
              className="w-36"
            >
              <option value="ALL">All Archives</option>
              <option value="READY">Ready</option>
              <option value="FAILED">Failed</option>
              <option value="EXPIRED">Expired</option>
            </Select>
          </div>
          <Button variant="secondary" size="sm" onClick={() => refetch()}><RefreshCw className="h-4 w-4 mr-1" />Refresh</Button>
        </div>
      </Card>

      {filteredArchives.length === 0 && !isLoading ? (
        <EmptyState
          title="No deleted school archives"
          description={search ? 'Try adjusting your search criteria.' : 'There are no restorable archives for deleted schools.'}
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredArchives}
          loading={isLoading}
          rowKey={(r) => r.id}
        />
      )}

      {/* Restore Confirmation Dialog */}
      <Modal
        open={!!restoreTarget}
        onOpenChange={(open) => { if (!open) setRestoreTarget(null) }}
        title={`Restore ${restoreTarget?.name}`}
        description={`Restore archived data for ${restoreTarget?.name ?? ''} (${restoreTarget?.slug ?? ''}).`}
        size="sm"
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setRestoreTarget(null)}>Cancel</Button>
            {canRestore && <Button onClick={handleRestore} disabled={!restoreTarget}>Restore School</Button>}
          </div>
        }
      >
        <div className="mt-4 space-y-4">
          <div className="rounded-lg bg-surface-2 p-3 text-xs space-y-1.5 text-ink-2">
            <p className="font-medium text-ink">Optional override:</p>
            <p>• Enter a new slug if the original address is already taken. The restored school will use <code>slug-restored</code> if the original is claimed.</p>
            <p>• All data, users, and links from the archive come back under the restored school.</p>
          </div>
          <div className="space-y-3">
            <Field id="restore-target-slug" label="Restore slug (optional)" hint="Leave blank to keep original slug">
              {(a) => <Input {...a} value={restoreForm.targetSlug} onChange={(e) => setRestoreForm({ ...restoreForm, targetSlug: e.target.value })} />}
            </Field>
            <Field id="restore-reason" label="Reason (optional)">
              {(a) => <Input {...a} value={restoreForm.reason} onChange={(e) => setRestoreForm({ ...restoreForm, reason: e.target.value })} />}
            </Field>
          </div>
        </div>
      </Modal>

      {/* Delete Archive Confirmation Dialog */}
      <ConfirmDialog
        open={!!deleteTarget}
        onOpenChange={(open) => !open && setDeleteTarget(null)}
        title={`Delete archive ${deleteTarget?.name}`}
        description={
          <div className="space-y-2 text-sm">
            <p>
              Permanently delete the restorable archive for <strong>{deleteTarget?.name}</strong>.
            </p>
            <div className="rounded-lg bg-danger-soft p-3 text-xs text-danger">
              <p className="font-medium">Irreversible. The tombstone and platform audit trail remain.</p>
            </div>
          </div>
        }
        confirmLabel={deleteTarget ? 'Delete Archive' : 'Delete'}
        danger
        onConfirm={handleDeleteArchive}
      />

      {/* Import ZIP Dialog */}
      <Modal
        open={importOpen}
        onOpenChange={setImportOpen}
        title="Import Data Archive"
        description="Upload a ZIP archive previously downloaded from a school's data export. The school will be restored from the archive contents."
        size="lg"
        footer={
          <>
            <Button variant="secondary" onClick={() => setImportOpen(false)} disabled={!importFile || importFile.size === 0}>Cancel</Button>
            {canRestore && <Button onClick={handleImport} disabled={!importFile || importFile.size === 0}>Import Archive</Button>}
          </>
        }
      >
        <form className="space-y-4">
          <Field id="import-file" label="Archive ZIP file" required error={!importFile ? 'Select a ZIP archive to import.' : undefined}>
            {(a) => (
              <div className="flex items-center gap-3">
                <Input {...a} type="file" accept=".zip" onChange={(e) => { setImportFile(e.target.files?.[0] ?? null) }} />
                <span className="text-xs text-ink-3">{importFile ? importFile.name : 'No file selected'}</span>
              </div>
            )}
          </Field>
          <Field id="import-confirm-slug" label="Confirm school slug" required hint="Typed confirmation of the school address to restore">
            {(a) => <Input {...a} value={importSlug} onChange={(e) => setImportSlug(e.target.value)} placeholder="oakridge" />}
          </Field>
          <Field id="import-password" label="Administrator password" required>
            {(a) => <Input {...a} type="password" value={importPassword} onChange={(e) => setImportPassword(e.target.value)} />}
          </Field>
          <Field id="import-2fa-code" label="2FA code (if enabled)" hint="Only if the account has two-factor authentication.">
            {(a) => <Input {...a} type="text" value={importCode} onChange={(e) => setImportCode(e.target.value)} />}
          </Field>
          <div className="rounded-lg bg-info-soft p-3 text-xs text-info-2">
            <p className="font-medium text-info">Import notes:</p>
            <p className="mt-1">• The archive must have been exported from this platform.</p>
            <p className="mt-1">• Password hashes are included so users can sign in with their existing credentials.</p>
            <p className="mt-1">• Two-factor authentication is forced off after restore; users must re-enrol.</p>
          </div>
        </form>
      </Modal>
    </div>
  )
}
