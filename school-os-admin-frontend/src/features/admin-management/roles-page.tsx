import { useState, useEffect } from 'react'
import {
  KeyRound,
  Plus,
  Search,
  CheckCircle2,
  Shield,
  Layers,
  Edit2,
  Lock,
} from 'lucide-react'
import {
  useGetAllRoles,
  useCreateRole,
  useGetAllPermissions,
  useGetRolePermissions,
  useUpdateRolePermissions,
  getGetAllRolesQueryKey,
} from '@/lib/api/generated/endpoints/platform-admin-manager-controller/platform-admin-manager-controller'
import type {
  PlatformRoleResponse,
  PlatformRoleUpsertRequest,
  PlatformPermissionResponse,
} from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field, Textarea } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'

export function RolesPage() {
  const [search, setSearch] = useState('')
  const [createOpen, setCreateOpen] = useState(false)
  const [manageRole, setManageRole] = useState<PlatformRoleResponse | null>(null)
  const [selectedPermIds, setSelectedPermIds] = useState<string[]>([])

  const { push: toast } = useToasts()
  const canManage = useAdminPermissions().has('ADMIN_MANAGE')

  // Queries
  const { data: roles, isLoading, error, refetch } = useGetAllRoles()
  const { data: allPermissions } = useGetAllPermissions()
  const rolePermsQuery = useGetRolePermissions(manageRole?.id ?? '', {
    query: { enabled: !!manageRole?.id },
  })

  // Mutations
  const createMutation = useCreateRole()
  const updatePermsMutation = useUpdateRolePermissions()

  // When opening role permissions, sync the selected permission IDs
  useEffect(() => {
    if (rolePermsQuery.data) {
      setSelectedPermIds(rolePermsQuery.data.map((p) => p.id!).filter(Boolean))
    }
  }, [rolePermsQuery.data])

  // Create form
  const [form, setForm] = useState<PlatformRoleUpsertRequest>({
    name: '',
    code: '',
    description: '',
    permissionIds: [],
  })
  const [formError, setFormError] = useState<string | null>(null)

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!form.name || !form.code) {
      setFormError('Please specify both a role name and a unique uppercase code.')
      return
    }

    try {
      await createMutation.mutateAsync({ data: form })
      toast(`Role "${form.name}" created successfully.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllRolesQueryKey() })
      setCreateOpen(false)
      setForm({ name: '', code: '', description: '', permissionIds: [] })
      setFormError(null)
    } catch (err: any) {
      setFormError(err?.message ?? 'Failed to create platform role.')
    }
  }

  const handleTogglePerm = (permId: string) => {
    setSelectedPermIds((prev) =>
      prev.includes(permId) ? prev.filter((id) => id !== permId) : [...prev, permId]
    )
  }

  const handleSavePermissions = async () => {
    if (!manageRole?.id) return
    if (selectedPermIds.length === 0) {
      toast('A platform role requires at least one assigned authority.', 'danger')
      return
    }

    try {
      await updatePermsMutation.mutateAsync({
        roleId: manageRole.id,
        data: { permissionIds: selectedPermIds },
      })
      toast(`Permissions for "${manageRole.name}" updated.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllRolesQueryKey() })
      setManageRole(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to update role permissions.', 'danger')
    }
  }

  const filteredRoles = (roles ?? []).filter((r) => {
    return (
      !search ||
      r.name?.toLowerCase().includes(search.toLowerCase()) ||
      r.code?.toLowerCase().includes(search.toLowerCase()) ||
      r.description?.toLowerCase().includes(search.toLowerCase())
    )
  })

  // Group all available platform permissions by prefix for clarity
  const groupedPerms = (allPermissions ?? []).reduce<Record<string, PlatformPermissionResponse[]>>(
    (acc, p) => {
      const prefix = p.code?.split('_')[0] ?? 'GENERAL'
      if (!acc[prefix]) acc[prefix] = []
      acc[prefix].push(p)
      return acc
    },
    {}
  )

  const columns: Column<PlatformRoleResponse>[] = [
    {
      header: 'Role Name & Code',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">{row.name}</span>
          <p className="text-xs font-mono text-ink-3">{row.code}</p>
        </div>
      ),
    },
    {
      header: 'Description',
      cell: (row) => <span className="text-xs text-ink-2 line-clamp-1">{row.description || '-'}</span>,
    },
    {
      header: 'Granted Authorities',
      cell: (row) => (
        <Badge tone="brand">
          {row.permissionCount !== undefined ? `${row.permissionCount} permissions` : 'Custom'}
        </Badge>
      ),
    },
    {
      header: 'Type',
      cell: (row) => (
        <Badge tone={row.isSystemRole ? 'neutral' : 'ok'}>
          {row.isSystemRole ? 'System Built-in' : 'Custom Platform'}
        </Badge>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          {canManage && !row.isSystemRole && (
            <Button
              variant="secondary"
              size="sm"
              onClick={() => {
                setManageRole(row)
              }}
            >
              <KeyRound className="h-4 w-4 mr-1.5" />
              Manage Permissions
            </Button>
          )}
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Platform Roles & RBAC Matrix"
        description="Fine-grained Role-Based Access Control matrix for system operators, support representatives, and platform engineers."
        actions={canManage ? (
          <Button onClick={() => setCreateOpen(true)}>
            <Plus className="h-4 w-4 mr-1.5" />
            Create Role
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
            placeholder="Search roles by title, code, or description..."
            className="pl-9"
          />
        </div>
      </Card>

      {filteredRoles.length === 0 && !isLoading ? (
        <EmptyState
          title="No platform roles defined"
          description="Define platform administration roles to assign authorities to operators."
          action={canManage ? (
            <Button onClick={() => setCreateOpen(true)} size="sm">
              <Plus className="h-4 w-4 mr-1.5" />
              Create Role
            </Button>
          ) : undefined}
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredRoles}
          loading={isLoading}
          rowKey={(r) => r.id ?? r.code ?? Math.random().toString()}
        />
      )}

      {/* Create Role Modal */}
      <Modal
        open={createOpen}
        onOpenChange={setCreateOpen}
        title="Create Platform Role"
        description="Define a new privilege profile for platform operators."
        footer={
          <>
            <Button variant="secondary" onClick={() => setCreateOpen(false)} disabled={createMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleCreateSubmit} loading={createMutation.isPending}>
              Create Role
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

          <Field id="roleName" label="Role Display Name" required>
            {(a) => (
              <Input
                {...a}
                value={form.name}
                onChange={(e) => setForm((p) => ({ ...p, name: e.target.value }))}
                placeholder="e.g. Platform Billing Specialist"
              />
            )}
          </Field>

          <Field id="roleCode" label="Unique Role Code" required hint="Uppercase underscore notation">
            {(a) => (
              <Input
                {...a}
                value={form.code}
                onChange={(e) => setForm((p) => ({ ...p, code: e.target.value.toUpperCase().replace(/[^A-Z0-9_]/g, '') }))}
                placeholder="PLATFORM_BILLING_SPECIALIST"
              />
            )}
          </Field>

          <Field id="roleDesc" label="Role Purpose & Description">
            {(a) => (
              <Textarea
                {...a}
                value={form.description ?? ''}
                onChange={(e) => setForm((p) => ({ ...p, description: e.target.value }))}
                placeholder="Granted authority to verify transactions, manage plans, and inspect payment ledgers..."
                className="min-h-20"
              />
            )}
          </Field>
        </form>
      </Modal>

      {/* Permissions Matrix Modal */}
      <Modal
        open={!!manageRole}
        onOpenChange={(open) => !open && setManageRole(null)}
        title={`Permissions: ${manageRole?.name ?? 'Role'}`}
        description={`Configure granular authorities for code: ${manageRole?.code}`}
        size="lg"
        footer={
          <>
            <Button variant="secondary" onClick={() => setManageRole(null)} disabled={updatePermsMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleSavePermissions} loading={updatePermsMutation.isPending}>
              Save Authority Matrix ({selectedPermIds.length} Selected)
            </Button>
          </>
        }
      >
        <div className="space-y-5 max-h-[60vh] overflow-y-auto pr-1">
          <div className="flex items-center justify-between border-b border-line pb-2">
            <span className="text-xs text-ink-3">
              Total platform permissions available: {allPermissions?.length ?? 0}
            </span>
            <div className="flex gap-2">
              <Button
                variant="ghost"
                size="sm"
                onClick={() => setSelectedPermIds((allPermissions ?? []).map((p) => p.id!).filter(Boolean))}
              >
                Select All
              </Button>
              <Button
                variant="ghost"
                size="sm"
                onClick={() => setSelectedPermIds([])}
              >
                Clear All
              </Button>
            </div>
          </div>

          {Object.entries(groupedPerms).map(([category, perms]) => (
            <div key={category} className="space-y-2">
              <h4 className="text-xs font-bold uppercase tracking-wider text-ink-3">
                {category} Domain
              </h4>
              <div className="grid gap-2 sm:grid-cols-2">
                {perms.map((p) => {
                  const checked = selectedPermIds.includes(p.id!)
                  return (
                    <label
                      key={p.id}
                      className={`flex items-start gap-2.5 rounded-lg border p-2.5 cursor-pointer text-xs transition-colors ${
                        checked
                          ? 'border-brand bg-brand-soft/30'
                          : 'border-line bg-surface hover:bg-surface-2'
                      }`}
                    >
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => handleTogglePerm(p.id!)}
                        className="mt-0.5 rounded border-line text-brand focus:ring-brand"
                      />
                      <div className="min-w-0 flex-1">
                        <p className="font-mono font-semibold text-ink">{p.code}</p>
                        <p className="mt-0.5 text-ink-3 line-clamp-1">{p.description || p.code}</p>
                      </div>
                    </label>
                  )
                })}
              </div>
            </div>
          ))}
        </div>
      </Modal>
    </div>
  )
}

