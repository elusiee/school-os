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

const INK = '#1F2937'
const WHITE = '#ffffff'

const spacing = (preset: string) => preset === 'COMPACT' ? 6 : preset === 'SPACIOUS' ? 14 : 10
const fontScale = (preset: string) => preset === 'SMALL' ? 0.85 : preset === 'LARGE' ? 1.15 : 1

function formatGradeRemark(grade?: string | null): string {
  return grade ? `Grade ${grade}` : '-'
}

const HolisticDomainCard = ({ domain, traits, primary, baseFont, gap, icon }: {
  domain: string
  traits: { name: string; rating?: string | null; label?: string | null; remark?: string | null }[]
  primary: string
  baseFont: number
  gap: number
  icon: string
}) => (
  <View style={{ marginTop: gap, backgroundColor: WHITE, borderRadius: 12, padding: 16, borderWidth: 1, borderColor: primary + '30', borderLeftWidth: 4, borderLeftColor: primary }}>
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, marginBottom: 12 }}>
      <View style={{ width: 28, height: 28, borderRadius: 14, backgroundColor: primary + '15', alignItems: 'center', justifyContent: 'center' }}>
        <Text style={{ fontSize: baseFont * 1.2, color: primary }}>{icon}</Text>
      </View>
      <Text style={{ fontSize: baseFont * 1.2, fontWeight: 700, color: INK, textTransform: 'uppercase', letterSpacing: 0.5 }}>{domain}</Text>
    </View>
    {traits.map((trait, i) => (
      <View key={`${domain}-${trait.name}-${i}`} style={{ marginTop: i === 0 ? 0 : 10, paddingTop: i === 0 ? 0 : 10, borderTopWidth: i === 0 ? 0 : 0.5, borderTopColor: '#E5E7EB' }}>
        <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 4 }}>
          <Text style={{ fontSize: baseFont * 1, fontWeight: 600, color: INK }}>{trait.name}</Text>
          {trait.label && (
            <View style={{ backgroundColor: primary + '15', borderRadius: 16, paddingHorizontal: 10, paddingVertical: 3 }}>
              <Text style={{ fontSize: baseFont * 0.75, fontWeight: 700, color: primary, textTransform: 'capitalize' }}>{trait.label}</Text>
            </View>
          )}
        </View>
        {trait.remark && <Text style={{ fontSize: baseFont * 0.85, color: '#6B7280', lineHeight: 1.4, fontStyle: 'italic' }}>{trait.remark}</Text>}
      </View>
    ))}
  </View>
)

export function PrimaryHolisticRenderer({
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
  const primary = config.primaryColor && config.primaryColor !== '#0B1F1C' ? config.primaryColor : '#7C3AED'
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#6B7280'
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

  const affectiveAssessments = data.assessments.filter((a) => a.kind === 'AFFECTIVE')
  const psychomotorAssessments = data.assessments.filter((a) => a.kind === 'PSYCHOMOTOR')

  const ordered = [...config.sections].filter((s) => s.enabled !== false && s.key !== 'FOOTER' && s.key !== 'WATERMARK' && s.key !== 'STAMP')
    .sort((a, b) => a.order - b.order)

  return (
    <Document title={`Primary Holistic Report - ${studentName}`} author={schoolName} subject="Holistic Development Report">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        <SchoolHeader config={config} brand={brand} schoolName={schoolName} baseFont={baseFont} primary={primary} gap={gap} address={address} phone={phone} email={email} />
        
        <View style={{ marginTop: gap, textAlign: 'center', paddingVertical: 14, backgroundColor: primary, borderRadius: 12 }}>
          <Text style={{ color: onPrimary, fontWeight: 700, fontSize: baseFont * 1.6, letterSpacing: 1 }}>PRIMARY HOLISTIC DEVELOPMENT</Text>
          <Text style={{ color: onPrimary, opacity: 0.85, fontSize: baseFont * 1.1, marginTop: 2 }}>COMPREHENSIVE PROGRESS REPORT</Text>
          <Text style={{ color: onPrimary, opacity: 0.7, fontSize: baseFont, marginTop: 4 }}>{[card.term?.name, card.academicSession?.name].filter(Boolean).join('  •  ')}</Text>
        </View>
        
        <StudentProfile config={config} card={card} baseFont={baseFont} secondary={secondary} photoDataUrl={photoDataUrl} gap={gap} localization={loc} />
        
        {ordered.map((section) => {
          switch (section.key) {
            case 'SESSION_TERM':
              return null
            case 'STUDENT_PROFILE':
              return null
            case 'ACADEMIC_RESULTS':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <Section title={titleOf('ACADEMIC_RESULTS', 'Academic Achievement')} color={primary} style={{ marginTop: gap }}>
                    <AcademicResultsTable config={config} card={card} baseFont={baseFont} primary={primary} secondary={secondary} onPrimary={onPrimary} striped={striped} bordered={bordered} gap={gap} />
                  </Section>
                </View>
              )
            case 'ACADEMIC_SUMMARY':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <Section title={titleOf('ACADEMIC_SUMMARY', 'Academic Summary')} color={primary} style={{ marginTop: gap }}>
                    <AcademicSummary config={config} card={card} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
                  </Section>
                </View>
              )
            case 'GRADING_LEGEND':
              return <GradingLegend key={section.key} config={config} data={data} primary={primary} accent={accent} baseFont={baseFont} gap={gap} />
            case 'AFFECTIVE_ASSESSMENT':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <Section title={titleOf('AFFECTIVE_ASSESSMENT', 'Social-Emotional Development')} color={primary} style={{ marginTop: gap }}>
                    {affectiveAssessments.map((category) => (
                      <HolisticDomainCard
                        key={category.id}
                        domain={category.name}
                        traits={category.traits.map((t) => ({ name: t.name, rating: t.rating, label: t.label, remark: t.remark }))}
                        primary={primary}
                        baseFont={baseFont}
                        gap={gap}
                        icon="♥"
                      />
                    ))}
                  </Section>
                </View>
              )
            case 'PSYCHOMOTOR_ASSESSMENT':
              return (
                <View key={section.key} style={{ marginTop: gap }}>
                  <Section title={titleOf('PSYCHOMOTOR_ASSESSMENT', 'Physical & Creative Development')} color={primary} style={{ marginTop: gap }}>
                    {psychomotorAssessments.map((category) => (
                      <HolisticDomainCard
                        key={category.id}
                        domain={category.name}
                        traits={category.traits.map((t) => ({ name: t.name, rating: t.rating, label: t.label, remark: t.remark }))}
                        primary={primary}
                        baseFont={baseFont}
                        gap={gap}
                        icon="⚡"
                      />
                    ))}
                  </Section>
                </View>
              )
            case 'TEACHER_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="TEACHER_REMARKS" label="Teacher's Holistic Observation" text={card.teacherRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('TEACHER_REMARKS', 'Teacher Remarks')} />
            case 'PRINCIPAL_REMARKS':
              return <RemarksBlock key={section.key} config={config} card={card} sectionKey="PRINCIPAL_REMARKS" label="Principal's Overview" text={card.principalRemark} secondary={secondary} baseFont={baseFont} gap={gap} title={titleOf('PRINCIPAL_REMARKS', 'Principal Remarks')} />
            case 'ATTENDANCE':
              return <AttendanceDisplay key={section.key} config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} title={titleOf('ATTENDANCE', 'Attendance')} />
            case 'SIGNATURES':
              return <SignaturesBlock key={section.key} config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
            case 'STAMP':
              return <StampDisplay key={section.key} config={config} data={data} signatoryImages={signatoryImages} />
            case 'NEXT_TERM':
              return config.nextTerm?.enabled && config.nextTerm.text
                ? <View key={section.key} style={{ marginTop: gap, backgroundColor: '#FEF3C7', borderRadius: 10, padding: 14, borderLeftWidth: 4, borderLeftColor: accent }}>
                    <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 6 }}>NEXT TERM FOCUS AREAS</Text>
                    <Text style={{ lineHeight: 1.5, color: INK }}>{config.nextTerm.text}</Text>
                  </View>
                : null
            case 'CUSTOM_SECTIONS':
              return enabled('CUSTOM_SECTIONS') ? (
                <View key={section.key}>
                  {data.customSections.map((cs) => (
                    <View key={cs.id} style={{ marginTop: gap, backgroundColor: '#F5F3FF', borderRadius: 10, padding: 14, borderLeftWidth: 4, borderLeftColor: primary }}>
                      <Text style={{ fontSize: 8, fontWeight: 700, letterSpacing: 1, color: primary, textTransform: 'uppercase', marginBottom: 8 }}>{cs.heading || cs.name}</Text>
                      {cs.fields.filter((f) => f.visible !== false).map((field) => {
                        const row = [...data.customValues, ...Object.entries(data.staticValues).map(([sid, vals]) => ({ sectionId: sid, values: vals }))].find((v) => v.sectionId === cs.id)
                        const value = row?.values?.[field.key]
                        return value != null ? (
                          <View key={field.key} style={{ marginTop: 4, flexDirection: 'row', gap: 8 }}>
                            <Text style={{ color: '#6B7280', fontSize: baseFont * 0.9 }}>{field.label}</Text>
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