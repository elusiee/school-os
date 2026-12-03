import { Document, Image, Page, StyleSheet, Text, View } from '@react-pdf/renderer'
import type { BrandConfig } from '@/features/settings/brand'
import { readableOn } from '@/features/settings/brand'
import { formatDate } from '@/lib/format'
import { buildColumns, flattenMetrics, formatScore, ordinal, scoreFor, teacherNameOf } from './model'
import { KeyValueTable, Section, type PdfFonts } from './report-card-document'
import type { RenderData, ReportCardConfig, CustomSection, CustomValue } from '@/lib/api/report-card-designer'

export interface ConfigReportCardContext {
  data: RenderData
  brand: BrandConfig
  schoolName: string
  className?: string
  termName?: string
  sessionName?: string
  fonts: PdfFonts
  signatoryImages: Record<string, string>
  photoDataUrl?: string
  templateKey?: string
}

const INK = '#0B1F1C', WHITE = '#ffffff'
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

/** One shared renderer for both the designer preview and the generated PDF. */
export function ConfigurableReportCardDocument({ data, brand, schoolName, className, termName, sessionName, fonts, signatoryImages, photoDataUrl }: ConfigReportCardContext) {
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
  const columns = buildColumns(subjects)
  const student = card.studentProfile
  const studentName = card.studentName || [student?.firstName, student?.lastName].filter(Boolean).join(' ') || '-'
  const term = card.term?.name ?? termName
  const session = card.academicSession?.name ?? sessionName
  const classNameText = [card.classSection?.className, card.classSection?.sectionName].filter(Boolean).join(' ') || className
  const draft = card.status !== 'FINALIZED'
  const snapshot = card.signatorySnapshot
  const snapshotText = (key: string) => typeof snapshot?.[key] === 'string' ? snapshot[key] as string : ''
  const teacher = snapshotText('teacherName') || teacherNameOf(card)
  const principal = snapshotText('headTeacherName') || brand.principalName.trim()
  const titleOf = (key: string, fallback: string) => {
    const section = config.sections.find((s) => s.key === key)
    return section?.title || SECTION_TITLES[key] || fallback
  }
  const enabled = (key: string) => config.sections.find((s) => s.key === key)?.enabled !== false
  const field = (key: string) => config.studentFields.includes(key)
  const summary = config.summaryFields
  const organizationIdentity = data.organizationIdentity
  const address = organizationIdentity?.address ?? card.organization?.address
  const contact = [organizationIdentity?.phone ?? card.organization?.phone, organizationIdentity?.email ?? card.organization?.email].filter(Boolean).join('  ·  ')
  const templateWatermarkText = config.watermark?.text?.trim()
  const watermarkText = templateWatermarkText || brand.assets.watermark.trim()
  const watermarkEnabled = templateWatermarkText
    ? config.watermark.enabled
    : brand.documents.reportCard.showWatermark
  const watermarkOpacity = Math.max(0.12, config.watermark.opacity ?? 0.12)
  const watermarkTop = config.watermark.placement === 'TOP_RIGHT'
    ? 48
    : config.orientation === 'LANDSCAPE' ? 230 : 340
  const present = card.totalPresent ?? 0, absent = card.totalAbsent ?? 0, late = card.totalLate ?? 0, excused = card.totalExcused ?? 0
  const hasAttendance = present + absent + late + excused > 0 || card.attendanceRatePercentage != null
  const skills = flattenMetrics(card.coscholasticSkills)
  const metrics = flattenMetrics(card.performanceMetrics)

  const styles = StyleSheet.create({
    page: {
      paddingTop: 30, paddingBottom: 48, paddingHorizontal: config.margin === 'WIDE' ? 46 : config.margin === 'COMPACT' ? 22 : 32,
      fontFamily: fonts.body, fontSize: baseFont, color: INK,
    },
    cell: { paddingVertical: 4, paddingHorizontal: 4 },
    row: { flexDirection: 'row', alignItems: 'center' },
    label: { fontSize: baseFont * 0.8, color: '#6b7280', textTransform: 'uppercase', letterSpacing: 0.5 },
  })

  const renderSchoolHeader = () => {
    const logoNode = brand.documents.reportCard.showLogo && config.schoolIdentity?.showLogo !== false && config.logoPlacement !== 'NONE' && brand.assets.logo
      ? <Image src={brand.assets.logo} style={{ width: 54, height: 54, objectFit: 'contain' }} />
      : null
    const centered = config.logoPlacement === 'CENTER'
    const identityBlock = (
      <View style={{ flex: centered ? undefined : 1, alignItems: config.headerStyle === 'CENTERED' || centered ? 'center' : 'flex-start' }}>
        {config.schoolIdentity?.showName !== false ? <Text style={{ fontSize: baseFont * 2, fontWeight: 700, color: primary }}>{schoolName}</Text> : null}
        {brand.documents.reportCard.showSchoolMotto && config.schoolIdentity?.showMotto !== false && brand.school.motto ? <Text style={{ fontSize: baseFont, color: '#6b7280' }}>{brand.school.motto}</Text> : null}
        {config.schoolIdentity?.showAddress !== false && address ? <Text style={{ fontSize: baseFont * 0.88, color: '#6b7280', marginTop: 2 }}>{address}</Text> : null}
        {config.schoolIdentity?.showContact !== false && contact ? <Text style={{ fontSize: baseFont * 0.88, color: '#6b7280', marginTop: 2 }}>{contact}</Text> : null}
      </View>
    )
    return (
      <>
        {config.headerStyle === 'BANNER' && <View style={{ height: 6, backgroundColor: primary, borderRadius: 3, marginBottom: gap }} />}
        {centered ? (
          <View style={{ alignItems: 'center', gap: 6 }}>
            {logoNode}
            {identityBlock}
          </View>
        ) : (
          <View style={[styles.row, { gap: 10, alignItems: config.headerStyle === 'CENTERED' ? 'center' : 'flex-start' }]}>
            {config.logoPlacement === 'RIGHT' ? null : logoNode}
            {identityBlock}
            {config.logoPlacement === 'RIGHT' ? logoNode : null}
          </View>
        )}
      </>
    )
  }

  const renderSessionTerm = () => (
    <View style={{ marginTop: gap, backgroundColor: primary, borderRadius: 3, paddingVertical: 5, flexDirection: 'row', justifyContent: 'center', gap: 8 }}>
      <Text style={{ color: onPrimary, fontWeight: 700, fontSize: baseFont * 1.15, letterSpacing: 1 }}>TERMINAL REPORT CARD</Text>
      {(term || session) && <Text style={{ color: onPrimary, fontSize: baseFont }}>{[term, session].filter(Boolean).join('  ·  ')}</Text>}
    </View>
  )

  const renderStudent = () => (
    <View style={{ marginTop: gap, flexDirection: 'row', borderWidth: bordered ? 1 : 0.75, borderColor: secondary }}>
      <View style={{ flex: 1.6, padding: 8, gap: 3 }}>
        {field('NAME') && <Text style={{ fontSize: baseFont * 1.4, fontWeight: 700 }}>{studentName}</Text>}
        {field('ADMISSION_NUMBER') && <Text style={{ color: '#6b7280' }}>Admission no. <Text style={{ color: INK, fontWeight: 600 }}>{card.admissionNumber || student?.admissionNumber || '-'}</Text></Text>}
        {field('CLASS') && <Text style={{ color: '#6b7280' }}>Class <Text style={{ color: INK, fontWeight: 600 }}>{classNameText || '-'}</Text></Text>}
        {field('GENDER') && <Text style={{ color: '#6b7280' }}>Gender <Text style={{ color: INK, fontWeight: 600 }}>{student?.gender ? student.gender.charAt(0) + student.gender.slice(1).toLowerCase() : '-'}</Text></Text>}
        {field('DATE_OF_BIRTH') && <Text style={{ color: '#6b7280' }}>Date of birth <Text style={{ color: INK, fontWeight: 600 }}>{formatDate(student?.dateOfBirth, loc)}</Text></Text>}
        {field('SESSION') && <Text style={{ color: '#6b7280' }}>Session <Text style={{ color: INK, fontWeight: 600 }}>{session || '-'}</Text></Text>}
        {field('TERM') && <Text style={{ color: '#6b7280' }}>Term <Text style={{ color: INK, fontWeight: 600 }}>{term || '-'}</Text></Text>}
      </View>
      {photoDataUrl ? <Image src={photoDataUrl} style={{ width: 58, height: 70, objectFit: 'cover', margin: 6 }} /> : null}
    </View>
  )

  const renderSummary = () => {
    const rows: { label: string; value: string }[] = []
    if (summary.includes('TOTAL')) rows.push({ label: 'Total score', value: formatScore(card.totalScore) })
    if (summary.includes('AVERAGE')) rows.push({ label: 'Average', value: formatScore(card.averageScore) })
    if (summary.includes('PERCENTAGE') && card.averageScore != null) rows.push({ label: 'Percentage', value: `${formatScore(card.averageScore)}%` })
    if (summary.includes('POSITION')) rows.push({ label: 'Position', value: card.position != null ? ordinal(card.position) : '-' })
    if (summary.includes('CLASS_SIZE') && data.classSize != null) rows.push({ label: 'Class size', value: String(data.classSize) })
    if (summary.includes('SUBJECT_COUNT')) rows.push({ label: 'Subjects', value: String(subjects.length) })
    if (summary.includes('GPA') && card.gpa != null) rows.push({ label: 'GPA', value: formatScore(card.gpa) })
    return rows.length ? <View style={{ marginTop: gap }}><KeyValueTable rows={rows} color={accent} /></View> : null
  }

  const renderResults = () => (
    <Section title={titleOf('ACADEMIC_RESULTS', 'Academic performance')} color={primary} style={{ marginTop: gap }}>
      {subjects.length === 0 ? <Text style={{ color: '#6b7280' }}>No subject results have been recorded for this term.</Text> : (
        <View style={{ borderWidth: bordered ? 1 : 0.75, borderColor: secondary }}>
          <View style={[styles.row, { backgroundColor: primary }]} fixed>
            <Text style={[styles.cell, { flex: 2.4, color: onPrimary, fontWeight: 700 }]}>Subject</Text>
            {config.academicResults?.showAssessments !== false && columns.map((c) => (
              <Text key={c.name} style={[styles.cell, { flex: 1, color: onPrimary, fontWeight: 700, textAlign: 'center', fontSize: baseFont * 0.88 }]}>{c.name}</Text>
            ))}
            {config.academicResults?.showTotal !== false && <Text style={[styles.cell, { flex: 1.1, color: onPrimary, fontWeight: 700, textAlign: 'center' }]}>Total</Text>}
            {config.academicResults?.showGrade !== false && <Text style={[styles.cell, { flex: 0.9, color: onPrimary, fontWeight: 700, textAlign: 'center' }]}>Grade</Text>}
            {config.academicResults?.showRemark && <Text style={[styles.cell, { flex: 1.3, color: onPrimary, fontWeight: 700, textAlign: 'center' }]}>Remark</Text>}
          </View>
          {subjects.map((sub, i) => (
            <View key={`${sub.subjectName}-${i}`} wrap={false} style={[styles.row, { backgroundColor: striped && i % 2 ? '#F4FAF9' : WHITE }]}>
              <Text style={[styles.cell, { flex: 2.4, fontWeight: 600 }]}>{sub.subjectName ?? '-'}</Text>
              {config.academicResults?.showAssessments !== false && columns.map((c) => (
                <Text key={c.name} style={[styles.cell, { flex: 1, textAlign: 'center' }]}>{formatScore(scoreFor(sub, c.name)?.scoreEarned, 1)}</Text>
              ))}
              {config.academicResults?.showTotal !== false && <Text style={[styles.cell, { flex: 1.1, textAlign: 'center', fontWeight: 700 }]}>{formatScore(sub.weightedTotal, 1)}</Text>}
              {config.academicResults?.showGrade !== false && <Text style={[styles.cell, { flex: 0.9, textAlign: 'center', fontWeight: 700, color: primary }]}>{sub.gradeLabel || '-'}</Text>}
              {config.academicResults?.showRemark && <Text style={[styles.cell, { flex: 1.3 }]}>{formatGradeRemark(sub.gradeLabel)}</Text>}
            </View>
          ))}
        </View>
      )}
    </Section>
  )

  const renderLegend = () => {
    if (!config.gradingLegend?.enabled || data.gradingLegend.length === 0) return null
    const rows = data.gradingLegend.map((g) => ({
      label: g.grade,
      value: [config.gradingLegend.showRange ? `${formatScore(g.min, 1)}–${formatScore(g.max, 1)}` : '',
        config.gradingLegend.showDescription ? (g.description || g.name || '') : ''].filter(Boolean).join('  '),
    }))
    return <Section title={titleOf('GRADING_LEGEND', 'Grading scale')} color={primary} style={{ marginTop: gap }}><KeyValueTable rows={rows} color={accent} /></Section>
  }

  const renderAttendance = () => {
    if (!config.attendance?.enabled || !hasAttendance) return null
    const cells = [
      ...(config.attendance.showDays ? [['Present', present], ['Absent', absent], ['Late', late], ['Excused', excused]] : []),
    ]
    return (
      <Section title={titleOf('ATTENDANCE', 'Attendance')} color={primary} style={{ marginTop: gap }}>
        <View style={styles.row}>
          {cells.map(([label, n]) => (
            <View key={String(label)} style={{ flex: 1, borderWidth: 0.75, borderColor: secondary, padding: 6, alignItems: 'center' }}>
              <Text style={{ fontSize: baseFont * 1.5, fontWeight: 700 }}>{String(n)}</Text><Text style={styles.label}>{String(label)}</Text>
            </View>
          ))}
          {config.attendance.showRate && <View style={{ flex: 1.2, borderRadius: 3, padding: 6, alignItems: 'center', backgroundColor: primary }}>
            <Text style={{ fontSize: baseFont * 1.5, fontWeight: 700, color: onPrimary }}>{card.attendanceRatePercentage != null ? `${formatScore(card.attendanceRatePercentage, 1)}%` : '-'}</Text>
            <Text style={{ fontSize: baseFont * 0.8, color: onPrimary }}>Attendance rate</Text>
          </View>}
        </View>
      </Section>
    )
  }

  const renderAssessments = (kind: string, key: string) => {
    const categories = data.assessments.filter((a) => a.kind === kind)
    if (!categories.length || !enabled(key)) return null
    return categories.map((category) => (
      <Section key={category.id} title={category.name} color={primary} style={{ marginTop: gap }}>
        <KeyValueTable rows={category.traits.map((t) => ({ label: t.name, value: t.label || t.rating || '-' }))} color={primary} />
      </Section>
    ))
  }

  const renderRemarks = (key: string, label: string, text?: string | null) => {
    if (!enabled(key) || !config[key === 'TEACHER_REMARKS' ? 'teacherRemarks' : 'principalRemarks']?.enabled) return null
    return (
      <View key={key} style={{ borderWidth: 0.75, borderColor: secondary, borderRadius: 3, padding: 7, marginTop: 5, minHeight: 34 }}>
        <Text style={styles.label}>{titleOf(key, label)}</Text>
        <Text style={{ lineHeight: 1.35 }}>{text || 'No remark recorded.'}</Text>
      </View>
    )
  }

  const renderSignatures = () => {
    if (!enabled('SIGNATURES')) return null
    const signatures = config.signatures.filter((s) => s.enabled !== false)
    return (
      <View style={{ marginTop: gap + 6, flexDirection: config.signatureLayout === 'STACKED' ? 'column' : 'row', gap: 24 }} wrap={false}>
        {signatures.map((sig) => {
          const isTeacher = sig.role === 'CLASS_TEACHER'
          const isPrincipal = sig.role === 'PRINCIPAL' || sig.role === 'HEAD_TEACHER'
          const name = isTeacher ? teacher : isPrincipal ? principal : ''
          const assetId = isTeacher ? snapshotText('teacherSignatureAssetId') : isPrincipal ? snapshotText('headTeacherSignatureAssetId') : ''
          const scriptSize = name.length > 22 ? 16 : 19
          return (
            <View key={sig.role} style={{ flex: 1, alignItems: 'center' }}>
              <View style={{ minHeight: 34, paddingBottom: 2, justifyContent: 'flex-end', alignItems: 'center' }}>
                {assetId && signatoryImages[assetId] ? <Image src={signatoryImages[assetId]} style={{ width: 120, height: 30, objectFit: 'contain' }} />
                  : name ? <Text style={{ fontFamily: fonts.script, fontSize: scriptSize, lineHeight: 1.15, textAlign: 'center' }}>{name}</Text> : null}
              </View>
              <View style={{ alignSelf: 'stretch', borderTopWidth: 0.75, borderTopColor: INK, marginTop: 2, paddingTop: 3, alignItems: 'center' }}>
                <Text style={{ fontWeight: 600 }}>{name || ' '}</Text>
                <Text style={{ fontSize: baseFont * 0.85, color: '#6b7280' }}>{sig.label}</Text>
              </View>
            </View>
          )
        })}
      </View>
    )
  }

  const renderCustom = () => {
    if (!enabled('CUSTOM_SECTIONS')) return null
    const values = [...data.customValues, ...Object.entries(data.staticValues).map(([sectionId, vals]) => ({ sectionId, values: vals } as CustomValue))]
    return data.customSections.map((section) => (
      <Section key={section.id} title={section.heading || section.name} color={primary} style={{ marginTop: gap }}>
        {renderCustomFields(section, values)}
      </Section>
    ))
  }

  const renderSection = (key: string) => {
    switch (key) {
      case 'SCHOOL_HEADER': return renderSchoolHeader()
      case 'SESSION_TERM': return renderSessionTerm()
      case 'STUDENT_PROFILE': return renderStudent()
      case 'ACADEMIC_RESULTS': return renderResults()
      case 'ACADEMIC_SUMMARY': return renderSummary()
      case 'GRADING_LEGEND': return renderLegend()
      case 'ATTENDANCE': return renderAttendance()
      case 'AFFECTIVE_ASSESSMENT': return renderAssessments('AFFECTIVE', 'AFFECTIVE_ASSESSMENT')
      case 'PSYCHOMOTOR_ASSESSMENT': return renderAssessments('PSYCHOMOTOR', 'PSYCHOMOTOR_ASSESSMENT')
      case 'TEACHER_REMARKS': return renderRemarks('TEACHER_REMARKS', 'Class teacher remark', card.teacherRemark)
      case 'PRINCIPAL_REMARKS': return renderRemarks('PRINCIPAL_REMARKS', 'Principal remark', card.principalRemark)
      case 'SIGNATURES': return renderSignatures()
      case 'STAMP': {
        const id = snapshotText('schoolStampAssetId') || data.schoolStampAssetId
        return enabled('STAMP') && config.stamp?.enabled !== false && config.stamp?.showImage !== false && id && signatoryImages[id]
          ? <View style={{ alignItems: 'center', marginTop: 10 }}><Image src={signatoryImages[id]} style={{ width: 112, height: 86, objectFit: 'contain' }} /></View>
          : null
      }
      case 'NEXT_TERM': return config.nextTerm?.enabled && config.nextTerm.text
        ? <Section title={titleOf('NEXT_TERM', 'Next term information')} color={primary} style={{ marginTop: gap }}><Text>{config.nextTerm.text}</Text></Section>
        : null
      case 'CUSTOM_SECTIONS': return renderCustom()
      case 'FOOTER': return null
      case 'WATERMARK': return null
      default: return null
    }
  }

  const ordered = [...config.sections].filter((s) => s.enabled !== false && s.key !== 'FOOTER' && s.key !== 'WATERMARK')
    .sort((a, b) => a.order - b.order)

  return (
    <Document title={`Report card - ${studentName}`} author={schoolName} subject="Terminal report card">
      <Page size={config.pageSize} orientation={config.orientation === 'LANDSCAPE' ? 'landscape' : 'portrait'} style={styles.page}>
        {draft && <Text style={{ marginBottom: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: baseFont }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}
        {ordered.map((section) => <View key={section.key}>{renderSection(section.key)}</View>)}
        {watermarkEnabled && watermarkText ? (
          <View fixed style={{ position: 'absolute', top: watermarkTop, left: 0, right: 0, alignItems: config.watermark.placement === 'TOP_RIGHT' ? 'flex-end' : 'center', paddingHorizontal: 20 }}>
            <Text style={{ fontSize: 56, fontWeight: 700, color: primary, opacity: watermarkOpacity, transform: 'rotate(-30deg)', textAlign: 'center', letterSpacing: 1.5 }}>{watermarkText.toUpperCase()}</Text>
          </View>
        ) : null}
        {config.footer?.enabled !== false && (
          <View fixed style={{ position: 'absolute', bottom: 20, left: 32, right: 32, flexDirection: 'row', justifyContent: 'space-between', borderTopWidth: 0.5, borderTopColor: secondary, paddingTop: 5 }}>
            <Text style={{ fontSize: baseFont * 0.8, color: '#6b7280' }}>{[config.footer?.text, schoolName, studentName].filter(Boolean).join('  ·  ')}</Text>
            {config.footer?.showPageNumber !== false ? <Text style={{ fontSize: baseFont * 0.8, color: '#6b7280' }} render={({ pageNumber, totalPages }) => `Page ${pageNumber} of ${totalPages}`} /> : null}
          </View>
        )}
      </Page>
    </Document>
  )
}

function formatGradeRemark(grade?: string | null): string {
  return grade ? `Grade ${grade}` : '-'
}

function renderCustomFields(section: CustomSection, values: { sectionId: string; values: Record<string, unknown> }[]) {
  const row = values.find((v) => v.sectionId === section.id)
  const rows = section.fields.filter((f) => f.visible !== false).map((field) => {
    const value = row?.values?.[field.key]
    return { label: field.label, value: value == null ? '-' : Array.isArray(value) ? value.map((v) => JSON.stringify(v)).join(' ') : String(value) }
  })
  return rows.length ? <KeyValueTable rows={rows} color="#0B1F1C" /> : null
}
