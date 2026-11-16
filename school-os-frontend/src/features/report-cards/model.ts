import type { ScoreLine, SubjectResult } from '@/lib/api/generated/model'

export function ordinal(n: number): string {
  const v = n % 100
  if (v >= 11 && v <= 13) return `${n}th`
  return `${n}${({ 1: 'st', 2: 'nd', 3: 'rd' } as Record<number, string>)[n % 10] ?? 'th'}`
}

/** "classAverage" and "class_average" both become "Class average". */
export function humanizeKey(key: string): string {
  const spaced = key.replace(/[_-]+/g, ' ').replace(/([a-z0-9])([A-Z])/g, '$1 $2').trim()
  return spaced ? spaced.charAt(0).toUpperCase() + spaced.slice(1).toLowerCase() : key
}

export function formatScore(n: number | null | undefined, digits = 2): string {
  if (n === null || n === undefined || Number.isNaN(n)) return '-'
  return Number(n.toFixed(digits)).toString()
}

const show = (v: unknown): string | null => {
  if (v === null || v === undefined || v === '') return null
  if (typeof v === 'number') return formatScore(v)
  if (typeof v === 'boolean') return v ? 'Yes' : 'No'
  if (Array.isArray(v)) { const parts = v.map(show).filter(Boolean); return parts.length ? parts.join(', ') : null }
  if (typeof v === 'object') return null
  return String(v)
}

/**
 * Turns a free-form map (coscholastic ratings, performance metrics) into label/value rows.
 * Key names are not guaranteed by the backend, so nothing is hard-coded. Empty values are dropped.
 */
export function flattenMetrics(map: Record<string, unknown> | null | undefined, prefix = ''): { label: string; value: string }[] {
  if (!map || typeof map !== 'object') return []
  const rows: { label: string; value: string }[] = []
  for (const [k, v] of Object.entries(map)) {
    const label = prefix ? `${prefix} › ${humanizeKey(k)}` : humanizeKey(k)
    if (v && typeof v === 'object' && !Array.isArray(v)) rows.push(...flattenMetrics(v as Record<string, unknown>, label))
    else { const value = show(v); if (value !== null) rows.push({ label, value }) }
  }
  return rows
}

export interface ResultColumn { name: string; weight?: number }

/** One column per assessment name, in the order first seen, so subjects with different items still line up. */
export function buildColumns(subjects: readonly SubjectResult[]): ResultColumn[] {
  const cols: ResultColumn[] = []
  for (const s of subjects) for (const it of s.items ?? []) {
    if (it.itemName && !cols.some((c) => c.name === it.itemName)) cols.push({ name: it.itemName, weight: it.weightPercentage })
  }
  return cols
}

export const scoreFor = (s: SubjectResult, name: string): ScoreLine | undefined => s.items?.find((i) => i.itemName === name)

/** The class teacher who signs the report card. A class with no teacher assigned leaves a blank signature line. */
export function teacherNameOf(rc: { classTeacherName?: string | null } | null | undefined): string {
  return rc?.classTeacherName?.trim() ?? ''
}
