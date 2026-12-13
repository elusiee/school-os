import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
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
  MailCheck,
  KeyRound,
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
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { resetUserTwoFactor, unverifyUserEmail, verifyUserEmail } from '@/lib/api/user-access'

type AdminUser = PlatformUserDetailResponse & {
  emailVerified?: boolean
  twoFactorEnabled?: boolean
}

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
  const [verifyTarget, setVerifyTarget] = useState<AdminUser | null>(null)
  const [unverifyTarget, setUnverifyTarget] = useState<AdminUser | null>(null)
  const [resetTarget, setResetTarget] = useState<AdminUser | null>(null)

  const { push: toast } = useToasts()
  const { has } = useAdminPermissions()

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
  const verifyMutation = useMutation({
    mutationFn: (userId: string) => verifyUserEmail(userId),
  })
  const unverifyMutation = useMutation({
    mutationFn: (userId: string) => unverifyUserEmail(userId),
  })
  const resetTwoFactorMutation = useMutation({
    mutationFn: (userId: string) => resetUserTwoFactor(userId),
  })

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

  const handleVerifyEmail = async () => {
    if (!verifyTarget?.id) return
    try {
      await verifyMutation.mutateAsync(verifyTarget.id)
      toast('Email address marked as verified.', 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllUsersQueryKey() })
      setDetailUserId(null)
      setVerifyTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to verify email address.', 'danger')
    }
  }

  const handleUnverifyEmail = async () => {
    if (!unverifyTarget?.id) return
    try {
      await unverifyMutation.mutateAsync(unverifyTarget.id)
      toast('Email address marked as unverified.', 'neutral')
      queryClient.invalidateQueries({ queryKey: getGetAllUsersQueryKey() })
      setDetailUserId(null)
      setUnverifyTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to unverify email address.', 'danger')
    }
  }

  const handleResetTwoFactor = async () => {
    if (!resetTarget?.id) return
    try {
      await resetTwoFactorMutation.mutateAsync(resetTarget.id)
      toast('Two-factor authentication reset. The user can enroll again.', 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllUsersQueryKey() })
      setDetailUserId(null)
      setResetTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to reset two-factor authentication.', 'danger')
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

  const totalUsers = (users ?? []).length
  const activeUsers = (users ?? []).filter((u) => u.isActive === true).length
  const suspendedUsers = (users ?? []).filter((u) => u.isActive === false).length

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

          {has('USER_MANAGE') && (row as AdminUser).emailVerified === false && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setVerifyTarget(row as AdminUser)}
              title="Verify Email"
              className="text-brand hover:text-brand"
            >
              <MailCheck className="h-4 w-4" />
            </Button>
          )}
          {has('USER_MANAGE') && (row as AdminUser).emailVerified === true && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setUnverifyTarget(row as AdminUser)}
              title="Unverify Email"
              className="text-warn hover:text-warn"
            >
              <Mail className="h-4 w-4" />
            </Button>
          )}

          {has('USER_MANAGE') && (row as AdminUser).twoFactorEnabled === true && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setResetTarget(row as AdminUser)}
              title="Reset 2FA"
              className="text-warn hover:text-warn"
            >
              <KeyRound className="h-4 w-4" />
            </Button>
          )}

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

      <div className="grid gap-4 sm:grid-cols-3">
        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Total school users</p>
          <p className="mt-2 text-2xl font-semibold text-ink">{isLoading ? '—' : totalUsers}</p>
          <p className="mt-1 text-xs text-ink-3">All users across school tenants</p>
        </Card>
        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Active</p>
          <p className="mt-2 text-2xl font-semibold text-ok">{isLoading ? '—' : activeUsers}</p>
          <p className="mt-1 text-xs text-ink-3">Accounts currently active</p>
        </Card>
        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Suspended</p>
          <p className="mt-2 text-2xl font-semibold text-danger">{isLoading ? '—' : suspendedUsers}</p>
          <p className="mt-1 text-xs text-ink-3">Accounts currently suspended</p>
        </Card>
      </div>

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

      <div className="flex items-center justify-between gap-3">
        <p className="text-sm text-ink-3">
          {isLoading ? 'Loading users…' : `Showing ${filteredUsers.length} of ${totalUsers} users`}
        </p>
      </div>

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
          <div className="flex flex-wrap items-center gap-2">
            {has('USER_MANAGE') && detailQuery.data && !(detailQuery.data as AdminUser).emailVerified && (
              <Button variant="secondary" onClick={() => setVerifyTarget(detailQuery.data as AdminUser)}>
                <MailCheck className="h-4 w-4" aria-hidden /> Verify email
              </Button>
            )}
            {has('USER_MANAGE') && detailQuery.data && (detailQuery.data as AdminUser).emailVerified && (
              <Button variant="secondary" onClick={() => setUnverifyTarget(detailQuery.data as AdminUser)}>
                <Mail className="h-4 w-4" aria-hidden /> Unverify email
              </Button>
            )}
            {has('USER_MANAGE') && detailQuery.data && (detailQuery.data as AdminUser).twoFactorEnabled && (
              <Button variant="secondary" onClick={() => setResetTarget(detailQuery.data as AdminUser)}>
                <KeyRound className="h-4 w-4" aria-hidden /> Reset 2FA
              </Button>
            )}
            <Button variant="secondary" onClick={() => setDetailUserId(null)}>
              Close
            </Button>
          </div>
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
              <span className="text-xs text-ink-3">Email Verification</span>
              <div className="mt-1">
                <Badge tone={(detailQuery.data as AdminUser | undefined)?.emailVerified ? 'ok' : 'warn'}>
                  {(detailQuery.data as AdminUser | undefined)?.emailVerified ? 'Verified' : 'Not verified'}
                </Badge>
              </div>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Two-Factor Authentication</span>
              <div className="mt-1">
                <Badge tone={(detailQuery.data as AdminUser | undefined)?.twoFactorEnabled ? 'brand' : 'neutral'}>
                  {(detailQuery.data as AdminUser | undefined)?.twoFactorEnabled ? 'Enabled' : 'Not enabled'}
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

      {/* Manual email verification */}
      <ConfirmDialog
        open={!!verifyTarget}
        onOpenChange={(open) => !open && setVerifyTarget(null)}
        title="Verify User Email"
        description={
          <>
            Mark <strong>{verifyTarget?.email}</strong> as verified? Use this only after you have confirmed the
            account belongs to this person. Any outstanding verification link will be invalidated.
          </>
        }
        confirmLabel="Verify email"
        onConfirm={handleVerifyEmail}
      />

      {/* Manual email unverify */}
      <ConfirmDialog
        open={!!unverifyTarget}
        onOpenChange={(open) => !open && setUnverifyTarget(null)}
        title="Unverify User Email"
        description={
          <>
            Mark <strong>{unverifyTarget?.email}</strong> as unverified? The user will be blocked from logging in
            until they complete a fresh verification link.
          </>
        }
        confirmLabel="Unverify email"
        danger
        onConfirm={handleUnverifyEmail}
      />

      {/* Manual 2FA reset */}
      <ConfirmDialog
        open={!!resetTarget}
        onOpenChange={(open) => !open && setResetTarget(null)}
        title="Reset User Two-Factor Authentication"
        description={
          <>
            Clear 2FA for <strong>{resetTarget?.email}</strong>? This removes their authenticator and recovery codes
            so they can enroll again. Confirm the person's identity before continuing.
          </>
        }
        confirmLabel="Reset 2FA"
        danger
        onConfirm={handleResetTwoFactor}
      />
    </div>
  )
}

