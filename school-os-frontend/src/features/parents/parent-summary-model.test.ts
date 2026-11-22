import { describe, expect, it } from 'vitest'
import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'
import { attendanceRate, feeStatus, isFirstPlace, positionText } from './parent-summary-model'

describe('parent summary model', () => {
  it('only shows a position for a published report', () => {
    const child: ParentChildSummaryResponse = { reportStatus: 'DRAFT', reportPosition: 1 }
    expect(positionText(child)).toBe('Not available')
    expect(isFirstPlace(child)).toBe(false)
    expect(positionText({ ...child, reportStatus: 'FINALIZED' })).toBe('1st')
    expect(isFirstPlace({ ...child, reportStatus: 'FINALIZED' })).toBe(true)
    expect(positionText({ ...child, reportStatus: 'FINALIZED', reportPosition: 23 })).toBe('23rd')
  })

  it('uses the backend attendance rate when available', () => {
    expect(attendanceRate({ attendanceRatePercentage: 92.5, presentCount: 1 })).toBe(92.5)
    expect(attendanceRate({ presentCount: 18, absentCount: 2 })).toBe(90)
    expect(attendanceRate({})).toBeUndefined()
  })

  it('describes fees from status and balances', () => {
    expect(feeStatus({ feeStatus: 'PAID', feeBalanceDue: 0 }).label).toBe('Paid')
    expect(feeStatus({ feeAmountPaid: 40, feeBalanceDue: 60 }).label).toBe('Partially paid')
    expect(feeStatus({ feeBalanceDue: 100 }).label).toBe('Not paid')
    expect(feeStatus({}).label).toBe('No bills')
  })
})
