import { Document, Image, Page, StyleSheet, Text, View } from '@react-pdf/renderer'
import type { BrandConfig } from '@/features/settings/brand'
import { readableOn } from '@/features/settings/brand'
import { formatDate } from '@/lib/format'
import { buildColumns, formatScore, scoreFor, ordinal } from '../model'
import type { RenderData, ReportCardConfig } from '@/lib/api/report-card-designer'
import type { SubjectResult } from '@/lib/api/generated/model'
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

const MetricCard = ({ label, value, change, primary, baseFont, bgColor }: {
  label: string
  value: string | number
  change?: string
  primary: string
  baseFont: number
  bgColor: string
}) => (
  <View style={{ flex: 1, backgroundColor: bgColor, borderRadius: 8, padding: 12, alignItems: 'center' }}>
    <Text style={{ fontSize: baseFont * 0.7, fontWeight: 700, color: primary, letterSpacing: 1, textTransform: 'uppercase', marginBottom: 4 }}>{label}</Text>
    <Text style={{ fontSize: baseFont * 2.5, fontWeight: 800, color: INK }}>{String(value)}</Text>
    {change && <Text style={{ fontSize: baseFont * 0.75, fontWeight: 600, color: '#059669', marginTop: 2 }}>{change}</Text>}
  </View>
)

const TrendBar = ({ value, max, color, width, height = 8 }: {
  value: number
  max: number
  color: string
  width: number
  height?: number
}) => {
  const pct = max > 0 ? Math.min(100, (value / max) * 100) : 0
  return (
    <View style={{ width, height, backgroundColor: '#E5E7EB', borderRadius: 4, overflow: 'hidden' }}>
      <View style={{ width: `${pct}%`, height: '100%', backgroundColor: color, borderRadius: 4 }} />
    </View>
  )
}

const SubjectSparkline = ({ subject, columns, primary, baseFont, gap }: {
  subject: SubjectResult
  columns: ReturnType<typeof buildColumns>
  primary: string
  baseFont: number
  gap: number
}) => {
  const values = columns.map(c => scoreFor(subject, c.name)?.scoreEarned ?? 0).filter(v => v > 0)
  const maxVal = Math.max(...values, 1)
  
  return (
    <View style={{ marginTop: gap }}>
      <View style={{ flexDirection: 'row', justifyContent: 'space-between', marginBottom: 4 }}>
        <Text style={{ fontSize: baseFont * 0.9, fontWeight: 600 }}>{subject.subjectName}</Text>
        <Text style={{ fontSize: baseFont * 0.9, fontWeight: 700, color: primary }}>{formatScore(subject.weightedTotal, 1)}</Text>
      </View>
      <View style={{ flexDirection: 'row', gap: 2, height: 20, alignItems: 'flex-end' }}>
        {values.map((v, i) => (
          <View key={i} style={{ flex: 1, backgroundColor: primary, height: Math.max(2, (v / maxVal) * 18), borderRadius: 1 }} />
        ))}
      </View>
    </View>
  )
}

export function PerformanceDashboardRenderer({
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
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : '#0F172A'
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#64748B'
  const accent = config.accentColor && config.accentColor !== '#0E7490' ? config.accentColor : '#22C55E'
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
    <Document title={`Performance Dashboard - ${studentName}`} author={schoolName} subject="Academic Performance Dashboard">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        <SchoolHeader config={config} brand={brand} schoolName={schoolName} baseFont={baseFont} primary={primary} gap={gap} address={address} phone={phone} email={email} />
        
        <View style={{ marginTop: gap, textAlign: 'center', paddingVertical: 10, backgroundColor: '#F1F5F9', borderRadius: 8 }}>
          <Text style={{ color: '#0F172A', fontWeight: 700, fontSize: baseFont * 1.5, letterSpacing: 1 }}>PERFORMANCE DASHBOARD</Text>
          <Text style={{ color: '#475569', fontSize: baseFont * 1.1, marginTop: 2 }}>{studentName}  •  {classNameText}</Text>
          <Text style={{ color: '#64748B', fontSize: baseFont, marginTop: 4 }}>{[card.term?.name, card.academicSession?.name].filter(Boolean).join('  •  ')}</Text>
        </View>
        
        <StudentProfile config={config} card={card} baseFont={baseFont} secondary={secondary} photoDataUrl={photoDataUrl} gap={gap} localization={loc} />
        
        {/* KPI Metrics Row */}
        <View style={{ flexDirection: 'row', gap: 8, marginTop: gap }}>
          <MetricCard label="Total" value={formatScore(card.totalScore)} primary={primary} baseFont={baseFont} bgColor="#EFF6FF" />
          <MetricCard label="Average" value={formatScore(card.averageScore)} primary={primary} baseFont={baseFont} bgColor="#F0FDF4" />
          <MetricCard label="Position" value={card.position != null ? ordinal(card.position) : '-'} primary={primary} baseFont={baseFont} bgColor="#FEF3C7" />
          <MetricCard label="Subjects" value={subjects.length} primary={primary} baseFont={baseFont} bgColor="#FCE7F3" />
        </View>
        
        {subjects.length > 0 && (
          <View style={{ marginTop: gap }}>
            <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 1, textTransform: 'uppercase', marginBottom: 8 }}>SUBJECT TRENDS</Text>
            <View style={{ backgroundColor: WHITE, borderRadius: 8, padding: 12, borderWidth: 0.5, borderColor: '#E5E7EB' }}>
              {subjects.map((sub, i) => (
                <SubjectSparkline key={sub.subjectName} subject={sub} columns={columns} primary={primary} baseFont={baseFont} gap={gap} />
              ))}
            </View>
          </View>
        )}
        
        {/* Subject Performance Comparison */}
        {subjects.length > 0 && enabled('ACADEMIC_RESULTS') && (
          <View style={{ marginTop: gap }}>
            <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 1, textTransform: 'uppercase', marginBottom: 8 }}>SUBJECT PERFORMANCE</Text>
            <AcademicResultsTable config={config} card={card} baseFont={baseFont} primary={primary} secondary={secondary} onPrimary={onPrimary} striped={striped} bordered={bordered} gap={gap} />
          </View>
        )}
        
        {/* Summary Metrics */}
        <View style={{ marginTop: gap }}>
          <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 1, textTransform: 'uppercase', marginBottom: 8 }}>KEY METRICS</Text>
          <View style={{ flexDirection: 'row', gap: 12, flexWrap: 'wrap' }}>
            <View style={{ flex: 1, minWidth: 140, backgroundColor: '#F8FAFC', borderRadius: 8, padding: 10 }}>
              <Text style={{ fontSize: baseFont * 0.7, fontWeight: 700, color: secondary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 4 }}>GPA</Text>
              <Text style={{ fontSize: baseFont * 1.8, fontWeight: 800, color: primary }}>{card.gpa != null ? formatScore(card.gpa) : '-'}</Text>
            </View>
            <View style={{ flex: 1, minWidth: 140, backgroundColor: '#F8FAFC', borderRadius: 8, padding: 10 }}>
              <Text style={{ fontSize: baseFont * 0.7, fontWeight: 700, color: secondary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 4 }}>Class Size</Text>
              <Text style={{ fontSize: baseFont * 1.8, fontWeight: 800, color: primary }}>{data.classSize ?? '-'}</Text>
            </View>
            <View style={{ flex: 1, minWidth: 140, backgroundColor: '#F8FAFC', borderRadius: 8, padding: 10 }}>
              <Text style={{ fontSize: baseFont * 0.7, fontWeight: 700, color: secondary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 4 }}>Attendance</Text>
              <Text style={{ fontSize: baseFont * 1.8, fontWeight: 800, color: primary }}>{card.attendanceRatePercentage != null ? `${formatScore(card.attendanceRatePercentage, 1)}%` : '-'}</Text>
            </View>
          </View>
        </View>
        
        {/* Grading Legend as Performance Bands */}
        {enabled('GRADING_LEGEND') && (
          <View style={{ marginTop: gap }}>
            <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 1, textTransform: 'uppercase', marginBottom: 8 }}>GRADE BANDS</Text>
            <GradingLegend config={config} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
          </View>
        )}
        
        {/* Attendance */}
        {enabled('ATTENDANCE') && (
          <View style={{ marginTop: gap }}>
            <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 1, textTransform: 'uppercase', marginBottom: 8 }}>ATTENDANCE TRACKER</Text>
            <AttendanceDisplay config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} />
          </View>
        )}
        
        {/* Teacher Remarks */}
        {enabled('TEACHER_REMARKS') && (
          <View style={{ marginTop: gap }}>
            <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 1, textTransform: 'uppercase', marginBottom: 8 }}>TEACHER INSIGHTS</Text>
            <RemarksBlock config={config} card={card} sectionKey="TEACHER_REMARKS" label="Teacher's Comment" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} />
          </View>
        )}
        
        {/* Signatures */}
        {enabled('SIGNATURES') && (
          <View style={{ marginTop: gap }}>
            <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 1, textTransform: 'uppercase', marginBottom: 8 }}>AUTHORIZATION</Text>
            <SignaturesBlock config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
          </View>
        )}
        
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