import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'

/** The school calls a finalized report card published; drafts or fee-restricted reports never expose a position. */
export const isPublishedReport = (child: ParentChildSummaryResponse): boolean =>
  child.reportStatus?.toUpperCase() === 'FINALIZED' && !child.reportAccessRestricted

export const isRestrictedReport = (child: ParentChildSummaryResponse): boolean =>
  child.reportStatus?.toUpperCase() === 'FINALIZED' && child.reportAccessRestricted === true

export function positionText(child: ParentChildSummaryResponse): string {
  if (isRestrictedReport(child)) {
    return 'Fee clearance required'
  }
  if (!isPublishedReport(child) || !Number.isFinite(child.reportPosition) || (child.reportPosition ?? 0) <= 0) {
    return 'Not available'
  }
  const n = child.reportPosition!
  const v = n % 100
  if (v >= 11 && v <= 13) return `${n}th`
  return `${n}${({ 1: 'st', 2: 'nd', 3: 'rd' } as Record<number, string>)[n % 10] ?? 'th'}`
}

export const isFirstPlace = (child: ParentChildSummaryResponse): boolean =>
  isPublishedReport(child) && child.reportPosition === 1

/** Prefer the backend rate; fall back to the same four buckets shown on the attendance page. */
export function attendanceRate(child: ParentChildSummaryResponse): number | undefined {
  if (Number.isFinite(child.attendanceRatePercentage)) return child.attendanceRatePercentage!
  const present = child.presentCount ?? 0
  const late = child.lateCount ?? 0
  const total = present + (child.absentCount ?? 0) + late + (child.excusedCount ?? 0)
  // Matches the report card: an on-time or late student still attended.
  return total > 0 ? Math.round(((present + late) / total) * 1000) / 10 : undefined
}

export type FeeTone = 'ok' | 'warn' | 'neutral'

export function feeStatus(child: ParentChildSummaryResponse): { label: string; tone: FeeTone } {
  const status = child.feeStatus?.toUpperCase()
  const balance = child.feeBalanceDue ?? 0
  const paid = child.feeAmountPaid ?? 0

  const hasAmounts = (child.feeBillCount ?? 0) > 0 || (child.feeTotalAmount ?? 0) > 0 || paid > 0 || balance > 0
  if (!status && !hasAmounts) return { label: 'No bills', tone: 'neutral' }
  if (status === 'PAID' || (balance <= 0 && hasAmounts)) return { label: 'Paid', tone: 'ok' }
  if (status === 'PARTIALLY_PAID' || (paid > 0 && balance > 0)) return { label: 'Partially paid', tone: 'warn' }
  if (status === 'UNPAID' || status === 'PENDING' || balance > 0) return { label: 'Not paid', tone: 'neutral' }
  return { label: 'No bills', tone: 'neutral' }
}

export const initials = (child: ParentChildSummaryResponse): string =>
  `${child.firstName?.charAt(0) ?? ''}${child.lastName?.charAt(0) ?? ''}`.toUpperCase() || '?'
