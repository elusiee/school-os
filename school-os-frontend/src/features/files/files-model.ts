export const CATEGORIES = [
  { value: 'DOCUMENT', label: 'Documents' },
  { value: 'IMAGE', label: 'Images' },
  { value: 'LOGO', label: 'Logos' },
  { value: 'IMPORT_FILE', label: 'Import files' },
  { value: 'OTHER', label: 'Other' },
] as const
export type Category = typeof CATEGORIES[number]['value']

export const categoryLabel = (c?: string): string => CATEGORIES.find((x) => x.value === c)?.label ?? c ?? ''

/** A picture the browser can show in an image tag. */
export const isImage = (contentType?: string): boolean => !!contentType && contentType.toLowerCase().startsWith('image/')

/** The share of storage used, from 0 to 1, or undefined when there is no limit to compare with. */
export function usedFraction(used?: number, limit?: number): number | undefined {
  if (used == null || !limit || limit <= 0) return undefined
  return Math.min(1, Math.max(0, used / limit))
}
export const usageTone = (f: number): 'ok' | 'warn' | 'danger' => (f >= 0.9 ? 'danger' : f >= 0.75 ? 'warn' : 'ok')

/** The name to show: the name given at upload, otherwise the file's own name. */
export const assetTitle = (a: { name?: string; fileName?: string }): string => a.name || a.fileName || 'File'

/** The school logo is in use by the school, so the list does not offer to delete it. */
export const canDeleteAsset = (a: { schoolLogo?: boolean }): boolean => !a.schoolLogo
