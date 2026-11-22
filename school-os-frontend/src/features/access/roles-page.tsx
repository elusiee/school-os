import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus, Upload } from 'lucide-react'
import { PermissionPicker } from './permission-picker'
import { ImportRolesDialog } from './import-roles-dialog'
import { useRefresh, useRun, RowMenu } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { getListRoleQueryKey, useListRole, usePermissions as usePermissionCatalogue } from '@/lib/api/generated/endpoints/role-controller/role-controller'
import { useCreateRole, useUpdateRole, useDeleteRole } from '@/lib/api/generated/endpoints/role-controller/role-controller'
import type { RoleResponse } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Field, Input } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const schema = z.object({ name: z.string().trim().min(1, 'Enter a role name').max(80, 'Keep the name under 80 characters'), description: z.string().trim().max(300, 'Keep the description under 300 characters').optional() })
type Values = z.infer<typeof schema>

function RoleEditor({ role, open, onOpenChange, canEdit }: { role: RoleResponse | null; open: boolean; onOpenChange: (o: boolean) => void; canEdit: boolean }) {
  const catalogue = usePermissionCatalogue({ query: { enabled: open, staleTime: 5 * 60_000 } })
  const create = useCreateRole()
  const update = useUpdateRole()
  const run = useRun()
  const refresh = useRefresh()
  const [codes, setCodes] = useState<string[]>([])
  const [query, setQuery] = useState('')
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { name: '', description: '' } })
  useEffect(() => { if (open) { reset({ name: role?.name ?? '', description: role?.description ?? '' }); setCodes(role?.permissionCodes ?? []); setQuery('') } }, [open, role, reset])

  const submit = handleSubmit(async (v) => {
    const data = { name: v.name, description: v.description || undefined, permissionCodes: codes }
    const ok = await run(async () => { if (role?.id) await update.mutateAsync({ roleId: role.id, data }); else await create.mutateAsync({ data }); await refresh(getListRoleQueryKey()) }, role ? 'Role saved.' : 'Role created.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} size="lg" title={role ? (canEdit ? `Edit ${role.name}` : role.name ?? 'Role') : 'New role'}
      description={canEdit ? 'A role is a named set of permissions. People get it through an assignment that sets where it applies.' : 'You can see this role but not change it.'}
      footer={canEdit ? <><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="role-form" type="submit" loading={isSubmitting}>{role ? 'Save role' : 'Create role'}</Button></> : <Button onClick={() => onOpenChange(false)}>Close</Button>}>
      <form id="role-form" onSubmit={submit} noValidate className="space-y-4">
        <fieldset disabled={!canEdit} className="grid gap-4 sm:grid-cols-2">
          <Field id="role-name" label="Role name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
          <Field id="role-desc" label="Description" error={errors.description?.message}>{(a) => <Input {...a} {...register('description')} />}</Field>
        </fieldset>
        <div>
          <h3 className="mb-2 text-sm font-semibold text-ink">Permissions</h3>
          {catalogue.isError ? <ErrorState error={catalogue.error} onRetry={() => catalogue.refetch()} />
            : catalogue.isPending ? <p className="text-sm text-ink-3">Loading permissions…</p>
            : <PermissionPicker catalogue={catalogue.data ?? []} value={codes} onChange={setCodes} readOnly={!canEdit} query={query} onQuery={setQuery} />}
        </div>
      </form>
    </Modal>
  )
}

export function RolesPage() {
  const { has, hasSchoolWide } = usePermissions()
  const roles = useListRole()
  const del = useDeleteRole()
  const run = useRun()
  const refresh = useRefresh()
  const [editing, setEditing] = useState<RoleResponse | null>(null)
  const [open, setOpen] = useState(false)
  const [importOpen, setImportOpen] = useState(false)
  const [deleting, setDeleting] = useState<RoleResponse | null>(null)
  // PATCH /roles/{id} checks school-wide roles only: a campus-only ROLE_UPDATE does not count.
  const canUpdate = hasSchoolWide('ROLE_UPDATE')
  const rows = [...(roles.data ?? [])].sort((a, b) => (a.name ?? '').localeCompare(b.name ?? ''))
  const openRole = (r: RoleResponse | null) => { setEditing(r); setOpen(true) }

  const columns: Column<RoleResponse>[] = [
    { header: 'Role', primary: true, cell: (r) => <div><p className="font-medium text-ink">{r.name}</p>{r.description && <p className="text-xs text-ink-3">{r.description}</p>}</div> },
    { header: 'Type', cell: (r) => <Badge tone={r.systemRole ? 'brand' : 'neutral'}>{r.systemRole ? 'Built-in' : 'Custom'}</Badge> },
    { header: 'Permissions', cell: (r) => <span className="tabular-nums">{r.permissionCodes?.length ?? 0}</span> },
    { header: 'Status', cell: (r) => <Badge tone={r.active === false ? 'warn' : 'ok'}>{r.active === false ? 'Inactive' : 'Active'}</Badge> },
    { header: '', className: 'w-10 text-right', cell: (r) => <RowMenu label={r.name ?? 'role'} actions={[{ label: canUpdate ? 'Edit permissions' : 'View permissions', onSelect: () => openRole(r) }, { label: 'Delete role', danger: true, separatorBefore: true, hidden: !has('ROLE_DELETE'), onSelect: () => setDeleting(r) }]} /> },
  ]

  return (
    <>
      <PageHeader title="Roles & permissions" description="Roles bundle permissions. What someone can do depends only on the permissions in the roles they are assigned."
        actions={has('ROLE_CREATE') ? <>
          <Button variant="secondary" onClick={() => setImportOpen(true)}><Upload className="h-4 w-4" aria-hidden />Import recommended roles</Button>
          <Button onClick={() => openRole(null)}><Plus className="h-4 w-4" aria-hidden />New role</Button>
        </> : undefined} />
      {roles.isError ? <ErrorState error={roles.error} onRetry={() => roles.refetch()} />
        : !roles.isPending && rows.length === 0 ? <EmptyState title="No roles yet" description="Create a role or import the recommended catalogue, then assign roles to people from their access page." />
        : <DataTable columns={columns} rows={rows} rowKey={(r) => r.id ?? r.name ?? ''} loading={roles.isPending} onRowClick={openRole} rowLabel={(r) => `Open ${r.name}`} />}
      <RoleEditor role={editing} open={open} onOpenChange={setOpen} canEdit={editing ? canUpdate : has('ROLE_CREATE')} />
      <ImportRolesDialog open={importOpen} onOpenChange={setImportOpen} roles={roles.data ?? []} />
      <ConfirmDialog open={!!deleting} onOpenChange={(o) => !o && setDeleting(null)} danger title={`Delete ${deleting?.name}?`} confirmLabel="Delete role"
        description="Anyone who has this role through an assignment will lose the permissions it gave them. This can't be undone."
        onConfirm={async () => { if (deleting?.id) await run(async () => { await del.mutateAsync({ roleId: deleting.id! }); await refresh(getListRoleQueryKey()) }, 'Role deleted.') }} />
    </>
  )
}
