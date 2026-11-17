import { useState } from 'react'
import {
  Users,
  Search,
  CheckCircle2,
  XCircle,
  Eye,
  Edit2,
  Mail,
  Phone,
  Building2,
  Shield,
} from 'lucide-react'
import {
  useGetAllUsers,
  useGetUserById,
  usePatchUser,
  useSuspendUser,
  useActivateUser,
  getGetAllUsersQueryKey,
} from '@/lib/api/generated/endpoints/platform-user-manager-controller/platform-user-manager-controller'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import type { PlatformUserDetailResponse, PlatformUserPatchRequest } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'

export function UsersPage() {
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'ACTIVE' | 'INACTIVE'>('ALL')
  const [selectedOrgId, setSelectedOrgId] = useState<string>('ALL')

  // Modals state
  const [detailUserId, setDetailUserId] = useState<string | null>(null)
  const [editUser, setEditUser] = useState<PlatformUserDetailResponse | null>(null)
  const [editForm, setEditForm] = useState<PlatformUserPatchRequest>({})
  const [suspendTarget, setSuspendTarget] = useState<PlatformUserDetailResponse | null>(null)
  const [activateTarget, setActivateTarget] = useState<PlatformUserDetailResponse | null>(null)

  const { push: toast } = useToasts()

  // Queries
  const { data: users, isLoading, error, refetch } = useGetAllUsers()
  const { data: orgs } = useGetAll()
  const detailQuery = useGetUserById(detailUserId ?? '', {
    query: { enabled: !!detailUserId },
  })

  // Mutations
  const patchMutation = usePatchUser()
  const suspendMutation = useSuspendUser()
  const activateMutation = useActivateUser()

  const orgMap = new Map((orgs ?? []).map((o) => [o.id, o.name]))

  const handleEditOpen = (user: PlatformUserDetailResponse) => {
    setEditUser(user)
    setEditForm({
      firstName: user.firstName ?? '',
      lastName: user.lastName ?? '',
      email: user.email ?? '',
      phone: user.phone ?? '',
    })
  }

  const handleEditSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!editUser?.id) return

    try {
      await patchMutation.mutateAsync({
        userId: editUser.id,
        data: editForm,
      })
      toast(`User ${editForm.firstName || ''} updated successfully.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllUsersQueryKey() })
      setEditUser(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to update user profile.', 'danger')
    }
  }

  const handleSuspend = async () => {
    if (!suspendTarget?.id) return
    try {
      await suspendMutation.mutateAsync({ userId: suspendTarget.id })
      toast(`User account suspended.`, 'neutral')
      queryClient.invalidateQueries({ queryKey: getGetAllUsersQueryKey() })
      setSuspendTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to suspend user.', 'danger')
    }
  }

  const handleActivate = async () => {
    if (!activateTarget?.id) return
    try {
      await activateMutation.mutateAsync({ userId: activateTarget.id })
      toast(`User account activated.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllUsersQueryKey() })
      setActivateTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to activate user.', 'danger')
    }
  }

  const filteredUsers = (users ?? []).filter((u) => {
    const matchesSearch =
      !search ||
      (`${u.firstName ?? ''} ${u.lastName ?? ''}`.toLowerCase().includes(search.toLowerCase())) ||
      (u.email?.toLowerCase().includes(search.toLowerCase()) ?? false) ||
      (u.phone?.toLowerCase().includes(search.toLowerCase()) ?? false)

    const matchesStatus =
      statusFilter === 'ALL' ||
      (statusFilter === 'ACTIVE' && u.isActive === true) ||
      (statusFilter === 'INACTIVE' && u.isActive === false)

    const matchesOrg = selectedOrgId === 'ALL' || u.organizationId === selectedOrgId

    return matchesSearch && matchesStatus && matchesOrg
  })

  const columns: Column<PlatformUserDetailResponse>[] = [
    {
      header: 'Full Name',
      primary: true,
      cell: (row) => (
        <div>
          <button
            type="button"
            onClick={() => setDetailUserId(row.id ?? null)}
            className="text-left font-medium text-ink hover:text-brand hover:underline"
          >
            {row.firstName || row.lastName ? `${row.firstName ?? ''} ${row.lastName ?? ''}`.trim() : 'Unnamed User'}
          </button>
          <p className="text-xs text-ink-3">{row.email ?? '-'}</p>
        </div>
      ),
    },
    {
      header: 'School Organization',
      cell: (row) => (
        <span className="text-sm text-ink-2">
          {row.organizationId ? orgMap.get(row.organizationId) ?? row.organizationId : 'Global'}
        </span>
      ),
    },
    {
      header: 'Contact Phone',
      cell: (row) => <span className="text-sm text-ink-3">{row.phone || '-'}</span>,
    },
    {
      header: 'Status',
      cell: (row) => (
        <Badge tone={row.isActive ? 'ok' : 'danger'}>
          {row.isActive ? 'Active' : 'Suspended'}
        </Badge>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          <Button
            variant="ghost"
            size="sm"
            onClick={() => setDetailUserId(row.id ?? null)}
            title="View Details"
          >
            <Eye className="h-4 w-4" />
          </Button>

          <Button
            variant="ghost"
            size="sm"
            onClick={() => handleEditOpen(row)}
            title="Edit User"
          >
            <Edit2 className="h-4 w-4" />
          </Button>

          {row.isActive ? (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setSuspendTarget(row)}
              title="Suspend User"
              className="text-danger hover:text-danger"
            >
              <XCircle className="h-4 w-4" />
            </Button>
          ) : (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setActivateTarget(row)}
              title="Activate User"
              className="text-ok hover:text-ok"
            >
              <CheckCircle2 className="h-4 w-4" />
            </Button>
          )}
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="School Users & Staff Directory"
        description="Global search across all multi-tenant schools: teachers, principals, staff, and account statuses."
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      <Card className="p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search by user name, email, or telephone..."
              className="pl-9"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Select
              value={selectedOrgId}
              onChange={(e) => setSelectedOrgId(e.target.value)}
              className="w-48"
            >
              <option value="ALL">All Organizations</option>
              {(orgs ?? []).map((org) => (
                <option key={org.id} value={org.id}>
                  {org.name}
                </option>
              ))}
            </Select>

            <Select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as any)}
              className="w-32"
            >
              <option value="ALL">All Status</option>
              <option value="ACTIVE">Active</option>
              <option value="INACTIVE">Suspended</option>
            </Select>
          </div>
        </div>
      </Card>

      {filteredUsers.length === 0 && !isLoading ? (
        <EmptyState
          title="No users found"
          description={search ? 'No users matched your query filters.' : 'Users will be registered as school tenants onboard staff.'}
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredUsers}
          loading={isLoading}
          rowKey={(r) => r.id ?? Math.random().toString()}
        />
      )}

      {/* User Details Modal */}
      <Modal
        open={!!detailUserId}
        onOpenChange={(open) => !open && setDetailUserId(null)}
        title={
          detailQuery.data?.firstName || detailQuery.data?.lastName
            ? `${detailQuery.data?.firstName ?? ''} ${detailQuery.data?.lastName ?? ''}`
            : 'School User Profile'
        }
        description={`User ID: ${detailQuery.data?.id ?? detailUserId}`}
        footer={
          <Button variant="secondary" onClick={() => setDetailUserId(null)}>
            Close
          </Button>
        }
      >
        <div className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">School Organization</span>
              <p className="font-semibold text-ink">
                {detailQuery.data?.organizationId
                  ? orgMap.get(detailQuery.data.organizationId) ?? detailQuery.data.organizationId
                  : 'Platform Wide'}
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Account Status</span>
              <div className="mt-1">
                <Badge tone={detailQuery.data?.isActive ? 'ok' : 'danger'}>
                  {detailQuery.data?.isActive ? 'Active Account' : 'Suspended Account'}
                </Badge>
              </div>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Email Address</span>
              <p className="font-medium text-ink">{detailQuery.data?.email ?? '-'}</p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Phone Number</span>
              <p className="font-medium text-ink">{detailQuery.data?.phone ?? '-'}</p>
            </div>
          </div>
        </div>
      </Modal>

      {/* Edit User Modal */}
      <Modal
        open={!!editUser}
        onOpenChange={(open) => !open && setEditUser(null)}
        title="Edit User Profile"
        description="Update personal identification and contact coordinates."
        footer={
          <>
            <Button variant="secondary" onClick={() => setEditUser(null)} disabled={patchMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleEditSubmit} loading={patchMutation.isPending}>
              Save Profile Changes
            </Button>
          </>
        }
      >
        <form onSubmit={handleEditSubmit} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="editFirstName" label="First Name" required>
              {(a) => (
                <Input
                  {...a}
                  value={editForm.firstName ?? ''}
                  onChange={(e) => setEditForm((p) => ({ ...p, firstName: e.target.value }))}
                />
              )}
            </Field>

            <Field id="editLastName" label="Last Name" required>
              {(a) => (
                <Input
                  {...a}
                  value={editForm.lastName ?? ''}
                  onChange={(e) => setEditForm((p) => ({ ...p, lastName: e.target.value }))}
                />
              )}
            </Field>
          </div>

          <Field id="editEmail" label="Email Address">
            {(a) => (
              <Input
                {...a}
                type="email"
                value={editForm.email ?? ''}
                onChange={(e) => setEditForm((p) => ({ ...p, email: e.target.value }))}
              />
            )}
          </Field>

          <Field id="editPhone" label="Contact Telephone">
            {(a) => (
              <Input
                {...a}
                value={editForm.phone ?? ''}
                onChange={(e) => setEditForm((p) => ({ ...p, phone: e.target.value }))}
              />
            )}
          </Field>
        </form>
      </Modal>

      {/* Suspend Confirmation Dialog */}
      <ConfirmDialog
        open={!!suspendTarget}
        onOpenChange={(open) => !open && setSuspendTarget(null)}
        title="Suspend User Account"
        description={
          <>
            Suspend access for <strong>{suspendTarget?.firstName} {suspendTarget?.lastName}</strong> ({suspendTarget?.email})?
            The user will be blocked from logging into the school system.
          </>
        }
        confirmLabel="Suspend User"
        danger
        onConfirm={handleSuspend}
      />

      {/* Activate Confirmation Dialog */}
      <ConfirmDialog
        open={!!activateTarget}
        onOpenChange={(open) => !open && setActivateTarget(null)}
        title="Activate User Account"
        description={
          <>
            Restore login capability for <strong>{activateTarget?.firstName} {activateTarget?.lastName}</strong>?
          </>
        }
        confirmLabel="Activate User"
        onConfirm={handleActivate}
      />
    </div>
  )
}

