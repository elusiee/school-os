import type { LogsParams } from '@/lib/api/generated/model'

export interface AuditFilters { action: string; entityType: string; from: string; to: string }
export const noFilters: AuditFilters = { action: '', entityType: '', from: '', to: '' }

const DAY = /^(\d{4})-(\d{2})-(\d{2})$/
function localDay(day: string, h: number, m: number, s: number, ms: number): string | undefined {
  const p = DAY.exec(day.trim())
  if (!p) return undefined
  const d = new Date(Number(p[1]), Number(p[2]) - 1, Number(p[3]), h, m, s, ms)
  return Number.isNaN(d.getTime()) ? undefined : d.toISOString()
}
/** The API wants a date and time. A chosen day starts at midnight in the browser's own time zone... */
export const startOfDay = (day: string) => localDay(day, 0, 0, 0, 0)
/** ...and ends at the last moment of that day, so "to" includes the whole day. */
export const endOfDay = (day: string) => localDay(day, 23, 59, 59, 999)

/** The dates are a valid range when "from" is not after "to" (or either is empty). */
export const rangeOk = (f: Pick<AuditFilters, 'from' | 'to'>): boolean => !f.from || !f.to || f.from <= f.to

export const isFiltered = (f: AuditFilters): boolean => !!(f.action.trim() || f.entityType.trim() || f.from || f.to)

/** Empty boxes are left out of the request. */
export function toLogParams(f: AuditFilters, page: number, size: number): LogsParams {
  const from = f.from ? startOfDay(f.from) : undefined, to = f.to ? endOfDay(f.to) : undefined
  return {
    page, size,
    ...(f.action.trim() ? { action: f.action.trim() } : {}),
    ...(f.entityType.trim() ? { entityType: f.entityType.trim() } : {}),
    ...(from ? { from } : {}),
    ...(to ? { to } : {}),
  }
}

/** The log has people as IDs only, so show the start of the ID instead of the whole thing. */
export const shortId = (id?: string): string => (id ? id.slice(0, 8) : '')

/** Details are plain text. When they happen to be JSON they are laid out for reading; otherwise they are shown as sent. */
export function prettyDetails(s?: string): string {
  if (!s) return ''
  const t = s.trim()
  if (t.startsWith('{') || t.startsWith('[')) {
    try { return JSON.stringify(JSON.parse(t), null, 2) } catch { /* not JSON, show as it is */ }
  }
  return s
}

/** One line for the table: the details with line breaks and runs of spaces folded away. */
export const oneLine = (s?: string): string => (s ?? '').replace(/\s+/g, ' ').trim()
