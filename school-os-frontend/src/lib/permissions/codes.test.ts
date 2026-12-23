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
  it('includes permissions added by the V48 and V77 migrations', () => {
    expect(isKnownPermission('NOTIFICATION_ADMIN_MANAGE')).toBe(true)
    expect(isKnownPermission('CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES')).toBe(true)
  })
  it('keeps the existing school, grading and communication codes', () => {
    for (const code of ['CLASS_VIEW', 'GRADE_SCALE_MANAGE', 'ANNOUNCEMENT_VIEW']) expect(PERMISSION_CODES).toContain(code)
  })
  it('includes the latest career, report-card, assessment and timetable permissions', () => {
    for (const code of [
      'ASSESSMENT_MANAGE_VENUES', 'ASSESSMENT_VIEW_ALL', 'ASSESSMENT_ATTEMPT_RESET', 'ASSESSMENT_PAPER_TEMPLATE_MANAGE',
      'CAREER_APPLICATION_MANAGE', 'CAREER_APPLICATION_VIEW', 'CAREER_EVALUATION_SUBMIT',
      'CAREER_EVALUATION_TEMPLATE_MANAGE', 'CAREER_EVALUATION_VIEW', 'CAREER_INTERVIEW_ASSIGNED_VIEW',
      'CAREER_INTERVIEW_MANAGE', 'CAREER_INTERVIEW_VIEW', 'CAREER_OFFER_MANAGE', 'CAREER_OFFER_VIEW',
      'CAREER_ONBOARDING_APPROVE', 'CAREER_ONBOARDING_MANAGE', 'CAREER_ONBOARDING_TEMPLATE_MANAGE',
      'CAREER_ONBOARDING_VIEW', 'CAREER_VACANCY_MANAGE', 'CAREER_VACANCY_VIEW', 'FORM_SENSITIVE_VIEW',
      'REPORT_CARD_ASSESSMENT_MANAGE', 'REPORT_CARD_CUSTOM_DATA_ENTRY', 'REPORT_CARD_TEMPLATE_ACTIVATE',
      'REPORT_CARD_TEMPLATE_ASSIGN', 'REPORT_CARD_TEMPLATE_CREATE', 'REPORT_CARD_TEMPLATE_UPDATE',
      'REPORT_CARD_TEMPLATE_VIEW', 'TIMETABLE_VIEW_ALL',
    ]) expect(isKnownPermission(code)).toBe(true)
    expect(PERMISSION_MODULES).toHaveProperty('CAREERS')
    expect(PERMISSION_MODULES).toHaveProperty('TIMETABLE')
  })
  it('includes the V101 Question Bank permissions used by the browser', () => {
    const questionBankCodes = [
      'QUESTION_BANK_VIEW', 'QUESTION_BANK_CREATE', 'QUESTION_BANK_UPDATE',
      'QUESTION_BANK_SHARE', 'QUESTION_BANK_REVIEW', 'QUESTION_BANK_APPROVE',
      'QUESTION_BANK_REJECT', 'QUESTION_BANK_PUBLISH_SHARED', 'QUESTION_BANK_ARCHIVE',
      'QUESTION_BANK_RESTORE', 'QUESTION_BANK_IMPORT', 'QUESTION_BANK_TOPIC_MANAGE',
      'QUESTION_BANK_DIFFICULTY_MANAGE', 'QUESTION_BANK_ANSWER_KEY_VIEW',
      'QUESTION_BANK_NEGATIVE_MARKING_CONFIGURE', 'QUESTION_BANK_REASSIGN',
    ]
    for (const code of questionBankCodes) {
      expect(isKnownPermission(code)).toBe(true)
      expect(PERMISSION_MODULES.ASSESSMENTS).toContain(code)
    }
  })
})
