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

const EditorialMasthead = ({ config, brand, schoolName, primary, onPrimary, baseFont, gap }: {
  config: ReportCardConfig
  brand: BrandConfig
  schoolName: string
  primary: string
  onPrimary: string
  baseFont: number
  gap: number
}) => {
  const logoNode = brand.documents.reportCard.showLogo && config.schoolIdentity?.showLogo !== false && config.logoPlacement !== 'NONE' && brand.assets.logo
    ? <Image src={brand.assets.logo} style={{ width: 64, height: 64, objectFit: 'contain' }} />
    : null

  return (
    <View style={{ marginBottom: gap * 1.5 }}>
      {/* Dark masthead banner */}
      <View style={{ backgroundColor: primary, borderRadius: 4, padding: 20, flexDirection: 'row', alignItems: 'center', gap: 16 }}>
        {logoNode}
        <View style={{ flex: 1 }}>
          <Text style={{ fontSize: baseFont * 2.5, fontWeight: 700, color: onPrimary, letterSpacing: 0.5 }}>{schoolName}</Text>
          {brand.documents.reportCard.showSchoolMotto && config.schoolIdentity?.showMotto !== false && brand.school.motto ? (
            <Text style={{ fontSize: baseFont * 1.1, color: onPrimary, opacity: 0.9, marginTop: 4, fontStyle: 'italic' }}>{brand.school.motto}</Text>
          ) : null}
        </View>
        <View style={{ borderLeftWidth: 1, borderLeftColor: onPrimary, opacity: 0.3, height: 60, marginLeft: 8 }} />
        <View style={{ alignItems: 'flex-end' }}>
          <Text style={{ fontSize: baseFont * 0.8, color: onPrimary, opacity: 0.7, textTransform: 'uppercase', letterSpacing: 1.5 }}>Academic Report</Text>
          <Text style={{ fontSize: baseFont * 0.7, color: onPrimary, opacity: 0.6, marginTop: 2 }}>TERMINAL REPORT CARD</Text>
        </View>
      </View>
      {/* Accent line */}
      <View style={{ height: 3, backgroundColor: '#14B8A6', borderRadius: 2, marginTop: 8, width: '40%' }} />
    </View>
  )
}

const EditorialStudentProfile = ({ config, card, baseFont, secondary, photoDataUrl, gap, localization }: {
  config: ReportCardConfig
  card: RenderData['base']
  baseFont: number
  secondary: string
  photoDataUrl?: string
  gap: number
  localization: BrandConfig['localization']
}) => {
  const student = card.studentProfile
  const studentName = card.studentName || [student?.firstName, student?.lastName].filter(Boolean).join(' ') || '-'
  const classNameText = [card.classSection?.className, card.classSection?.sectionName].filter(Boolean).join(' ') || '-'
  const term = card.term?.name ?? '-'
  const session = card.academicSession?.name ?? '-'

  return (
    <View style={{ marginTop: gap, backgroundColor: '#F8FAFC', borderRadius: 6, padding: 16, flexDirection: 'row', gap: 20 }}>
      <View style={{ flex: 1, gap: 4 }}>
        <Text style={{ fontSize: baseFont * 1.8, fontWeight: 700, color: INK }}>{studentName}</Text>
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 16, marginTop: 4 }}>
          {config.studentFields.includes('ADMISSION_NUMBER') && <Text style={{ color: '#64748B' }}>Admission: <Text style={{ color: INK, fontWeight: 600 }}>{card.admissionNumber || student?.admissionNumber || '-'}</Text></Text>}
          {config.studentFields.includes('CLASS') && <Text style={{ color: '#64748B' }}>Class: <Text style={{ color: INK, fontWeight: 600 }}>{classNameText}</Text></Text>}
          {config.studentFields.includes('SECTION') && <Text style={{ color: '#64748B' }}>Section: <Text style={{ color: INK, fontWeight: 600 }}>{card.classSection?.sectionName || '-'}</Text></Text>}
          {config.studentFields.includes('GENDER') && <Text style={{ color: '#64748B' }}>Gender: <Text style={{ color: INK, fontWeight: 600 }}>{student?.gender ? student.gender.charAt(0) + student.gender.slice(1).toLowerCase() : '-'}</Text></Text>}
          {config.studentFields.includes('DATE_OF_BIRTH') && <Text style={{ color: '#64748B' }}>DOB: <Text style={{ color: INK, fontWeight: 600 }}>{formatDate(student?.dateOfBirth, localization)}</Text></Text>}
          {config.studentFields.includes('AGE') && student?.dateOfBirth && <Text style={{ color: '#64748B' }}>Age: <Text style={{ color: INK, fontWeight: 600 }}>{calculateAge(student.dateOfBirth)}</Text></Text>}
          {config.studentFields.includes('SESSION') && <Text style={{ color: '#64748B' }}>Session: <Text style={{ color: INK, fontWeight: 600 }}>{session}</Text></Text>}
          {config.studentFields.includes('TERM') && <Text style={{ color: '#64748B' }}>Term: <Text style={{ color: INK, fontWeight: 600 }}>{term}</Text></Text>}
        </View>
      </View>
      {photoDataUrl ? <Image src={photoDataUrl} style={{ width: 72, height: 88, objectFit: 'cover', borderRadius: 4, borderWidth: 1, borderColor: secondary }} /> : null}
    </View>
  )
}

function calculateAge(dateOfBirth: string): string {
  const birth = new Date(dateOfBirth)
  const today = new Date()
  let age = today.getFullYear() - birth.getFullYear()
  const monthDiff = today.getMonth() - birth.getMonth()
  if (monthDiff < 0 || (monthDiff === 0 && today.getDate() < birth.getDate())) age--
  return `${age} years`
}

const EditorialAcademicSummary = ({ config, card, data, primary, accent, baseFont, gap }: {
  config: ReportCardConfig
  card: RenderData['base']
  data: RenderData
  primary: string
  accent: string
  baseFont: number
  gap: number
}) => {
  const summary = config.summaryFields
  const subjects = card.subjects ?? []

  const rows: { label: string; value: string }[] = []
  if (summary.includes('TOTAL')) rows.push({ label: 'TOTAL SCORE', value: formatScore(card.totalScore) })
  if (summary.includes('AVERAGE')) rows.push({ label: 'AVERAGE', value: formatScore(card.averageScore) })
  if (summary.includes('PERCENTAGE') && card.averageScore != null) rows.push({ label: 'PERCENTAGE', value: `${formatScore(card.averageScore, 1)}%` })
  if (summary.includes('POSITION')) rows.push({ label: 'POSITION', value: card.position != null ? `${card.position}${['th','st','nd','rd'][card.position % 10] || 'th'}` : '-' })
  if (summary.includes('CLASS_SIZE') && data.classSize != null) rows.push({ label: 'CLASS SIZE', value: String(data.classSize) })
  if (summary.includes('SUBJECT_COUNT')) rows.push({ label: 'SUBJECTS', value: String(subjects.length) })
  if (summary.includes('GPA') && card.gpa != null) rows.push({ label: 'GPA', value: formatScore(card.gpa) })

  if (!rows.length) return null

  return (
    <View style={{ marginTop: gap, backgroundColor: primary, borderRadius: 6, padding: 16 }}>
      <Text style={{ fontSize: baseFont * 1.1, fontWeight: 700, color: '#14B8A6', letterSpacing: 1, textTransform: 'uppercase', marginBottom: 12 }}>ACADEMIC SUMMARY</Text>
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 16 }}>
        {rows.map((r, i) => (
          <View key={r.label} style={{ flex: 1, minWidth: 100, backgroundColor: 'rgba(255,255,255,0.08)', borderRadius: 4, padding: 10, alignItems: 'center' }}>
            <Text style={{ fontSize: baseFont * 0.7, color: '#14B8A6', fontWeight: 600, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 4 }}>{r.label}</Text>
            <Text style={{ fontSize: baseFont * 1.6, fontWeight: 700, color: WHITE }}>{r.value}</Text>
          </View>
        ))}
      </View>
    </View>
  )
}

const EditorialRemarks = ({ config, card, sectionKey, label, text, secondary, baseFont, gap, title, primary }: {
  config: ReportCardConfig
  card: RenderData['base']
  sectionKey: 'TEACHER_REMARKS' | 'PRINCIPAL_REMARKS'
  label: string
  text?: string | null
  secondary: string
  baseFont: number
  gap: number
  title?: string
  primary: string
}) => {
  const enabled = (k: string) => config.sections.find((s) => s.key === k)?.enabled !== false

  if (!enabled(sectionKey)) return null
  if (sectionKey === 'TEACHER_REMARKS' && !config.teacherRemarks?.enabled) return null
  if (sectionKey === 'PRINCIPAL_REMARKS' && !config.principalRemarks?.enabled) return null

  const sectionTitle = title || (config.sections.find((s) => s.key === sectionKey)?.title) || label

  return (
    <View style={{ marginTop: gap, backgroundColor: '#F8FAFC', borderRadius: 6, padding: 14, borderLeftWidth: 3, borderLeftColor: primary }}>
      <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 6 }}>{sectionTitle}</Text>
      <Text style={{ lineHeight: 1.5, color: INK }}>{text || 'No remark recorded.'}</Text>
    </View>
  )
}

export function EditorialAcademicRenderer({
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
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : '#102A43'
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#475569'
  const accent = config.accentColor && config.accentColor !== '#0E7490' ? config.accentColor : '#14B8A6'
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

  const ordered = [...config.sections].filter((s) => s.enabled !== false && s.key !== 'FOOTER' && s.key !== 'WATERMARK')
    .sort((a, b) => a.order - b.order)

  return (
    <Document title={`Report card - ${studentName}`} author={schoolName} subject="Terminal report card">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        <EditorialMasthead config={config} brand={brand} schoolName={schoolName} primary={primary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} />
        
        {enabled('STUDENT_PROFILE') && <EditorialStudentProfile config={config} card={card} baseFont={baseFont} secondary={secondary} photoDataUrl={photoDataUrl} gap={gap} localization={loc} />}
        
        {ordered.map((section) => {
          switch (section.key) {
            case 'ACADEMIC_RESULTS':
              return <AcademicResultsTable key={section.key} config={config} card={card} baseFont={baseFont} primary={primary} secondary={secondary} onPrimary={onPrimary} striped={striped} bordered={bordered} gap={gap} title={titleOf('ACADEMIC_RESULTS', 'Academic Performance')} />
            case 'ACADEMIC_SUMMARY':
              return <EditorialAcademicSummary key={section.key} config={config} card={card} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
            case 'GRADING_LEGEND':
              return <GradingLegend key={section.key} config={config} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} title={titleOf('GRADING_LEGEND', 'Grading Scale')} />
            case 'ATTENDANCE':
              return <AttendanceDisplay key={section.key} config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} title={titleOf('ATTENDANCE', 'Attendance')} />
            case 'AFFECTIVE_ASSESSMENT':
              return <AssessmentSection key={section.key} data={data} kind="AFFECTIVE" sectionKey="AFFECTIVE_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'PSYCHOMOTOR_ASSESSMENT':
              return <AssessmentSection key={section.key} data={data} kind="PSYCHOMOTOR" sectionKey="PSYCHOMOTOR_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'TEACHER_REMARKS':
              return <EditorialRemarks key={section.key} config={config} card={card} sectionKey="TEACHER_REMARKS" label="Class Teacher Remark" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('TEACHER_REMARKS', 'Teacher Remarks')} primary={primary} />
            case 'PRINCIPAL_REMARKS':
              return <EditorialRemarks key={section.key} config={config} card={card} sectionKey="PRINCIPAL_REMARKS" label="Principal Remark" text={card.principalRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('PRINCIPAL_REMARKS', 'Principal Remarks')} primary={primary} />
            case 'SIGNATURES':
              return <SignaturesBlock key={section.key} config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
            case 'STAMP':
              return <StampDisplay key={section.key} config={config} data={data} signatoryImages={signatoryImages} />
            case 'NEXT_TERM':
              return config.nextTerm?.enabled && config.nextTerm.text
                ? <View key={section.key} style={{ marginTop: gap, backgroundColor: '#F8FAFC', borderRadius: 6, padding: 14, borderLeftWidth: 3, borderLeftColor: primary }}>
                    <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 6 }}>NEXT TERM INFORMATION</Text>
                    <Text style={{ lineHeight: 1.5, color: INK }}>{config.nextTerm.text}</Text>
                  </View>
                : null
            case 'CUSTOM_SECTIONS':
              return enabled('CUSTOM_SECTIONS') ? (
                <View key={section.key}>
                  {data.customSections.map((cs) => (
                    <View key={cs.id} style={{ marginTop: gap, backgroundColor: '#F8FAFC', borderRadius: 6, padding: 14 }}>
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