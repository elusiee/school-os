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

const NigerianClassicFrame = ({ children, primary, secondary, baseFont, gap }: {
  children: React.ReactNode
  primary: string
  secondary: string
  baseFont: number
  gap: number
}) => (
  <View style={{ borderWidth: 2, borderColor: primary, borderStyle: 'solid', padding: gap * 1.5 }}>
    <View style={{ borderWidth: 1, borderColor: secondary, borderStyle: 'solid', padding: gap }}>
      {children}
    </View>
  </View>
)

const NigerianClassicHeader = ({ config, brand, schoolName, primary, onPrimary, baseFont, gap, address, phone, email }: {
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
    <View style={{ alignItems: 'center', gap: 6, marginBottom: gap }}>
      <Text style={{ fontSize: baseFont * 2.2, fontWeight: 700, color: primary, fontFamily: 'Times-Roman' }}>{schoolName}</Text>
      {brand.documents.reportCard.showSchoolMotto && config.schoolIdentity?.showMotto !== false && brand.school.motto ? (
        <Text style={{ fontSize: baseFont * 1, color: primary, fontStyle: 'italic', fontFamily: 'Times-Roman' }}>{brand.school.motto}</Text>
      ) : null}
      {config.schoolIdentity?.showAddress !== false && address ? <Text style={{ fontSize: baseFont * 0.9, color: primary, fontFamily: 'Times-Roman', marginTop: 2 }}>{address}</Text> : null}
      {config.schoolIdentity?.showContact !== false && contact ? <Text style={{ fontSize: baseFont * 0.9, color: primary, fontFamily: 'Times-Roman', marginTop: 2 }}>{contact}</Text> : null}
      <View style={{ width: '60%', height: 1, backgroundColor: primary, marginTop: gap / 2, marginBottom: gap / 2 }} />
      <Text style={{ fontSize: baseFont * 1.5, fontWeight: 700, color: primary, fontFamily: 'Times-Roman', letterSpacing: 1 }}>PUPIL'S TERMINAL REPORT</Text>
      <View style={{ width: '60%', height: 1, backgroundColor: primary, marginTop: gap / 2 }} />
    </View>
  )
}

const NigerianClassicStudentProfile = ({ config, card, baseFont, primary, gap, localization }: {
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
    <View style={{ marginTop: gap, gap: 4 }}>
      <View style={{ flexDirection: 'row', gap: 20 }}>
        <View style={{ flex: 1 }}>
          <Text style={{ color: primary, fontSize: baseFont * 0.9, fontFamily: 'Times-Roman' }}>NAME: <Text style={{ fontWeight: 700, fontSize: baseFont * 1.1 }}>{studentName}</Text></Text>
          <Text style={{ color: primary, fontSize: baseFont * 0.9, fontFamily: 'Times-Roman', marginTop: 2 }}>CLASS: <Text style={{ fontWeight: 700, fontSize: baseFont * 1.1 }}>{classNameText}</Text></Text>
        </View>
        <View style={{ flex: 1, alignItems: 'flex-end' }}>
          <Text style={{ color: primary, fontSize: baseFont * 0.9, fontFamily: 'Times-Roman' }}>SESSION: <Text style={{ fontWeight: 700, fontSize: baseFont * 1.1 }}>{session}</Text></Text>
          <Text style={{ color: primary, fontSize: baseFont * 0.9, fontFamily: 'Times-Roman', marginTop: 2 }}>TERM: <Text style={{ fontWeight: 700, fontSize: baseFont * 1.1 }}>{term}</Text></Text>
        </View>
      </View>
    </View>
  )
}

const NigerianClassicResultsTable = ({ config, card, baseFont, primary, secondary, onPrimary, striped, bordered, gap }: {
  config: ReportCardConfig
  card: RenderData['base']
  baseFont: number
  primary: string
  secondary: string
  onPrimary: string
  striped: boolean
  bordered: boolean
  gap: number
}) => {
  const subjects = card.subjects ?? []
  const columns = buildColumns(subjects)

  return (
    <Section title="SUBJECT MARKS AND GRADES" color={primary} style={{ marginTop: gap }}>
      {subjects.length === 0 ? (
        <Text style={{ color: '#6b7280', fontFamily: 'Times-Roman' }}>No subject results have been recorded for this term.</Text>
      ) : (
        <View style={{ borderWidth: 2, borderColor: primary }}>
          <View style={{ flexDirection: 'row', backgroundColor: primary }} fixed>
            <Text style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 3, color: onPrimary, fontWeight: 700, fontFamily: 'Times-Roman' }}>SUBJECT</Text>
            {config.academicResults?.showAssessments !== false && columns.map((c) => (
              <Text key={c.name} style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 1, color: onPrimary, fontWeight: 700, textAlign: 'center', fontSize: baseFont * 0.85, fontFamily: 'Times-Roman' }}>{c.name}</Text>
            ))}
            {config.academicResults?.showTotal !== false && <Text style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 1.2, color: onPrimary, fontWeight: 700, textAlign: 'center', fontFamily: 'Times-Roman' }}>TOTAL</Text>}
            {config.academicResults?.showGrade !== false && <Text style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 1, color: onPrimary, fontWeight: 700, textAlign: 'center', fontFamily: 'Times-Roman' }}>GRADE</Text>}
            {config.academicResults?.showRemark && <Text style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 1.5, color: onPrimary, fontWeight: 700, textAlign: 'center', fontFamily: 'Times-Roman' }}>REMARK</Text>}
            {config.academicResults?.showTeacher && <Text style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 1.3, color: onPrimary, fontWeight: 700, textAlign: 'center', fontSize: baseFont * 0.8, fontFamily: 'Times-Roman' }}>TEACHER</Text>}
          </View>
          {subjects.map((sub, i) => (
            <View key={`${sub.subjectName}-${i}`} wrap={false} style={{ flexDirection: 'row', backgroundColor: striped && i % 2 ? '#FDFBF7' : WHITE, borderBottomWidth: 1, borderBottomColor: secondary }}>
              <Text style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 3, fontWeight: 600, fontFamily: 'Times-Roman' }}>{sub.subjectName ?? '-'}</Text>
              {config.academicResults?.showAssessments !== false && columns.map((c) => (
                <Text key={c.name} style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 1, textAlign: 'center', fontFamily: 'Times-Roman' }}>{formatScore(scoreFor(sub, c.name)?.scoreEarned, 1)}</Text>
              ))}
              {config.academicResults?.showTotal !== false && <Text style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 1.2, textAlign: 'center', fontWeight: 700, fontFamily: 'Times-Roman' }}>{formatScore(sub.weightedTotal, 1)}</Text>}
              {config.academicResults?.showGrade !== false && <Text style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 1, textAlign: 'center', fontWeight: 700, color: primary, fontFamily: 'Times-Roman' }}>{sub.gradeLabel || '-'}</Text>}
              {config.academicResults?.showRemark && <Text style={{ paddingVertical: 6, paddingHorizontal: 4, flex: 1.5, fontFamily: 'Times-Roman' }}>{formatGradeRemark(sub.gradeLabel)}</Text>}
            </View>
          ))}
        </View>
      )}
    </Section>
  )
}

function formatGradeRemark(grade?: string | null): string {
  return grade ? `Grade ${grade}` : '-'
}

const NigerianClassicSummary = ({ config, card, data, primary, accent, baseFont, gap, secondary }: {
  config: ReportCardConfig
  card: RenderData['base']
  data: RenderData
  primary: string
  accent: string
  baseFont: number
  gap: number
  secondary: string
}) => {
  const summary = config.summaryFields
  const subjects = card.subjects ?? []

  const rows: { label: string; value: string }[] = []
  if (summary.includes('TOTAL')) rows.push({ label: 'TOTAL SCORE', value: formatScore(card.totalScore) })
  if (summary.includes('AVERAGE')) rows.push({ label: 'AVERAGE', value: formatScore(card.averageScore) })
  if (summary.includes('PERCENTAGE') && card.averageScore != null) rows.push({ label: 'PERCENTAGE', value: `${formatScore(card.averageScore, 1)}%` })
  if (summary.includes('POSITION')) rows.push({ label: 'POSITION IN CLASS', value: card.position != null ? `${card.position}${['th','st','nd','rd'][card.position % 10] || 'th'}` : '-' })
  if (summary.includes('CLASS_SIZE') && data.classSize != null) rows.push({ label: 'CLASS SIZE', value: String(data.classSize) })
  if (summary.includes('SUBJECT_COUNT')) rows.push({ label: 'SUBJECTS TAKEN', value: String(subjects.length) })
  if (summary.includes('GPA') && card.gpa != null) rows.push({ label: 'GPA', value: formatScore(card.gpa) })

  if (!rows.length) return null

  return (
    <Section title="ACADEMIC SUMMARY" color={primary} style={{ marginTop: gap }}>
      <View style={{ borderWidth: 1, borderColor: secondary, borderRadius: 2 }}>
        {rows.map((r, i) => (
          <View key={r.label} style={{ flexDirection: 'row', backgroundColor: i % 2 ? '#FDFBF7' : WHITE, borderBottomWidth: i < rows.length - 1 ? 1 : 0, borderBottomColor: secondary }}>
            <View style={{ flex: 1.5, padding: 8, borderRightWidth: 1, borderRightColor: secondary }}>
              <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, fontFamily: 'Times-Roman' }}>{r.label}</Text>
            </View>
            <View style={{ flex: 1, padding: 8, textAlign: 'right' }}>
              <Text style={{ fontSize: baseFont * 1.1, fontWeight: 700, color: INK, fontFamily: 'Times-Roman' }}>{r.value}</Text>
            </View>
          </View>
        ))}
      </View>
    </Section>
  )
}

const NigerianClassicRemarks = ({ config, card, sectionKey, label, text, secondary, baseFont, gap, title, primary }: {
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
    <Section title={sectionTitle} color={primary} style={{ marginTop: gap }}>
      <View style={{ borderWidth: 1, borderColor: secondary, borderRadius: 2, padding: 12, minHeight: 60, backgroundColor: '#FDFBF7' }}>
        <Text style={{ lineHeight: 1.5, color: INK, fontFamily: 'Times-Roman' }}>{text || 'No remark recorded.'}</Text>
      </View>
    </Section>
  )
}

const NigerianClassicSignatures = ({ config, card, brand, snapshot, fonts, signatoryImages, primary, baseFont, gap }: {
  config: ReportCardConfig
  card: RenderData['base']
  brand: BrandConfig
  snapshot: Record<string, unknown> | null
  fonts: { body: string | string[]; script: string | string[] }
  signatoryImages: Record<string, string>
  primary: string
  baseFont: number
  gap: number
}) => {
  const enabled = (k: string) => config.sections.find((s) => s.key === k)?.enabled !== false

  if (!enabled('SIGNATURES')) return null

  const signatures = config.signatures.filter((s) => s.enabled !== false)
  const snapshotText = (key: string) => typeof snapshot?.[key] === 'string' ? snapshot[key] as string : ''

  const teacher = snapshotText('teacherName') || card.classTeacherName?.trim() || ''
  const principal = snapshotText('headTeacherName') || brand.principalName.trim()

  return (
    <Section title="SIGNATURES" color={primary} style={{ marginTop: gap + 12 }}>
      <View style={{ flexDirection: 'column', gap: 24 }}>
        {signatures.map((sig) => {
          const isTeacher = sig.role === 'CLASS_TEACHER'
          const isPrincipal = sig.role === 'PRINCIPAL' || sig.role === 'HEAD_TEACHER'
          const name = isTeacher ? teacher : isPrincipal ? principal : ''
          const assetId = isTeacher ? snapshotText('teacherSignatureAssetId') : isPrincipal ? snapshotText('headTeacherSignatureAssetId') : ''
          const scriptSize = name.length > 22 ? 16 : 19
          return (
            <View key={sig.role} style={{ alignItems: 'center', width: '100%' }}>
              <View style={{ minHeight: 40, paddingBottom: 2, justifyContent: 'flex-end', alignItems: 'center', width: '100%' }}>
                {assetId && signatoryImages[assetId] ? (
                  <Image src={signatoryImages[assetId]} style={{ width: 160, height: 40, objectFit: 'contain' }} />
                ) : name ? (
                  <Text style={{ fontFamily: fonts.script, fontSize: scriptSize, lineHeight: 1.15, textAlign: 'center' }}>{name}</Text>
                ) : null}
              </View>
              <View style={{ alignSelf: 'stretch', borderTopWidth: 1.5, borderTopColor: INK, marginTop: 2, paddingTop: 4, alignItems: 'center' }}>
                <Text style={{ fontWeight: 600, fontFamily: 'Times-Roman' }}>{name || '________________________'}</Text>
                <Text style={{ fontSize: baseFont * 0.9, color: '#6b7280', fontFamily: 'Times-Roman' }}>{sig.label}</Text>
              </View>
            </View>
          )
        })}
      </View>
    </Section>
  )
}

const NigerianClassicNextTerm = ({ config, primary, baseFont, gap, secondary }: {
  config: ReportCardConfig
  primary: string
  baseFont: number
  gap: number
  secondary: string
}) => {
  if (!config.nextTerm?.enabled || !config.nextTerm.text) return null
  return (
    <Section title="RESUMPTION / NEXT TERM INFORMATION" color={primary} style={{ marginTop: gap }}>
      <View style={{ borderWidth: 1, borderColor: secondary, borderRadius: 2, padding: 12, backgroundColor: '#FDFBF7' }}>
        <Text style={{ lineHeight: 1.5, color: INK, fontFamily: 'Times-Roman' }}>{config.nextTerm.text}</Text>
      </View>
    </Section>
  )
}

export function NigerianClassicRenderer({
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
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : '#7C2D12'
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#D6A34A'
  const accent = config.accentColor && config.accentColor !== '#0E7490' ? config.accentColor : '#FEF3C7'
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
        
        <NigerianClassicFrame primary={primary} secondary={secondary} baseFont={baseFont} gap={gap}>
          <NigerianClassicHeader config={config} brand={brand} schoolName={schoolName} primary={primary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} address={address} phone={phone} email={email} />
          
          <NigerianClassicStudentProfile config={config} card={card} baseFont={baseFont} primary={primary} gap={gap} localization={loc} />
          
          {ordered.map((section) => {
            switch (section.key) {
              case 'ACADEMIC_RESULTS':
                return <NigerianClassicResultsTable key={section.key} config={config} card={card} baseFont={baseFont} primary={primary} secondary={secondary} onPrimary={onPrimary} striped={striped} bordered={bordered} gap={gap} />
              case 'ACADEMIC_SUMMARY':
                return <NigerianClassicSummary key={section.key} config={config} card={card} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} secondary={secondary} />
              case 'GRADING_LEGEND':
                return <GradingLegend key={section.key} config={config} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} title={titleOf('GRADING_LEGEND', 'Grading Scale')} />
              case 'ATTENDANCE':
                return <AttendanceDisplay key={section.key} config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} title={titleOf('ATTENDANCE', 'Attendance')} />
              case 'AFFECTIVE_ASSESSMENT':
                return <AssessmentSection key={section.key} data={data} kind="AFFECTIVE" sectionKey="AFFECTIVE_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
              case 'PSYCHOMOTOR_ASSESSMENT':
                return <AssessmentSection key={section.key} data={data} kind="PSYCHOMOTOR" sectionKey="PSYCHOMOTOR_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
              case 'TEACHER_REMARKS':
                return <NigerianClassicRemarks key={section.key} config={config} card={card} sectionKey="TEACHER_REMARKS" label="Class Teacher Remark" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('TEACHER_REMARKS', 'Teacher Remarks')} primary={primary} />
              case 'PRINCIPAL_REMARKS':
                return <NigerianClassicRemarks key={section.key} config={config} card={card} sectionKey="PRINCIPAL_REMARKS" label="Head Teacher Remark" text={card.principalRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('PRINCIPAL_REMARKS', 'Principal Remarks')} primary={primary} />
              case 'SIGNATURES':
                return <NigerianClassicSignatures key={section.key} config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
              case 'STAMP':
                return <StampDisplay key={section.key} config={config} data={data} signatoryImages={signatoryImages} />
              case 'NEXT_TERM':
                return <NigerianClassicNextTerm key={section.key} config={config} primary={primary} baseFont={baseFont} gap={gap} secondary={secondary} />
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
        </NigerianClassicFrame>
        
        <Footer config={config} schoolName={schoolName} studentName={studentName} secondary={secondary} baseFont={baseFont} />
      </Page>
    </Document>
  )
}