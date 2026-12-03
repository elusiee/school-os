// @vitest-environment node
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { writeFileSync } from 'node:fs'
import { createElement } from 'react'
import { Font, renderToBuffer } from '@react-pdf/renderer'
import { describe, expect, it } from 'vitest'
import { parseBrand } from '@/features/settings/brand'
import type { ReportCardResponse } from '@/lib/api/generated/model'
import { ReportCardDocument, type PdfFonts } from './report-card-document'

const dir = (f: string) => `${process.cwd()}/node_modules/@fontsource/${f}`
function realFonts(): PdfFonts {
  const fam = (name: string, sub: string) => Font.register({ family: name, fonts: [400, 600, 700].map((w) => ({ src: `${dir('inter')}/files/inter-${sub}-${w}-normal.woff`, fontWeight: w as 400 })) })
  fam('Inter', 'latin'); fam('InterExt', 'latin-ext'); fam('InterVi', 'vietnamese')
  Font.register({ family: 'Signature', src: `${dir('dancing-script')}/files/dancing-script-latin-700-normal.woff` })
  Font.register({ family: 'SignatureExt', src: `${dir('dancing-script')}/files/dancing-script-latin-ext-700-normal.woff` })
  Font.register({ family: 'SignatureVi', src: `${dir('dancing-script')}/files/dancing-script-vietnamese-700-normal.woff` })
  return {
    body: ['Inter', 'InterExt', 'InterVi'],
    script: ['Signature', 'SignatureExt', 'SignatureVi', 'Inter', 'InterExt', 'InterVi'],
  }
}

const brand = parseBrand({ theme: { primaryColor: '#1e3a8a' }, school: { name: 'Greenwich Academy', motto: 'Knowledge, Character, Excellence', shortName: 'GA' }, principalName: 'Dr. Adaobi Nwosu', assets: { watermark: 'GREENWICH ACADEMY OFFICIAL' } })
const subject = (name: string, ca1: number, ca2: number, exam: number, grade: string) => ({ subjectName: name, weightedTotal: ca1 + ca2 + exam, gradeLabel: grade, items: [{ itemName: 'CA 1', scoreEarned: ca1, maxScore: 20, weightPercentage: 20 }, { itemName: 'CA 2', scoreEarned: ca2, maxScore: 20, weightPercentage: 20 }, { itemName: 'Exam', scoreEarned: exam, maxScore: 60, weightPercentage: 60 }] })
const card = (over: Partial<ReportCardResponse> = {}): ReportCardResponse => ({
  studentName: 'Ọlaọluwa Ṣade Chukwuemeka', term: { name: 'First Term' }, classSection: { id: 'cs1' }, academicSession: { name: '2026/2027' }, admissionNumber: 'GA/2026/0007', totalScore: 689.5, averageScore: 76.61, gpa: 4.2, position: 3, status: 'FINALIZED',
  studentProfile: { gender: 'FEMALE', dateOfBirth: '2012-03-14', admissionNumber: 'GA/2026/0007' },
  organization: { name: 'Greenwich Academy', address: '123 School Road, Lagos', phone: '08012345678', email: 'school@example.com' },
  subjects: [subject('Mathematics', 18, 17, 52, 'A'), subject('English Language', 15, 16, 44, 'B'), subject('Basic Science', 12, 14, 40, 'B'), subject('Civic Education', 19, 18, 55, 'A'), subject('Igbo Language', 16, 15, 48, 'B')],
  coscholasticSkills: { Punctuality: 'Excellent', Neatness: 'Very good', 'Team work': 'Good' }, performanceMetrics: { classAverage: 61.2, subjectsPassed: 5 },
  teacherRemark: 'A diligent and thoughtful student who contributes well in class.', principalRemark: 'Keep up the excellent work.',
  totalPresent: 58, totalAbsent: 2, totalLate: 3, totalExcused: 1, attendanceRatePercentage: 90.6, generatedAt: '2026-10-07T10:00:00Z', classTeacherName: 'Mrs. Folake Bello', ...over,
})
const ctx = (c: ReportCardResponse, fonts: PdfFonts) => ({ card: c, brand, schoolName: 'Greenwich Academy', className: 'JSS 2 A', fonts, signatoryImages: {} })
const render = (c: ReportCardResponse, fonts: PdfFonts) => renderToBuffer(createElement(ReportCardDocument, ctx(c, fonts)) as never)

describe('report card PDF', () => {
  it('renders a full report card with real fonts and Yoruba/Igbo names', async () => {
    const buf = await render(card(), realFonts())
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(20_000)
    writeFileSync(join(tmpdir(), 'report-card-full.pdf'), buf)
  })
  it('renders a sparse draft: no skills, no metrics, no teacher, no attendance, no subjects', async () => {
    const buf = await render(card({ status: 'DRAFT', subjects: [], coscholasticSkills: {}, performanceMetrics: {}, teacherRemark: undefined, principalRemark: undefined, totalPresent: 0, totalAbsent: 0, totalLate: 0, totalExcused: 0, attendanceRatePercentage: undefined, classTeacherName: undefined, gpa: undefined, position: undefined }), realFonts())
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    writeFileSync(join(tmpdir(), 'report-card-sparse.pdf'), buf)
  })
  it('flows onto a second page with many subjects', async () => {
    const many = Array.from({ length: 22 }, (_, i) => subject(`Subject number ${i + 1}`, 15, 15, 40, 'B'))
    const buf = await render(card({ subjects: many }), realFonts())
    expect((buf.toString('latin1').match(/\/Type \/Page\b/g) ?? []).length).toBeGreaterThanOrEqual(2)
    writeFileSync(join(tmpdir(), 'report-card-long.pdf'), buf)
  })
  it('renders finalized Nigerian diacritic teacher signature and principal fallback', async () => {
    const finalizedCard = card({
      status: 'FINALIZED',
      classTeacherName: 'Ọlájídé Ṣóyínká',
    }) as ReportCardResponse & { signatorySnapshot?: Record<string, unknown> }
    finalizedCard.signatorySnapshot = { teacherName: 'Ọlájídé Ṣóyínká', headTeacherName: null }
    const buf = await render(finalizedCard, realFonts())
    expect(buf.subarray(0, 5).toString()).toBe('%PDF-')
    expect(buf.length).toBeGreaterThan(20_000)
  })
})
