import { Document, Image, Page, StyleSheet, Text, View } from '@react-pdf/renderer'
import type { BrandConfig } from '@/features/settings/brand'
import { readableOn } from '@/features/settings/brand'
import { formatDate } from '@/lib/format'
import { buildColumns, flattenMetrics, formatScore, ordinal, scoreFor, teacherNameOf } from '../model'
import type { RenderData, ReportCardConfig, CustomSection, CustomValue } from '@/lib/api/report-card-designer'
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

const INK = '#0B1F1C'
const WHITE = '#ffffff'
const SECTION_TITLES: Record<string, string> = {
  SCHOOL_HEADER: 'School', SESSION_TERM: 'Academic period', STUDENT_PROFILE: 'Student information',
  ACADEMIC_RESULTS: 'Academic performance', ACADEMIC_SUMMARY: 'Academic summary', GRADING_LEGEND: 'Grading scale',
  ATTENDANCE: 'Attendance', AFFECTIVE_ASSESSMENT: 'Affective assessment', PSYCHOMOTOR_ASSESSMENT: 'Psychomotor assessment',
  TEACHER_REMARKS: 'Teacher remarks', PRINCIPAL_REMARKS: 'Principal remarks', SIGNATURES: 'Signatures',
  STAMP: 'School stamp', WATERMARK: 'Watermark', NEXT_TERM: 'Next term information', FOOTER: 'Footer',
  CUSTOM_SECTIONS: 'Additional information',
}

const spacing = (preset: string) => preset === 'COMPACT' ? 6 : preset === 'SPACIOUS' ? 16 : 10
const fontScale = (preset: string) => preset === 'SMALL' ? 0.85 : preset === 'LARGE' ? 1.15 : 1

const SessionTerm = ({ config, card, primary, onPrimary, baseFont, gap, loc }: {
  config: ReportCardConfig
  card: RenderData['base']
  primary: string
  onPrimary: string
  baseFont: number
  gap: number
  loc: BrandConfig['localization']
}) => (
  <View style={{ marginTop: gap, backgroundColor: primary, borderRadius: 3, paddingTop: 5, paddingBottom: 5, flexDirection: 'row', justifyContent: 'center', gap: 8 }}>
    <Text style={{ color: onPrimary, fontWeight: 700, fontSize: baseFont * 1.15, letterSpacing: 1 }}>TERMINAL REPORT CARD</Text>
    {(card.term?.name || card.academicSession?.name) && <Text style={{ color: onPrimary, fontSize: baseFont }}>{[card.term?.name, card.academicSession?.name].filter(Boolean).join('  ·  ')}</Text>}
  </View>
)

const CustomSections = ({ config, data, primary, baseFont, gap }: {
  config: ReportCardConfig
  data: RenderData
  primary: string
  baseFont: number
  gap: number
}) => {
  const enabled = (k: string) => config.sections.find((s) => s.key === k)?.enabled !== false
  if (!enabled('CUSTOM_SECTIONS')) return null

  const values = [...data.customValues, ...Object.entries(data.staticValues).map(([sectionId, vals]) => ({ sectionId, values: vals } as CustomValue))]
  return (
    <View>
      {data.customSections.map((section) => (
        <View key={section.id} style={{ marginTop: gap }}>
          <Text style={{ fontSize: 8, fontWeight: 700, letterSpacing: 1, color: primary, textTransform: 'uppercase', marginBottom: 4 }}>{section.heading || section.name}</Text>
          {renderCustomFields(section, values, primary)}
        </View>
      ))}
    </View>
  )
}

function renderCustomFields(section: CustomSection, values: { sectionId: string; values: Record<string, unknown> }[], color: string) {
  const row = values.find((v) => v.sectionId === section.id)
  const rows = section.fields.filter((f) => f.visible !== false).map((field) => {
    const value = row?.values?.[field.key]
    return { label: field.label, value: value == null ? '-' : Array.isArray(value) ? value.map((v) => JSON.stringify(v)).join(' ') : String(value) }
  })
  return rows.length ? (
    <View style={{ borderWidth: 0.75, borderColor: '#d9dde4', borderRadius: 3 }}>
      {rows.map((r, i) => (
        <View key={r.label} style={{ flexDirection: 'row', backgroundColor: i % 2 ? '#F4FAF9' : '#fff', paddingTop: 3.5, paddingBottom: 3.5, paddingHorizontal: 6 }}>
          <Text style={{ flex: 1.4, color: '#0B1F1C' }}>{r.label}</Text>
          <Text style={{ flex: 1, fontWeight: 600, color, textAlign: 'right' }}>{r.value}</Text>
        </View>
      ))}
    </View>
  ) : null
}

const NextTerm = ({ config, primary, baseFont, gap }: {
  config: ReportCardConfig
  primary: string
  baseFont: number
  gap: number
}) => {
  if (!config.nextTerm?.enabled || !config.nextTerm.text) return null
  return (
    <View style={{ marginTop: gap }}>
      <Text style={{ fontSize: 8, fontWeight: 700, letterSpacing: 1, color: primary, textTransform: 'uppercase', marginBottom: 4 }}>Next term information</Text>
      <Text>{config.nextTerm.text}</Text>
    </View>
  )
}

export function LegacyRenderer({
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
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : brand.theme.primaryColor
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : brand.theme.secondaryColor
  const accent = config.accentColor && config.accentColor !== '#0E7490' ? config.accentColor : brand.theme.accentColor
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
  const snapshot = card.signatorySnapshot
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
    return section?.title || SECTION_TITLES[key] || fallback
  }

  const ordered = [...config.sections].filter((s) => s.enabled !== false && s.key !== 'FOOTER' && s.key !== 'WATERMARK')
    .sort((a, b) => a.order - b.order)

  return (
    <Document title={`Report card - ${studentName}`} author={schoolName} subject="Terminal report card">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        <SchoolHeader config={config} brand={brand} schoolName={schoolName} baseFont={baseFont} primary={primary} gap={gap} address={address} phone={phone} email={email} />
        
        {enabled('SESSION_TERM') && <SessionTerm config={config} card={card} primary={primary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} loc={loc} />}
        
        {enabled('STUDENT_PROFILE') && <StudentProfile config={config} card={card} baseFont={baseFont} secondary={secondary} photoDataUrl={photoDataUrl} gap={gap} localization={loc} />}
        
        {ordered.map((section) => {
          switch (section.key) {
            case 'ACADEMIC_RESULTS':
              return <AcademicResultsTable key={section.key} config={config} card={card} baseFont={baseFont} primary={primary} secondary={secondary} onPrimary={onPrimary} striped={striped} bordered={bordered} gap={gap} title={titleOf('ACADEMIC_RESULTS', 'Academic performance')} />
            case 'ACADEMIC_SUMMARY':
              return <AcademicSummary key={section.key} config={config} card={card} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} title={titleOf('ACADEMIC_SUMMARY', 'Academic summary')} />
            case 'GRADING_LEGEND':
              return <GradingLegend key={section.key} config={config} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} title={titleOf('GRADING_LEGEND', 'Grading scale')} />
            case 'ATTENDANCE':
              return <AttendanceDisplay key={section.key} config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} title={titleOf('ATTENDANCE', 'Attendance')} />
            case 'AFFECTIVE_ASSESSMENT':
              return <AssessmentSection key={section.key} data={data} kind="AFFECTIVE" sectionKey="AFFECTIVE_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'PSYCHOMOTOR_ASSESSMENT':
              return <AssessmentSection key={section.key} data={data} kind="PSYCHOMOTOR" sectionKey="PSYCHOMOTOR_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'TEACHER_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="TEACHER_REMARKS" label="Class teacher remark" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('TEACHER_REMARKS', 'Teacher remarks')} />
            case 'PRINCIPAL_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="PRINCIPAL_REMARKS" label="Principal remark" text={card.principalRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('PRINCIPAL_REMARKS', 'Principal remarks')} />
            case 'SIGNATURES':
              return <SignaturesBlock key={section.key} config={config} card={card} brand={brand} snapshot={snapshot ?? {}} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
            case 'STAMP':
              return <StampDisplay key={section.key} config={config} data={data} signatoryImages={signatoryImages} />
            case 'NEXT_TERM':
              return <NextTerm key={section.key} config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'CUSTOM_SECTIONS':
              return <CustomSections key={section.key} config={config} data={data} primary={primary} baseFont={baseFont} gap={gap} />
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