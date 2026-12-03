import { describe, expect, it } from 'vitest'
import { PERMISSION_CODES, PERMISSION_MODULES, isKnownPermission } from './codes'

// The catalogue is generated from backend SQL. Look-alike tuples in other tables (CHECK lists of
// priorities, statuses, relationships) once leaked in as fake permissions such as LOW and OPEN.
describe('permission catalogue', () => {
  it('has no codes that are really enum values from other tables', () => {
    for (const fake of ['LOW', 'OPEN', 'PARENT', 'NORMAL', 'HIGH', 'URGENT', 'STUDENT', 'STAFF', 'OTHER']) expect(isKnownPermission(fake)).toBe(false)
    for (const fake of ['URGENT', 'WAITING_FOR_SUPPORT', 'OTHER']) expect(PERMISSION_MODULES).not.toHaveProperty(fake)
  })
  it('knows the codes added for support, media and legal', () => {
    for (const code of ['SUPPORT_TICKET_CREATE', 'SUPPORT_TICKET_VIEW_OWN', 'ASSET_UPLOAD', 'BRANDING_MANAGE', 'LEGAL_VIEW', 'LEGAL_ACCEPT']) expect(isKnownPermission(code)).toBe(true)
  })
  it('knows the grantable organization dashboard code', () => {
    expect(isKnownPermission('ORGANIZATION_DASHBOARD_VIEW')).toBe(true)
    expect(PERMISSION_MODULES.DASHBOARD).toContain('ORGANIZATION_DASHBOARD_VIEW')
  })
  it('knows ASSET_VIEW, whose description has an escaped apostrophe in the migration', () => expect(isKnownPermission('ASSET_VIEW')).toBe(true))
  it('keeps the existing school, grading and communication codes', () => {
    for (const code of ['CLASS_VIEW', 'GRADE_SCALE_MANAGE', 'ANNOUNCEMENT_VIEW']) expect(PERMISSION_CODES).toContain(code)
  })
})
