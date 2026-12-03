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

function formatGradeRemark(grade?: string | null): string {
  return grade ? `Grade ${grade}` : '-'
}

export function NurseryEarlyYearsRenderer({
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
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : '#C2410C'
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#9A3412'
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

  const ordered = [...config.sections].filter((s) => s.enabled !== false && s.key !== 'FOOTER' && s.key !== 'WATERMARK' && s.key !== 'ACADEMIC_RESULTS' && s.key !== 'ACADEMIC_SUMMARY' && s.key !== 'GRADING_LEGEND')
    .sort((a, b) => a.order - b.order)

  return (
    <Document title={`Nursery Report - ${studentName}`} author={schoolName} subject="Nursery & Early Years Development Report">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        <SchoolHeader config={config} brand={brand} schoolName={schoolName} baseFont={baseFont} primary={primary} gap={gap} address={address} phone={phone} email={email} />
        
        <View style={{ marginTop: gap, textAlign: 'center', paddingVertical: 10, backgroundColor: primary, borderRadius: 8 }}>
          <Text style={{ color: onPrimary, fontWeight: 700, fontSize: baseFont * 1.5, letterSpacing: 1 }}>NURSERY & EARLY YEARS</Text>
          <Text style={{ color: onPrimary, opacity: 0.85, fontSize: baseFont * 1.1, marginTop: 2 }}>DEVELOPMENTAL PROGRESS REPORT</Text>
          <Text style={{ color: onPrimary, opacity: 0.7, fontSize: baseFont, marginTop: 4 }}>{[card.term?.name, card.academicSession?.name].filter(Boolean).join('  •  ')}</Text>
        </View>
        
        <StudentProfile config={config} card={card} baseFont={baseFont} secondary={secondary} photoDataUrl={photoDataUrl} gap={gap} localization={loc} />
        
        {ordered.map((section) => {
          switch (section.key) {
            case 'SESSION_TERM':
              return null
            case 'STUDENT_PROFILE':
              return null
            case 'AFFECTIVE_ASSESSMENT':
              return <AssessmentSection key={section.key} data={data} kind="AFFECTIVE" sectionKey="AFFECTIVE_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'PSYCHOMOTOR_ASSESSMENT':
              return <AssessmentSection key={section.key} data={data} kind="PSYCHOMOTOR" sectionKey="PSYCHOMOTOR_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'TEACHER_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="TEACHER_REMARKS" label="Teacher's Observations" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('TEACHER_REMARKS', 'Teacher Remarks')} />
            case 'PRINCIPAL_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="PRINCIPAL_REMARKS" label="Lead Teacher's Notes" text={card.principalRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('PRINCIPAL_REMARKS', 'Principal Remarks')} />
            case 'ATTENDANCE':
              return <AttendanceDisplay key={section.key} config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} title={titleOf('ATTENDANCE', 'Attendance')} />
            case 'SIGNATURES':
              return <SignaturesBlock key={section.key} config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
            case 'STAMP':
              return <StampDisplay key={section.key} config={config} data={data} signatoryImages={signatoryImages} />
            case 'NEXT_TERM':
              return config.nextTerm?.enabled && config.nextTerm.text
                ? <View key={section.key} style={{ marginTop: gap, backgroundColor: '#FEF3C7', borderRadius: 8, padding: 12, borderLeftWidth: 4, borderLeftColor: accent }}>
                    <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 6 }}>NEXT STEPS & HOME SUPPORT</Text>
                    <Text style={{ lineHeight: 1.5, color: INK }}>{config.nextTerm.text}</Text>
                  </View>
                : null
            case 'CUSTOM_SECTIONS':
              return enabled('CUSTOM_SECTIONS') ? (
                <View key={section.key}>
                  {data.customSections.map((cs) => (
                    <View key={cs.id} style={{ marginTop: gap, backgroundColor: '#FEF3C7', borderRadius: 8, padding: 12, borderLeftWidth: 4, borderLeftColor: accent }}>
                      <Text style={{ fontSize: 8, fontWeight: 700, letterSpacing: 1, color: primary, textTransform: 'uppercase', marginBottom: 8 }}>{cs.heading || cs.name}</Text>
                      {cs.fields.filter((f) => f.visible !== false).map((field) => {
                        const row = [...data.customValues, ...Object.entries(data.staticValues).map(([sid, vals]) => ({ sectionId: sid, values: vals }))].find((v) => v.sectionId === cs.id)
                        const value = row?.values?.[field.key]
                        return value != null ? (
                          <View key={field.key} style={{ marginTop: 4, flexDirection: 'row', gap: 8 }}>
                            <Text style={{ color: '#6b7280', fontSize: baseFont * 0.9 }}>{field.label}</Text>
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