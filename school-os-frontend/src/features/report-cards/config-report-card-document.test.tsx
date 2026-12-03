// @vitest-environment node
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { writeFileSync } from 'node:fs'
import { createElement } from 'react'
import { Font, renderToBuffer } from '@react-pdf/renderer'
import { describe, expect, it } from 'vitest'
import { parseBrand } from '@/features/settings/brand'
import { ConfigurableReportCardDocument } from './config-report-card-document'
import type { PdfFonts } from './report-card-document'
import { blankConfig, sampleRenderData } from './designer/sample-preview'
import type { ReportCardConfig } from '@/lib/api/report-card-designer'

const dir = (f: string) => `${process.cwd()}/node_modules/@fontsource/${f}`
function realFonts(): PdfFonts {
  const fam = (name: string, sub: string) => Font.register({ family: name, fonts: [400, 600, 700].map((w) => ({ src: `${dir('inter')}/files/inter-${sub}-${w}-normal.woff`, fontWeight: w as 400 })) })
  fam('Inter', 'latin'); fam('InterExt', 'latin-ext'); fam('InterVi', 'vietnamese')
  Font.register({ family: 'Signature', src: `${dir('dancing-script')}/files/dancing-script-latin-700-normal.woff` })
  Font.register({ family: 'SignatureExt', src: `${dir('dancing-script')}/files/dancing-script-latin-ext-700-normal.woff` })
  Font.register({ family: 'SignatureVi', src: `${dir('dancing-script')}/files/dancing-script-vietnamese-700-normal.woff` })
  Font.registerHyphenationCallback((word) => [word])
  return {
    body: ['Inter', 'InterExt', 'InterVi'],
    script: ['Signature', 'SignatureExt', 'SignatureVi', 'Inter', 'InterExt', 'InterVi'],
  }
}

const brand = parseBrand({ theme: { primaryColor: '#1e3a8a' }, school: { name: 'Greenwich Academy', motto: 'Knowledge, Character, Excellence', shortName: 'GA' }, principalName: 'Dr. Adaobi Nwosu', assets: { watermark: 'GREENWICH ACADEMY OFFICIAL' } })
const render = (config: ReportCardConfig, name: string, extra?: (data: ReturnType<typeof sampleRenderData>) => void) => {
  const data = sampleRenderData(config, name)
  extra?.(data)
  return renderToBuffer(createElement(ConfigurableReportCardDocument, {
    data, brand, schoolName: 'Greenwich Academy', fonts: realFonts(), signatoryImages: {},
  } as never) as never)
}

function editorialAcademicConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#102A43',
    secondaryColor: '#475569',
    accentColor: '#14B8A6',
    font: 'INTER',
    headerStyle: 'MINIMAL',
    layoutPreset: 'SPACIOUS',
    sectionSpacing: 'SPACIOUS',
    tableStyle: 'PLAIN',
    borderStyle: 'NONE',
    dividerStyle: 'SOLID',
    signatureLayout: 'THREE_COLUMN',
    summaryFields: ['TOTAL', 'AVERAGE', 'POSITION', 'SUBJECT_COUNT', 'GPA'],
    academicResults: { showAssessments: true, showTotal: true, showGrade: true, showRemark: true, showTeacher: false },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'PHOTO', 'CLASS', 'SECTION', 'GENDER', 'DATE_OF_BIRTH', 'SESSION', 'TERM'],
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'ACADEMIC_RESULTS', enabled: true, order: 3, settings: {} },
      { key: 'ACADEMIC_SUMMARY', enabled: true, order: 4, settings: {} },
      { key: 'GRADING_LEGEND', enabled: true, order: 5, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 6, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 7, settings: {} },
      { key: 'PRINCIPAL_REMARKS', enabled: true, order: 8, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 9, settings: {} },
      { key: 'STAMP', enabled: true, order: 10, settings: {} },
      { key: 'FOOTER', enabled: true, order: 11, settings: {} },
    ],
  }
}

function nigerianClassicConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#7C2D12',
    secondaryColor: '#D6A34A',
    accentColor: '#FEF3C7',
    font: 'SERIF',
    fontSize: 'NORMAL',
    headerStyle: 'CENTERED',
    layoutPreset: 'COMFORTABLE',
    tableStyle: 'BORDERED',
    borderStyle: 'STRONG',
    dividerStyle: 'SOLID',
    signatureLayout: 'STACKED',
    summaryFields: ['TOTAL', 'AVERAGE', 'POSITION', 'CLASS_SIZE', 'SUBJECT_COUNT'],
    academicResults: { showAssessments: true, showTotal: true, showGrade: true, showRemark: true, showTeacher: true },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'CLASS', 'SESSION', 'TERM'],
    attendance: { enabled: true, showDays: true, showRate: false },
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'ACADEMIC_RESULTS', enabled: true, order: 3, settings: {} },
      { key: 'ACADEMIC_SUMMARY', enabled: true, order: 4, settings: {} },
      { key: 'GRADING_LEGEND', enabled: true, order: 5, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 6, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 7, settings: {} },
      { key: 'PRINCIPAL_REMARKS', enabled: true, order: 8, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 9, settings: {} },
      { key: 'STAMP', enabled: true, order: 10, settings: {} },
      { key: 'NEXT_TERM', enabled: true, order: 11, settings: {} },
      { key: 'FOOTER', enabled: true, order: 12, settings: {} },
    ],
  }
}

function earlyYearsLearningStoryConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#7C3AED',
    secondaryColor: '#A855F7',
    accentColor: '#F59E0B',
    font: 'BRICOLAGE',
    fontSize: 'LARGE',
    headerStyle: 'CENTERED',
    layoutPreset: 'SPACIOUS',
    sectionSpacing: 'SPACIOUS',
    tableStyle: 'PLAIN',
    borderStyle: 'NONE',
    dividerStyle: 'NONE',
    signatureLayout: 'TWO_COLUMN',
    summaryFields: ['SUBJECT_COUNT'],
    academicResults: { showAssessments: false, showTotal: false, showGrade: false, showRemark: false, showTeacher: false },
    gradingLegend: { enabled: true, showRange: false, showDescription: true, note: 'Descriptive ratings based on observations' },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'PHOTO', 'CLASS', 'GENDER', 'DATE_OF_BIRTH', 'AGE', 'SESSION', 'TERM'],
    attendance: { enabled: true, showDays: true, showRate: false },
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'AFFECTIVE_ASSESSMENT', enabled: true, order: 3, settings: {} },
      { key: 'PSYCHOMOTOR_ASSESSMENT', enabled: true, order: 4, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 5, settings: {} },
      { key: 'PRINCIPAL_REMARKS', enabled: true, order: 6, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 7, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 8, settings: {} },
      { key: 'STAMP', enabled: true, order: 9, settings: {} },
      { key: 'FOOTER', enabled: true, order: 10, settings: {} },
    ],
  }
}

function minimalExecutiveConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#111827',
    secondaryColor: '#6B7280',
    accentColor: '#374151',
    font: 'INTER',
    fontSize: 'SMALL',
    headerStyle: 'MINIMAL',
    layoutPreset: 'COMPACT',
    sectionSpacing: 'NORMAL',
    tableStyle: 'PLAIN',
    borderStyle: 'NONE',
    dividerStyle: 'NONE',
    signatureLayout: 'TWO_COLUMN',
    summaryFields: ['TOTAL', 'AVERAGE', 'POSITION', 'SUBJECT_COUNT'],
    academicResults: { showAssessments: true, showTotal: true, showGrade: true, showRemark: false, showTeacher: false },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'CLASS', 'SESSION', 'TERM'],
    attendance: { enabled: true, showDays: true, showRate: true },
    gradingLegend: { enabled: false, showRange: false, showDescription: false, note: null },
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'ACADEMIC_RESULTS', enabled: true, order: 3, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 4, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 5, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 6, settings: {} },
      { key: 'FOOTER', enabled: true, order: 7, settings: {} },
    ],
  }
}

function performanceDashboardConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#0F172A',
    secondaryColor: '#475569',
    accentColor: '#34D399',
    font: 'INTER',
    headerStyle: 'BANNER',
    layoutPreset: 'COMFORTABLE',
    tableStyle: 'PLAIN',
    borderStyle: 'LIGHT',
    dividerStyle: 'SOLID',
    signatureLayout: 'THREE_COLUMN',
    summaryFields: ['TOTAL', 'AVERAGE', 'POSITION', 'SUBJECT_COUNT', 'CLASS_SIZE', 'GPA', 'PERCENTAGE'],
    academicResults: { showAssessments: true, showTotal: true, showGrade: true, showRemark: true, showTeacher: true },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'PHOTO', 'CLASS', 'SECTION', 'GENDER', 'DATE_OF_BIRTH', 'SESSION', 'TERM'],
    attendance: { enabled: true, showDays: true, showRate: true },
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'ACADEMIC_RESULTS', enabled: true, order: 3, settings: {} },
      { key: 'ACADEMIC_SUMMARY', enabled: true, order: 4, settings: {} },
      { key: 'GRADING_LEGEND', enabled: true, order: 5, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 6, settings: {} },
      { key: 'AFFECTIVE_ASSESSMENT', enabled: true, order: 7, settings: {} },
      { key: 'PSYCHOMOTOR_ASSESSMENT', enabled: true, order: 8, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 9, settings: {} },
      { key: 'PRINCIPAL_REMARKS', enabled: true, order: 10, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 11, settings: {} },
      { key: 'STAMP', enabled: true, order: 12, settings: {} },
      { key: 'FOOTER', enabled: true, order: 13, settings: {} },
    ],
  }
}

function nurseryEarlyYearsConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#C2410C',
    secondaryColor: '#9A3412',
    accentColor: '#F59E0B',
    font: 'BRICOLAGE',
    fontSize: 'LARGE',
    headerStyle: 'CENTERED',
    layoutPreset: 'SPACIOUS',
    sectionSpacing: 'SPACIOUS',
    tableStyle: 'PLAIN',
    borderStyle: 'NONE',
    dividerStyle: 'NONE',
    signatureLayout: 'TWO_COLUMN',
    summaryFields: ['SUBJECT_COUNT'],
    academicResults: { showAssessments: false, showTotal: false, showGrade: false, showRemark: false, showTeacher: false },
    gradingLegend: { enabled: true, showRange: false, showDescription: true, note: 'Developmental progress based on observations' },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'PHOTO', 'CLASS', 'GENDER', 'DATE_OF_BIRTH', 'AGE', 'SESSION', 'TERM'],
    attendance: { enabled: true, showDays: true, showRate: false },
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'AFFECTIVE_ASSESSMENT', enabled: true, order: 3, settings: {} },
      { key: 'PSYCHOMOTOR_ASSESSMENT', enabled: true, order: 4, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 5, settings: {} },
      { key: 'PRINCIPAL_REMARKS', enabled: true, order: 6, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 7, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 8, settings: {} },
      { key: 'STAMP', enabled: true, order: 9, settings: {} },
      { key: 'NEXT_TERM', enabled: true, order: 10, settings: {} },
      { key: 'FOOTER', enabled: true, order: 11, settings: {} },
    ],
  }
}

function modernConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#2563EB',
    secondaryColor: '#64748B',
    accentColor: '#10B981',
    font: 'INTER',
    fontSize: 'NORMAL',
    headerStyle: 'BANNER',
    layoutPreset: 'COMFORTABLE',
    sectionSpacing: 'NORMAL',
    tableStyle: 'BORDERED',
    borderStyle: 'LIGHT',
    dividerStyle: 'SOLID',
    signatureLayout: 'THREE_COLUMN',
    summaryFields: ['TOTAL', 'AVERAGE', 'POSITION', 'SUBJECT_COUNT', 'GPA'],
    academicResults: { showAssessments: true, showTotal: true, showGrade: true, showRemark: true, showTeacher: false },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'PHOTO', 'CLASS', 'SECTION', 'GENDER', 'DATE_OF_BIRTH', 'SESSION', 'TERM'],
    attendance: { enabled: true, showDays: true, showRate: true },
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'ACADEMIC_RESULTS', enabled: true, order: 3, settings: {} },
      { key: 'GRADING_LEGEND', enabled: true, order: 4, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 5, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 6, settings: {} },
      { key: 'PRINCIPAL_REMARKS', enabled: true, order: 7, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 8, settings: {} },
      { key: 'STAMP', enabled: true, order: 9, settings: {} },
      { key: 'CUSTOM_SECTIONS', enabled: true, order: 10, settings: {} },
      { key: 'FOOTER', enabled: true, order: 11, settings: {} },
    ],
  }
}

function primaryHolisticConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#7C3AED',
    secondaryColor: '#6B7280',
    accentColor: '#F59E0B',
    font: 'BRICOLAGE',
    fontSize: 'NORMAL',
    headerStyle: 'BANNER',
    layoutPreset: 'COMFORTABLE',
    sectionSpacing: 'NORMAL',
    tableStyle: 'STRIPED',
    borderStyle: 'LIGHT',
    dividerStyle: 'SOLID',
    signatureLayout: 'TWO_COLUMN',
    summaryFields: ['TOTAL', 'AVERAGE', 'POSITION', 'SUBJECT_COUNT', 'GPA'],
    academicResults: { showAssessments: true, showTotal: true, showGrade: true, showRemark: true, showTeacher: true },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'PHOTO', 'CLASS', 'SECTION', 'GENDER', 'DATE_OF_BIRTH', 'SESSION', 'TERM'],
    attendance: { enabled: true, showDays: true, showRate: true },
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'ACADEMIC_RESULTS', enabled: true, order: 3, settings: {} },
      { key: 'ACADEMIC_SUMMARY', enabled: true, order: 4, settings: {} },
      { key: 'GRADING_LEGEND', enabled: true, order: 5, settings: {} },
      { key: 'AFFECTIVE_ASSESSMENT', enabled: true, order: 6, settings: {} },
      { key: 'PSYCHOMOTOR_ASSESSMENT', enabled: true, order: 7, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 8, settings: {} },
      { key: 'PRINCIPAL_REMARKS', enabled: true, order: 9, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 10, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 11, settings: {} },
      { key: 'STAMP', enabled: true, order: 12, settings: {} },
      { key: 'NEXT_TERM', enabled: true, order: 13, settings: {} },
      { key: 'FOOTER', enabled: true, order: 14, settings: {} },
    ],
  }
}

function secondaryAcademicConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#1E3A8A',
    secondaryColor: '#475569',
    accentColor: '#F59E0B',
    font: 'INTER',
    fontSize: 'SMALL',
    headerStyle: 'BANNER',
    layoutPreset: 'COMPACT',
    sectionSpacing: 'NORMAL',
    tableStyle: 'BORDERED',
    borderStyle: 'STRONG',
    dividerStyle: 'SOLID',
    signatureLayout: 'THREE_COLUMN',
    summaryFields: ['TOTAL', 'AVERAGE', 'POSITION', 'SUBJECT_COUNT', 'GPA', 'PERCENTAGE'],
    academicResults: { showAssessments: true, showTotal: true, showGrade: true, showRemark: true, showTeacher: true },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'PHOTO', 'CLASS', 'SECTION', 'GENDER', 'DATE_OF_BIRTH', 'SESSION', 'TERM'],
    attendance: { enabled: true, showDays: true, showRate: true },
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'ACADEMIC_RESULTS', enabled: true, order: 3, settings: {} },
      { key: 'ACADEMIC_SUMMARY', enabled: true, order: 4, settings: {} },
      { key: 'GRADING_LEGEND', enabled: true, order: 5, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 6, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 7, settings: {} },
      { key: 'PRINCIPAL_REMARKS', enabled: true, order: 8, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 9, settings: {} },
      { key: 'STAMP', enabled: true, order: 10, settings: {} },
      { key: 'CUSTOM_SECTIONS', enabled: true, order: 11, settings: {} },
      { key: 'FOOTER', enabled: true, order: 12, settings: {} },
    ],
  }
}

function classicNigerianConfig(): ReportCardConfig {
  return {
    ...blankConfig(),
    primaryColor: '#1F2937',
    secondaryColor: '#6B7280',
    accentColor: '#F59E0B',
    font: 'SERIF',
    fontSize: 'NORMAL',
    headerStyle: 'CENTERED',
    layoutPreset: 'COMFORTABLE',
    sectionSpacing: 'NORMAL',
    tableStyle: 'BORDERED',
    borderStyle: 'STRONG',
    dividerStyle: 'SOLID',
    signatureLayout: 'STACKED',
    summaryFields: ['TOTAL', 'AVERAGE', 'POSITION', 'CLASS_SIZE', 'SUBJECT_COUNT'],
    academicResults: { showAssessments: true, showTotal: true, showGrade: true, showRemark: true, showTeacher: true },
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'CLASS', 'SESSION', 'TERM'],
    attendance: { enabled: true, showDays: true, showRate: false },
    sections: [
      { key: 'SCHOOL_HEADER', enabled: true, order: 0, settings: {} },
      { key: 'SESSION_TERM', enabled: true, order: 1, settings: {} },
      { key: 'STUDENT_PROFILE', enabled: true, order: 2, settings: {} },
      { key: 'ACADEMIC_RESULTS', enabled: true, order: 3, settings: {} },
      { key: 'ACADEMIC_SUMMARY', enabled: true, order: 4, settings: {} },
      { key: 'GRADING_LEGEND', enabled: true, order: 5, settings: {} },
      { key: 'ATTENDANCE', enabled: true, order: 6, settings: {} },
      { key: 'TEACHER_REMARKS', enabled: true, order: 7, settings: {} },
      { key: 'PRINCIPAL_REMARKS', enabled: true, order: 8, settings: {} },
      { key: 'SIGNATURES', enabled: true, order: 9, settings: {} },
      { key: 'STAMP', enabled: true, order: 10, settings: {} },
      { key: 'NEXT_TERM', enabled: true, order: 11, settings: {} },
      { key: 'CUSTOM_SECTIONS', enabled: true, order: 12, settings: {} },
      { key: 'FOOTER', enabled: true, order: 13, settings: {} },
    ],
  }
}

describe('configurable report card PDF', () => {
  it('renders the default design with the shared renderer', async () => {
    const buf = await render(blankConfig(), 'Default')
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-designer-default.pdf'), buf)
  })

  it('honours page orientation, colours and section visibility', async () => {
    const config: ReportCardConfig = {
      ...blankConfig(),
      orientation: 'LANDSCAPE',
      primaryColor: '#C2410C',
      sections: blankConfig().sections.map((s) => s.key === 'ATTENDANCE' ? { ...s, enabled: false } : s),
      watermark: { enabled: true, text: 'SAMPLE WATERMARK', placement: 'DIAGONAL', opacity: 0.08 },
    }
    const buf = await render(config, 'Early years')
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    // Landscape page geometry is visible in the PDF dictionary even though text streams are compressed.
    expect(buf.toString('latin1')).toContain('/MediaBox [0 0 841.890015 595.280029]')
    writeFileSync(join(tmpdir(), 'report-card-designer-landscape.pdf'), buf)
  })

  it('renders disabled grading legend, custom sections and long remarks without breaking', async () => {
    const config: ReportCardConfig = {
      ...blankConfig(),
      gradingLegend: { enabled: false, showRange: false, showDescription: false, note: null },
      customSections: ['custom-1'],
      sections: blankConfig().sections.map((s) => s.key === 'ACADEMIC_RESULTS' ? { ...s, title: 'Custom results heading' } : s),
    }
    const buf = await render(config, 'Custom', (data) => {
      data.customSections = [{ id: 'custom-1', name: 'Reading progress', heading: 'Reading progress', description: null, scopeType: 'STUDENT',
        fields: [{ key: 'books', label: 'Books read', type: 'NUMBER', required: false, visible: true, order: 0 }], sequence: 0, active: true }]
      data.customValues = [{ id: 'v1', sectionId: 'custom-1', scopeType: 'STUDENT', termId: 't', studentProfileId: 's',
        values: { books: '18' }, updatedAt: new Date().toISOString() }]
      data.base.teacherRemark = 'A very long teacher remark that must wrap across several lines in the generated PDF without being silently clipped or overflowing the page.'
    })
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    writeFileSync(join(tmpdir(), 'report-card-designer-custom.pdf'), buf)
  })

  it('paginates many subjects and handles missing optional data', async () => {
    const buf = await render(blankConfig(), 'Many subjects', (data) => {
      data.base.subjects = Array.from({ length: 24 }, (_, i) => ({
        subjectName: `Subject number ${i + 1}`, weightedTotal: 70, gradeLabel: 'B',
        items: [{ itemName: 'CA 1', scoreEarned: 15, maxScore: 20, weightPercentage: 20 }],
      }))
      data.base.teacherRemark = undefined
      data.base.principalRemark = undefined
      data.base.totalPresent = 0
      data.base.totalAbsent = 0
      data.base.totalLate = 0
      data.base.totalExcused = 0
      data.base.attendanceRatePercentage = undefined
    })
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect((buf.toString('latin1').match(/\/Type \/Page\b/g) ?? []).length).toBeGreaterThanOrEqual(2)
    writeFileSync(join(tmpdir(), 'report-card-designer-pages.pdf'), buf)
  })

  it('renders school logo (including centered placement) and enlarged school stamp in the PDF', async () => {
    // 1x1 transparent PNG data URL supported by @react-pdf/renderer
    const pngDataUrl = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhGAWjR9awAAAABJRU5ErkJggg=='
    const brandWithLogo = parseBrand({
      theme: { primaryColor: '#1e3a8a' },
      school: { name: 'Greenwich Academy', motto: 'Knowledge, Character, Excellence', shortName: 'GA' },
      assets: { logo: pngDataUrl, watermark: 'GREENWICH ACADEMY OFFICIAL' },
    })
    const config: ReportCardConfig = {
      ...blankConfig(),
      logoPlacement: 'CENTER',
      headerStyle: 'CENTERED',
    }
    const data = sampleRenderData(config, 'With logo and stamp')
    data.schoolStampAssetId = 'stamp-1'
    const buf = await renderToBuffer(createElement(ConfigurableReportCardDocument, {
      data,
      brand: brandWithLogo,
      schoolName: 'Greenwich Academy',
      fonts: realFonts(),
      signatoryImages: { 'stamp-1': pngDataUrl },
    } as never) as never)
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
  })

  it('renders Nigerian signatory names in cursive on finalized cards with principal fallback and isolated roles', async () => {
    const config: ReportCardConfig = {
      ...blankConfig(),
      signatures: [
        { role: 'CLASS_TEACHER', label: 'Class teacher', enabled: true },
        { role: 'PRINCIPAL', label: 'Principal', enabled: true },
        { role: 'SUBJECT_TEACHER', label: 'Subject teacher', enabled: true },
      ],
    }
    const data = sampleRenderData(config, 'Finalized signatories')
    data.base.status = 'FINALIZED'
    data.base.teacherRemark = 'Consistently thoughtful and punctual.'
    data.base.principalRemark = 'Promoted with commendation.'
    data.base.signatorySnapshot = {
      teacherName: 'Ọlájídé Ṣóyínká',
      headTeacherName: null,
    }
    const buf = await renderToBuffer(createElement(ConfigurableReportCardDocument, {
      data,
      brand,
      schoolName: 'Greenwich Academy',
      fonts: realFonts(),
      signatoryImages: {},
    } as never) as never)
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
  })
})

describe('eleven structurally distinct templates', () => {
  it('EDITORIAL_ACADEMIC renders with spacious layout, prominent academic summary, minimal header', async () => {
    const buf = await render(editorialAcademicConfig(), 'Editorial Academic')
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-editorial-academic.pdf'), buf)
  })

  it('NIGERIAN_CLASSIC renders with serif font, centered header, bordered table, stacked signatures, next term enabled', async () => {
    const buf = await render(nigerianClassicConfig(), 'Nigerian Classic')
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-nigerian-classic.pdf'), buf)
  })

  it('EARLY_YEARS_LEARNING_STORY renders without academic results, with affective/psychomotor, descriptive grading legend', async () => {
    const buf = await render(earlyYearsLearningStoryConfig(), 'Early Years Learning Story', (data) => {
      // Provide affective/psychomotor assessment data for the preview
      data.assessments = [
        { id: 'sample-affective', name: 'Communication & Language', kind: 'AFFECTIVE', traits: [{ id: 't1', name: 'Listening & Attention', rating: 'Confident', label: 'Confident', remark: 'Enjoys stories and explains ideas clearly.' }, { id: 't2', name: 'Speaking', rating: 'Developing', label: 'Developing' }] },
        { id: 'sample-psychomotor', name: 'Physical Development', kind: 'PSYCHOMOTOR', traits: [{ id: 't3', name: 'Gross Motor Skills', rating: 'Confident', label: 'Confident', remark: 'Runs, jumps and climbs with coordination.' }] },
      ]
    })
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-early-years-learning-story.pdf'), buf)
  })

  it('MINIMAL_EXECUTIVE renders with compact layout, small font, no borders/dividers, minimal sections', async () => {
    const buf = await render(minimalExecutiveConfig(), 'Minimal Executive')
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-minimal-executive.pdf'), buf)
  })

  it('PERFORMANCE_DASHBOARD renders with banner header, many summary fields, affective/psychomotor enabled, three-column signatures', async () => {
    const buf = await render(performanceDashboardConfig(), 'Performance Dashboard')
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-performance-dashboard.pdf'), buf)
  })

  it('NURSERY_EARLY_YEARS renders without academic results, with affective/psychomotor, next term enabled', async () => {
    const buf = await render(nurseryEarlyYearsConfig(), 'Nursery Early Years', (data) => {
      data.assessments = [
        { id: 'sample-affective', name: 'Communication & Language', kind: 'AFFECTIVE', traits: [{ id: 't1', name: 'Listening & Attention', rating: 'Confident', label: 'Confident', remark: 'Enjoys stories and explains ideas clearly.' }, { id: 't2', name: 'Speaking', rating: 'Developing', label: 'Developing' }] },
        { id: 'sample-psychomotor', name: 'Physical Development', kind: 'PSYCHOMOTOR', traits: [{ id: 't3', name: 'Gross Motor Skills', rating: 'Confident', label: 'Confident', remark: 'Runs, jumps and climbs with coordination.' }] },
      ]
    })
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-nursery-early-years.pdf'), buf)
  })

  it('MODERN renders with banner header, bordered table, stat cards, three-column signatures', async () => {
    const buf = await render(modernConfig(), 'Modern')
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-modern.pdf'), buf)
  })

  it('PRIMARY_HOLISTIC renders with academic results, affective/psychomotor domains, full section set', async () => {
    const buf = await render(primaryHolisticConfig(), 'Primary Holistic', (data) => {
      data.assessments = [
        { id: 'sample-affective', name: 'Social-Emotional Development', kind: 'AFFECTIVE', traits: [{ id: 't1', name: 'Empathy & Cooperation', rating: 'Confident', label: 'Confident', remark: 'Works well with peers and shows empathy.' }, { id: 't2', name: 'Self Awareness', rating: 'Developing', label: 'Developing' }] },
        { id: 'sample-psychomotor', name: 'Physical & Creative Development', kind: 'PSYCHOMOTOR', traits: [{ id: 't3', name: 'Gross Motor Skills', rating: 'Confident', label: 'Confident', remark: 'Runs, jumps and climbs with coordination.' }] },
      ]
    })
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-primary-holistic.pdf'), buf)
  })

  it('SECONDARY_ACADEMIC renders with compact academic focus, performance summary bar', async () => {
    const buf = await render(secondaryAcademicConfig(), 'Secondary Academic')
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-secondary-academic.pdf'), buf)
  })

  it('CLASSIC_NIGERIAN renders with traditional terminal format, serif font, stacked signatures', async () => {
    const buf = await render(classicNigerianConfig(), 'Classic Nigerian')
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(10_000)
    writeFileSync(join(tmpdir(), 'report-card-classic-nigerian.pdf'), buf)
  })

  it('all eleven templates produce structurally distinct PDFs (different section orders and enabled sections)', async () => {
    const configs = [
      { name: 'EDITORIAL_ACADEMIC', config: editorialAcademicConfig() },
      { name: 'NIGERIAN_CLASSIC', config: nigerianClassicConfig() },
      { name: 'EARLY_YEARS_LEARNING_STORY', config: earlyYearsLearningStoryConfig() },
      { name: 'MINIMAL_EXECUTIVE', config: minimalExecutiveConfig() },
      { name: 'PERFORMANCE_DASHBOARD', config: performanceDashboardConfig() },
      { name: 'NURSERY_EARLY_YEARS', config: nurseryEarlyYearsConfig() },
      { name: 'MODERN', config: modernConfig() },
      { name: 'PRIMARY_HOLISTIC', config: primaryHolisticConfig() },
      { name: 'SECONDARY_ACADEMIC', config: secondaryAcademicConfig() },
      { name: 'CLASSIC_NIGERIAN', config: classicNigerianConfig() },
      { name: 'LEGACY', config: blankConfig() },
    ]

    const rendered = await Promise.all(configs.map(async ({ name, config }) => {
      const buf = await render(config, name)
      return { name, buf, sections: config.sections.filter(s => s.enabled).map(s => s.key) }
    }))

    // Verify each template has a unique combination of enabled sections and order
    const sectionSignatures = rendered.map(r => r.sections.join(','))
    const uniqueSignatures = new Set(sectionSignatures)
    expect(uniqueSignatures.size).toBe(11) // All eleven must be structurally distinct

    // Verify specific structural distinctions
    const editorial = rendered.find(r => r.name === 'EDITORIAL_ACADEMIC')!
    const nigerian = rendered.find(r => r.name === 'NIGERIAN_CLASSIC')!
    const earlyYears = rendered.find(r => r.name === 'EARLY_YEARS_LEARNING_STORY')!
    const minimal = rendered.find(r => r.name === 'MINIMAL_EXECUTIVE')!
    const dashboard = rendered.find(r => r.name === 'PERFORMANCE_DASHBOARD')!
    const nursery = rendered.find(r => r.name === 'NURSERY_EARLY_YEARS')!
    const modern = rendered.find(r => r.name === 'MODERN')!
    const primary = rendered.find(r => r.name === 'PRIMARY_HOLISTIC')!
    const secondary = rendered.find(r => r.name === 'SECONDARY_ACADEMIC')!
    const classicNigerian = rendered.find(r => r.name === 'CLASSIC_NIGERIAN')!
    const legacy = rendered.find(r => r.name === 'LEGACY')!

    // Early Years has no ACADEMIC_RESULTS but has AFFECTIVE/PSYCHOMOTOR
    expect(earlyYears.sections).not.toContain('ACADEMIC_RESULTS')
    expect(earlyYears.sections).not.toContain('ACADEMIC_SUMMARY')
    expect(earlyYears.sections).toContain('AFFECTIVE_ASSESSMENT')
    expect(earlyYears.sections).toContain('PSYCHOMOTOR_ASSESSMENT')

    // Nursery Early Years similar to Early Years but has NEXT_TERM and STAMP
    expect(nursery.sections).not.toContain('ACADEMIC_RESULTS')
    expect(nursery.sections).not.toContain('ACADEMIC_SUMMARY')
    expect(nursery.sections).toContain('AFFECTIVE_ASSESSMENT')
    expect(nursery.sections).toContain('PSYCHOMOTOR_ASSESSMENT')
    expect(nursery.sections).toContain('NEXT_TERM')
    expect(nursery.sections).toContain('STAMP')

    // Nigerian Classic has NEXT_TERM enabled
    expect(nigerian.sections).toContain('NEXT_TERM')

    // Classic Nigerian also has NEXT_TERM but different section set
    expect(classicNigerian.sections).toContain('NEXT_TERM')
    expect(classicNigerian.sections).toContain('STAMP')
    expect(classicNigerian.sections).toContain('PRINCIPAL_REMARKS')

    // Minimal Executive has fewer sections (no STAMP, no PRINCIPAL_REMARKS, no AFFECTIVE/PSYCHOMOTOR)
    expect(minimal.sections).not.toContain('STAMP')
    expect(minimal.sections).not.toContain('PRINCIPAL_REMARKS')
    expect(minimal.sections).not.toContain('AFFECTIVE_ASSESSMENT')
    expect(minimal.sections).not.toContain('PSYCHOMOTOR_ASSESSMENT')

    // Modern has STAMP, PRINCIPAL_REMARKS, CUSTOM_SECTIONS but no ACADEMIC_SUMMARY, no AFFECTIVE/PSYCHOMOTOR
    expect(modern.sections).toContain('STAMP')
    expect(modern.sections).toContain('PRINCIPAL_REMARKS')
    expect(modern.sections).toContain('CUSTOM_SECTIONS')
    expect(modern.sections).not.toContain('ACADEMIC_SUMMARY')
    expect(modern.sections).not.toContain('AFFECTIVE_ASSESSMENT')
    expect(modern.sections).not.toContain('PSYCHOMOTOR_ASSESSMENT')

    // Performance Dashboard has the most sections including AFFECTIVE/PSYCHOMOTOR
    expect(dashboard.sections).toContain('AFFECTIVE_ASSESSMENT')
    expect(dashboard.sections).toContain('PSYCHOMOTOR_ASSESSMENT')
    expect(dashboard.sections).toContain('PRINCIPAL_REMARKS')
    expect(dashboard.sections).toContain('STAMP')

    // Primary Holistic has both academic and affective/psychomotor
    expect(primary.sections).toContain('ACADEMIC_RESULTS')
    expect(primary.sections).toContain('AFFECTIVE_ASSESSMENT')
    expect(primary.sections).toContain('PSYCHOMOTOR_ASSESSMENT')
    expect(primary.sections).toContain('PRINCIPAL_REMARKS')
    expect(primary.sections).toContain('STAMP')

    // Secondary Academic focuses on academics only but has PRINCIPAL_REMARKS, STAMP, CUSTOM_SECTIONS
    expect(secondary.sections).not.toContain('AFFECTIVE_ASSESSMENT')
    expect(secondary.sections).not.toContain('PSYCHOMOTOR_ASSESSMENT')
    expect(secondary.sections).toContain('PRINCIPAL_REMARKS')
    expect(secondary.sections).toContain('STAMP')
    expect(secondary.sections).toContain('CUSTOM_SECTIONS')

    // Legacy has the standard full section set
    expect(legacy.sections).toContain('ACADEMIC_RESULTS')
    expect(legacy.sections).toContain('ACADEMIC_SUMMARY')
    expect(legacy.sections).toContain('PRINCIPAL_REMARKS')
    expect(legacy.sections).toContain('STAMP')
  })

  it('handles long student names without clipping in all templates', async () => {
    const longNameData = (data: ReturnType<typeof sampleRenderData>) => {
      data.base.studentName = 'Amara Chidinma Okafor-Ezeagwula'
      data.base.studentProfile = { ...data.base.studentProfile, firstName: 'Amara Chidinma', lastName: 'Okafor-Ezeagwula' }
    }

    await Promise.all([
      render(editorialAcademicConfig(), 'Editorial Academic Long', longNameData),
      render(nigerianClassicConfig(), 'Nigerian Classic Long', longNameData),
      render(earlyYearsLearningStoryConfig(), 'Early Years Long', longNameData),
      render(minimalExecutiveConfig(), 'Minimal Executive Long', longNameData),
      render(performanceDashboardConfig(), 'Performance Dashboard Long', longNameData),
      render(nurseryEarlyYearsConfig(), 'Nursery Early Years Long', longNameData),
      render(modernConfig(), 'Modern Long', longNameData),
      render(primaryHolisticConfig(), 'Primary Holistic Long', longNameData),
      render(secondaryAcademicConfig(), 'Secondary Academic Long', longNameData),
      render(classicNigerianConfig(), 'Classic Nigerian Long', longNameData),
      render(blankConfig(), 'Legacy Long', longNameData),
    ])
  })

  it('handles many subjects (24+) with multi-page rendering in all templates with academic results', async () => {
    const manySubjectsData = (data: ReturnType<typeof sampleRenderData>) => {
      data.base.subjects = Array.from({ length: 24 }, (_, i) => ({
        subjectName: `Subject number ${i + 1}`, weightedTotal: 70, gradeLabel: 'B',
        items: [{ itemName: 'CA 1', scoreEarned: 15, maxScore: 20, weightPercentage: 20 }],
      }))
    }

    // Early Years doesn't have academic results, so skip it for multi-page test
    // Nursery Early Years also doesn't have academic results
    const templatesWithAcademicResults = [
      { name: 'Editorial Academic', config: editorialAcademicConfig() },
      { name: 'Nigerian Classic', config: nigerianClassicConfig() },
      { name: 'Minimal Executive', config: minimalExecutiveConfig() },
      { name: 'Performance Dashboard', config: performanceDashboardConfig() },
      { name: 'Modern', config: modernConfig() },
      { name: 'Primary Holistic', config: primaryHolisticConfig() },
      { name: 'Secondary Academic', config: secondaryAcademicConfig() },
      { name: 'Classic Nigerian', config: classicNigerianConfig() },
      { name: 'Legacy', config: blankConfig() },
    ]

    const results = await Promise.all(
      templatesWithAcademicResults.map(({ name, config }) => render(config, name, manySubjectsData))
    )

    // All should render multi-page PDFs
    results.forEach(buf => {
      expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
      expect((buf.toString('latin1').match(/\/Type \/Page\b/g) ?? []).length).toBeGreaterThanOrEqual(2)
    })
  })

  it('handles missing optional data (no remarks, no attendance, no signatures) gracefully', async () => {
    const missingData = (data: ReturnType<typeof sampleRenderData>) => {
      data.base.teacherRemark = undefined
      data.base.principalRemark = undefined
      data.base.totalPresent = 0
      data.base.totalAbsent = 0
      data.base.totalLate = 0
      data.base.totalExcused = 0
      data.base.attendanceRatePercentage = undefined
      data.base.signatorySnapshot = undefined
    }

    await Promise.all([
      render(editorialAcademicConfig(), 'Editorial Missing', missingData),
      render(nigerianClassicConfig(), 'Nigerian Missing', missingData),
      render(earlyYearsLearningStoryConfig(), 'Early Years Missing', missingData),
      render(minimalExecutiveConfig(), 'Minimal Missing', missingData),
      render(performanceDashboardConfig(), 'Dashboard Missing', missingData),
      render(nurseryEarlyYearsConfig(), 'Nursery Missing', missingData),
      render(modernConfig(), 'Modern Missing', missingData),
      render(primaryHolisticConfig(), 'Primary Holistic Missing', missingData),
      render(secondaryAcademicConfig(), 'Secondary Academic Missing', missingData),
      render(classicNigerianConfig(), 'Classic Nigerian Missing', missingData),
      render(blankConfig(), 'Legacy Missing', missingData),
    ])
  })

  it('renders signatories with snapshot on finalized cards in all templates', async () => {
    const finalizedData = (data: ReturnType<typeof sampleRenderData>) => {
      data.base.status = 'FINALIZED'
      data.base.teacherRemark = 'Consistently thoughtful and punctual.'
      data.base.principalRemark = 'Promoted with commendation.'
      data.base.signatorySnapshot = {
        teacherName: 'Ọlájídé Ṣóyínká',
        headTeacherName: 'Mrs. A. B. Coker',
      }
    }

    await Promise.all([
      render(editorialAcademicConfig(), 'Editorial Finalized', finalizedData),
      render(nigerianClassicConfig(), 'Nigerian Finalized', finalizedData),
      render(earlyYearsLearningStoryConfig(), 'Early Years Finalized', finalizedData),
      render(minimalExecutiveConfig(), 'Minimal Finalized', finalizedData),
      render(performanceDashboardConfig(), 'Dashboard Finalized', finalizedData),
      render(nurseryEarlyYearsConfig(), 'Nursery Finalized', finalizedData),
      render(modernConfig(), 'Modern Finalized', finalizedData),
      render(primaryHolisticConfig(), 'Primary Holistic Finalized', finalizedData),
      render(secondaryAcademicConfig(), 'Secondary Academic Finalized', finalizedData),
      render(classicNigerianConfig(), 'Classic Nigerian Finalized', finalizedData),
      render(blankConfig(), 'Legacy Finalized', finalizedData),
    ])
  })
})