import { useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { Plus, Search } from 'lucide-react'
import { useDebounced } from '@/hooks/use-debounced'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { usePlan } from '@/lib/api/subscription'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { useLocale } from '@/features/settings/brand-context'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { formatBytes } from '@/features/support/support-model'
import { getListAssetQueryKey, getUsageQueryKey, useDeleteAsset, useListAsset, useUsage } from '@/lib/api/generated/endpoints/asset-controller/asset-controller'
import type { AssetResponse, ListAssetCategory, ListAssetParams } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Badge, Card, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { AssetDetailDialog } from './asset-detail-dialog'
import { downloadAsset } from './asset-files'
import { assetTitle, canDeleteAsset, CATEGORIES, categoryLabel, usageTone, usedFraction } from './files-model'
import { UploadDialog } from './upload-dialog'

const PAGE = 20

function StorageCard() {
  const q = useUsage({ query: { retry: false } })
  const used = q.data?.usedBytes, limit = q.data?.limitBytes
  const f = usedFraction(used, limit)
  if (q.isError || (!q.isPending && used == null)) return null
  const tone = f == null ? 'bg-brand' : usageTone(f) === 'danger' ? 'bg-danger' : usageTone(f) === 'warn' ? 'bg-warn' : 'bg-brand'
  // Both figures come from the backend /assets/usage response; no separate frontend calculation.
  const available = used != null && limit != null ? Math.max(0, limit - used) : null
  return (
    <Card className="mb-4 p-4">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <p className="text-sm font-medium text-ink">Storage</p>
        <p className="text-sm text-ink-2">{q.isPending ? 'Checking...' : limit ? `${formatBytes(used)} of ${formatBytes(limit)} used` : `${formatBytes(used)} used`}</p>
      </div>
      {!q.isPending && available != null && <p className="mt-1 text-xs text-ink-3">{formatBytes(available)} available</p>}
      {f != null && <div className="mt-2 h-2 overflow-hidden rounded-full bg-surface-2" role="progressbar" aria-label="Storage used" aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(f * 100)}><div className={`h-full rounded-full ${tone}`} style={{ width: `${Math.round(f * 100)}%` }} /></div>}
    </Card>
  )
}

export function FilesPage() {
  const { has } = usePermissions()
  const plan = usePlan()
  const { dateTime } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const del = useDeleteAsset()
  const [search, setSearch] = useState(''), [category, setCategory] = useState(''), [page, setPage] = useState(0)
  const [uploading, setUploading] = useState(false), [viewing, setViewing] = useState<string | null>(null), [removing, setRemoving] = useState<AssetResponse | null>(null)
  const q = useDebounced(search.trim())
  const storageFull = plan.remaining(ENTITLEMENTS.STORAGE_LIMIT_MB) === 0
  const canUpload = has('ASSET_UPLOAD') && plan.allows(ENTITLEMENTS.ASSET_UPLOAD) && !storageFull
  const canDelete = has('ASSET_DELETE')

  const params: ListAssetParams = {
    ...(q ? { q } : {}),
    ...(category ? { category: category as ListAssetCategory } : {}),
    pageable: { page, size: PAGE },
  }
  const list = useListAsset(params, { query: { placeholderData: keepPreviousData, retry: false } })
  const rows = list.data?.content ?? []
  const filtered = !!(q || category)
  const change = <T,>(set: (v: T) => void) => (v: T) => { set(v); setPage(0) }

  const columns: Column<AssetResponse>[] = [
    { header: 'Name', primary: true, cell: (a) => <span><span className="font-medium text-ink">{assetTitle(a)}</span>{a.schoolLogo && <> <Badge tone="brand">School logo</Badge></>}{a.name && a.fileName && a.name !== a.fileName && <span className="block text-xs text-ink-3">{a.fileName}</span>}</span> },
    { header: 'Category', cell: (a) => categoryLabel(a.category) },
    { header: 'Size', cell: (a) => formatBytes(a.sizeBytes) },
    { header: 'Uploaded', cell: (a) => <span>{dateTime(a.createdAt)}{a.uploadedBy?.name && <span className="block text-xs text-ink-3">{a.uploadedBy.name}</span>}</span> },
    {
      header: '', className: 'w-10 text-right', cell: (a) => (
        <RowMenu label={assetTitle(a)} actions={[
          { label: 'View details', onSelect: () => setViewing(a.id ?? null) },
          { label: 'Download', onSelect: () => void run(() => downloadAsset(a)) },
          { label: 'Delete', danger: true, separatorBefore: true, hidden: !(canDelete && canDeleteAsset(a)), onSelect: () => setRemoving(a) },
        ]} />
      ),
    },
  ]

  return (
    <>
      <PageHeader title="Files" description="Documents and images stored for your school."
        actions={canUpload ? <Button onClick={() => setUploading(true)}><Plus className="h-4 w-4" aria-hidden />Upload a file</Button> : undefined} />
      {has('ASSET_UPLOAD') && !plan.allows(ENTITLEMENTS.ASSET_UPLOAD) && (
        <p className="mb-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">File uploads are not included in your plan. Upgrade to unlock them.</p>
      )}
      {has('ASSET_UPLOAD') && plan.allows(ENTITLEMENTS.ASSET_UPLOAD) && storageFull && (
        <p className="mb-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">Your plan's file storage is full. Free up space or view your plan for more capacity.</p>
      )}
      <StorageCard />
      <div className="mb-4 grid gap-3 sm:grid-cols-[1fr_14rem]">
        <div className="relative">
          <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-ink-3" aria-hidden />
          <Input aria-label="Search files" placeholder="Search by name" className="pl-9" value={search} onChange={(e) => change(setSearch)(e.target.value)} />
        </div>
        <Select aria-label="Category" value={category} onChange={(e) => change(setCategory)(e.target.value)} placeholder="All categories">{CATEGORIES.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}</Select>
      </div>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title={filtered ? 'No files match' : 'No files yet'} description={filtered ? 'Try a different search or category.' : canUpload ? 'Upload a file and it will be listed here.' : 'Files that are uploaded will be listed here.'} />
        : (
          <div className={list.isPlaceholderData ? 'opacity-60' : undefined}>
            <DataTable columns={columns} rows={rows} rowKey={(a) => a.id ?? ''} loading={list.isPending} onRowClick={(a) => setViewing(a.id ?? null)} rowLabel={(a) => `Open ${assetTitle(a)}`} />
            <Pagination page={page} meta={list.data?.page} size={PAGE} onPage={setPage} />
          </div>
        )}
      <UploadDialog open={uploading} onOpenChange={setUploading} />
      <AssetDetailDialog assetId={viewing} onClose={() => setViewing(null)} canDelete={canDelete} onDelete={(a) => { setViewing(null); setRemoving(a) }} />
      <ConfirmDialog open={!!removing} onOpenChange={(o) => !o && setRemoving(null)} danger title="Delete this file?" confirmLabel="Delete file"
        description={removing ? `"${assetTitle(removing)}" will be deleted. Anything that still uses the file may lose it.` : ''}
        onConfirm={async () => { const t = removing; if (!t?.id) return; await run(async () => { await del.mutateAsync({ assetId: t.id! }); await refresh(getListAssetQueryKey(), getUsageQueryKey()) }, 'File deleted.') }} />
    </>
  )
}
