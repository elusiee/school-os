import { describe, expect, it } from 'vitest'
import { NAV, navItemPermissionAllowed } from './navigation'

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

  it('allows only assigned invigilators or assessment administrators to open Examination Devices', () => {
    const devices = NAV.flatMap((group) => group.items)
      .find((item) => item.path === '/academics/assessment-devices')!
    const noPermissions = () => false
    const invigilatorPermission = (rule?: { any?: readonly string[] }) =>
      rule?.any?.includes('ASSESSMENT_MANAGE_INVIGILATORS') ?? false

    expect(navItemPermissionAllowed(devices, false, noPermissions, true)).toBe(true)
    expect(navItemPermissionAllowed(devices, false, noPermissions, false)).toBe(false)
    expect(navItemPermissionAllowed(devices, false, invigilatorPermission, false)).toBe(true)
    expect(navItemPermissionAllowed(devices, true, noPermissions, true)).toBe(false)
  })
})
