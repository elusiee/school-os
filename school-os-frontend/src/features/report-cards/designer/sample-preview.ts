import type { RenderData, ReportCardConfig } from '@/lib/api/report-card-designer'

/**
 * Clearly labelled sample data for the design preview only. It is never persisted and never
 * presented as a real student's report card. The PDF is produced by the same renderer as a real card.
 */
export function sampleRenderData(config: RenderData['config'], templateName: string): RenderData {
  const base = {
    studentName: 'SAMPLE STUDENT',
    admissionNumber: 'SAMPLE/0000',
    term: { id: 'sample-term', name: 'Sample Term' },
    classSection: { id: 'sample-section', className: 'Sample Class', sectionName: 'A' },
    academicSession: { id: 'sample-session', name: 'Sample Session' },
    studentProfile: { id: 'sample-student', firstName: 'Sample', lastName: 'Student', admissionNumber: 'SAMPLE/0000', gender: 'FEMALE', dateOfBirth: '2012-01-01' },
    organization: { id: 'sample-org', name: 'Sample School', address: 'Sample address', phone: '', email: '' },
    totalScore: 642,
    averageScore: 80.25,
    gpa: 4.1,
    position: 2,
    status: 'DRAFT' as const,
    subjects: [
      { subjectName: 'Mathematics', weightedTotal: 88, gradeLabel: 'A', items: [{ itemName: 'CA 1', scoreEarned: 18, maxScore: 20, weightPercentage: 20 }, { itemName: 'Exam', scoreEarned: 70, maxScore: 80, weightPercentage: 80 }] },
      { subjectName: 'English Language', weightedTotal: 79, gradeLabel: 'B', items: [{ itemName: 'CA 1', scoreEarned: 16, maxScore: 20, weightPercentage: 20 }, { itemName: 'Exam', scoreEarned: 63, maxScore: 80, weightPercentage: 80 }] },
      { subjectName: 'Basic Science', weightedTotal: 84, gradeLabel: 'A', items: [{ itemName: 'CA 1', scoreEarned: 17, maxScore: 20, weightPercentage: 20 }, { itemName: 'Exam', scoreEarned: 67, maxScore: 80, weightPercentage: 80 }] },
    ],
    coscholasticSkills: { Punctuality: 'Excellent', Cooperation: 'Very good' },
    performanceMetrics: { classAverage: 72.4, subjectsPassed: 3 },
    teacherRemark: 'A sample remark showing how teacher comments appear on the report card.',
    principalRemark: 'A sample principal remark.',
    totalPresent: 58,
    totalAbsent: 2,
    totalLate: 1,
    totalExcused: 0,
    attendanceRatePercentage: 95.1,
    generatedAt: new Date().toISOString(),
  }
  return {
    base,
    template: { id: 'sample', name: templateName, versionNumber: 0 },
    config: config as RenderData['config'],
    gradingLegend: [
      { id: 'sample-a', grade: 'A', name: 'Excellent', min: 75, max: 100, description: 'Excellent' },
      { id: 'sample-b', grade: 'B', name: 'Very good', min: 60, max: 74, description: 'Very good' },
      { id: 'sample-c', grade: 'C', name: 'Good', min: 50, max: 59, description: 'Good' },
    ],
    assessments: [
      { id: 'sample-affective', name: 'Affective assessment', kind: 'AFFECTIVE', traits: [{ id: 't1', name: 'Punctuality', rating: 'A', label: 'Excellent' }, { id: 't2', name: 'Cooperation', rating: 'B', label: 'Very good' }] },
      { id: 'sample-psychomotor', name: 'Psychomotor assessment', kind: 'PSYCHOMOTOR', traits: [{ id: 't3', name: 'Handwriting', rating: 'B', label: 'Very good' }] },
    ],
    customSections: [],
    customValues: [],
    staticValues: {},
    historical: false,
  }
}

export function blankConfig(): RenderData['config'] {
  return {
    pageSize: 'A4', orientation: 'PORTRAIT', margin: 'NORMAL', sectionSpacing: 'NORMAL', layoutPreset: 'COMFORTABLE',
    font: 'INTER', fontSize: 'NORMAL', headerStyle: 'BANNER', footerStyle: 'SIMPLE', tableStyle: 'STRIPED',
    borderStyle: 'LIGHT', dividerStyle: 'SOLID', signatureLayout: 'TWO_COLUMN', logoPlacement: 'LEFT',
    primaryColor: '#0B1F1C', secondaryColor: '#6B7280', accentColor: '#0E7490',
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
      { key: 'NEXT_TERM', enabled: false, order: 13, settings: {} },
      { key: 'CUSTOM_SECTIONS', enabled: true, order: 14, settings: {} },
      { key: 'FOOTER', enabled: true, order: 15, settings: {} },
      { key: 'WATERMARK', enabled: false, order: 16, settings: {} },
    ],
    studentFields: ['NAME', 'ADMISSION_NUMBER', 'CLASS', 'GENDER', 'DATE_OF_BIRTH', 'SESSION', 'TERM'],
    academicResults: { showAssessments: true, showTotal: true, showGrade: true, showRemark: false, showTeacher: false },
    summaryFields: ['TOTAL', 'AVERAGE', 'POSITION', 'SUBJECT_COUNT'],
    gradingLegend: { enabled: true, showRange: true, showDescription: true, note: null },
    attendance: { enabled: true, showDays: true, showRate: true },
    teacherRemarks: { enabled: true },
    principalRemarks: { enabled: true },
    signatures: [{ role: 'CLASS_TEACHER', label: 'Class teacher', enabled: true }, { role: 'PRINCIPAL', label: 'Principal', enabled: true }],
    stamp: { enabled: true, showImage: true },
    watermark: { enabled: false, text: null, placement: 'CENTER', opacity: 0.08 },
    nextTerm: { enabled: false, text: null },
    footer: { enabled: true, showPageNumber: true, text: null },
    traitCategories: [],
    customSections: [],
    schoolIdentity: { showName: true, showLogo: true, showAddress: true, showContact: true, showMotto: true, showBranch: false },
  }
}

export function configFromTemplate(config: Partial<ReportCardConfig> | undefined): RenderData['config'] {
  return { ...blankConfig(), ...(config ?? {}) } as RenderData['config']
}
