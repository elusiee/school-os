import { Document, Image, Page, StyleSheet, Text, View } from '@react-pdf/renderer'
import type { BrandConfig } from '@/features/settings/brand'
import { readableOn } from '@/features/settings/brand'
import { formatDate } from '@/lib/format'
import { buildColumns, formatScore, scoreFor, ordinal } from '../model'
import type { RenderData, ReportCardConfig } from '@/lib/api/report-card-designer'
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

const INK = '#111827'
const WHITE = '#ffffff'

const spacing = (preset: string) => preset === 'COMPACT' ? 4 : preset === 'SPACIOUS' ? 12 : 8
const fontScale = (preset: string) => preset === 'SMALL' ? 0.8 : preset === 'LARGE' ? 1.1 : 1

function formatGradeRemark(grade?: string | null): string {
  return grade ? `Grade ${grade}` : '-'
}

const MinimalSectionTitle = ({ number, title, primary, baseFont }: {
  number: string
  title: string
  primary: string
  baseFont: number
}) => (
  <View style={{ marginBottom: 8 }}>
    <Text style={{ fontSize: baseFont * 0.7, fontWeight: 700, color: primary, letterSpacing: 2, textTransform: 'uppercase' }}>{number}  {title.toUpperCase()}</Text>
    <View style={{ width: 40, height: 1, backgroundColor: primary, marginTop: 4 }} />
  </View>
)

export function MinimalExecutiveRenderer({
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
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : '#111827'
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#6B7280'
  const accent = config.accentColor && config.accentColor !== '#0E7490' ? config.accentColor : '#374151'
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
    <Document title={`Report - ${studentName}`} author={schoolName} subject="Academic Report">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        {/* Left accent bar */}
        <View fixed style={{ position: 'absolute', top: 0, left: 0, bottom: 0, width: 4, backgroundColor: primary }} />
        
        <View style={{ marginBottom: gap * 2 }}>
          <Text style={{ fontSize: baseFont * 0.7, color: '#6B7280', fontWeight: 700, letterSpacing: 2, textTransform: 'uppercase', marginBottom: 4 }}>SCHOOL OS  /  ACADEMIC SERVICES</Text>
          <Text style={{ fontSize: baseFont * 0.75, color: '#6B7280', fontWeight: 700, letterSpacing: 1.5, textTransform: 'uppercase', marginBottom: 6 }}>STUDENT</Text>
          <Text style={{ fontSize: baseFont * 3.5, fontWeight: 700, color: INK, letterSpacing: -0.5 }}>{studentName}</Text>
          <Text style={{ fontSize: baseFont * 1, color: '#6B7280', marginTop: 4 }}>{classNameText}  /  {card.admissionNumber || student?.admissionNumber || '-'}</Text>
        </View>
        
        <View style={{ height: 2, backgroundColor: INK, marginTop: gap, marginBottom: gap }} />
        
        {ordered.map((section, idx) => {
          const sectionNumber = String(idx + 1).padStart(2, '0')
          switch (section.key) {
            case 'SESSION_TERM':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <MinimalSectionTitle number={sectionNumber} title={titleOf('SESSION_TERM', 'Report Period')} primary={primary} baseFont={baseFont} />
                  <View style={{ flexDirection: 'row', gap: 16, marginTop: 8 }}>
                    <Text style={{ fontSize: baseFont * 1.5, fontWeight: 700, color: INK }}>{card.academicSession?.name || sessionName}</Text>
                    <Text style={{ fontSize: baseFont * 1.5, fontWeight: 700, color: INK }}>{card.term?.name || termName}</Text>
                  </View>
                </View>
              )
            case 'STUDENT_PROFILE':
              return null
            case 'ACADEMIC_RESULTS':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <MinimalSectionTitle number={sectionNumber} title={titleOf('ACADEMIC_RESULTS', 'Academic Record')} primary={primary} baseFont={baseFont} />
                  <AcademicResultsTable config={config} card={card} baseFont={baseFont} primary={primary} secondary={secondary} onPrimary={onPrimary} striped={striped} bordered={bordered} gap={gap} />
                </View>
              )
            case 'ACADEMIC_SUMMARY':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <MinimalSectionTitle number={sectionNumber} title={titleOf('ACADEMIC_SUMMARY', 'Summary')} primary={primary} baseFont={baseFont} />
                  <AcademicSummary config={config} card={card} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                </View>
              )
            case 'GRADING_LEGEND':
              return <GradingLegend key={section.key} config={config} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
            case 'ATTENDANCE':
              return <AttendanceDisplay key={section.key} config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} />
            case 'TEACHER_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="TEACHER_REMARKS" label="Teacher's Comment" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} />
            case 'SIGNATURES':
              return <SignaturesBlock key={section.key} config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
            case 'CUSTOM_SECTIONS':
              return enabled('CUSTOM_SECTIONS') ? (
                <View key={section.key} style={{ marginTop: gap }}>
                  <MinimalSectionTitle number={sectionNumber} title={titleOf('CUSTOM_SECTIONS', 'Additional Information')} primary={primary} baseFont={baseFont} />
                  {data.customSections.map((cs) => (
                    <View key={cs.id} style={{ marginTop: 10, padding: 12, borderWidth: 0.5, borderColor: secondary }}>
                      <Text style={{ fontSize: baseFont * 0.9, fontWeight: 700, color: primary }}>{cs.heading || cs.name}</Text>
                      {cs.fields.filter((f) => f.visible !== false).map((field) => {
                        const row = [...data.customValues, ...Object.entries(data.staticValues).map(([sid, vals]) => ({ sectionId: sid, values: vals }))].find((v) => v.sectionId === cs.id)
                        const value = row?.values?.[field.key]
                        return value != null ? (
                          <View key={field.key} style={{ marginTop: 4, flexDirection: 'row', gap: 8 }}>
                            <Text style={{ color: '#6B7280', fontSize: baseFont * 0.85 }}>{field.label}</Text>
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