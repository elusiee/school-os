import { describe, expect, it } from 'vitest'
import { NAV } from './navigation'

describe('assessment navigation', () => {
  it('groups assessment pages under Assessment & Examination', () => {
    const assessmentGroup = NAV.find((group) => group.label === 'Assessment & Examination')

    expect(assessmentGroup?.items.map((item) => item.path)).toEqual([
      '/academics/assessments',
      '/academics/question-bank',
      '/academics/assessment-calendar',
      '/academics/assessment-devices',
      '/academics/assessment-operations',
    ])
    const academicPaths = NAV.find((group) => group.label === 'Academics')?.items
      .map((item) => item.path)
    expect(academicPaths).not.toContain('/academics/assessments')
    expect(academicPaths).not.toContain('/academics/question-bank')
  })
})
