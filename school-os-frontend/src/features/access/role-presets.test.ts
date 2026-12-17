import { describe, expect, it } from 'vitest'
import { ROLE_PRESETS, TEACHER_CANONICAL_PERMISSION_CODES } from './role-presets'
import { presetImportAction } from './role-preset-import'
import { PERMISSION_CODES } from '@/lib/permissions/codes'

const EXPECTED_NAMES = [
  'SCHOOL_ADMINISTRATOR', 'PRINCIPAL', 'VICE_PRINCIPAL', 'TEACHER',
  'ACCOUNTANT', 'FRONT_DESK', 'HR_MANAGER', 'LIBRARIAN', 'GATEMAN', 'PARENT', 'STUDENT',
]

describe('recommended role presets', () => {
  it('contains the 11 editable starting roles and never the owner or Class Teacher role', () => {
    expect(ROLE_PRESETS.map((p) => p.name).sort()).toEqual([...EXPECTED_NAMES].sort())
    expect(ROLE_PRESETS.some((p) => p.name === 'SCHOOL_OWNER')).toBe(false)
    expect(ROLE_PRESETS.some((p) => p.name === 'CLASS_TEACHER')).toBe(false)
  })

  it('uses the approved 30-permission Teacher profile as the preset', () => {
    const teacher = ROLE_PRESETS.find((p) => p.name === 'TEACHER')!
    expect(teacher.permissionCodes).toHaveLength(30)
    const approved = [
      'DASHBOARD_VIEW', 'ACADEMIC_SESSION_VIEW', 'TERM_VIEW', 'CLASS_VIEW', 'CLASS_SECTION_VIEW',
      'SUBJECT_VIEW', 'STUDENT_VIEW', 'ATTENDANCE_VIEW', 'ATTENDANCE_MARK', 'ATTENDANCE_UPDATE',
      'ASSESSMENT_VIEW', 'ASSESSMENT_SCHEDULE_VIEW', 'SCORE_VIEW', 'SCORE_CREATE', 'SCORE_UPDATE',
      'SCORE_SUBMIT', 'ASSIGNMENT_VIEW', 'ASSIGNMENT_CREATE', 'ASSIGNMENT_UPDATE', 'ASSIGNMENT_PUBLISH',
      'ASSIGNMENT_TRACK', 'ASSIGNMENT_SCORE', 'TIMETABLE_VIEW', 'ANNOUNCEMENT_VIEW', 'MESSAGE_VIEW',
      'MESSAGE_SEND', 'NOTIFICATION_VIEW', 'RESULT_VIEW', 'ASSET_UPLOAD', 'ASSET_VIEW',
    ]
    expect([...teacher.permissionCodes].sort()).toEqual(approved.sort())
    expect([...TEACHER_CANONICAL_PERMISSION_CODES].sort()).toEqual(approved.sort())
    expect(teacher.permissionCodes).not.toContain('SCORE_DELETE')
    expect(teacher.permissionCodes).not.toContain('ASSESSMENT_CONFIG_MANAGE')
  })

  it('keeps the parent preset relationship-scoped', () => {
    const parent = ROLE_PRESETS.find((p) => p.name === 'PARENT')!
    expect([...parent.permissionCodes].sort()).toEqual([
      'ACADEMIC_SESSION_VIEW', 'ASSESSMENT_SCHEDULE_VIEW', 'ATTENDANCE_VIEW', 'FEE_VIEW',
      'MESSAGE_SEND', 'MESSAGE_VIEW', 'NOTIFICATION_VIEW', 'PARENT_PORTAL_VIEW',
      'PAYMENT_VIEW', 'RECEIPT_PRINT', 'RECEIPT_VIEW', 'RESULT_PRINT', 'RESULT_VIEW',
      'TIMETABLE_VIEW',
    ].sort())
    for (const code of ['DASHBOARD_VIEW', 'STUDENT_VIEW', 'PARENT_VIEW', 'RESULT_EXPORT']) {
      expect(parent.permissionCodes).not.toContain(code)
    }
  })

  it('includes gateman with all gate permissions', () => {
    const gateman = ROLE_PRESETS.find((p) => p.name === 'GATEMAN')!
    expect([...gateman.permissionCodes].sort()).toEqual([
      'GATE_ARRIVAL_RECORD',
      'GATE_CAMPUS_VIEW',
      'GATE_DASHBOARD_VIEW',
      'GATE_DEPARTURE_RECORD',
      'GATE_HISTORY_VIEW',
      'GATE_REPORT_VIEW',
      'GATE_SETTINGS_MANAGE',
      'PICKUP_EXCEPTIONAL_RELEASE',
      'PICKUP_RELEASE',
      'PICKUP_VERIFY',
    ].sort())
  })

  it('has unique names, a description and no raw database identifiers', () => {
    const names = new Set<string>()
    for (const preset of ROLE_PRESETS) {
      expect(preset.name.trim()).toBe(preset.name)
      expect(preset.description.trim().length).toBeGreaterThan(0)
      expect(preset.permissionCodes.length).toBeGreaterThan(0)
      expect(names.has(preset.name.toLowerCase())).toBe(false)
      names.add(preset.name.toLowerCase())
      for (const code of preset.permissionCodes) {
        expect(code).toMatch(/^[A-Z][A-Z0-9_]*$/)
        expect(code).not.toMatch(/[0-9a-f]{8}-/)
        expect(PERMISSION_CODES).toContain(code)
      }
      expect(new Set(preset.permissionCodes).size).toBe(preset.permissionCodes.length)
    }
  })

  it('never refreshes built-in roles through the preset importer', () => {
    expect(presetImportAction(
      { systemRole: true, permissionCodes: ['OLD_PERMISSION'] },
      ['NEW_PERMISSION'],
    )).toBe('protected')
    expect(presetImportAction(
      { systemRole: false, permissionCodes: [' teacher_view '] },
      ['TEACHER_VIEW'],
    )).toBe('skip')
    expect(presetImportAction(
      { systemRole: false, permissionCodes: ['OLD_PERMISSION'] },
      ['NEW_PERMISSION'],
    )).toBe('update')
    expect(presetImportAction(undefined, ['NEW_PERMISSION'])).toBe('create')
  })
})
