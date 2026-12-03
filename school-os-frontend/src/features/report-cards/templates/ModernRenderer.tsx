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

const INK = '#1E293B'
const WHITE = '#ffffff'

const spacing = (preset: string) => preset === 'COMPACT' ? 6 : preset === 'SPACIOUS' ? 14 : 10
const fontScale = (preset: string) => preset === 'SMALL' ? 0.85 : preset === 'LARGE' ? 1.15 : 1

function formatGradeRemark(grade?: string | null): string {
  return grade ? `Grade ${grade}` : '-'
}

const ModernStatCard = ({ label, value, primary, accent, baseFont }: {
  label: string
  value: string | number
  primary: string
  accent: string
  baseFont: number
}) => (
  <View style={{ flex: 1, backgroundColor: WHITE, borderRadius: 12, padding: 16, alignItems: 'center', borderWidth: 1, borderColor: '#E2E8F0' }}>
    <Text style={{ fontSize: baseFont * 0.7, fontWeight: 600, color: '#64748B', letterSpacing: 0.8, textTransform: 'uppercase', marginBottom: 6 }}>{label}</Text>
    <Text style={{ fontSize: baseFont * 2.2, fontWeight: 800, color: primary }}>{String(value)}</Text>
    <View style={{ width: 40, height: 3, backgroundColor: accent, borderRadius: 2, marginTop: 8 }} />
  </View>
)

const ModernSectionTitle = ({ title, primary, accent, baseFont, gap }: {
  title: string
  primary: string
  accent: string
  baseFont: number
  gap: number
}) => (
  <View style={{ marginTop: gap, marginBottom: gap * 0.5, flexDirection: 'row', alignItems: 'center', gap: 10 }}>
    <View style={{ width: 4, height: 20, backgroundColor: accent, borderRadius: 2 }} />
    <Text style={{ fontSize: baseFont * 1.1, fontWeight: 700, color: INK, letterSpacing: 0.5 }}>{title.toUpperCase()}</Text>
    <View style={{ flex: 1, height: 1, backgroundColor: primary + '20' }} />
  </View>
)

export function ModernRenderer({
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
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : '#2563EB'
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#64748B'
  const accent = config.accentColor && config.accentColor !== '#0E7490' ? config.accentColor : '#10B981'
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

  const ordered = [...config.sections].filter((s) => s.enabled !== false && s.key !== 'FOOTER' && s.key !== 'WATERMARK' && s.key !== 'STAMP' && s.key !== 'PRINCIPAL_REMARKS' && s.key !== 'AFFECTIVE_ASSESSMENT' && s.key !== 'PSYCHOMOTOR_ASSESSMENT')
    .sort((a, b) => a.order - b.order)

  return (
    <Document title={`Modern Report - ${studentName}`} author={schoolName} subject="Academic Report">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        <SchoolHeader config={config} brand={brand} schoolName={schoolName} baseFont={baseFont} primary={primary} gap={gap} address={address} phone={phone} email={email} />
        
        <View style={{ marginTop: gap, backgroundColor: WHITE, borderRadius: 16, padding: 20, borderWidth: 1, borderColor: '#E2E8F0' }}>
          <View style={{ flexDirection: 'row', alignItems: 'flex-start', justifyContent: 'space-between', marginBottom: 16 }}>
            <View>
              <Text style={{ fontSize: baseFont * 0.65, fontWeight: 700, color: '#64748B', letterSpacing: 1.5, textTransform: 'uppercase', marginBottom: 4 }}>STUDENT REPORT</Text>
              <Text style={{ fontSize: baseFont * 2.2, fontWeight: 800, color: INK, letterSpacing: -0.5 }}>{studentName}</Text>
              <Text style={{ fontSize: baseFont * 1, color: '#64748B', marginTop: 4 }}>{classNameText}  •  {card.admissionNumber || student?.admissionNumber || '-'}</Text>
            </View>
            {photoDataUrl && <Image style={{ width: 60, height: 60, borderRadius: 30, borderWidth: 2, borderColor: primary }} src={photoDataUrl} />}
          </View>
          
          <View style={{ height: 1, backgroundColor: '#E2E8F0', marginBottom: 16 }} />
          
          <View style={{ flexDirection: 'row', gap: 12 }}>
            <ModernStatCard label="Total" value={formatScore(card.totalScore)} primary={primary} accent={accent} baseFont={baseFont} />
            <ModernStatCard label="Average" value={formatScore(card.averageScore)} primary={primary} accent={accent} baseFont={baseFont} />
            <ModernStatCard label="Position" value={card.position != null ? ordinal(card.position) : '-'} primary={primary} accent={accent} baseFont={baseFont} />
            <ModernStatCard label="Subjects" value={subjects.length} primary={primary} accent={accent} baseFont={baseFont} />
          </View>
        </View>
        
        {ordered.map((section, idx) => {
          switch (section.key) {
            case 'SESSION_TERM':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <ModernSectionTitle title={titleOf('SESSION_TERM', 'Report Period')} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                  <View style={{ flexDirection: 'row', gap: 16, backgroundColor: WHITE, borderRadius: 12, padding: 16, borderWidth: 1, borderColor: '#E2E8F0' }}>
                    <View style={{ flex: 1, padding: 12, backgroundColor: primary + '10', borderRadius: 8 }}>
                      <Text style={{ fontSize: baseFont * 0.7, fontWeight: 700, color: primary, letterSpacing: 0.8, textTransform: 'uppercase', marginBottom: 4 }}>ACADEMIC SESSION</Text>
                      <Text style={{ fontSize: baseFont * 1.3, fontWeight: 700, color: INK }}>{card.academicSession?.name || sessionName}</Text>
                    </View>
                    <View style={{ flex: 1, padding: 12, backgroundColor: accent + '10', borderRadius: 8 }}>
                      <Text style={{ fontSize: baseFont * 0.7, fontWeight: 700, color: accent, letterSpacing: 0.8, textTransform: 'uppercase', marginBottom: 4 }}>TERM</Text>
                      <Text style={{ fontSize: baseFont * 1.3, fontWeight: 700, color: INK }}>{card.term?.name || termName}</Text>
                    </View>
                  </View>
                </View>
              )
            case 'STUDENT_PROFILE':
              return null
            case 'ACADEMIC_RESULTS':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <ModernSectionTitle title={titleOf('ACADEMIC_RESULTS', 'Academic Record')} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                  <AcademicResultsTable config={config} card={card} baseFont={baseFont} primary={primary} secondary={secondary} onPrimary={onPrimary} striped={striped} bordered={bordered} gap={gap} />
                </View>
              )
            case 'ACADEMIC_SUMMARY':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <ModernSectionTitle title={titleOf('ACADEMIC_SUMMARY', 'Summary')} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                  <AcademicSummary config={config} card={card} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                </View>
              )
            case 'GRADING_LEGEND':
              return <GradingLegend key={section.key} config={config} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
            case 'ATTENDANCE':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <ModernSectionTitle title={titleOf('ATTENDANCE', 'Attendance')} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                  <AttendanceDisplay config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} />
                </View>
              )
            case 'TEACHER_REMARKS':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <ModernSectionTitle title="Teacher's Comment" primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                  <RemarksBlock config={config} card={card} sectionKey="TEACHER_REMARKS" label="Teacher's Comment" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} />
                </View>
              )
            case 'SIGNATURES':
              return <SignaturesBlock key={section.key} config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
            case 'CUSTOM_SECTIONS':
              return enabled('CUSTOM_SECTIONS') ? (
                <View key={section.key} style={{ marginTop: gap }}>
                  <ModernSectionTitle title={titleOf('CUSTOM_SECTIONS', 'Additional Information')} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                  {data.customSections.map((cs) => (
                    <View key={cs.id} style={{ marginTop: 10, backgroundColor: WHITE, borderRadius: 12, padding: 16, borderWidth: 1, borderColor: '#E2E8F0' }}>
                      <Text style={{ fontSize: baseFont * 0.9, fontWeight: 700, color: primary }}>{cs.heading || cs.name}</Text>
                      {cs.fields.filter((f) => f.visible !== false).map((field) => {
                        const row = [...data.customValues, ...Object.entries(data.staticValues).map(([sid, vals]) => ({ sectionId: sid, values: vals }))].find((v) => v.sectionId === cs.id)
                        const value = row?.values?.[field.key]
                        return value != null ? (
                          <View key={field.key} style={{ marginTop: 8, flexDirection: 'row', gap: 8, alignItems: 'flex-start' }}>
                            <Text style={{ color: '#64748B', fontSize: baseFont * 0.9, minWidth: 100 }}>{field.label}</Text>
                            <Text style={{ fontWeight: 600, color: INK, flex: 1 }}>{Array.isArray(value) ? value.map((v) => JSON.stringify(v)).join(' ') : String(value)}</Text>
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