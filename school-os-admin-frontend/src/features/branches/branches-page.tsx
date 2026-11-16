import { useState } from 'react'
import { GitBranch, Building2, Search, MapPin, Clock, Eye, Layers } from 'lucide-react'
import {
  useGetAllPlatformBranches,
  useGetPlatformBranchById,
  useGetBranchesByOrganization,
} from '@/lib/api/generated/endpoints/platform-branch-manager-controller/platform-branch-manager-controller'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import type { PlatformBranchDetailResponse } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'

export function BranchesPage() {
  const [search, setSearch] = useState('')
  const [selectedOrgId, setSelectedOrgId] = useState<string>('ALL')
  const [detailBranchId, setDetailBranchId] = useState<string | null>(null)

  const orgsQuery = useGetAll()
  const allBranchesQuery = useGetAllPlatformBranches({
    query: { enabled: selectedOrgId === 'ALL' },
  })
  const orgBranchesQuery = useGetBranchesByOrganization(selectedOrgId, {
    query: { enabled: selectedOrgId !== 'ALL' },
  })

  const detailQuery = useGetPlatformBranchById(detailBranchId ?? '', {
    query: { enabled: !!detailBranchId },
  })

  const branches = selectedOrgId === 'ALL' ? allBranchesQuery.data : orgBranchesQuery.data
  const isLoading = selectedOrgId === 'ALL' ? allBranchesQuery.isLoading : orgBranchesQuery.isLoading
  const error = selectedOrgId === 'ALL' ? allBranchesQuery.error : orgBranchesQuery.error
  const refetch = selectedOrgId === 'ALL' ? allBranchesQuery.refetch : orgBranchesQuery.refetch

  const orgMap = new Map((orgsQuery.data ?? []).map((o) => [o.id, o.name]))

  const filteredBranches = (branches ?? []).filter((b) => {
    const matchesSearch =
      !search ||
      (b.name?.toLowerCase().includes(search.toLowerCase()) ?? false) ||
      (b.address?.toLowerCase().includes(search.toLowerCase()) ?? false) ||
      (b.timezone?.toLowerCase().includes(search.toLowerCase()) ?? false)
    return matchesSearch
  })

  const columns: Column<PlatformBranchDetailResponse>[] = [
    {
      header: 'Branch Name',
      primary: true,
      cell: (row) => (
        <div>
          <button
            type="button"
            onClick={() => setDetailBranchId(row.id ?? null)}
            className="text-left font-medium text-ink hover:text-brand hover:underline"
          >
            {row.name ?? 'Main Campus'}
          </button>
          {row.isDefault && (
            <Badge tone="brand" className="ml-2">
              Primary HQ
            </Badge>
          )}
        </div>
      ),
    },
    {
      header: 'Organization',
      cell: (row) => (
        <span className="text-sm text-ink-2">
          {row.organizationId ? orgMap.get(row.organizationId) ?? row.organizationId : '-'}
        </span>
      ),
    },
    {
      header: 'Campus Address',
      cell: (row) => (
        <div className="flex items-center gap-1.5 text-sm text-ink-2">
          <MapPin className="h-3.5 w-3.5 text-ink-3 shrink-0" />
          <span className="truncate max-w-xs">{row.address || 'Address unlisted'}</span>
        </div>
      ),
    },
    {
      header: 'Timezone',
      cell: (row) => (
        <div className="flex items-center gap-1.5 text-sm text-ink-3">
          <Clock className="h-3.5 w-3.5 shrink-0" />
          <span>{row.timezone || 'UTC'}</span>
        </div>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <Button
          variant="ghost"
          size="sm"
          onClick={() => setDetailBranchId(row.id ?? null)}
          title="View Branch Details"
        >
          <Eye className="h-4 w-4" />
        </Button>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="School Branches & Campuses"
        description="Global view of cross-organization campuses, physical locations, and timezones."
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      <Card className="p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search by campus name, address, or timezone..."
              className="pl-9"
            />
          </div>

          <div className="flex items-center gap-2">
            <span className="text-xs font-medium text-ink-3">Organization:</span>
            <Select
              value={selectedOrgId}
              onChange={(e) => setSelectedOrgId(e.target.value)}
              className="w-56"
            >
              <option value="ALL">All Organizations</option>
              {(orgsQuery.data ?? []).map((org) => (
                <option key={org.id} value={org.id}>
                  {org.name}
                </option>
              ))}
            </Select>
          </div>
        </div>
      </Card>

      {filteredBranches.length === 0 && !isLoading ? (
        <EmptyState
          title="No school campuses found"
          description={search ? 'No branches match your current filter query.' : 'Campuses will show up as organizations add their branches.'}
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredBranches}
          loading={isLoading}
          rowKey={(r) => r.id ?? Math.random().toString()}
        />
      )}

      {/* Branch Details Modal */}
      <Modal
        open={!!detailBranchId}
        onOpenChange={(open) => !open && setDetailBranchId(null)}
        title={detailQuery.data?.name ?? 'Branch Campus Details'}
        description={`Branch ID: ${detailQuery.data?.id ?? detailBranchId}`}
        footer={
          <Button variant="secondary" onClick={() => setDetailBranchId(null)}>
            Close
          </Button>
        }
      >
        <div className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Owning Organization</span>
              <p className="font-semibold text-ink">
                {detailQuery.data?.organizationId
                  ? orgMap.get(detailQuery.data.organizationId) ?? detailQuery.data.organizationId
                  : '-'}
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Campus Designation</span>
              <div className="mt-1">
                <Badge tone={detailQuery.data?.isDefault ? 'brand' : 'neutral'}>
                  {detailQuery.data?.isDefault ? 'Primary Campus' : 'Sub-Branch Campus'}
                </Badge>
              </div>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Campus Address</span>
              <p className="text-sm font-medium text-ink">
                {detailQuery.data?.address || 'Not specified'}
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Operating Timezone</span>
              <p className="text-sm font-medium text-ink">
                {detailQuery.data?.timezone || 'UTC'}
              </p>
            </div>
          </div>
        </div>
      </Modal>
    </div>
  )
}

