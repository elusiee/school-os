import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from '@tanstack/react-router'
import { keepPreviousData } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus, Search, Wand2 } from 'lucide-react'
import { useBranches } from '@/app/workspace'
import { generatePassword, RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { SecretDialog } from '@/features/shared/secret-dialog'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { usePlan } from '@/lib/api/subscription'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { useAuth } from '@/stores/auth'
import { useDebounced } from '@/hooks/use-debounced'
import { fullName } from '@/lib/format'
import { getListUsersQueryKey, getListUsersInCurrentBranchQueryKey, getGetUserProfileQueryKey, useGetUserProfile, useListUsers, useListUsersInCurrentBranch } from '@/lib/api/generated/endpoints/user-controller/user-controller'
import { useAssignRoleUser, useCreateUser, useDisable, useEnable, useResetPasswordUser, useUpdateUserProfile } from '@/lib/api/generated/endpoints/user-controller/user-controller'
import { useListRole } from '@/lib/api/generated/endpoints/role-controller/role-controller'
import type { UserResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Field, Input, PasswordInput } from '@/components/ui/primitives'
import { Combobox, Segmented, Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { CustomFieldsSection, useCustomFields } from '@/features/forms/custom-fields-section'
import { ResourceScopeEditor, SCOPE_TYPES, type ScopeRow } from '@/features/shared/resource-scope'
import { useToasts } from '@/stores/toast'

const PAGE_SIZE = 20
// Mirrors UserCreateRequest / UserUpdateRequest in the contract.
const createSchema = z.object({
  firstName: z.string().trim().min(1, 'Enter a first name'), lastName: z.string().trim().min(1, 'Enter a last name'),
  email: z.string().trim().min(1, 'Enter an email address').email('Enter a valid email address'),
  phone: z.string().trim().optional(), password: z.string().min(8, 'Use at least 8 characters'),
})
const editSchema = createSchema.omit({ password: true })
type CreateValues = z.infer<typeof createSchema>

export function UserFormDialog({ user, open, onOpenChange, onCreated }: { user: UserResponse | null; open: boolean; onOpenChange: (o: boolean) => void; onCreated?: (u: UserResponse, typedPassword: string, warnings?: string[]) => void }) {
  const create = useCreateUser()
  const update = useUpdateUserProfile()
  const assignRole = useAssignRoleUser()
  const run = useRun()
  const refresh = useRefresh()
  const toast = useToasts((s) => s.push)
  const { branches, active, orgWide } = useBranches()
  const editing = !!user
  const record = useGetUserProfile(user?.id ?? '', { query: { enabled: open && !!user?.id } })
  const cf = useCustomFields({ kind: 'user', open, mode: editing ? 'edit' : 'create', saved: record.data?.customFields, savedStatus: record.isError ? 'error' : record.isPending ? 'pending' : 'ready' })
  const rolesQuery = useListRole({ query: { enabled: open && !editing, staleTime: 60_000 } })
  const roles = rolesQuery.data ?? []
  const { register, handleSubmit, reset, setValue, formState: { errors, isSubmitting } } = useForm<CreateValues>({ resolver: zodResolver(editing ? (editSchema as unknown as typeof createSchema) : createSchema), defaultValues: { firstName: '', lastName: '', email: '', phone: '', password: '' } })

  const [isParent, setIsParent] = useState(false)
  const [isSchoolUser, setIsSchoolUser] = useState(false)
  const [assignRoleId, setAssignRoleId] = useState('')
  const [assignScopeType, setAssignScopeType] = useState<'ORGANIZATION' | 'BRANCH'>('BRANCH')
  const [assignBranchId, setAssignBranchId] = useState('')
  const [assignRows, setAssignRows] = useState<ScopeRow[]>([])
  const [assignTouched, setAssignTouched] = useState(false)

  useEffect(() => {
    if (open) {
      reset({ firstName: user?.firstName ?? '', lastName: user?.lastName ?? '', email: user?.email ?? '', phone: user?.phone ?? '', password: '' })
      setIsParent(false)
      setIsSchoolUser(false)
      setAssignRoleId('')
      setAssignScopeType('BRANCH')
      setAssignBranchId(active?.id ?? branches[0]?.id ?? '')
      setAssignRows([])
      setAssignTouched(false)
    }
  }, [open, user, reset]) // eslint-disable-line react-hooks/exhaustive-deps

  const submit = handleSubmit(async (v) => {
    if (!cf.validate()) return
    if (!editing) {
      if (isSchoolUser) {
        setAssignTouched(true)
        const rowsComplete = assignRows.every((r) => r.resourceId)
        if (!assignRoleId || (assignScopeType === 'BRANCH' && !assignBranchId) || !rowsComplete) return
      }
    }
    const customFields = cf.payload()
    let created: UserResponse | undefined
    const ok = await run(async () => {
      try {
        if (user?.id) {
          await update.mutateAsync({ userId: user.id, data: { firstName: v.firstName, lastName: v.lastName, email: v.email, phone: v.phone || undefined, customFields } })
        } else {
          created = await create.mutateAsync({ data: { firstName: v.firstName, lastName: v.lastName, email: v.email, phone: v.phone || undefined, password: v.password, customFields } })
        }
      } catch (e) { throw cf.intercept(e) }
      await refresh(getListUsersQueryKey(), getListUsersInCurrentBranchQueryKey(), getGetUserProfileQueryKey(user?.id ?? ''))
    }, editing ? 'User updated.' : undefined)
    if (!ok) return
    if (!editing && created?.id) {
      const assignmentErrors: string[] = []
      if (isParent) {
        const parentRole = roles.find((r) => (r.name ?? '').toUpperCase() === 'PARENT' && r.active !== false) ?? roles.find((r) => (r.name ?? '').toUpperCase() === 'PARENT')
        if (!parentRole?.id) {
          assignmentErrors.push("Parent role not found in this organization. Assign it manually from the user's Access page after creation (link children separately).")
        } else {
          try {
            await assignRole.mutateAsync({ userId: created.id, data: { roleId: parentRole.id, scopeType: 'ORGANIZATION' } })
          } catch (e) {
            assignmentErrors.push(e instanceof Error ? e.message : "Could not assign the Parent role. Assign it from the user's Access page (link children separately).")
          }
        }
      }
      if (isSchoolUser && assignRoleId) {
        try {
          await assignRole.mutateAsync({
            userId: created.id,
            data: {
              roleId: assignRoleId,
              scopeType: assignScopeType,
              branchId: assignScopeType === 'BRANCH' ? assignBranchId : undefined,
              resourceScopes: assignRows.length ? assignRows.map((r) => ({ resourceType: r.resourceType, resourceId: r.resourceId })) : undefined,
            },
          })
        } catch (e) {
          assignmentErrors.push(e instanceof Error ? e.message : "Could not assign the selected school/staff role. You can finish this from the user's Access page.")
        }
      }
      if (assignmentErrors.length) {
        toast(assignmentErrors.join(' '), 'danger')
        onOpenChange(false)
        onCreated?.(created, v.password, assignmentErrors)
        return
      }
      onOpenChange(false)
      onCreated?.(created, v.password, isParent ? ["Parent role assigned (organization-wide). Remember to link children separately."] : undefined)
      return
    }
    if (ok) { onOpenChange(false); if (created) onCreated?.(created, v.password) }
  })

  const schoolRoleOptions = roles.filter((r) => r.id && r.active !== false && (r.name ?? '').toUpperCase() !== 'PARENT').map((r) => ({ value: r.id!, label: r.name ?? 'Role', hint: r.description }))
  const assignRowsComplete = assignRows.every((r) => r.resourceId)

  return (
    <Modal open={open} onOpenChange={onOpenChange} title={editing ? 'Edit user' : 'Add a user'} description={editing ? undefined : 'Create the account first, then give them a role so they can do something.'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="user-form" type="submit" loading={isSubmitting || assignRole.isPending}>{editing ? 'Save changes' : 'Create user'}</Button></>}>
      <form id="user-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="u-first" label="First name" required error={errors.firstName?.message}>{(a) => <Input {...a} autoFocus autoComplete="off" {...register('firstName')} />}</Field>
          <Field id="u-last" label="Last name" required error={errors.lastName?.message}>{(a) => <Input {...a} autoComplete="off" {...register('lastName')} />}</Field>
        </div>
        <Field id="u-email" label="Email" required error={errors.email?.message}>{(a) => <Input {...a} type="email" inputMode="email" autoComplete="off" {...register('email')} />}</Field>
        <Field id="u-phone" label="Phone" error={errors.phone?.message}>{(a) => <Input {...a} type="tel" autoComplete="off" {...register('phone')} />}</Field>
        {!editing && (
          <Field id="u-password" label="Temporary password" required hint="They can use this to sign in. Share it with them privately." error={errors.password?.message}>
            {(a) => (
              <div className="flex gap-2">
                <div className="flex-1"><PasswordInput {...a} autoComplete="new-password" {...register('password')} /></div>
                <Button type="button" variant="secondary" onClick={() => setValue('password', generatePassword(), { shouldValidate: true })}><Wand2 className="h-4 w-4" aria-hidden />Generate</Button>
              </div>
            )}
          </Field>
        )}
        <CustomFieldsSection cf={cf} idPrefix="u-cf" />
        {!editing && (
          <div className="space-y-4 rounded-lg border border-line bg-surface-2/40 p-4">
            <p className="text-sm font-medium text-ink">Roles (optional)</p>
            <label className="flex items-start gap-2 text-sm text-ink-2">
              <input type="checkbox" className="mt-1" checked={isParent} onChange={(e) => setIsParent(e.target.checked)} />
              <span><span className="font-medium text-ink">This user is a parent</span> — requests the Parent role (organization-wide). If it is not applied automatically, assign it from the user’s Access page. Child linking is done separately.</span>
            </label>
            <label className="flex items-start gap-2 text-sm text-ink-2">
              <input type="checkbox" className="mt-1" checked={isSchoolUser} onChange={(e) => setIsSchoolUser(e.target.checked)} />
              <span><span className="font-medium text-ink">This is a school/staff user</span> — assign a role now (you can also add Parent above if needed).</span>
            </label>
            {isSchoolUser && (
              <div className="space-y-4 rounded-lg border border-line bg-surface p-4">
                <Field id="u-assign-role" label="Role" required error={assignTouched && !assignRoleId ? 'Choose a role' : undefined} hint={rolesQuery.isError ? "Couldn't load roles." : undefined}>
                  {(a) => <Combobox id={a.id} invalid={a['aria-invalid']} value={assignRoleId} onChange={setAssignRoleId} options={schoolRoleOptions} placeholder="Search roles…" />}
                </Field>
                <div className="space-y-2">
                  <p className="text-sm font-medium text-ink">Where it applies</p>
                  {orgWide ? (
                    <Segmented label="Where the role applies" value={assignScopeType} onChange={(v) => setAssignScopeType(v as 'ORGANIZATION' | 'BRANCH')} options={[{ value: 'BRANCH', label: 'One branch' }, { value: 'ORGANIZATION', label: 'Whole school' }]} />
                  ) : (
                    <p className="text-sm text-ink-2">Assigned within your available branches.</p>
                  )}
                  {assignScopeType === 'BRANCH' && (
                    <Field id="u-assign-branch" label="Branch" required error={assignTouched && !assignBranchId ? 'Choose a branch' : undefined}>
                      {(a) => <Select {...a} value={assignBranchId} onChange={(e) => setAssignBranchId(e.target.value)} placeholder="Choose a branch">{branches.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}</Select>}
                    </Field>
                  )}
                </div>
                <div className="space-y-2">
                  <p className="text-sm font-medium text-ink">Limit it <span className="font-normal text-ink-3">(optional)</span></p>
                  <ResourceScopeEditor rows={assignRows} onChange={setAssignRows} />
                  {assignTouched && !assignRowsComplete && <p role="alert" className="text-xs font-medium text-danger">Choose something for every restriction, or remove it.</p>}
                </div>
              </div>
            )}
          </div>
        )}
      </form>
    </Modal>
  )
}

export function UsersPage() {
  const slug = useAuth((s) => s.tenantSlug)!
  const navigate = useNavigate()
  const { has } = usePermissions()
  const plan = usePlan()
  const { orgWide } = useBranches()
  const { date } = useLocale()
  const run = useRun()
  const refresh = useRefresh()
  const [scope, setScope] = useState<'branch' | 'school'>('branch')
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [formOpen, setFormOpen] = useState(false)
  const [editing, setEditing] = useState<UserResponse | null>(null)
  const [secret, setSecret] = useState<{ value: string; title: string; intro: string; thenOpen?: string } | null>(null)
  const [confirm, setConfirm] = useState<{ user: UserResponse; kind: 'disable' | 'enable' | 'reset' } | null>(null)
  const search = useDebounced(q)
  useEffect(() => setPage(0), [search, scope])

  const params = useMemo(() => ({ search: search.trim() || undefined, page, size: PAGE_SIZE }), [search, page])
  const inBranch = useListUsersInCurrentBranch(params, { query: { enabled: scope === 'branch', placeholderData: keepPreviousData } })
  const wholeSchool = useListUsers(params, { query: { enabled: scope === 'school', placeholderData: keepPreviousData } })
  const list = scope === 'branch' ? inBranch : wholeSchool
  const disable = useDisable(), enable = useEnable(), reset = useResetPasswordUser()
  const rows = list.data?.content ?? []
  const goto = (id?: string) => id && navigate({ to: `/${slug}/admin/users/${id}` as never })

  const columns: Column<UserResponse>[] = [
    { header: 'Person', primary: true, cell: (u) => <div><p className="font-medium text-ink">{fullName(u)}</p><p className="text-xs text-ink-3">{u.email}</p></div> },
    { header: 'Phone', cell: (u) => u.phone || '-' },
    { header: 'Status', cell: (u) => <Badge tone={u.isActive === false ? 'warn' : 'ok'}>{u.isActive === false ? 'Disabled' : 'Active'}</Badge> },
    { header: 'Added', cell: (u) => date(u.createdAt) },
    { header: '', className: 'w-10 text-right', cell: (u) => (
      <RowMenu label={fullName(u)} actions={[
        { label: 'Manage access', onSelect: () => goto(u.id) },
        { label: 'Edit details', hidden: !has('USER_UPDATE'), onSelect: () => { setEditing(u); setFormOpen(true) } },
        { label: 'Reset password', hidden: !has('USER_RESET_PASSWORD'), separatorBefore: true, onSelect: () => setConfirm({ user: u, kind: 'reset' }) },
        u.isActive === false ? { label: 'Enable account', hidden: !has('USER_ENABLE'), onSelect: () => setConfirm({ user: u, kind: 'enable' }) } : { label: 'Disable account', danger: true, hidden: !has('USER_DISABLE'), onSelect: () => setConfirm({ user: u, kind: 'disable' }) },
      ]} />
    ) },
  ]

  const doConfirm = async () => {
    if (!confirm?.user.id) return
    const id = confirm.user.id
    if (confirm.kind === 'reset') {
      let temp: string | undefined
      const ok = await run(async () => { const r = await reset.mutateAsync({ userId: id }); temp = r.temporaryPassword })
      if (ok) setSecret({ value: temp ?? '', title: 'Password reset', intro: temp ? `${fullName(confirm.user)} has a new temporary password.` : 'The password was reset.' })
      if (ok && !temp) setSecret(null)
    } else {
      await run(async () => { await (confirm.kind === 'disable' ? disable : enable).mutateAsync({ userId: id }); await refresh(getListUsersQueryKey(), getListUsersInCurrentBranchQueryKey()) }, confirm.kind === 'disable' ? 'Account disabled.' : 'Account enabled.')
    }
  }

  return (
    <>
      <PageHeader title="Users" description="Everyone with an account. Open a person to see and change what they can do." actions={has('USER_CREATE') && !plan.atLimit(ENTITLEMENTS.MAX_USERS) ? <Button onClick={() => { setEditing(null); setFormOpen(true) }}><Plus className="h-4 w-4" aria-hidden />Add user</Button> : undefined} />
      {has('USER_CREATE') && plan.atLimit(ENTITLEMENTS.MAX_USERS) && (
        <p className="mb-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">Your plan's user limit has been reached. Upgrade to add more users.</p>
      )}
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <div className="relative min-w-56 flex-1"><Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-ink-3" aria-hidden /><Input aria-label="Search users" placeholder="Search name or email" className="pl-9" value={q} onChange={(e) => setQ(e.target.value)} /></div>
        {orgWide && <Segmented label="Which users" value={scope} onChange={setScope} options={[{ value: 'branch', label: 'This branch' }, { value: 'school', label: 'Whole school' }]} />}
      </div>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title={search ? 'No one matches that search' : 'No users yet'} description={search ? 'Try a different name or email.' : undefined} />
        : <>
            <div className={list.isPlaceholderData ? 'opacity-60 transition-opacity' : ''}><DataTable columns={columns} rows={rows} rowKey={(u) => u.id ?? u.email ?? ''} loading={list.isPending} onRowClick={(u) => goto(u.id)} rowLabel={(u) => `Open ${fullName(u)}`} /></div>
            <Pagination page={page} meta={list.data?.page} size={PAGE_SIZE} onPage={setPage} />
          </>}

      {/* The password is shown first and only then do we leave the page, or the dialog would vanish with it. */}
      <UserFormDialog user={editing} open={formOpen} onOpenChange={setFormOpen} onCreated={(u, typed, warnings) => {
        const base = `${fullName(u)} can sign in with this temporary password.`
        const intro = warnings && warnings.length ? `${base} ${warnings.join(' ')}` : base
        setSecret({ value: u.temporaryPassword || typed, title: 'User created', intro, thenOpen: u.id })
      }} />
      <SecretDialog secret={secret?.value || null} title={secret?.title ?? ''} intro={secret?.intro ?? ''} onClose={() => { const next = secret?.thenOpen; setSecret(null); goto(next) }} />
      <ConfirmDialog open={!!confirm} onOpenChange={(o) => !o && setConfirm(null)} danger={confirm?.kind !== 'enable'}
        title={confirm?.kind === 'reset' ? 'Reset password?' : confirm?.kind === 'disable' ? `Disable ${confirm ? fullName(confirm.user) : ''}?` : `Enable ${confirm ? fullName(confirm.user) : ''}?`}
        confirmLabel={confirm?.kind === 'reset' ? 'Reset password' : confirm?.kind === 'disable' ? 'Disable account' : 'Enable account'}
        description={confirm?.kind === 'reset' ? `${confirm ? fullName(confirm.user) : 'They'} will get a new temporary password and the old one stops working.` : confirm?.kind === 'disable' ? 'They will not be able to sign in until the account is enabled again. Their records stay as they are.' : 'They will be able to sign in again.'}
        onConfirm={doConfirm} />
    </>
  )
}
