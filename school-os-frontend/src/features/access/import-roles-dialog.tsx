import { useEffect, useMemo, useState } from 'react'
import {
  useCreateRole,
  useUpdateRole,
  usePermissions as usePermissionCatalogue,
  getListRoleQueryKey,
} from '@/lib/api/generated/endpoints/role-controller/role-controller'
import type { PermissionResponse, RoleResponse } from '@/lib/api/generated/model'
import { ROLE_PRESETS, type RolePreset } from './role-presets'
import { presetImportAction } from './role-preset-import'
import { useRefresh, useRun } from '@/features/shared/actions'
import { useToasts } from '@/stores/toast'
import { humanizeKey } from '@/features/report-cards/model'
import { Modal } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { ErrorState } from '@/components/ui/states'
import { Badge } from '@/components/ui/primitives'

type ImportResult = {
  created: string[]
  updated: string[]
  skipped: string[]
  builtInUnchanged: string[]
  failed: string[]
}

type ImportAction = {
  preset: RolePreset
  existing?: RoleResponse
  action: 'create' | 'update' | 'skip' | 'protected'
}

function groupedCodes(codes: string[], catalogue: PermissionResponse[]) {
  const byCode = new Map(catalogue.filter((p) => p.code).map((p) => [p.code!, p]))
  const groups = new Map<string, { code: string; label: string | undefined; known: boolean }[]>()
  for (const code of codes) {
    const permission = byCode.get(code)
    const module = permission?.module || 'UNKNOWN'
    groups.set(module, [...(groups.get(module) ?? []), { code, label: permission?.name, known: !!permission }])
  }
  return [...groups.entries()].sort((a, b) => a[0].localeCompare(b[0]))
}

/**
 * Opt-in catalogue import. Creates missing roles from school_db_data.sql and can refresh
 * the permissions of an existing role when they no longer match the recommendation.
 * Role assignments are never changed.
 */
export function ImportRolesDialog({ open, onOpenChange, roles }: { open: boolean; onOpenChange: (open: boolean) => void; roles: RoleResponse[] }) {
  const catalogue = usePermissionCatalogue({ query: { enabled: open, staleTime: 5 * 60_000 } })
  const create = useCreateRole()
  const update = useUpdateRole()
  const run = useRun()
  const refresh = useRefresh()
  const toast = useToasts((s) => s.push)
  const [selected, setSelected] = useState<Set<string>>(() => new Set(ROLE_PRESETS.map((p) => p.name)))
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState<ImportResult | null>(null)

  useEffect(() => {
    if (open) { setSelected(new Set(ROLE_PRESETS.map((p) => p.name))); setResult(null) }
  }, [open])

  const existingByName = useMemo(() => new Map(
    roles.map((role) => [role.name?.trim().toLowerCase(), role]).filter((entry): entry is [string, RoleResponse] => !!entry[0])
  ), [roles])

  const knownCodes = useMemo(() => new Set(catalogue.data?.map((p) => p.code).filter((c): c is string => !!c) ?? []), [catalogue.data])
  const missingCodes = useMemo(() => new Set(ROLE_PRESETS.flatMap((p) => p.permissionCodes.filter((c) => !knownCodes.has(c)))), [knownCodes, catalogue.data])

  const actions: ImportAction[] = ROLE_PRESETS.filter((preset) => selected.has(preset.name)).map((preset) => {
    const existing = existingByName.get(preset.name.trim().toLowerCase())
    return { preset, existing, action: presetImportAction(existing, preset.permissionCodes) }
  })

  const importable = actions.filter((a) => a.action === 'create')
  const updatable = actions.filter((a) => a.action === 'update')
  const skipped = actions.filter((a) => a.action === 'skip')
  const protectedRoles = actions.filter((a) => a.action === 'protected')
  const actionable = importable.length + updatable.length

  const toggle = (name: string) => setSelected((prev) => {
    const next = new Set(prev)
    if (next.has(name)) next.delete(name); else next.add(name)
    return next
  })

  const submit = async () => {
    setBusy(true)
    const next: ImportResult = {
      created: [],
      updated: [],
      skipped: skipped.map((a) => a.preset.name),
      builtInUnchanged: protectedRoles.map((a) => a.preset.name),
      failed: [],
    }
    const ok = await run(async () => {
      for (const item of importable) {
        try {
          await create.mutateAsync({ data: { name: item.preset.name, description: item.preset.description, permissionCodes: item.preset.permissionCodes } })
          next.created.push(item.preset.name)
        } catch { next.failed.push(item.preset.name) }
      }
      for (const item of updatable) {
        try {
          await update.mutateAsync({
            roleId: item.existing!.id!,
            data: {
              name: item.preset.name,
              description: item.existing?.description || item.preset.description,
              permissionCodes: item.preset.permissionCodes,
            },
          })
          next.updated.push(item.preset.name)
        } catch { next.failed.push(item.preset.name) }
      }
      if (next.created.length || next.updated.length) await refresh(getListRoleQueryKey())
      setResult(next)
    })
    setBusy(false)
    const parts = [`Created ${next.created.length}`, `updated ${next.updated.length}`]
    if (next.skipped.length) parts.push(`skipped ${next.skipped.length} that were already up to date`)
    if (next.builtInUnchanged.length) parts.push(`left ${next.builtInUnchanged.length} built-in roles unchanged`)
    if (next.failed.length) parts.push(`failed ${next.failed.length}`)
    const summary = parts.join('; ') + '.'
    if (ok) toast(summary, next.failed.length ? 'danger' : 'ok')
    if (ok && next.failed.length === 0
      && next.skipped.length + next.builtInUnchanged.length === actions.length) onOpenChange(false)
  }

  return (
    <Modal open={open} onOpenChange={(o) => !busy && onOpenChange(o)} size="lg" title="Import recommended roles"
      description="Create missing roles and refresh the permissions of existing roles that no longer match the recommendation. Role assignments are never changed."
      footer={<>
        {result && <span role="status" className="mr-auto text-xs text-ink-2">Created {result.created.length}; updated {result.updated.length}; skipped {result.skipped.length}; built-in unchanged {result.builtInUnchanged.length}; failed {result.failed.length}.</span>}
        <Button variant="secondary" onClick={() => onOpenChange(false)} disabled={busy}>Cancel</Button>
        <Button onClick={submit} loading={busy} disabled={!actionable}>Import / update {actionable} role{actionable === 1 ? '' : 's'}</Button>
      </>}>
      <div className="space-y-3">
        <div className="rounded-xl bg-surface-2 p-3 text-xs text-ink-2">
          All {ROLE_PRESETS.length} presets are selected by default. Built-in roles are never changed by this import. Existing custom roles with differing permissions can be refreshed.
          {' '}SCHOOL_OWNER is never imported; Class Teacher is an appointment, not a role preset.
        </div>
        <div className="flex flex-wrap items-center gap-2 text-xs">
          <button type="button" className="font-medium text-brand hover:underline" onClick={() => setSelected(new Set(ROLE_PRESETS.map((p) => p.name)))} disabled={busy}>Select all</button>
          <span className="text-ink-3">·</span>
          <button type="button" className="font-medium text-brand hover:underline" onClick={() => setSelected(new Set())} disabled={busy}>Clear</button>
          <span className="ml-auto text-ink-2">{selected.size} of {ROLE_PRESETS.length} selected · {actionable} to apply</span>
        </div>
        {catalogue.isError ? <ErrorState error={catalogue.error} onRetry={() => catalogue.refetch()} />
          : catalogue.isPending ? <p className="text-xs text-ink-3">Loading the permission catalogue…</p>
            : missingCodes.size > 0 && <p role="status" className="rounded-lg bg-warn-soft px-3 py-2 text-xs text-warn">{missingCodes.size} preset permission{missingCodes.size === 1 ? '' : 's'} are not in the current catalogue and are flagged below.</p>}
        <div className="space-y-2">
          {ROLE_PRESETS.map((preset) => {
            const existing = existingByName.get(preset.name.trim().toLowerCase())
            const protectedRole = existing?.systemRole === true
            const stale = !!existing && !protectedRole && presetImportAction(existing, preset.permissionCodes) === 'update'
            const upToDate = !!existing && !protectedRole && !stale
            const isSelected = selected.has(preset.name)
            const missing = preset.permissionCodes.filter((code) => !knownCodes.has(code))
            const groups = groupedCodes(preset.permissionCodes, catalogue.data ?? [])
            return (
              <details key={preset.name} className="rounded-xl border border-line bg-surface">
                <summary className="flex cursor-pointer list-none items-start gap-3 px-3 py-2.5">
                  <input
                    type="checkbox"
                    aria-label={`Import ${preset.name}`}
                    checked={isSelected}
                    disabled={busy || upToDate || protectedRole}
                    onChange={() => toggle(preset.name)}
                    onClick={(e) => e.stopPropagation()}
                    className="mt-0.5 h-4 w-4 accent-[color:var(--brand)]"
                  />
                  <span className="min-w-0 flex-1">
                    <span className="flex flex-wrap items-center gap-2">
                      <span className="text-sm font-medium text-ink">{preset.name}</span>
                      {!existing && isSelected && <Badge tone="brand">New</Badge>}
                      {stale && <Badge tone="warn">Needs permission update</Badge>}
                      {upToDate && <Badge tone="neutral">Already up to date — skipped</Badge>}
                      {protectedRole && <Badge tone="neutral">Built-in — unchanged</Badge>}
                      {missing.length > 0 && <Badge tone="warn">{missing.length} unknown permission{missing.length === 1 ? '' : 's'}</Badge>}
                    </span>
                    <span className="mt-0.5 block text-xs text-ink-3">
                      {preset.description} · recommended {preset.permissionCodes.length} permissions
                      {existing && ` · currently ${existing.permissionCodes?.length ?? 0}`}
                    </span>
                  </span>
                </summary>
                <div className="space-y-2 border-t border-line px-3 py-3">
                  <p className="text-[11px] uppercase tracking-wide text-ink-3">Permissions in this preset</p>
                  {groups.map(([module, permissions]) => (
                    <details key={module} className="rounded-lg bg-surface-2">
                      <summary className="cursor-pointer list-none px-3 py-2 text-xs font-medium text-ink-2">{humanizeKey(module)} <span className="tabular-nums text-ink-3">({permissions.length})</span></summary>
                      <ul className="flex flex-wrap gap-1.5 px-3 pb-3">
                        {permissions.map((p) => <li key={p.code} className={`rounded-md border px-2 py-1 font-mono text-[11px] ${p.known ? 'border-line text-ink-2' : 'border-warn text-warn'}`} title={p.label ?? p.code}>{p.code}{p.known ? '' : ' (not in catalogue)'}</li>)}
                      </ul>
                    </details>
                  ))}
                </div>
              </details>
            )
          })}
        </div>
      </div>
    </Modal>
  )
}
