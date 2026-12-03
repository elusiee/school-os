import { useEffect, useState } from 'react'
import { useNavigate } from '@tanstack/react-router'
import { keepPreviousData } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus, Wand2 } from 'lucide-react'
import { AssignRoleDialog } from '@/features/access/assign-role-dialog'
import { generatePassword, RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { SecretDialog } from '@/features/shared/secret-dialog'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { api } from '@/lib/api/client'
import { useAuth } from '@/stores/auth'
import { fullName } from '@/lib/format'
import { getListStaffQueryKey, useAssignRoleStaff, useCreateStaff, useDeactivate, useListStaff, useUpdateStaff } from '@/lib/api/generated/endpoints/staff-controller/staff-controller'
import { getGetUserProfileQueryKey, useGetUserProfile } from '@/lib/api/generated/endpoints/user-controller/user-controller'
import { useListRole } from '@/lib/api/generated/endpoints/role-controller/role-controller'
import type { StaffResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Field, Input, PasswordInput } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { CustomFieldsSection, useCustomFields } from '@/features/forms/custom-fields-section'

const PAGE_SIZE = 20
// Mirrors StaffCreateRequest / StaffUpdateRequest: first name, last name and email are required; password is optional.
const schema = z.object({
  firstName: z.string().trim().min(1, 'Enter a first name'), lastName: z.string().trim().min(1, 'Enter a last name'),
  email: z.string().trim().min(1, 'Enter an email address').email('Enter a valid email address'),
  phone: z.string().trim().optional(), password: z.string().optional(),
})
type Values = z.infer<typeof schema>
type StaffRow = StaffResponse & { isArchived?: boolean }

function StaffForm({ person, open, onOpenChange, onCreated }: { person: StaffResponse | null; open: boolean; onOpenChange: (o: boolean) => void; onCreated: (name: string, password: string) => void }) {
  const create = useCreateStaff(), update = useUpdateStaff()
  const run = useRun(), refresh = useRefresh()
  const editing = !!person
  // Staff records do not carry custom values. They live on the user record, so an edit reads them from there.
  const record = useGetUserProfile(person?.id ?? '', { query: { enabled: open && !!person?.id } })
  const cf = useCustomFields({ kind: 'user', open, mode: editing ? 'edit' : 'create', saved: record.data?.customFields, savedStatus: record.isError ? 'error' : record.isPending ? 'pending' : 'ready' })
  const { register, handleSubmit, reset, setValue, setError, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { firstName: '', lastName: '', email: '', phone: '', password: '' } })
  useEffect(() => { if (open) reset({ firstName: person?.firstName ?? '', lastName: person?.lastName ?? '', email: person?.email ?? '', phone: person?.phone ?? '', password: '' }) }, [open, person, reset])
  const submit = handleSubmit(async (v) => {
    if (v.password && v.password.length < 8) return setError('password', { message: 'Use at least 8 characters, or leave it empty' })
    if (!cf.validate()) return
    const customFields = cf.payload()
    const ok = await run(async () => {
      try {
        if (person?.id) await update.mutateAsync({ id: person.id, data: { firstName: v.firstName, lastName: v.lastName, phone: v.phone || undefined, customFields } })
        else await create.mutateAsync({ data: { firstName: v.firstName, lastName: v.lastName, email: v.email, phone: v.phone || undefined, password: v.password || undefined, customFields } })
      } catch (e) { throw cf.intercept(e) }
      await refresh(getListStaffQueryKey(), getGetUserProfileQueryKey(person?.id ?? ''))
    }, editing ? 'Staff member updated.' : `${v.firstName} ${v.lastName} was added.`)
    if (ok) { onOpenChange(false); if (!editing && v.password) onCreated(`${v.firstName} ${v.lastName}`, v.password) }
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title={editing ? 'Edit staff member' : 'Add a staff member'} description={editing ? 'Email can\'t be changed here.' : 'Add them first, then assign a role to decide what they can do.'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="staff-form" type="submit" loading={isSubmitting}>{editing ? 'Save changes' : 'Add staff member'}</Button></>}>
      <form id="staff-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="s-first" label="First name" required error={errors.firstName?.message}>{(a) => <Input {...a} autoFocus autoComplete="off" {...register('firstName')} />}</Field>
          <Field id="s-last" label="Last name" required error={errors.lastName?.message}>{(a) => <Input {...a} autoComplete="off" {...register('lastName')} />}</Field>
        </div>
        <Field id="s-email" label="Email" required error={errors.email?.message}>{(a) => <Input {...a} type="email" inputMode="email" autoComplete="off" disabled={editing} {...register('email')} />}</Field>
        <Field id="s-phone" label="Phone" error={errors.phone?.message}>{(a) => <Input {...a} type="tel" autoComplete="off" {...register('phone')} />}</Field>
        {!editing && (
          <Field id="s-password" label="Password" hint="Optional. If you set one, share it with them privately." error={errors.password?.message}>
            {(a) => <div className="flex gap-2"><div className="flex-1"><PasswordInput {...a} autoComplete="new-password" {...register('password')} /></div><Button type="button" variant="secondary" onClick={() => setValue('password', generatePassword())}><Wand2 className="h-4 w-4" aria-hidden />Generate</Button></div>}
          </Field>
        )}
        <CustomFieldsSection cf={cf} idPrefix="s-cf" />
      </form>
    </Modal>
  )
}

export function StaffPage() {
  const slug = useAuth((s) => s.tenantSlug)!
  const navigate = useNavigate()
  const { has } = usePermissions()
  const { date } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const [page, setPage] = useState(0)
  const [formOpen, setFormOpen] = useState(false)
  const [editing, setEditing] = useState<StaffResponse | null>(null)
  const [assigning, setAssigning] = useState<StaffResponse | null>(null)
  const [deactivating, setDeactivating] = useState<StaffResponse | null>(null)
  const [archiving, setArchiving] = useState<{ kind: 'archive' | 'restore'; person: StaffRow } | null>(null)
  const [secret, setSecret] = useState<{ name: string; value: string } | null>(null)
  const list = useListStaff({ page, size: PAGE_SIZE }, { query: { placeholderData: keepPreviousData } })
  const roles = useListRole({ query: { enabled: has('STAFF_ASSIGN_ROLE') && has('ROLE_VIEW'), staleTime: 60_000 } })
  const assign = useAssignRoleStaff(), deactivate = useDeactivate()
  const rows = (list.data?.content ?? []) as StaffRow[]

  const columns: Column<StaffRow>[] = [
    { header: 'Person', primary: true, cell: (s) => <div><p className="font-medium text-ink">{fullName(s)}</p><p className="text-xs text-ink-3">{s.email}</p></div> },
    { header: 'Roles', cell: (s) => (s.roles?.length ? <div className="flex flex-wrap gap-1">{s.roles.slice(0, 3).map((r) => <Badge key={r}>{r}</Badge>)}{s.roles.length > 3 && <Badge>+{s.roles.length - 3}</Badge>}</div> : <span className="text-ink-3">None yet</span>) },
    { header: 'Status', cell: (s) => <div className="flex gap-1"><Badge tone={s.isArchived ? 'neutral' : s.active === false ? 'warn' : 'ok'}>{s.isArchived ? 'Archived' : s.active === false ? 'Deactivated' : 'Active'}</Badge></div> },
    { header: 'Added', cell: (s) => date(s.createdAt) },
    { header: '', className: 'w-10 text-right', cell: (s) => (
      <RowMenu label={fullName(s)} actions={[
        { label: 'Assign a role', hidden: !has('STAFF_ASSIGN_ROLE') || s.active === false, onSelect: () => setAssigning(s) },
        { label: 'See full access', hidden: !has('USER_VIEW') || !s.id, onSelect: () => navigate({ to: `/${slug}/admin/users/${s.id}` as never }) },
        { label: 'Edit details', hidden: !has('STAFF_UPDATE'), onSelect: () => { setEditing(s); setFormOpen(true) } },
        { label: 'Archive staff', danger: true, separatorBefore: true, hidden: !has('STAFF_DELETE') || !!s.isArchived, onSelect: () => setArchiving({ kind: 'archive', person: s }) },
        { label: 'Restore staff', hidden: !has('STAFF_UPDATE') || !s.isArchived, onSelect: () => setArchiving({ kind: 'restore', person: s }) },
        { label: 'Deactivate', danger: true, hidden: !has('STAFF_DELETE') || s.active === false || !!s.isArchived, onSelect: () => setDeactivating(s) },
      ]} />
    ) },
  ]

  return (
    <>
      <PageHeader title="Staff" description="Teachers and other staff. Add people here, then give them a role to decide what they can do."
        actions={has('STAFF_CREATE') ? <Button onClick={() => { setEditing(null); setFormOpen(true) }}><Plus className="h-4 w-4" aria-hidden />Add staff member</Button> : undefined} />
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="No staff yet" description="Add your first staff member." action={has('STAFF_CREATE') ? <Button onClick={() => { setEditing(null); setFormOpen(true) }}><Plus className="h-4 w-4" aria-hidden />Add staff member</Button> : undefined} />
        : <>
            <div className={list.isPlaceholderData ? 'opacity-60 transition-opacity' : ''}><DataTable columns={columns} rows={rows} rowKey={(s) => s.id ?? s.email ?? ''} loading={list.isPending} /></div>
            <Pagination page={page} meta={list.data?.page} size={PAGE_SIZE} onPage={setPage} />
          </>}
      <StaffForm person={editing} open={formOpen} onOpenChange={setFormOpen} onCreated={(name, value) => setSecret({ name, value })} />
      <SecretDialog secret={secret?.value ?? null} title="Staff member added" intro={`${secret?.name ?? 'They'} can sign in with this password.`} onClose={() => setSecret(null)} />
      <AssignRoleDialog open={!!assigning} onOpenChange={(o) => !o && setAssigning(null)} roles={roles.data ?? []} rolesError={roles.isError} personName={assigning ? fullName(assigning) : ''}
        submit={async (p) => { if (assigning?.id) { await assign.mutateAsync({ id: assigning.id, data: p }); await refresh(getListStaffQueryKey()) } }} />
      <ConfirmDialog open={!!deactivating} onOpenChange={(o) => !o && setDeactivating(null)} danger title={`Deactivate ${deactivating ? fullName(deactivating) : ''}?`} confirmLabel="Deactivate"
        description="They will no longer be able to work in the system. Their records stay as they are."
        onConfirm={async () => { if (deactivating?.id) await run(async () => { await deactivate.mutateAsync({ id: deactivating.id! }); await refresh(getListStaffQueryKey()) }, 'Staff member deactivated.') }} />
      <ConfirmDialog open={!!archiving} onOpenChange={(o) => !o && setArchiving(null)} danger={archiving?.kind === 'archive'}
        title={archiving?.kind === 'archive' ? `Archive ${archiving ? fullName(archiving.person) : ''}?` : `Restore ${archiving ? fullName(archiving.person) : ''}?`}
        confirmLabel={archiving?.kind === 'archive' ? 'Archive staff' : 'Restore staff'}
        description="Archived staff are hidden from active lists and cannot sign in. Their records and history are kept."
        onConfirm={async () => {
          if (!archiving?.person.id) return
          await run(async () => {
            if (archiving.kind === 'archive') await api.post(`/users/${archiving.person.id}/archive`)
            else await api.post(`/users/${archiving.person.id}/restore`)
            await refresh(getListStaffQueryKey())
          }, archiving.kind === 'archive' ? 'Staff member archived.' : 'Staff member restored.')
        }} />
    </>
  )
}
