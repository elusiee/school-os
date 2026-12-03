import { Document, Image, Page, StyleSheet, Text, View } from '@react-pdf/renderer'
import type { BrandConfig } from '@/features/settings/brand'
import { readableOn } from '@/features/settings/brand'
import { formatDate } from '@/lib/format'
import type { RenderData, ReportCardConfig } from '@/lib/api/report-card-designer'
import type { PdfFonts } from '../report-card-document'
import type { ConfigReportCardContext } from '../config-report-card-document'
import {
  SchoolHeader,
  StudentProfile,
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

const LearningStoryHeader = ({ config, brand, schoolName, primary, onPrimary, baseFont, gap }: {
  config: ReportCardConfig
  brand: BrandConfig
  schoolName: string
  primary: string
  onPrimary: string
  baseFont: number
  gap: number
}) => {
  return (
    <View style={{ alignItems: 'center', gap: 8, marginBottom: gap * 1.5 }}>
      <View style={{ backgroundColor: primary, borderRadius: 12, padding: 20, alignItems: 'center', width: '100%' }}>
        <Text style={{ fontSize: baseFont * 1.2, fontWeight: 700, color: onPrimary, opacity: 0.8, letterSpacing: 1.5, textTransform: 'uppercase' }}>{schoolName.toUpperCase()}</Text>
        {brand.documents.reportCard.showSchoolMotto && config.schoolIdentity?.showMotto !== false && brand.school.motto ? (
          <Text style={{ fontSize: baseFont * 1, color: onPrimary, opacity: 0.7, marginTop: 4, fontStyle: 'italic' }}>{brand.school.motto}</Text>
        ) : null}
        <View style={{ width: 60, height: 3, backgroundColor: '#F59E0B', borderRadius: 2, marginTop: 12, marginBottom: 12 }} />
        <Text style={{ fontSize: baseFont * 2.8, fontWeight: 700, color: onPrimary, marginTop: 8 }}>My Learning Story</Text>
        <Text style={{ fontSize: baseFont * 1.3, color: onPrimary, opacity: 0.85, marginTop: 4 }}>Early Years Development Report</Text>
      </View>
    </View>
  )
}

const LearningStoryChildProfile = ({ config, card, baseFont, primary, gap, localization, photoDataUrl }: {
  config: ReportCardConfig
  card: RenderData['base']
  baseFont: number
  primary: string
  gap: number
  localization: BrandConfig['localization']
  photoDataUrl?: string
}) => {
  const student = card.studentProfile
  const studentName = card.studentName || [student?.firstName, student?.lastName].filter(Boolean).join(' ') || '-'
  const classNameText = [card.classSection?.className, card.classSection?.sectionName].filter(Boolean).join(' ') || '-'
  const term = card.term?.name ?? '-'
  const session = card.academicSession?.name ?? '-'

  return (
    <View style={{ marginTop: gap, backgroundColor: '#FDF8F3', borderRadius: 12, padding: 16, flexDirection: 'row', gap: 16 }}>
      <View style={{ flex: 1, gap: 4 }}>
        <Text style={{ fontSize: baseFont * 0.8, color: primary, fontWeight: 700, letterSpacing: 1, textTransform: 'uppercase' }}>CHILD</Text>
        <Text style={{ fontSize: baseFont * 2.2, fontWeight: 700, color: INK }}>{studentName}</Text>
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 12, marginTop: 8 }}>
          {config.studentFields.includes('CLASS') && <Text style={{ color: '#6b7280' }}>Class: <Text style={{ color: INK, fontWeight: 600 }}>{classNameText}</Text></Text>}
          {config.studentFields.includes('GENDER') && <Text style={{ color: '#6b7280' }}>Gender: <Text style={{ color: INK, fontWeight: 600 }}>{student?.gender ? student.gender.charAt(0) + student.gender.slice(1).toLowerCase() : '-'}</Text></Text>}
          {config.studentFields.includes('DATE_OF_BIRTH') && <Text style={{ color: '#6b7280' }}>DOB: <Text style={{ color: INK, fontWeight: 600 }}>{formatDate(student?.dateOfBirth, localization)}</Text></Text>}
          {config.studentFields.includes('AGE') && student?.dateOfBirth && <Text style={{ color: '#6b7280' }}>Age: <Text style={{ color: INK, fontWeight: 600 }}>{calculateAge(student.dateOfBirth)}</Text></Text>}
          {config.studentFields.includes('SESSION') && <Text style={{ color: '#6b7280' }}>Session: <Text style={{ color: INK, fontWeight: 600 }}>{session}</Text></Text>}
          {config.studentFields.includes('TERM') && <Text style={{ color: '#6b7280' }}>Term: <Text style={{ color: INK, fontWeight: 600 }}>{term}</Text></Text>}
        </View>
      </View>
      {photoDataUrl ? <Image src={photoDataUrl} style={{ width: 72, height: 72, objectFit: 'cover', borderRadius: 36, borderWidth: 2, borderColor: '#F59E0B' }} /> : null}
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

const LearningDomainCard = ({ domain, traits, primary, accent, baseFont, gap, domainColor }: {
  domain: string
  traits: { name: string; rating?: string | null; label?: string | null; remark?: string | null }[]
  primary: string
  accent: string
  baseFont: number
  gap: number
  domainColor: string
}) => {
  return (
    <View style={{ marginTop: gap, backgroundColor: WHITE, borderRadius: 10, padding: 14, borderWidth: 1, borderColor: domainColor, borderLeftWidth: 4, borderLeftColor: domainColor }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 10 }}>
        <Text style={{ fontSize: baseFont * 1.1, fontWeight: 700, color: primary, textTransform: 'uppercase', letterSpacing: 0.5 }}>{domain}</Text>
        <View style={{ backgroundColor: domainColor, borderRadius: 12, paddingHorizontal: 10, paddingVertical: 4 }}>
          <Text style={{ fontSize: baseFont * 0.75, fontWeight: 700, color: WHITE, textTransform: 'uppercase' }}>DEVELOPMENTAL</Text>
        </View>
      </View>
      {traits.map((trait, i) => (
        <View key={`${domain}-${trait.name}-${i}`} style={{ marginTop: i === 0 ? 0 : 10, paddingTop: i === 0 ? 0 : 10, borderTopWidth: i === 0 ? 0 : 0.5, borderTopColor: '#E5E7EB' }}>
          <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 4 }}>
            <Text style={{ fontSize: baseFont * 1, fontWeight: 600, color: INK }}>{trait.name}</Text>
            {trait.label && (
              <View style={{ backgroundColor: domainColor + '20', borderRadius: 8, paddingHorizontal: 8, paddingVertical: 2 }}>
                <Text style={{ fontSize: baseFont * 0.8, fontWeight: 700, color: domainColor, textTransform: 'capitalize' }}>{trait.label}</Text>
              </View>
            )}
          </View>
          {trait.remark && <Text style={{ fontSize: baseFont * 0.9, color: '#4B5563', lineHeight: 1.4, fontStyle: 'italic' }}>{trait.remark}</Text>}
        </View>
      ))}
    </View>
  )
}

const LearningStoryAssessments = ({ data, kind, sectionKey, config, primary, baseFont, gap, domainColors }: {
  data: RenderData
  kind: 'AFFECTIVE' | 'PSYCHOMOTOR'
  sectionKey: 'AFFECTIVE_ASSESSMENT' | 'PSYCHOMOTOR_ASSESSMENT'
  config: ReportCardConfig
  primary: string
  baseFont: number
  gap: number
  domainColors: Record<string, string>
}) => {
  const enabled = (k: string) => config.sections.find((s) => s.key === k)?.enabled !== false

  if (!enabled(sectionKey)) return null

  const categories = data.assessments.filter((a) => a.kind === kind)
  if (!categories.length) return null

  const title = kind === 'AFFECTIVE' ? 'How I Am Growing - Social & Emotional' : 'How I Am Growing - Physical & Creative'

  return categories.map((category) => (
    <View key={category.id} style={{ marginTop: gap }}>
      {category.traits.map((trait, i) => (
        <LearningDomainCard
          key={`${category.id}-${trait.id}-${i}`}
          domain={category.name}
          traits={[{ name: trait.name, rating: trait.rating, label: trait.label, remark: trait.remark }]}
          primary={primary}
          accent={primary}
          baseFont={baseFont}
          gap={gap}
          domainColor={domainColors[category.name] || primary}
        />
      ))}
    </View>
  ))
}

const LearningStoryRemarks = ({ config, card, sectionKey, label, text, primary, baseFont, gap }: {
  config: ReportCardConfig
  card: RenderData['base']
  sectionKey: 'TEACHER_REMARKS' | 'PRINCIPAL_REMARKS'
  label: string
  text?: string | null
  primary: string
  baseFont: number
  gap: number
}) => {
  const enabled = (k: string) => config.sections.find((s) => s.key === k)?.enabled !== false

  if (!enabled(sectionKey)) return null
  if (sectionKey === 'TEACHER_REMARKS' && !config.teacherRemarks?.enabled) return null
  if (sectionKey === 'PRINCIPAL_REMARKS' && !config.principalRemarks?.enabled) return null

  const sectionTitle = sectionKey === 'TEACHER_REMARKS' ? "Teacher's Observations" : "Lead Teacher's Notes"

  return (
    <View style={{ marginTop: gap, backgroundColor: '#FDF8F3', borderRadius: 10, padding: 14, borderLeftWidth: 4, borderLeftColor: primary }}>
      <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 6 }}>{sectionTitle}</Text>
      <Text style={{ lineHeight: 1.5, color: INK }}>{text || 'No observation recorded yet.'}</Text>
    </View>
  )
}

const LearningStoryNextTerm = ({ config, primary, baseFont, gap }: {
  config: ReportCardConfig
  primary: string
  baseFont: number
  gap: number
}) => {
  if (!config.nextTerm?.enabled || !config.nextTerm.text) return null
  return (
    <View style={{ marginTop: gap, backgroundColor: '#FDF8F3', borderRadius: 10, padding: 14, borderLeftWidth: 4, borderLeftColor: '#F59E0B' }}>
      <Text style={{ fontSize: baseFont * 0.85, fontWeight: 700, color: primary, letterSpacing: 0.5, textTransform: 'uppercase', marginBottom: 6 }}>NEXT STEPS & HOME SUPPORT</Text>
      <Text style={{ lineHeight: 1.5, color: INK }}>{config.nextTerm.text}</Text>
    </View>
  )
}

export function EarlyYearsLearningStoryRenderer({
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
  const secondary = config.secondaryColor && config.secondaryColor !== '#6B7280' ? config.secondaryColor : '#A855F7'
  const accent = config.accentColor && config.accentColor !== '#0E7490' ? config.accentColor : '#F59E0B'
  const onPrimary = readableOn(primary)
  const gap = spacing(config.sectionSpacing)
  const baseFont = 8.5 * fontScale(config.fontSize)
  const loc = brand.localization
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

  const domainColors: Record<string, string> = {
    'Communication & Language': '#7C3AED',
    'Early Mathematics': '#F59E0B',
    'Physical Development': '#10B981',
    'Personal, Social & Emotional': '#EC4899',
    'Understanding the World': '#3B82F6',
    'Expressive Arts & Design': '#F97316',
  }

  const ordered = [...config.sections].filter((s) => s.enabled !== false && s.key !== 'FOOTER' && s.key !== 'WATERMARK' && s.key !== 'ACADEMIC_RESULTS' && s.key !== 'ACADEMIC_SUMMARY' && s.key !== 'GRADING_LEGEND')
    .sort((a, b) => a.order - b.order)

  return (
    <Document title={`Learning Story - ${studentName}`} author={schoolName} subject="Early Years Development Report">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        
        <LearningStoryHeader config={config} brand={brand} schoolName={schoolName} primary={primary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} />
        
        <LearningStoryChildProfile config={config} card={card} baseFont={baseFont} primary={primary} gap={gap} localization={loc} photoDataUrl={photoDataUrl} />
        
        {ordered.map((section) => {
          switch (section.key) {
            case 'SESSION_TERM':
              return <View key={section.key} style={{ marginTop: gap, textAlign: 'center', paddingVertical: 8, backgroundColor: primary, borderRadius: 8 }}>
                <Text style={{ color: onPrimary, fontWeight: 700, fontSize: baseFont * 1.2, letterSpacing: 1 }}>EARLY YEARS REPORT</Text>
                <Text style={{ color: onPrimary, opacity: 0.85, fontSize: baseFont, marginTop: 2 }}>{[card.term?.name, card.academicSession?.name].filter(Boolean).join('  •  ')}</Text>
              </View>
            case 'STUDENT_PROFILE':
              return null
            case 'AFFECTIVE_ASSESSMENT':
              return <LearningStoryAssessments key={section.key} data={data} kind="AFFECTIVE" sectionKey="AFFECTIVE_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} domainColors={domainColors} />
            case 'PSYCHOMOTOR_ASSESSMENT':
              return <LearningStoryAssessments key={section.key} data={data} kind="PSYCHOMOTOR" sectionKey="PSYCHOMOTOR_ASSESSMENT" config={config} primary={primary} baseFont={baseFont} gap={gap} domainColors={domainColors} />
            case 'TEACHER_REMARKS':
              return <LearningStoryRemarks key={section.key} config={config} card={card} sectionKey="TEACHER_REMARKS" label="Teacher's Observations" text={card.teacherRemark} primary={primary} baseFont={baseFont} gap={gap} />
            case 'PRINCIPAL_REMARKS':
              return <LearningStoryRemarks key={section.key} config={config} card={card} sectionKey="PRINCIPAL_REMARKS" label="Lead Teacher's Notes" text={card.principalRemark} primary={primary} baseFont={baseFont} gap={gap} />
            case 'ATTENDANCE':
              return <AttendanceDisplay key={section.key} config={config} card={card} primary={primary} secondary={secondary} onPrimary={onPrimary} baseFont={baseFont} gap={gap} title={titleOf('ATTENDANCE', 'Attendance')} />
            case 'SIGNATURES':
              return <SignaturesBlock key={section.key} config={config} card={card} brand={brand} snapshot={snapshot} fonts={fonts} signatoryImages={signatoryImages} primary={primary} baseFont={baseFont} gap={gap} />
            case 'STAMP':
              return <StampDisplay key={section.key} config={config} data={data} signatoryImages={signatoryImages} />
            case 'NEXT_TERM':
              return <LearningStoryNextTerm key={section.key} config={config} primary={primary} baseFont={baseFont} gap={gap} />
            case 'CUSTOM_SECTIONS':
              return enabled('CUSTOM_SECTIONS') ? (
                <View key={section.key}>
                  {data.customSections.map((cs) => (
                    <View key={cs.id} style={{ marginTop: gap, backgroundColor: '#FDF8F3', borderRadius: 10, padding: 14, borderLeftWidth: 4, borderLeftColor: primary }}>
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