import type { BrandConfig } from '@/features/settings/brand'

type Loc = BrandConfig['localization']
const pad = (n: number) => String(n).padStart(2, '0')

/** Date-only values ("2026-10-07") are formatted from their parts, so time zones can never shift the day. */
export function formatDate(value: string | Date | null | undefined, loc: Loc): string {
  if (!value) return '-'
  let y: number, m: number, d: number
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) [y, m, d] = value.split('-').map(Number)
  else {
    const dt = new Date(value)
    if (Number.isNaN(dt.getTime())) return '-'
    const parts = new Intl.DateTimeFormat('en-CA', { timeZone: loc.timezone, year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(dt)
    const get = (t: string) => Number(parts.find((p) => p.type === t)?.value)
    ;[y, m, d] = [get('year'), get('month'), get('day')]
  }
  return loc.dateFormat === 'YYYY-MM-DD' ? `${y}-${pad(m)}-${pad(d)}` : loc.dateFormat === 'MM/DD/YYYY' ? `${pad(m)}/${pad(d)}/${y}` : `${pad(d)}/${pad(m)}/${y}`
}

export function formatDateTime(value: string | Date | null | undefined, loc: Loc): string {
  if (!value) return '-'
  const dt = new Date(value)
  if (Number.isNaN(dt.getTime())) return '-'
  const time = new Intl.DateTimeFormat('en-GB', { timeZone: loc.timezone, hour: '2-digit', minute: '2-digit', hour12: loc.timeFormat === '12-hour' }).format(dt)
  return `${formatDate(dt, loc)} ${time}`
}

export function formatMoney(amount: number | null | undefined, loc: Loc): string {
  if (amount === null || amount === undefined) return '-'
  return `${loc.currencySymbol}${new Intl.NumberFormat(loc.locale, { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(amount)}`
}

export const fullName = (p: { firstName?: string; lastName?: string; otherNames?: string } | null | undefined) =>
  [p?.firstName, p?.otherNames, p?.lastName].filter(Boolean).join(' ') || '-'
