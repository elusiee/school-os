import { useEffect, useMemo, useState } from 'react'
import { Check, RefreshCw, ShieldPlus } from 'lucide-react'
import { useAuth } from '@/stores/auth'
import { useBranches } from '@/app/workspace'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'
import { PERMISSION_LABELS, PERMISSION_MODULES } from '@/lib/permissions/codes'
import { assignmentAppliesToBranch, computeAccess } from '@/lib/permissions/effective'
import type { AuthorizationAssignment } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Badge, Card } from '@/components/ui/primitives'
import { PageHeader } from '@/components/ui/states'
import { ConfirmDialog } from '@/components/ui/dialog'
import { useToasts } from '@/stores/toast'

const label = (code: string) => PERMISSION_LABELS[code as keyof typeof PERMISSION_LABELS] ?? code

function groupCodes(codes: ReadonlySet<string>): { module: string; codes: string[] }[] {
  const groups: { module: string; codes: string[] }[] = Object.entries(PERMISSION_MODULES)
    .map(([module, list]) => ({ module, codes: list.filter((code) => codes.has(code)) as string[] }))
    .filter((group) => group.codes.length > 0)
  const known = new Set<string>(groups.flatMap((group) => group.codes))
  const other = [...codes].filter((code) => !known.has(code))
  if (other.length) groups.push({ module: 'Other', codes: other })
  return groups
}

function PermissionGroups({ codes }: { codes: ReadonlySet<string> }) {
  const groups = useMemo(() => groupCodes(codes), [codes])
  if (!codes.size) return <p className="text-sm text-ink-3">None.</p>
  return (
    <div className="space-y-2">
      {groups.map((group) => (
        <details key={group.module} className="rounded-lg border border-line bg-surface-2/40 px-3 py-2" open={groups.length === 1}>
          <summary className="cursor-pointer text-sm font-medium text-ink">
            {group.module} <span className="text-ink-3">({group.codes.length})</span>
          </summary>
          <ul className="mt-2 grid gap-1 sm:grid-cols-2">
            {group.codes.map((code) => (
              <li key={code} className="text-xs text-ink-2">
                {label(code)} <span className="text-ink-3">· {code}</span>
              </li>
            ))}
          </ul>
        </details>
      ))}
    </div>
  )
}

function scopeLabel(assignment: AuthorizationAssignment): string {
  if (assignment.scope?.type === 'ORGANIZATION') return 'All campuses'
  const parts = [assignment.scope?.branch?.name ?? 'Branch']
  if (assignment.scope?.classInfo?.name) parts.push(assignment.scope.classInfo.name)
  if (assignment.scope?.classSection?.name) parts.push(assignment.scope.classSection.name)
  if (assignment.scope?.subject?.name) parts.push(assignment.scope.subject.name)
  return parts.join(' · ')
}

function resourceLabel(assignment: AuthorizationAssignment): string {
  const count = assignment.scope?.resources?.length ?? 0
  if (count > 0) return `${count} specific ${count === 1 ? 'resource' : 'resources'}`
  if (assignment.scope?.classInfo || assignment.scope?.classSection || assignment.scope?.subject) return 'Specific class or subject'
  return 'Whole branch'
}

function AssignmentCard({ assignment }: { assignment: AuthorizationAssignment }) {
  const codes = useMemo(() => new Set(assignment.permissions ?? []), [assignment.permissions])
  return (
    <details className="rounded-xl border border-line bg-surface p-4">
      <summary className="flex cursor-pointer flex-wrap items-center gap-2">
        <span className="font-medium text-ink">{assignment.role?.name ?? 'Unknown role'}</span>
        <Badge tone={assignment.scope?.type === 'ORGANIZATION' ? 'brand' : 'neutral'}>{scopeLabel(assignment)}</Badge>
        <span className="text-xs text-ink-3">{codes.size} permissions</span>
      </summary>
      <p className="mt-3 text-xs text-ink-3">{assignment.role?.description ?? 'No description available.'}</p>
      <p className="mt-1 text-xs text-ink-3">Scope: {resourceLabel(assignment)}</p>
      <div className="mt-3">
        <PermissionGroups codes={codes} />
      </div>
    </details>
  )
}

export function ProfilePage() {
  const user = useAuth((s) => s.user)
  const assignments = useAuth((s) => s.assignments)
  const refreshAssignments = useAuth((s) => s.refreshAssignments)
  const selfAssignParent = useAuth((s) => s.selfAssignParent)
  const { active, roles, activeRole, switchRole } = useBranches()
  const { access } = usePermissions()
  const isParentPortal = useIsParentPortal()
  const toast = useToasts((s) => s.push)
  const [showAddParent, setShowAddParent] = useState(false)

  useEffect(() => {
    void refreshAssignments()
  }, [refreshAssignments])

  const branchId = active?.id ?? null
  const isSchoolOwner = assignments.some((a) => a.role?.systemRole === true && a.role.name === 'SCHOOL_OWNER')
  const hasParent = assignments.some((a) => a.permissions?.includes('PARENT_PORTAL_VIEW'))
  const canAddParent = isSchoolOwner && !hasParent
  const applicable = useMemo(
    () => assignments.filter((assignment) => assignmentAppliesToBranch(assignment, branchId)),
    [assignments, branchId]
  )
  const elsewhere = useMemo(
    () => assignments.filter((assignment) => !applicable.includes(assignment)),
    [assignments, applicable]
  )
  const allBranchAccess = useMemo(() => computeAccess(assignments, branchId), [assignments, branchId])

  return (
    <>
      <PageHeader
        title="My profile"
        description="Who you are in this school, what roles you hold, and which permissions those roles give you here."
        actions={
          <Button variant="secondary" onClick={() => void refreshAssignments()}>
            <RefreshCw className="h-4 w-4" aria-hidden />Refresh
          </Button>
        }
      />

      <div className="space-y-5">
        <Card className="p-5">
          <div className="flex flex-wrap items-center gap-4">
            <span className="flex h-12 w-12 items-center justify-center rounded-full bg-brand text-sm font-semibold text-brand-ink">
              {user?.firstName?.[0] ?? ''}{user?.lastName?.[0] ?? ''}
            </span>
            <div className="min-w-0">
              <p className="text-lg font-semibold text-ink">{user?.firstName} {user?.lastName}</p>
              <p className="text-sm text-ink-2">{user?.email}</p>
              <p className="mt-1 text-xs text-ink-3">Working in {active?.name ?? 'your school'} · {assignments.length} role assignment{assignments.length === 1 ? '' : 's'}</p>
            </div>
          </div>
        </Card>

        <Card className="p-5">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h2 className="text-base font-semibold text-ink">Roles & Access</h2>
              <p className="mt-1 max-w-2xl text-sm text-ink-2">
                Review the roles assigned to your account in this school. Changing your active role focus affects what you see here; the server still enforces all roles assigned to you.
              </p>
            </div>
          </div>
          <div className="mt-4 space-y-4">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-ink-3">Assigned roles</p>
              {assignments.length === 0 ? (
                <p className="mt-2 text-sm text-ink-3">No role assignments on your account.</p>
              ) : (
                <ul className="mt-2 flex flex-wrap gap-2">
                  {assignments.map((a) => (
                    <li key={a.assignmentId ?? `${a.role?.name}-${a.scope?.type}`}>
                      <Badge tone="neutral">
                        {a.role?.name ?? 'Unknown role'}{a.scope?.type === 'ORGANIZATION' ? ' (All campuses)' : a.scope?.branch?.name ? ` (${a.scope.branch.name})` : ''}
                      </Badge>
                    </li>
                  ))}
                </ul>
              )}
            </div>
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-ink-3">Active role</p>
              <p className="mt-2 text-sm text-ink-2">
                {activeRole ? (
                  <>
                    <span className="font-medium text-ink">{activeRole.roleName}</span>
                    <span className="text-ink-3"> — {activeRole.scopeLabel}</span>
                  </>
                ) : (
                  <>
                    <span className="font-medium text-ink">All roles</span>
                    <span className="text-ink-3"> — Combined view of permissions from every role assigned to you in this context.</span>
                  </>
                )}
              </p>
            </div>
            {canAddParent && (
              <div className="rounded-lg border border-line bg-surface-2/40 p-4">
                <p className="text-sm font-medium text-ink">Add a role to your account</p>
                <p className="mt-1 text-sm text-ink-2">
                  You can add the <span className="font-medium">Parent</span> role to switch into Parent Portal. Adding it does not automatically grant access to any student — you must be linked to children, and relationship checks still apply.
                </p>
                <div className="mt-3">
                  <Button size="sm" onClick={() => setShowAddParent(true)}>
                    <ShieldPlus className="h-4 w-4" aria-hidden />Add Parent role
                  </Button>
                </div>
              </div>
            )}
            {!canAddParent && isSchoolOwner && hasParent && (
              <p className="text-sm text-ink-3">You already have the Parent role assigned.</p>
            )}
          </div>
        </Card>

        {!isParentPortal && roles.length > 0 && (
          <Card className="p-5">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <h2 className="text-base font-semibold text-ink">Role focus</h2>
                <p className="mt-1 max-w-2xl text-sm text-ink-2">
                  Choose which role this portal shows you. This is a view setting only — the server still enforces
                  every role assigned to you, and it does not change what your account can actually do.
                </p>
              </div>
              <Badge tone={activeRole ? 'brand' : 'neutral'}>{activeRole ? `Focused: ${activeRole.roleName}` : 'All roles'}</Badge>
            </div>
            <div className="mt-4 flex flex-wrap gap-2">
              <Button
                size="sm"
                variant={activeRole ? 'secondary' : 'primary'}
                onClick={() => switchRole(null)}
              >
                {!activeRole && <Check className="h-4 w-4" aria-hidden />}All roles
              </Button>
              {roles.map((role) => (
                <Button
                  key={role.id}
                  size="sm"
                  variant={activeRole?.id === role.id ? 'primary' : 'secondary'}
                  onClick={() => switchRole(role.id)}
                  title={role.scopeLabel}
                >
                  {activeRole?.id === role.id && <Check className="h-4 w-4" aria-hidden />}
                  {role.roleName} <span className="opacity-70">· {role.scopeLabel}</span>
                </Button>
              ))}
            </div>
          </Card>
        )}

        <Card className="p-5">
          <h2 className="text-base font-semibold text-ink">Your roles in {active?.name ?? 'this branch'}</h2>
          <p className="mt-1 text-sm text-ink-2">These assignments are active in the branch you are currently working in.</p>
          <div className="mt-4 space-y-3">
            {applicable.length === 0 ? <p className="text-sm text-ink-3">No role assignments apply to this branch.</p> : applicable.map((assignment) => (
              <AssignmentCard key={assignment.assignmentId ?? assignment.role?.name} assignment={assignment} />
            ))}
          </div>
          {elsewhere.length > 0 && (
            <details className="mt-4 rounded-xl border border-line bg-surface-2/40 p-4">
              <summary className="cursor-pointer text-sm font-medium text-ink">
                Other branches ({elsewhere.length})
              </summary>
              <p className="mt-2 text-xs text-ink-3">
                {elsewhere.map((a) => `${a.role?.name ?? 'Role'} — ${scopeLabel(a)}`).join(' · ')}
              </p>
            </details>
          )}
        </Card>

        <Card className="p-5">
          <h2 className="text-base font-semibold text-ink">Effective permissions here</h2>
          <p className="mt-1 text-sm text-ink-2">
            The union of the roles above, as used to show menus and screens. The backend checks your real permissions
            on every request, so this list is a guide rather than a security boundary.
          </p>
          <div className="mt-3 flex flex-wrap gap-2 text-xs">
            <Badge tone="brand">Focused: {access.all.size} held</Badge>
            <Badge tone="neutral">All roles: {allBranchAccess.all.size} held</Badge>
            <Badge tone="neutral">{access.broad.size} broad in focus</Badge>
            <Badge tone="neutral">{access.org.size} school-wide in focus</Badge>
          </div>
          <div className="mt-4">
            <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-3">Focused view: {activeRole?.roleName ?? 'all roles'}</p>
            <PermissionGroups codes={access.all} />
          </div>
          <div className="mt-5">
            <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-3">All roles in this branch</p>
            <PermissionGroups codes={allBranchAccess.all} />
          </div>
        </Card>
      </div>
      <ConfirmDialog
        open={showAddParent}
        onOpenChange={setShowAddParent}
        title="Add Parent role to your account"
        description="This lets you switch to Parent Portal using your existing account. It does not automatically grant access to any student — you must be linked to children, and relationship checks still apply."
        confirmLabel="Add Parent role"
        onConfirm={async () => {
          try {
            await selfAssignParent()
            toast('Parent role added. You can now switch to Parent Portal if available.', 'ok')
          } catch (e) {
            toast(e instanceof Error ? e.message : 'Could not add Parent role.', 'danger')
          }
        }}
      />
    </>
  )
}
