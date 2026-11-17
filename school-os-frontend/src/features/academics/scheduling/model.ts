import { humanizeKey } from '@/features/report-cards/model'

export const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'] as const
export const SCHOOL_DAYS = DAYS.slice(0, 5)
export type Day = (typeof DAYS)[number]

export const ASSESSMENT_TYPES = ['QUIZ', 'CONTINUOUS_ASSESSMENT', 'TEST', 'MID_TERM_EXAMINATION', 'FINAL_EXAMINATION', 'OTHER'] as const
export const VENUE_TYPES = ['CLASSROOM', 'EXAMINATION_HALL', 'LABORATORY', 'OTHER'] as const
export const INVIGILATOR_ROLES = ['CHIEF', 'INVIGILATOR', 'ASSISTANT'] as const

export const label = (value?: string | null) => (value ? humanizeKey(value) : '-')

/** "08:00" from "08:00:00" or "08:00:00.000". */
export function clock(value?: string | null) {
  if (!value) return '-'
  return value.slice(0, 5)
}

export function minutes(value?: string | null) {
  if (!value) return 0
  const [h, m] = value.split(':').map(Number)
  return (h || 0) * 60 + (m || 0)
}

export function addMinutes(value: string, delta: number) {
  const [h, m] = value.split(':').map(Number)
  const total = (h || 0) * 60 + (m || 0) + delta
  const hh = Math.floor((total + 1440) % 1440 / 60)
  const mm = (total + 1440) % 60
  return `${String(hh).padStart(2, '0')}:${String(mm).padStart(2, '0')}`
}

/** Plain date for people; timestamps are truncated to the date part. */
export function isoDate(value?: string | null) {
  return value ? value.slice(0, 10) : ''
}

export function prettyDate(value?: string | null) {
  const d = isoDate(value)
  if (!d) return '-'
  const date = new Date(`${d}T00:00:00`)
  return date.toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' })
}

export function prettyDateTime(value?: string | null) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString(undefined, { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' })
}

export type ScheduleStatus = 'DRAFT' | 'PUBLISHED' | 'SUPERSEDED' | 'ARCHIVED' | string

export function statusTone(status?: ScheduleStatus | null): 'ok' | 'brand' | 'warn' | 'neutral' {
  if (status === 'PUBLISHED') return 'ok'
  if (status === 'DRAFT') return 'brand'
  if (status === 'SUPERSEDED' || status === 'ARCHIVED') return 'warn'
  return 'neutral'
}

/** Publication state shown in assessment/timetable overviews. */
export function publicationLabel(activeVersionId?: string | null, draftVersionId?: string | null) {
  if (activeVersionId) return 'Published'
  if (draftVersionId) return 'Draft'
  return 'No version'
}

export function publicationTone(activeVersionId?: string | null, draftVersionId?: string | null): 'ok' | 'brand' | 'neutral' {
  if (activeVersionId) return 'ok'
  if (draftVersionId) return 'brand'
  return 'neutral'
}

/** Read the period list a published timetable version was built from. */
export interface SnapshotPeriod {
  id?: string
  name?: string
  sequence?: number
  startTime?: string
  endTime?: string
  isBreak?: boolean
}

export function periodsFromSnapshot(snapshot?: unknown): SnapshotPeriod[] {
  if (!Array.isArray(snapshot)) return []
  return snapshot
    .filter((p): p is Record<string, unknown> => !!p && typeof p === 'object')
    .map((p) => ({
      id: typeof p.id === 'string' ? p.id : undefined,
      name: typeof p.name === 'string' ? p.name : undefined,
      sequence: typeof p.sequence === 'number' ? p.sequence : undefined,
      startTime: typeof p.startTime === 'string' ? p.startTime : undefined,
      endTime: typeof p.endTime === 'string' ? p.endTime : undefined,
      isBreak: typeof p.isBreak === 'boolean' ? p.isBreak : undefined,
    }))
    .sort((a, b) => (a.sequence ?? 0) - (b.sequence ?? 0))
}

export function monthStart(date: Date) {
  return new Date(date.getFullYear(), date.getMonth(), 1)
}

export function daysInMonth(date: Date) {
  return new Date(date.getFullYear(), date.getMonth() + 1, 0).getDate()
}

export function isoDay(date: Date) {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}
