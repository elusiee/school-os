type ExistingRole = {
  systemRole?: boolean
  permissionCodes?: string[]
}

export type PresetImportAction = 'create' | 'update' | 'skip' | 'protected'

export function presetImportAction(
  existing: ExistingRole | undefined,
  recommended: readonly string[],
): PresetImportAction {
  if (!existing) return 'create'
  if (existing.systemRole) return 'protected'

  const current = new Set((existing.permissionCodes ?? []).map((code) => code.trim().toUpperCase()))
  const next = new Set(recommended.map((code) => code.trim().toUpperCase()))
  return current.size === next.size && [...current].every((code) => next.has(code))
    ? 'skip'
    : 'update'
}
