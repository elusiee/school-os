import { useEffect, useState } from 'react'
import { useBranches } from '@/app/workspace'
import { ResourceScopeEditor, SCOPE_TYPES, type ScopeRow } from '@/features/shared/resource-scope'
import { useRun } from '@/features/shared/actions'
import type { RoleResponse } from '@/lib/api/generated/model'
import { Modal } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/primitives'
import { Combobox, Segmented, Select } from '@/components/ui/controls'

export interface AssignPayload { roleId: string; scopeType: 'ORGANIZATION' | 'BRANCH'; branchId?: string; resourceScopes?: { resourceType: ScopeRow['resourceType']; resourceId: string }[] }

/**
 * Giving someone a role, step by step: which role, where it applies, and (optionally) which classes,
 * subjects or students it is limited to. The summary line says what will actually happen.
 */
export function AssignRoleDialog({ open, onOpenChange, roles, rolesError, personName, submit }: {
  open: boolean
  onOpenChange: (o: boolean) => void
  roles: RoleResponse[]
  rolesError?: boolean
  personName: string
  submit: (payload: AssignPayload) => Promise<unknown>
}) {
  const { branches, active, orgWide } = useBranches()
  const run = useRun()
  const [roleId, setRoleId] = useState('')
  const [scopeType, setScopeType] = useState<'ORGANIZATION' | 'BRANCH'>('BRANCH')
  const [branchId, setBranchId] = useState('')
  const [rows, setRows] = useState<ScopeRow[]>([])
  const [busy, setBusy] = useState(false)
  const [touched, setTouched] = useState(false)

  useEffect(() => { if (open) { setRoleId(''); setScopeType('BRANCH'); setBranchId(active?.id ?? branches[0]?.id ?? ''); setRows([]); setTouched(false) } }, [open]) // eslint-disable-line react-hooks/exhaustive-deps
  const role = roles.find((r) => r.id === roleId)
  const branch = branches.find((b) => b.id === branchId)
  const complete = rows.every((r) => r.resourceId)
  const valid = !!roleId && (scopeType === 'ORGANIZATION' || !!branchId) && complete
  const where = scopeType === 'ORGANIZATION' ? 'across the whole school' : `in ${branch?.name ?? 'the chosen branch'}`
  const limits = rows.filter((r) => r.resourceId).map((r) => r.label ?? SCOPE_TYPES.find((t) => t.value === r.resourceType)?.label)

  const go = async () => {
    setTouched(true)
    if (!valid) return
    setBusy(true)
    const ok = await run(() => submit({ roleId, scopeType, branchId: scopeType === 'BRANCH' ? branchId : undefined, resourceScopes: rows.length ? rows.map((r) => ({ resourceType: r.resourceType, resourceId: r.resourceId })) : undefined }), 'Role assigned.')
    setBusy(false)
    if (ok) onOpenChange(false)
  }

  return (
    <Modal open={open} onOpenChange={onOpenChange} size="md" title="Assign a role" description={`Choose what ${personName} can do, and where.`}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={busy}>Cancel</Button><Button onClick={go} loading={busy}>Assign role</Button></>}>
      <div className="space-y-5">
        <Field id="assign-role" label="Role" required error={touched && !roleId ? 'Choose a role' : undefined}
          hint={rolesError ? "You can't see the list of roles with your access." : role ? `${role.permissionCodes?.length ?? 0} permissions` : undefined}>
          {(a) => <Combobox id={a.id} invalid={a['aria-invalid']} value={roleId} onChange={setRoleId} options={roles.filter((r) => r.id && r.active !== false).map((r) => ({ value: r.id!, label: r.name ?? 'Role', hint: r.description }))} placeholder="Search roles…" />}
        </Field>

        <div className="space-y-2">
          <p className="text-sm font-medium text-ink">Where it applies</p>
          {orgWide
            ? <Segmented label="Where the role applies" value={scopeType} onChange={setScopeType} options={[{ value: 'BRANCH', label: 'One branch' }, { value: 'ORGANIZATION', label: 'Whole school' }]} />
            : <p className="text-sm text-ink-2">Your access lets you give roles in your own branches.</p>}
          {scopeType === 'BRANCH' && (
            <Field id="assign-branch" label="Branch" required error={touched && !branchId ? 'Choose a branch' : undefined}>
              {(a) => <Select {...a} value={branchId} onChange={(e) => setBranchId(e.target.value)} placeholder="Choose a branch">{branches.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}</Select>}
            </Field>
          )}
        </div>

        <div className="space-y-2">
          <p className="text-sm font-medium text-ink">Limit it <span className="font-normal text-ink-3">(optional)</span></p>
          <ResourceScopeEditor rows={rows} onChange={setRows} />
          {touched && !complete && <p role="alert" className="text-xs font-medium text-danger">Choose something for every restriction, or remove it.</p>}
        </div>

        {role && (
          <p className="rounded-lg bg-surface-2 p-3 text-sm text-ink-2" aria-live="polite">
            {personName} will have <b className="text-ink">{role.name}</b> {where}{limits.length ? <>, limited to <b className="text-ink">{limits.join(', ')}</b></> : ''}.
          </p>
        )}
      </div>
    </Modal>
  )
}
