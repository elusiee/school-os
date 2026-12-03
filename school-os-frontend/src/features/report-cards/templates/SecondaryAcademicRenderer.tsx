import { Document, Image, Page, StyleSheet, Text, View } from '@react-pdf/renderer'
import type { BrandConfig } from '@/features/settings/brand'
import { readableOn } from '@/features/settings/brand'
import { formatDate } from '@/lib/format'
import { buildColumns, formatScore, scoreFor, ordinal } from '../model'
import type { RenderData, ReportCardConfig } from '@/lib/api/report-card-designer'
import type { SubjectResult } from '@/lib/api/generated/model'
import type { PdfFonts } from '../report-card-document'
import type { ConfigReportCardContext } from '../config-report-card-document'
import {
  SchoolHeader,
  StudentProfile,
  AcademicResultsTable,
  AcademicSummary,
  GradingLegend,
  AttendanceDisplay,
  AssessmentSection,
  RemarksBlock,
  SignaturesBlock,
  StampDisplay,
  Footer,
  Watermark,
  Section,
  KeyValueTable,
} from '../shared-components'

const INK = '#0F172A'
const WHITE = '#ffffff'

const spacing = (preset: string) => preset === 'COMPACT' ? 4 : preset === 'SPACIOUS' ? 12 : 8
const fontScale = (preset: string) => preset === 'SMALL' ? 0.8 : preset === 'LARGE' ? 1.1 : 1

function formatGradeRemark(grade?: string | null): string {
  return grade ? `Grade ${grade}` : '-'
}

const SecondarySubjectRow = ({ subject, columns, config, baseFont, primary, secondary, onPrimary, striped, bordered, i }: {
  subject: SubjectResult
  columns: ReturnType<typeof buildColumns>
  config: ReportCardConfig
  baseFont: number
  primary: string
  secondary: string
  onPrimary: string
  striped: boolean
  bordered: boolean
  i: number
}) => (
  <View key={`${subject.subjectName}-${i}`} wrap={false} style={{ flexDirection: 'row', backgroundColor: striped && i % 2 ? '#F4FAF9' : '#fff' }}>
    <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 2.2, fontWeight: 600 }}>{subject.subjectName ?? '-'}</Text>
    {config.academicResults?.showAssessments !== false && columns.map((c) => (
      <Text key={c.name} style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1, textAlign: 'center' }}>{formatScore(scoreFor(subject, c.name)?.scoreEarned, 1)}</Text>
    ))}
    {config.academicResults?.showTotal !== false && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1, textAlign: 'center', fontWeight: 700 }}>{formatScore(subject.weightedTotal, 1)}</Text>}
    {config.academicResults?.showGrade !== false && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 0.8, textAlign: 'center', fontWeight: 700, color: primary }}>{subject.gradeLabel || '-'}</Text>}
    {config.academicResults?.showRemark && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1.1 }}>{formatGradeRemark(subject.gradeLabel)}</Text>}
  </View>
)

export function SecondaryAcademicRenderer({
  data,
  brand,
  schoolName,
  className,
  termName,
  sessionName,
  fonts,
  signatoryImages,
  photoDataUrl,
}: ConfigReportCardContext) {
  const { base: card, config } = data
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : '#1E3A8A'
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#475569'
  const accent = config.accentColor && config.accentColor !== '#0E7490' ? config.accentColor : '#F59E0B'
  const onPrimary = readableOn(primary)
  const gap = spacing(config.sectionSpacing)
  const baseFont = 8.5 * fontScale(config.fontSize)
  const bordered = config.tableStyle === 'BORDERED'
  const striped = config.tableStyle === 'STRIPED'
  const loc = brand.localization
  const subjects = card.subjects ?? []
  const student = card.studentProfile
  const studentName = card.studentName || [student?.firstName, student?.lastName].filter(Boolean).join(' ') || '-'
  const classNameText = [card.classSection?.className, card.classSection?.sectionName].filter(Boolean).join(' ') || className
  const draft = card.status !== 'FINALIZED'
  const snapshot = card.signatorySnapshot ?? {}
  const organizationIdentity = data.organizationIdentity
  const address = organizationIdentity?.address ?? card.organization?.address
  const phone = organizationIdentity?.phone ?? card.organization?.phone
  const email = organizationIdentity?.email ?? card.organization?.email
  const templateWatermarkText = config.watermark?.text?.trim()
  const watermarkText = templateWatermarkText || brand.assets.watermark.trim()
  const watermarkEnabled = templateWatermarkText
    ? config.watermark.enabled
    : brand.documents.reportCard.showWatermark
  const watermarkOpacity = Math.max(0.12, config.watermark.opacity ?? 0.12)
  const watermarkTop = config.watermark.placement === 'TOP_RIGHT'
    ? 48
    : config.orientation === 'LANDSCAPE' ? 230 : 340
  const present = card.totalPresent ?? 0
  const absent = card.totalAbsent ?? 0
  const late = card.totalLate ?? 0
  const excused = card.totalExcused ?? 0
  const hasAttendance = present + absent + late + excused > 0 || card.attendanceRatePercentage != null

  const styles = StyleSheet.create({
    page: {
      paddingTop: 30, paddingBottom: 48, paddingHorizontal: config.margin === 'WIDE' ? 46 : config.margin === 'COMPACT' ? 22 : 32,
      fontFamily: fonts.body, fontSize: baseFont, color: INK,
    },
  })

  const enabled = (key: string) => config.sections.find((s) => s.key === key)?.enabled !== false
  const field = (key: string) => config.studentFields.includes(key)
  const summary = config.summaryFields
  const titleOf = (key: string, fallback: string) => {
    const section = config.sections.find((s) => s.key === key)
    return section?.title || fallback
  }

  const columns = buildColumns(subjects)

  const ordered = [...config.sections].filter((s) => s.enabled !== false && s.key !== 'FOOTER' && s.key !== 'WATERMARK' && s.key !== 'STAMP' && s.key !== 'PRINCIPAL_REMARKS' && s.key !== 'AFFECTIVE_ASSESSMENT' && s.key !== 'PSYCHOMOTOR_ASSESSMENT')
    .sort((a, b) => a.order - b.order)

  return (
    <Document title={`Secondary Academic Report - ${studentName}`} author={schoolName} subject="Secondary Academic Report">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        <SchoolHeader config={config} brand={brand} schoolName={schoolName} baseFont={baseFont} primary={primary} gap={gap} address={address} phone={phone} email={email} />
        
        <View style={{ marginTop: gap, backgroundColor: primary, borderRadius: 8, padding: 16 }}>
          <View style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'flex-start' }}>
            <View>
              <Text style={{ color: onPrimary, fontWeight: 700, fontSize: baseFont * 0.65, letterSpacing: 2, textTransform: 'uppercase', marginBottom: 4 }}>SECONDARY SCHOOL</Text>
              <Text style={{ color: onPrimary, fontWeight: 700, fontSize: baseFont * 1.8, letterSpacing: -0.5 }}>ACADEMIC REPORT CARD</Text>
            </View>
            <View style={{ textAlign: 'right' }}>
              <Text style={{ color: onPrimary, fontSize: baseFont * 1.1, fontWeight: 700 }}>{card.term?.name || termName}</Text>
              <Text style={{ color: onPrimary, opacity: 0.85, fontSize: baseFont * 0.9, marginTop: 2 }}>{card.academicSession?.name || sessionName}</Text>
            </View>
          </View>
        </View>
        
        <StudentProfile config={config} card={card} baseFont={baseFont} secondary={secondary} photoDataUrl={photoDataUrl} gap={gap} localization={loc} />
        
        <View style={{ marginTop: gap, backgroundColor: '#F8FAFC', borderRadius: 8, padding: 12 }}>
          <Text style={{ fontSize: baseFont * 0.7, fontWeight: 700, color: primary, letterSpacing: 1.5, textTransform: 'uppercase', marginBottom: 8 }}>PERFORMANCE SUMMARY</Text>
          <View style={{ flexDirection: 'row', gap: 16, flexWrap: 'wrap' }}>
            <View style={{ flex: 1, minWidth: 100 }}>
              <Text style={{ fontSize: baseFont * 0.65, color: '#64748B', textTransform: 'uppercase', letterSpacing: 1, marginBottom: 2 }}>TOTAL SCORE</Text>
              <Text style={{ fontSize: baseFont * 1.8, fontWeight: 800, color: INK }}>{formatScore(card.totalScore)}</Text>
            </View>
            <View style={{ flex: 1, minWidth: 100 }}>
              <Text style={{ fontSize: baseFont * 0.65, color: '#64748B', textTransform: 'uppercase', letterSpacing: 1, marginBottom: 2 }}>AVERAGE</Text>
              <Text style={{ fontSize: baseFont * 1.8, fontWeight: 800, color: INK }}>{formatScore(card.averageScore)}</Text>
            </View>
            <View style={{ flex: 1, minWidth: 100 }}>
              <Text style={{ fontSize: baseFont * 0.65, color: '#64748B', textTransform: 'uppercase', letterSpacing: 1, marginBottom: 2 }}>POSITION</Text>
              <Text style={{ fontSize: baseFont * 1.8, fontWeight: 800, color: primary }}>{card.position != null ? ordinal(card.position) : '-'}</Text>
            </View>
            <View style={{ flex: 1, minWidth: 100 }}>
              <Text style={{ fontSize: baseFont * 0.65, color: '#64748B', textTransform: 'uppercase', letterSpacing: 1, marginBottom: 2 }}>GPA</Text>
              <Text style={{ fontSize: baseFont * 1.8, fontWeight: 800, color: accent }}>{card.gpa != null ? formatScore(card.gpa) : '-'}</Text>
            </View>
          </View>
        </View>
        
        {ordered.map((section) => {
          switch (section.key) {
            case 'SESSION_TERM':
              return null
            case 'STUDENT_PROFILE':
              return null
            case 'ACADEMIC_RESULTS':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <Section title={titleOf('ACADEMIC_RESULTS', 'Subject Results')} color={primary} style={{ marginTop: gap }}>
                    {subjects.length === 0 ? (
                      <Text style={{ color: '#6B7280' }}>No subject results have been recorded for this term.</Text>
                    ) : (
                      <View style={{ borderWidth: bordered ? 1 : 0.75, borderColor: secondary }}>
                        <View style={{ flexDirection: 'row', backgroundColor: primary }} fixed>
                          <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 2.2, color: onPrimary, fontWeight: 700 }}>Subject</Text>
                          {config.academicResults?.showAssessments !== false && columns.map((c) => (
                            <Text key={c.name} style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1, color: onPrimary, fontWeight: 700, textAlign: 'center', fontSize: baseFont * 0.88 }}>{c.name}</Text>
                          ))}
                          {config.academicResults?.showTotal !== false && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1, color: onPrimary, fontWeight: 700, textAlign: 'center' }}>Total</Text>}
                          {config.academicResults?.showGrade !== false && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 0.8, color: onPrimary, fontWeight: 700, textAlign: 'center' }}>Grade</Text>}
                          {config.academicResults?.showRemark && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1.1, color: onPrimary, fontWeight: 700, textAlign: 'center' }}>Remark</Text>}
                        </View>
                        {subjects.map((sub, i) => (
                          <SecondarySubjectRow subject={sub} columns={columns} config={config} baseFont={baseFont} primary={primary} secondary={secondary} onPrimary={onPrimary} striped={striped} bordered={bordered} i={i} />
                        ))}
                      </View>
                    )}
                  </Section>
                </View>
              )
            case 'ACADEMIC_SUMMARY':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <Section title={titleOf('ACADEMIC_SUMMARY', 'Summary')} color={primary} style={{ marginTop: gap }}>
                    <AcademicSummary config={config} card={card} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                  </Section>
                </View>
              )
            case 'GRADING_LEGEND':
              return <GradingLegend key={section.key} config={config} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
            case 'ATTENDANCE':
              return <AttendanceDisplay key={section.key} config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} title={titleOf('ATTENDANCE', 'Attendance')} />
            case 'TEACHER_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="TEACHER_REMARKS" label="Class Teacher's Comment" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('TEACHER_REMARKS', 'Teacher Remarks')} />
            case 'SIGNATURES':
              return <SignaturesBlock key={section.key} config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
            case 'CUSTOM_SECTIONS':
              return enabled('CUSTOM_SECTIONS') ? (
                <View key={section.key}>
                  {data.customSections.map((cs) => (
                    <View key={cs.id} style={{ marginTop: gap, backgroundColor: '#F8FAFC', borderRadius: 8, padding: 12, borderWidth: 1, borderColor: secondary }}>
                      <Text style={{ fontSize: 8, fontWeight: 700, letterSpacing: 1, color: primary, textTransform: 'uppercase', marginBottom: 8 }}>{cs.heading || cs.name}</Text>
                      {cs.fields.filter((f) => f.visible !== false).map((field) => {
                        const row = [...data.customValues, ...Object.entries(data.staticValues).map(([sid, vals]) => ({ sectionId: sid, values: vals }))].find((v) => v.sectionId === cs.id)
                        const value = row?.values?.[field.key]
                        return value != null ? (
                          <View key={field.key} style={{ marginTop: 4, flexDirection: 'row', gap: 8 }}>
                            <Text style={{ color: '#64748B', fontSize: baseFont * 0.9 }}>{field.label}</Text>
                            <Text style={{ fontWeight: 600, color: INK }}>{Array.isArray(value) ? value.map((v) => JSON.stringify(v)).join(' ') : String(value)}</Text>
                          </View>
                        ) : null
                      })}
                    </View>
                  ))}
                </View>
              ) : null
            default:
              return null
          }
        })}
        
        {watermarkEnabled && watermarkText ? (
          <View fixed style={{ position: 'absolute', top: watermarkTop, left: 0, right: 0, alignItems: config.watermark.placement === 'TOP_RIGHT' ? 'flex-end' : 'center', paddingHorizontal: 20 }}>
            <Text style={{ fontSize: 56, fontWeight: 700, color: primary, opacity: watermarkOpacity, transform: 'rotate(-30deg)', textAlign: 'center', letterSpacing: 1.5 }}>{watermarkText.toUpperCase()}</Text>
          </View>
        ) : null}
        
        <Footer config={config} schoolName={schoolName} studentName={studentName} secondary={secondary} baseFont={baseFont} />
      </Page>
    </Document>
  )
}