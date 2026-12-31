import { useState } from 'react'
import { useBranches } from '@/app/workspace'
import {
  useBranchModuleSettings,
  useOrganizationModuleSettings,
  useUpdateBranchModuleSetting,
  useUpdateOrganizationModuleSetting,
  type EffectiveModuleStatus,
  type ManagedModuleCode,
} from '@/lib/api/module-settings'
import { normalizeError } from '@/lib/api/errors'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useToasts } from '@/stores/toast'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Switch } from '@/components/ui/controls'
import { ErrorState } from '@/components/ui/states'

function statusBadge(item: EffectiveModuleStatus): { label: string; tone: 'ok' | 'warn' | 'neutral' | 'danger' } {
  if (!item.planEntitled) return { label: 'Not in plan', tone: 'neutral' }
  if (!item.orgEnabled) return { label: 'Disabled (org)', tone: 'warn' }
  if (item.branchId && !item.branchEnabled) return { label: 'Disabled (branch)', tone: 'warn' }
  return { label: 'Enabled', tone: 'ok' }
}

function descriptionFor(moduleCode: ManagedModuleCode): string {
  return moduleCode === 'HOSTEL'
    ? 'Boarding facilities, full-time & temporary allocations, roll calls, leave/exeat, feeding, welfare and maintenance.'
    : 'School-owned and contracted buses, driver/attendant accounts, routes, allocations, trips, QR boarding and GPS tracking.'
}

export function ModuleSettingsSection() {
  const { has, hasSchoolWide } = usePermissions()
  const { branches, active } = useBranches()
  const toast = useToasts((s) => s.push)
  const canView = has('MODULE_SETTINGS_VIEW')
  const canManageOrg = hasSchoolWide('MODULE_SETTINGS_MANAGE')
  const canManageBranch = has('BRANCH_MODULE_SETTINGS_MANAGE')
  const selectedBranchId = active?.id ?? branches[0]?.id ?? null
  const [reason, setReason] = useState('')

  const orgQuery = useOrganizationModuleSettings(canView)
  const branchQuery = useBranchModuleSettings(selectedBranchId, canView && !!selectedBranchId)
  const updateOrg = useUpdateOrganizationModuleSetting()
  const updateBranch = useUpdateBranchModuleSetting()

  if (!canView) return null
  if (orgQuery.isLoading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-32 w-full" />
        <Skeleton className="h-32 w-full" />
      </div>
    )
  }
  if (orgQuery.isError) {
    return <ErrorState error={orgQuery.error} onRetry={() => orgQuery.refetch()} />
  }

  const toggleOrg = async (item: EffectiveModuleStatus, enabled: boolean) => {
    try {
      await updateOrg.mutateAsync({
        moduleCode: item.moduleCode,
        body: { enabled, reason: reason.trim() || undefined },
      })
      toast(`${item.displayName} ${enabled ? 'enabled' : 'disabled'} for the organization.`, 'ok')
    } catch (e) {
      toast(normalizeError(e).message, 'danger')
    }
  }

  const toggleBranch = async (item: EffectiveModuleStatus, enabled: boolean) => {
    if (!selectedBranchId) return
    try {
      await updateBranch.mutateAsync({
        branchId: selectedBranchId,
        moduleCode: item.moduleCode,
        body: { enabled, reason: reason.trim() || undefined },
      })
      toast(`${item.displayName} ${enabled ? 'enabled' : 'disabled'} for this branch.`, 'ok')
    } catch (e) {
      toast(normalizeError(e).message, 'danger')
    }
  }

  return (
    <div className="space-y-5">
      <Card className="p-5">
        <h2 className="text-sm font-semibold text-ink">Organization modules</h2>
        <p className="mt-0.5 text-sm text-ink-2">
          Hostel and Transportation are independently controlled. Both require plan entitlement and organization activation before any branch can enable them. Disabling preserves historical records.
        </p>

        {(canManageOrg || canManageBranch) && (
          <div className="mt-4 max-w-md">
            <Field id="module-change-reason" label="Change reason (optional)" hint="Recorded in the audit trail when toggling a module.">
              {(a) => <Input {...a} value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} placeholder="e.g. Pilot launch for Main Campus" />}
            </Field>
          </div>
        )}

        <div className="mt-4 divide-y divide-line rounded-lg border border-line bg-surface">
          {(orgQuery.data ?? []).map((item) => {
            const badge = statusBadge(item)
            const toggleDisabled = !canManageOrg || updateOrg.isPending || (!item.orgEnabled && !item.planEntitled)
            return (
              <div key={item.moduleCode} className="flex flex-wrap items-center justify-between gap-4 p-4">
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <span className="text-sm font-medium text-ink">{item.displayName}</span>
                    <Badge tone={badge.tone}>{badge.label}</Badge>
                  </div>
                  <p className="mt-1 text-xs text-ink-3">{descriptionFor(item.moduleCode)}</p>
                </div>
                <Switch
                  label={`Enable ${item.displayName} for organization`}
                  checked={item.orgEnabled}
                  disabled={toggleDisabled}
                  onCheckedChange={(next: boolean) => toggleOrg(item, next)}
                />
              </div>
            )
          })}
        </div>
      </Card>

      {selectedBranchId && (
        <Card className="p-5">
          <h2 className="text-sm font-semibold text-ink">
            Active branch modules{active?.name ? ` — ${active.name}` : ''}
          </h2>
          <p className="mt-0.5 text-sm text-ink-2">
            Switch branches from the top bar to configure each campus independently. Unset branches default to disabled.
          </p>

          {branchQuery.isLoading ? (
            <div className="mt-4 space-y-2"><Skeleton className="h-16 w-full" /><Skeleton className="h-16 w-full" /></div>
          ) : branchQuery.isError ? (
            <div className="mt-4"><ErrorState error={branchQuery.error} onRetry={() => branchQuery.refetch()} /></div>
          ) : (
            <div className="mt-4 divide-y divide-line rounded-lg border border-line bg-surface">
              {(branchQuery.data ?? []).map((item) => {
                const badge = statusBadge(item)
                const branchOn = Boolean(item.branchEnabled)
                const toggleDisabled = !canManageBranch || updateBranch.isPending || (!branchOn && (!item.planEntitled || !item.orgEnabled))
                return (
                  <div key={item.moduleCode} className="flex flex-wrap items-center justify-between gap-4 p-4">
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-medium text-ink">{item.displayName}</span>
                        <Badge tone={badge.tone}>{badge.label}</Badge>
                      </div>
                      {!item.planEntitled && (
                        <p className="mt-1 text-xs text-ink-3">This module is not included in your current subscription plan.</p>
                      )}
                      {item.planEntitled && !item.orgEnabled && (
                        <p className="mt-1 text-xs text-ink-3">Enable this module at organization level before turning it on for this branch.</p>
                      )}
                    </div>
                    <Switch
                      label={`Enable ${item.displayName} for branch`}
                      checked={branchOn}
                      disabled={toggleDisabled}
                      onCheckedChange={(next: boolean) => toggleBranch(item, next)}
                    />
                  </div>
                )
              })}
            </div>
          )}
        </Card>
      )}
    </div>
  )
}
