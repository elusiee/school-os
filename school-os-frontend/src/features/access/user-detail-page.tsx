import { useMemo, useState } from 'react'
import { Link, useParams } from '@tanstack/react-router'
import { ArrowLeft, KeyRound, Pencil, Plus, ShieldCheck } from 'lucide-react'
import { AssignRoleDialog } from './assign-role-dialog'
import { UserFormDialog } from './users-page'
import { useBranches } from '@/app/workspace'
import { humanizeKey } from '@/features/report-cards/model'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { SecretDialog } from '@/features/shared/secret-dialog'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { modulesOf } from '@/lib/permissions/codes'
import { useAuth } from '@/stores/auth'
import { fullName } from '@/lib/format'
import { getGetEffectiveRolesQueryKey, getGetUserProfileQueryKey, getGetUserRolesQueryKey, getListUsersQueryKey, getListUsersInCurrentBranchQueryKey, useAssignRoleUser, useDisable, useEnable, useGetEffectiveRoles, useGetUserProfile, useGetUserRoles, useResetPasswordUser, useRevokeRoleAssignment } from '@/lib/api/generated/endpoints/user-controller/user-controller'
import { useListRole } from '@/lib/api/generated/endpoints/role-controller/role-controller'
import type { UserRoleAssignmentResponse as UserRoleAssignment } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState } from '@/components/ui/states'

type Tab = 'access' | 'details'

export function UserDetailPage() {
  const { userId } = useParams({ strict: false }) as { userId: string }
  const slug = useAuth((s) => s.tenantSlug)!
  const { has } = usePermissions()
  const { branches, active } = useBranches()
  const { date } = useLocale()
  const run = useRun()
  const refresh = useRefresh()
  const [tab, setTab] = useState<Tab>('access')
  const [editOpen, setEditOpen] = useState(false)
  const [assignOpen, setAssignOpen] = useState(false)
  const [revoking, setRevoking] = useState<UserRoleAssignment | null>(null)
  const [confirm, setConfirm] = useState<'disable' | 'enable' | 'reset' | null>(null)
  const [secret, setSecret] = useState<string | null>(null)

  const profile = useGetUserProfile(userId)
  const all = useGetUserRoles(userId)
  const effective = useGetEffectiveRoles(userId)
  const roles = useListRole({ query: { enabled: has('ROLE_VIEW'), staleTime: 60_000 } })
  const assign = useAssignRoleUser(), revoke = useRevokeRoleAssignment(), disable = useDisable(), enable = useEnable(), reset = useResetPasswordUser()
  const u = profile.data
  const name = fullName(u)
  const roleById = useMemo(() => new Map((roles.data ?? []).map((r) => [r.id, r])), [roles.data])
  const scopeText = (a: UserRoleAssignment) => (a.scopeType === 'ORGANIZATION' ? 'Whole school' : branches.find((b) => b.id === a.branchId)?.name ?? 'One branch')
  const TYPE_NAME: Record<string, string> = { CLASS_SECTION: 'a class section', CLASS: 'a class', SUBJECT: 'a subject', STUDENT: 'a student', RESULT: 'a result', ASSESSMENT_CONFIG: 'an assessment' }
  /** What this assignment is limited to, by name. Empty means it applies to everything in its scope. */
  const limits = (a: UserRoleAssignment) => (a.resources ?? []).map((r) => r.name ?? TYPE_NAME[r.resourceType ?? ''] ?? 'something')
  const areas = (a: UserRoleAssignment) => modulesOf(roleById.get(a.role?.id)?.permissionCodes ?? []).map(humanizeKey)
  const refreshAccess = () => refresh(getGetUserRolesQueryKey(userId), getGetEffectiveRolesQueryKey(userId))

  const columns: Column<UserRoleAssignment>[] = [
    { header: 'Role', primary: true, cell: (a) => <div><p className="font-medium text-ink">{a.role?.name}</p><p className="text-xs text-ink-3">{roleById.get(a.role?.id)?.permissionCodes?.length ?? '?'} permissions</p></div> },
    { header: 'Applies', cell: (a) => <Badge tone={a.scopeType === 'ORGANIZATION' ? 'brand' : 'neutral'}>{scopeText(a)}</Badge> },
    { header: 'Limited to', cell: (a) => (limits(a).length ? <span className="text-ink">{limits(a).join(', ')}</span> : <span className="text-ink-3">Everything in scope</span>) },
    { header: 'Since', cell: (a) => date(a.createdAt) },
    { header: '', className: 'w-10 text-right', cell: (a) => <RowMenu label={a.role?.name ?? 'role'} actions={[{ label: 'Revoke', danger: true, hidden: !has('ROLE_REVOKE'), onSelect: () => setRevoking(a) }]} /> },
  ]

  const doConfirm = async () => {
    if (confirm === 'reset') {
      let temp: string | undefined
      const ok = await run(async () => { temp = (await reset.mutateAsync({ userId })).temporaryPassword })
      if (ok && temp) setSecret(temp)
    } else {
      await run(async () => { await (confirm === 'disable' ? disable : enable).mutateAsync({ userId }); await refresh(getGetUserProfileQueryKey(userId), getListUsersQueryKey(), getListUsersInCurrentBranchQueryKey()) }, confirm === 'disable' ? 'Account disabled.' : 'Account enabled.')
    }
  }

  if (profile.isError) return <><Back slug={slug} /><ErrorState error={profile.error} onRetry={() => profile.refetch()} /></>
  return (
    <>
      <Back slug={slug} />
      <div className="mb-6 flex flex-wrap items-start justify-between gap-4">
        <div className="min-w-0">
          {profile.isPending ? <Skeleton className="h-8 w-64" /> : <h1 className="truncate text-2xl font-semibold tracking-tight text-ink">{name}</h1>}
          {u && <div className="mt-2 flex flex-wrap items-center gap-2 text-sm text-ink-2"><span>{u.email}</span><span aria-hidden>·</span><Badge tone={u.isActive === false ? 'warn' : 'ok'}>{u.isActive === false ? 'Disabled' : 'Active'}</Badge></div>}
        </div>
        {u && <div className="flex flex-wrap gap-2">
          {has('USER_RESET_PASSWORD') && <Button variant="secondary" onClick={() => setConfirm('reset')}><KeyRound className="h-4 w-4" aria-hidden />Reset password</Button>}
          {u.isActive === false ? has('USER_ENABLE') && <Button variant="secondary" onClick={() => setConfirm('enable')}>Enable account</Button> : has('USER_DISABLE') && <Button variant="secondary" onClick={() => setConfirm('disable')}>Disable account</Button>}
          {has('USER_UPDATE') && <Button onClick={() => setEditOpen(true)}><Pencil className="h-4 w-4" aria-hidden />Edit</Button>}
        </div>}
      </div>

      <Tabs label="User sections" value={tab} onChange={setTab} tabs={[{ value: 'access', label: 'Access' }, { value: 'details', label: 'Details' }]} />

      {tab === 'details' && (
        <Card className="p-5"><dl className="grid gap-x-8 gap-y-5 sm:grid-cols-2">
          {[['First name', u?.firstName], ['Last name', u?.lastName], ['Email', u?.email], ['Phone', u?.phone || '-'], ['Account created', date(u?.createdAt)]].map(([k, v]) => <div key={k}><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">{k}</dt><dd className="mt-0.5 text-sm text-ink">{profile.isPending ? <Skeleton className="h-5 w-40" /> : v ?? '-'}</dd></div>)}
        </dl></Card>
      )}

      {tab === 'access' && (
        <div className="space-y-8">
          <section aria-labelledby="eff">
            <h2 id="eff" className="mb-1 flex items-center gap-2 text-sm font-semibold text-ink"><ShieldCheck className="h-4 w-4 text-brand" aria-hidden />What {u?.firstName ?? 'they'} can do in {active?.name ?? 'this branch'}</h2>
            <p className="mb-3 text-sm text-ink-2">This is what applies right now, combining everything they have been assigned.</p>
            {effective.isError ? <ErrorState error={effective.error} onRetry={() => effective.refetch()} />
              : effective.isPending ? <Skeleton className="h-24 w-full" />
              : (effective.data ?? []).length === 0 ? <EmptyState title="No access here" description="They have no role that applies in this branch." />
              : <Card className="divide-y divide-line">{(effective.data ?? []).map((a) => (
                  <div key={a.id} className="space-y-2 p-4">
                    <div className="flex items-center justify-between gap-2"><p className="text-sm font-medium text-ink">{a.role?.name}</p><Badge tone={a.scopeType === 'ORGANIZATION' ? 'brand' : 'neutral'}>{scopeText(a)}</Badge></div>
                    {limits(a).length > 0 && <p className="text-xs text-ink-2">Limited to <b className="text-ink">{limits(a).join(', ')}</b></p>}
                    {areas(a).length > 0 ? <div className="flex flex-wrap gap-1.5">{areas(a).map((m) => <span key={m} className="rounded-md bg-surface-2 px-2 py-0.5 text-xs text-ink-2">{m}</span>)}</div> : <p className="text-xs text-ink-3">{roles.isError ? "You can't see the permissions in this role." : 'This role has no permissions yet.'}</p>}
                  </div>))}</Card>}
          </section>

          <section aria-labelledby="all">
            <div className="mb-3 flex items-center justify-between gap-3">
              <h2 id="all" className="text-sm font-semibold text-ink">All role assignments</h2>
              {has('ROLE_ASSIGN') && <Button size="sm" onClick={() => setAssignOpen(true)}><Plus className="h-4 w-4" aria-hidden />Assign a role</Button>}
            </div>
            {all.isError ? <ErrorState error={all.error} onRetry={() => all.refetch()} />
              : !all.isPending && (all.data ?? []).length === 0 ? <EmptyState title="No roles assigned" description="Assign a role so they can start working." action={has('ROLE_ASSIGN') ? <Button onClick={() => setAssignOpen(true)}><Plus className="h-4 w-4" aria-hidden />Assign a role</Button> : undefined} />
              : <DataTable columns={columns} rows={all.data ?? []} rowKey={(a) => a.id ?? ''} loading={all.isPending} />}
          </section>
        </div>
      )}

      {u && <UserFormDialog user={u} open={editOpen} onOpenChange={setEditOpen} />}
      <AssignRoleDialog open={assignOpen} onOpenChange={setAssignOpen} roles={roles.data ?? []} rolesError={roles.isError} personName={name}
        submit={async (p) => { await assign.mutateAsync({ userId, data: p }); await refreshAccess() }} />
      <ConfirmDialog open={!!revoking} onOpenChange={(o) => !o && setRevoking(null)} danger title={`Revoke ${revoking?.role?.name}?`} confirmLabel="Revoke role"
        description={<>{name} will lose what <b>{revoking?.role?.name}</b> gave them ({revoking ? scopeText(revoking) : ''}{revoking && limits(revoking).length ? `, limited to ${limits(revoking).join(', ')}` : ''}). Other roles they have are not affected.</>}
        onConfirm={async () => { if (revoking?.id) await run(async () => { await revoke.mutateAsync({ userId, assignmentId: revoking.id! }); await refreshAccess() }, 'Role revoked.') }} />
      <ConfirmDialog open={!!confirm} onOpenChange={(o) => !o && setConfirm(null)} danger={confirm !== 'enable'}
        title={confirm === 'reset' ? 'Reset password?' : confirm === 'disable' ? `Disable ${name}?` : `Enable ${name}?`} confirmLabel={confirm === 'reset' ? 'Reset password' : confirm === 'disable' ? 'Disable account' : 'Enable account'}
        description={confirm === 'reset' ? 'They will get a new temporary password and the old one stops working.' : confirm === 'disable' ? 'They will not be able to sign in until the account is enabled again.' : 'They will be able to sign in again.'} onConfirm={doConfirm} />
      <SecretDialog secret={secret} title="Password reset" intro={`${name} has a new temporary password.`} onClose={() => setSecret(null)} />
    </>
  )
}

function Back({ slug }: { slug: string }) {
  return <Link to={`/${slug}/admin/users` as never} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-ink"><ArrowLeft className="h-4 w-4" aria-hidden />All users</Link>
}
