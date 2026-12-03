import { Document, Image, Page, StyleSheet, Text, View } from '@react-pdf/renderer'
import type { BrandConfig } from '@/features/settings/brand'
import { readableOn } from '@/features/settings/brand'
import { formatDate } from '@/lib/format'
import { buildColumns, formatScore, scoreFor } from '../model'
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

const INK = '#0B1F1C'
const WHITE = '#ffffff'

const spacing = (preset: string) => preset === 'COMPACT' ? 6 : preset === 'SPACIOUS' ? 16 : 10
const fontScale = (preset: string) => preset === 'SMALL' ? 0.85 : preset === 'LARGE' ? 1.15 : 1

const ClassicNigerianHeader = ({ config, brand, schoolName, primary, onPrimary, baseFont, gap, address, phone, email }: {
  config: ReportCardConfig
  brand: BrandConfig
  schoolName: string
  primary: string
  onPrimary: string
  baseFont: number
  gap: number
  address?: string
  phone?: string
  email?: string
}) => {
  const contact = [phone, email].filter(Boolean).join('  ·  ')

  return (
    <View style={{ alignItems: 'center', gap: 4, marginBottom: gap, paddingBottom: gap, borderBottomWidth: 2, borderBottomColor: primary }}>
      <Text style={{ fontSize: baseFont * 2.4, fontWeight: 700, color: primary, fontFamily: 'Times-Roman', letterSpacing: 0.5 }}>{schoolName}</Text>
      {brand.documents.reportCard.showSchoolMotto && config.schoolIdentity?.showMotto !== false && brand.school.motto ? (
        <Text style={{ fontSize: baseFont * 1.1, color: primary, fontStyle: 'italic', fontFamily: 'Times-Roman' }}>{brand.school.motto}</Text>
      ) : null}
      {config.schoolIdentity?.showAddress !== false && address ? <Text style={{ fontSize: baseFont * 0.9, color: primary, fontFamily: 'Times-Roman', marginTop: 2 }}>{address}</Text> : null}
      {config.schoolIdentity?.showContact !== false && contact ? <Text style={{ fontSize: baseFont * 0.9, color: primary, fontFamily: 'Times-Roman', marginTop: 2 }}>{contact}</Text> : null}
      <View style={{ width: '70%', height: 2, backgroundColor: primary, marginTop: gap / 2 }} />
      <Text style={{ fontSize: baseFont * 1.6, fontWeight: 700, color: primary, fontFamily: 'Times-Roman', marginTop: 4 }}>TERMINAL REPORT CARD</Text>
      <View style={{ width: '50%', height: 1, backgroundColor: primary, marginTop: 4 }} />
    </View>
  )
}

const ClassicNigerianStudentProfile = ({ config, card, baseFont, primary, gap, localization }: {
  config: ReportCardConfig
  card: RenderData['base']
  baseFont: number
  primary: string
  gap: number
  localization: BrandConfig['localization']
}) => {
  const student = card.studentProfile
  const studentName = card.studentName || [student?.firstName, student?.lastName].filter(Boolean).join(' ') || '-'
  const classNameText = [card.classSection?.className, card.classSection?.sectionName].filter(Boolean).join(' ') || '-'
  const term = card.term?.name ?? '-'
  const session = card.academicSession?.name ?? '-'

  return (
    <View style={{ marginTop: gap, gap: 6, borderWidth: 1, borderColor: primary, padding: 12 }}>
      <View style={{ flexDirection: 'row', gap: 16 }}>
        <View style={{ flex: 1 }}>
          <Text style={{ color: primary, fontSize: baseFont * 1, fontFamily: 'Times-Roman' }}>NAME: <Text style={{ fontWeight: 700, fontSize: baseFont * 1.2 }}>{studentName}</Text></Text>
          <Text style={{ color: primary, fontSize: baseFont * 1, fontFamily: 'Times-Roman', marginTop: 4 }}>CLASS: <Text style={{ fontWeight: 700, fontSize: baseFont * 1.2 }}>{classNameText}</Text></Text>
        </View>
        <View style={{ flex: 1, alignItems: 'flex-end' }}>
          <Text style={{ color: primary, fontSize: baseFont * 1, fontFamily: 'Times-Roman' }}>SESSION: <Text style={{ fontWeight: 700, fontSize: baseFont * 1.2 }}>{session}</Text></Text>
          <Text style={{ color: primary, fontSize: baseFont * 1, fontFamily: 'Times-Roman', marginTop: 4 }}>TERM: <Text style={{ fontWeight: 700, fontSize: baseFont * 1.2 }}>{term}</Text></Text>
        </View>
      </View>
    </View>
  )
}

function formatGradeRemark(grade?: string | null): string {
  return grade ? `Grade ${grade}` : '-'
}

export function ClassicNigerianRenderer({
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
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : '#1F3B2C'
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#6B5B3A'
  const accent = config.accentColor && config.accentColor !== '#0E7490' ? config.accentColor : '#8C6A2F'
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
      fontFamily: 'Times-Roman', fontSize: baseFont, color: INK,
    },
  })

  const enabled = (key: string) => config.sections.find((s) => s.key === key)?.enabled !== false
  const field = (key: string) => config.studentFields.includes(key)
  const summary = config.summaryFields
  const titleOf = (key: string, fallback: string) => {
    const section = config.sections.find((s) => s.key === key)
    return section?.title || fallback
  }

  const ordered = [...config.sections].filter((s) => s.enabled !== false && s.key !== 'FOOTER' && s.key !== 'WATERMARK')
    .sort((a, b) => a.order - b.order)

  return (
    <Document title={`Report card - ${studentName}`} author={schoolName} subject="Terminal report card">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        <ClassicNigerianHeader config={config} brand={brand} schoolName={schoolName} primary={primary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} address={address} phone={phone} email={email} />
        
        <ClassicNigerianStudentProfile config={config} card={card} baseFont={baseFont} primary={primary} gap={gap} localization={loc} />
        
        {ordered.map((section) => {
          switch (section.key) {
            case 'ACADEMIC_RESULTS':
              return <AcademicResultsTable key={section.key} config={config} card={card} baseFont={baseFont} primary={primary} secondary={secondary} onPrimary={onPrimary} striped={striped} bordered={bordered} gap={gap} title={titleOf('ACADEMIC_RESULTS', 'Subject Marks and Grades')} />
            case 'ACADEMIC_SUMMARY':
              return <AcademicSummary key={section.key} config={config} card={card} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} title={titleOf('ACADEMIC_SUMMARY', 'Academic Summary')} />
            case 'GRADING_LEGEND':
              return <GradingLegend key={section.key} config={config} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} title={titleOf('GRADING_LEGEND', 'Grading Scale')} />
            case 'ATTENDANCE':
              return <AttendanceDisplay key={section.key} config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} title={titleOf('ATTENDANCE', 'Attendance')} />
            case 'AFFECTIVE_ASSESSMENT':
              return <AssessmentSection key={section.key} data={data} kind="AFFECTIVE" sectionKey="AFFECTIVE_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'PSYCHOMOTOR_ASSESSMENT':
              return <AssessmentSection key={section.key} data={data} kind="PSYCHOMOTOR" sectionKey="PSYCHOMOTOR_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'TEACHER_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="TEACHER_REMARKS" label="Class Teacher Remark" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('TEACHER_REMARKS', 'Teacher Remarks')} />
            case 'PRINCIPAL_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="PRINCIPAL_REMARKS" label="Head Teacher Remark" text={card.principalRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('PRINCIPAL_REMARKS', 'Principal Remarks')} />
            case 'SIGNATURES':
              return <SignaturesBlock key={section.key} config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
            case 'STAMP':
              return <StampDisplay key={section.key} config={config} data={data} signatoryImages={signatoryImages} />
            case 'NEXT_TERM':
              return config.nextTerm?.enabled && config.nextTerm.text
                ? <View key={section.key} style={{ marginTop: gap, borderWidth: 1, borderColor: secondary, borderRadius: 2, padding: 12, backgroundColor: '#FDFBF7' }}>
                    <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 6, fontFamily: 'Times-Roman' }}>RESUMPTION / NEXT TERM</Text>
                    <Text style={{ lineHeight: 1.5, color: INK, fontFamily: 'Times-Roman' }}>{config.nextTerm.text}</Text>
                  </View>
                : null
            case 'CUSTOM_SECTIONS':
              return enabled('CUSTOM_SECTIONS') ? (
                <View key={section.key}>
                  {data.customSections.map((cs) => (
                    <Section key={cs.id} title={cs.heading || cs.name} color={primary} style={{ marginTop: gap }}>
                      <View style={{ borderWidth: 1, borderColor: secondary, borderRadius: 2, padding: 12 }}>
                          {cs.fields.filter((f) => f.visible !== false).map((field) => {
                            const row = [...data.customValues, ...Object.entries(data.staticValues).map(([sid, vals]) => ({ sectionId: sid, values: vals }))].find((v) => v.sectionId === cs.id)
                            const value = row?.values?.[field.key]
                            return value != null ? (
                              <View key={field.key} style={{ marginTop: 4, flexDirection: 'row', gap: 8 }}>
                                <Text style={{ color: '#6b7280', fontSize: baseFont * 0.9, fontFamily: 'Times-Roman' }}>{field.label}</Text>
                                <Text style={{ fontWeight: 600, color: INK, fontFamily: 'Times-Roman' }}>{Array.isArray(value) ? value.map((v) => JSON.stringify(v)).join(' ') : String(value)}</Text>
                              </View>
                            ) : null
                          })}
                      </View>
                    </Section>
                  ))}
                </View>
              ) : null
            default:
              return null
          }
        })}
        
        {watermarkEnabled && watermarkText ? (
          <View fixed style={{ position: 'absolute', top: watermarkTop, left: 0, right: 0, alignItems: config.watermark.placement === 'TOP_RIGHT' ? 'flex-end' : 'center', paddingHorizontal: 20 }}>
            <Text style={{ fontSize: 56, fontWeight: 700, color: primary, opacity: watermarkOpacity, transform: 'rotate(-30deg)', textAlign: 'center', letterSpacing: 1.5, fontFamily: 'Times-Roman' }}>{watermarkText.toUpperCase()}</Text>
          </View>
        ) : null}
        
        <Footer config={config} schoolName={schoolName} studentName={studentName} secondary={secondary} baseFont={baseFont} />
      </Page>
    </Document>
  )
}