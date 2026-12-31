import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'

export type ManagedModuleCode = 'HOSTEL' | 'TRANSPORTATION'

export interface EffectiveModuleStatus {
  moduleCode: ManagedModuleCode
  entitlementCode: string
  displayName: string
  branchId: string | null
  planEntitled: boolean
  orgEnabled: boolean
  branchEnabled: boolean | null
  effectiveEnabled: boolean
  statusReason: 'ENABLED' | 'PLAN_NOT_ENTITLED' | 'ORG_DISABLED' | 'BRANCH_DISABLED' | string
  updatedAt: string | null
}

export interface ModuleSettingsUpdateRequest {
  enabled: boolean
  reason?: string
  forceWindDown?: boolean
}

export const moduleSettingsKeys = {
  all: ['module-settings'] as const,
  org: () => ['module-settings', 'organization'] as const,
  branch: (branchId: string) => ['module-settings', 'branch', branchId] as const,
}

export function useOrganizationModuleSettings(enabled = true) {
  return useQuery({
    queryKey: moduleSettingsKeys.org(),
    enabled,
    queryFn: async () => (await api.get<EffectiveModuleStatus[]>('/module-settings/organization')).data,
  })
}

export function useBranchModuleSettings(branchId: string | null | undefined, enabled = true) {
  return useQuery({
    queryKey: moduleSettingsKeys.branch(branchId ?? ''),
    enabled: enabled && !!branchId,
    queryFn: async () => (await api.get<EffectiveModuleStatus[]>(`/module-settings/branches/${branchId}`)).data,
  })
}

export function useUpdateOrganizationModuleSetting() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: async ({ moduleCode, body }: { moduleCode: ManagedModuleCode; body: ModuleSettingsUpdateRequest }) =>
      (await api.put<EffectiveModuleStatus>(`/module-settings/organization/${moduleCode}`, body)).data,
    onSuccess: () => qc.invalidateQueries({ queryKey: moduleSettingsKeys.all }),
  })
}

export function useUpdateBranchModuleSetting() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: async ({
      branchId,
      moduleCode,
      body,
    }: {
      branchId: string
      moduleCode: ManagedModuleCode
      body: ModuleSettingsUpdateRequest
    }) => (await api.put<EffectiveModuleStatus>(`/module-settings/branches/${branchId}/${moduleCode}`, body)).data,
    onSuccess: () => qc.invalidateQueries({ queryKey: moduleSettingsKeys.all }),
  })
}

/** Pure helper mirroring the backend fail-closed rule for navigation & UI visibility. */
export function isModuleEffective(
  statuses: readonly EffectiveModuleStatus[] | undefined,
  moduleCode: ManagedModuleCode,
): boolean {
  if (!statuses) return false
  return statuses.some((s) => s.moduleCode === moduleCode && s.effectiveEnabled)
}
