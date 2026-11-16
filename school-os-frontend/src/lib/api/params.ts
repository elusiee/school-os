/**
 * Spring binds a search object as flat query parameters (?nameOrId=ada&classSectionId=...).
 * Axios would send nested objects as criteria[nameOrId]=ada, which the backend would ignore.
 * Empty values are dropped, arrays repeat the key.
 */
export function serializeParams(params: Record<string, unknown>): string {
  const out = new URLSearchParams()
  const add = (key: string, value: unknown) => {
    if (value === undefined || value === null || value === '') return
    if (Array.isArray(value)) return value.forEach((v) => add(key, v))
    if (value instanceof Date) return out.append(key, value.toISOString())
    if (typeof value === 'object') return Object.entries(value as Record<string, unknown>).forEach(([k, v]) => add(k, v))
    out.append(key, String(value))
  }
  Object.entries(params).forEach(([k, v]) => add(k, v))
  return out.toString()
}
