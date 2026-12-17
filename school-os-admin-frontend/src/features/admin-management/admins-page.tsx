import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import {
  ShieldCheck,
  Plus,
  Search,
  CheckCircle2,
  XCircle,
  Eye,
  KeyRound,
  Mail,
  User,
} from 'lucide-react'
import {
  useGetAllAdmins,
  useCreateAdmin,
  useSuspendAdmin,
  useActivateAdmin,
  useGetAllRoles,
  getGetAllAdminsQueryKey,
} from '@/lib/api/generated/endpoints/platform-admin-manager-controller/platform-admin-manager-controller'
import type { PlatformAdminSummaryResponse, PlatformAdminCreateRequest } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field, PasswordInput } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { resetAdminTwoFactor } from '@/lib/api/user-access'

type AdminRow = PlatformAdminSummaryResponse & { twoFactorEnabled?: boolean }

export function AdminsPage() {
  const [search, setSearch] = useState('')
  const [createOpen, setCreateOpen] = useState(false)
  const [suspendTarget, setSuspendTarget] = useState<PlatformAdminSummaryResponse | null>(null)
  const [activateTarget, setActivateTarget] = useState<PlatformAdminSummaryResponse | null>(null)
  const [reset2faTarget, setReset2faTarget] = useState<AdminRow | null>(null)

  const { push: toast } = useToasts()
  const { has } = useAdminPermissions()
  const canManage = has('ADMIN_MANAGE')

  // Queries
  const { data: admins, isLoading, error, refetch } = useGetAllAdmins()
  const { data: roles } = useGetAllRoles()

  // Mutations
  const createMutation = useCreateAdmin()
  const suspendMutation = useSuspendAdmin()
  const activateMutation = useActivateAdmin()
  const reset2faMutation = useMutation({
    mutationFn: (adminId: string) => resetAdminTwoFactor(adminId),
  })

  // Form state
  const initialForm: PlatformAdminCreateRequest = {
    email: '',
    password: '',
    firstName: '',
    lastName: '',
    roleIds: [],
  }
  const [form, setForm] = useState<PlatformAdminCreateRequest>(initialForm)
  const [formError, setFormError] = useState<string | null>(null)

  const handleRoleToggle = (roleId: string) => {
    setForm((prev) => {
      const exists = prev.roleIds.includes(roleId)
      const next = exists ? prev.roleIds.filter((id) => id !== roleId) : [...prev.roleIds, roleId]
      return { ...prev, roleIds: next }
    })
  }

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!form.email || !form.password || !form.firstName || !form.lastName || form.roleIds.length === 0) {
      setFormError('Please fill in all required fields and assign at least one platform role.')
      return
    }

    try {
      await createMutation.mutateAsync({ data: form })
      toast(`Platform administrator "${form.firstName} ${form.lastName}" invited successfully.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllAdminsQueryKey() })
      setCreateOpen(false)
      setForm(initialForm)
      setFormError(null)
    } catch (err: any) {
      setFormError(err?.message ?? 'Failed to create platform administrator account.')
    }
  }

  const handleSuspend = async () => {
    if (!suspendTarget?.id) return
    try {
      await suspendMutation.mutateAsync({ id: suspendTarget.id })
      toast(`Administrator "${suspendTarget.firstName}" suspended.`, 'neutral')
      queryClient.invalidateQueries({ queryKey: getGetAllAdminsQueryKey() })
      setSuspendTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to suspend administrator.', 'danger')
    }
  }

  const handleActivate = async () => {
    if (!activateTarget?.id) return
    try {
      await activateMutation.mutateAsync({ id: activateTarget.id })
      toast(`Administrator "${activateTarget.firstName}" activated.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllAdminsQueryKey() })
      setActivateTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to activate administrator.', 'danger')
    }
  }

  const handleReset2fa = async () => {
    if (!reset2faTarget?.id) return
    try {
      await reset2faMutation.mutateAsync(reset2faTarget.id)
      toast(`Two-factor authentication reset for "${reset2faTarget.firstName}".`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllAdminsQueryKey() })
      setReset2faTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to reset two-factor authentication.', 'danger')
    }
  }

  const filteredAdmins = (admins ?? []).filter((a) => {
    return (
      !search ||
      `${a.firstName ?? ''} ${a.lastName ?? ''}`.toLowerCase().includes(search.toLowerCase()) ||
      a.email?.toLowerCase().includes(search.toLowerCase()) ||
      a.roleCodes?.some((rc) => rc.toLowerCase().includes(search.toLowerCase()))
    )
  })

  const columns: Column<PlatformAdminSummaryResponse>[] = [
    {
      header: 'Administrator Name',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">
            {row.firstName || row.lastName ? `${row.firstName ?? ''} ${row.lastName ?? ''}`.trim() : 'Admin'}
          </span>
          <p className="text-xs text-ink-3">{row.email}</p>
        </div>
      ),
    },
    {
      header: 'Assigned Platform Roles',
      cell: (row) => (
        <div className="flex flex-wrap gap-1">
          {row.roleCodes?.map((rc) => (
            <Badge key={rc} tone="brand">{rc}</Badge>
          )) ?? <span className="text-xs text-ink-3">None</span>}
        </div>
      ),
    },
    {
      header: 'Last Authentication',
      cell: (row) => (
        <span className="text-xs text-ink-3">
          {row.lastLoginAt ? new Date(row.lastLoginAt).toLocaleString() : 'Never logged in'}
        </span>
      ),
    },
    {
      header: 'Status',
      cell: (row) => (
        <div className="flex flex-wrap gap-1">
          <Badge tone={row.status === 'ACTIVE' ? 'ok' : 'danger'}>
            {row.status ?? 'ACTIVE'}
          </Badge>
          <Badge tone={(row as AdminRow).twoFactorEnabled ? 'brand' : 'neutral'}>
            {(row as AdminRow).twoFactorEnabled ? '2FA on' : '2FA off'}
          </Badge>
        </div>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          {has('ADMIN_MANAGE') && (row as AdminRow).twoFactorEnabled === true && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setReset2faTarget(row as AdminRow)}
              title="Reset Admin 2FA"
              className="text-warn hover:text-warn"
            >
              <KeyRound className="h-4 w-4" />
            </Button>
          )}
          {canManage && (
            row.status === 'ACTIVE' ? (
              <Button
                variant="ghost"
                size="sm"
                onClick={() => setSuspendTarget(row)}
                title="Suspend Admin"
                className="text-danger hover:text-danger"
              >
                <XCircle className="h-4 w-4" />
              </Button>
            ) : (
              <Button
                variant="ghost"
                size="sm"
                onClick={() => setActivateTarget(row)}
                title="Activate Admin"
                className="text-ok hover:text-ok"
              >
                <CheckCircle2 className="h-4 w-4" />
              </Button>
            )
          )}
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Platform Administrators"
        description="Global system administrators with platform-wide privileges, user management, and governance authority."
        actions={canManage ? (
          <Button onClick={() => setCreateOpen(true)}>
            <Plus className="h-4 w-4 mr-1.5" />
            New Administrator
          </Button>
        ) : undefined}
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      <Card className="p-4">
        <div className="relative max-w-md">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
          <Input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search admins by name, email, or role..."
            className="pl-9"
          />
        </div>
      </Card>

      {filteredAdmins.length === 0 && !isLoading ? (
        <EmptyState
          title="No administrators found"
          description={search ? 'No administrators matched your search.' : 'Invite your first platform administrator.'}
          action={canManage ? (
            <Button onClick={() => setCreateOpen(true)} size="sm">
              <Plus className="h-4 w-4 mr-1.5" />
              New Administrator
            </Button>
          ) : undefined}
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredAdmins}
          loading={isLoading}
          rowKey={(r) => r.id ?? r.email ?? Math.random().toString()}
        />
      )}

      {/* Create Admin Modal */}
      <Modal
        open={createOpen}
        onOpenChange={setCreateOpen}
        title="Create Platform Administrator"
        description="Provision a new privileged user to manage platform-wide resources."
        footer={
          <>
            <Button variant="secondary" onClick={() => setCreateOpen(false)} disabled={createMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleCreateSubmit} loading={createMutation.isPending}>
              Create Administrator
            </Button>
          </>
        }
      >
        <form onSubmit={handleCreateSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
              {formError}
            </div>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="adminFirstName" label="First Name" required>
              {(a) => (
                <Input
                  {...a}
                  value={form.firstName}
                  onChange={(e) => setForm((p) => ({ ...p, firstName: e.target.value }))}
                  placeholder="e.g. Alex"
                />
              )}
            </Field>

            <Field id="adminLastName" label="Last Name" required>
              {(a) => (
                <Input
                  {...a}
                  value={form.lastName}
                  onChange={(e) => setForm((p) => ({ ...p, lastName: e.target.value }))}
                  placeholder="e.g. Vance"
                />
              )}
            </Field>
          </div>

          <Field id="adminEmail" label="Corporate Email" required>
            {(a) => (
              <Input
                {...a}
                type="email"
                value={form.email}
                onChange={(e) => setForm((p) => ({ ...p, email: e.target.value }))}
                placeholder="alex.vance@platform.io"
              />
            )}
          </Field>

          <Field id="adminPassword" label="Initial Temporary Password" required hint="Must be at least 8 characters.">
            {(a) => (
              <PasswordInput
                {...a}
                value={form.password}
                onChange={(e) => setForm((p) => ({ ...p, password: e.target.value }))}
                placeholder="••••••••••••"
              />
            )}
          </Field>

          <div className="space-y-2 border-t border-line pt-3">
            <label className="text-sm font-medium text-ink">
              Assign Platform Roles <span className="text-danger">*</span>
            </label>
            <div className="grid gap-2 sm:grid-cols-2">
              {(roles ?? []).map((r) => {
                const checked = form.roleIds.includes(r.id!)
                return (
                  <label
                    key={r.id}
                    className={`flex items-start gap-2.5 rounded-lg border p-3 cursor-pointer transition-colors ${
                      checked
                        ? 'border-brand bg-brand-soft/30'
                        : 'border-line bg-surface hover:bg-surface-2'
                    }`}
                  >
                    <input
                      type="checkbox"
                      checked={checked}
                      onChange={() => handleRoleToggle(r.id!)}
                      className="mt-0.5 rounded border-line text-brand focus:ring-brand"
                    />
                    <div>
                      <p className="text-xs font-semibold text-ink">{r.name}</p>
                      <p className="text-xs text-ink-3 line-clamp-1">{r.description ?? r.code}</p>
                    </div>
                  </label>
                )
              })}
            </div>
          </div>
        </form>
      </Modal>

      {/* Suspend Confirmation Dialog */}
      <ConfirmDialog
        open={!!suspendTarget}
        onOpenChange={(open) => !open && setSuspendTarget(null)}
        title="Suspend Platform Administrator"
        description={
          <>
            Revoke administrative console privileges for <strong>{suspendTarget?.firstName} {suspendTarget?.lastName}</strong> ({suspendTarget?.email})?
          </>
        }
        confirmLabel="Suspend Admin"
        danger
        onConfirm={handleSuspend}
      />

      {/* Activate Confirmation Dialog */}
      <ConfirmDialog
        open={!!activateTarget}
        onOpenChange={(open) => !open && setActivateTarget(null)}
        title="Activate Platform Administrator"
        description={
          <>
            Restore administrative console privileges for <strong>{activateTarget?.firstName} {activateTarget?.lastName}</strong>?
          </>
        }
        confirmLabel="Activate Admin"
        onConfirm={handleActivate}
      />

      {/* Admin 2FA reset confirmation */}
      <ConfirmDialog
        open={!!reset2faTarget}
        onOpenChange={(open) => !open && setReset2faTarget(null)}
        title="Reset Administrator Two-Factor Authentication"
        description={
          <>
            Clear 2FA for <strong>{reset2faTarget?.email}</strong>? They will need to enroll again from Settings →
            Security. Confirm the person's identity before continuing.
          </>
        }
        confirmLabel="Reset 2FA"
        danger
        onConfirm={handleReset2fa}
      />
    </div>
  )
}

