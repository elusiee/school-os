import { Document, Image, Page, StyleSheet, Text, View } from '@react-pdf/renderer'
import type { ReportCardResponse } from '@/lib/api/generated/model'
import type { BrandConfig } from '@/features/settings/brand'
import { readableOn } from '@/features/settings/brand'
import { formatDate } from '@/lib/format'
import { buildColumns, flattenMetrics, formatScore, ordinal, scoreFor, teacherNameOf } from './model'

export interface PdfFonts { body: string | string[]; script: string | string[] }
export type ReportCardWithSignatories = ReportCardResponse & { signatorySnapshot?: Record<string, unknown> | null }

export interface ReportCardContext {
  card: ReportCardWithSignatories
  brand: BrandConfig
  schoolName: string
  className?: string
  termName?: string
  sessionName?: string
  fonts: PdfFonts
  signatoryImages: Record<string, string>
}

const INK = '#0B1F1C', MUTED = '#6b7280', LINE = '#d9dde4', SOFT = '#F4FAF9'

export function Section({ title, color, children, style }: { title: string; color: string; children: React.ReactNode; style?: React.ComponentProps<typeof View>['style'] }) {
  return (
    <View style={[{ marginTop: 12 }, style]} wrap={false}>
      <Text style={{ fontSize: 8, fontWeight: 700, letterSpacing: 1, color, textTransform: 'uppercase', marginBottom: 4 }}>{title}</Text>
      {children}
    </View>
  )
}

export function KeyValueTable({ rows, color }: { rows: { label: string; value: string }[]; color: string }) {
  return (
    <View style={{ borderWidth: 0.75, borderColor: LINE, borderRadius: 3 }}>
      {rows.map((r, i) => (
        <View key={r.label} style={{ flexDirection: 'row', backgroundColor: i % 2 ? SOFT : '#fff', paddingVertical: 3.5, paddingHorizontal: 6 }}>
          <Text style={{ flex: 1.4, color: INK }}>{r.label}</Text>
          <Text style={{ flex: 1, fontWeight: 600, color, textAlign: 'right' }}>{r.value}</Text>
        </View>
      ))}
    </View>
  )
}

export function ReportCardDocument({ card, brand, schoolName, className: classFallback, termName: termFallback, sessionName: sessionFallback, fonts, signatoryImages }: ReportCardContext) {
  // The report card names its own term and session. The backend sends only the section id, so the class name is passed in.
  const className = classFallback
  const termName = card.term?.name ?? termFallback
  const sessionName = card.academicSession?.name ?? sessionFallback
  const primary = brand.theme.primaryColor
  const onPrimary = readableOn(primary)
  const rc = brand.documents.reportCard
  const loc = brand.localization
  const subjects = card.subjects ?? []
  const columns = buildColumns(subjects)
  const student = card.studentProfile
  const studentName = card.studentName || [student?.firstName, student?.lastName].filter(Boolean).join(' ') || '-'
  const org = card.organization
  const contact = [org?.address, org?.phone, org?.email].filter(Boolean).join('  ·  ')
  const skills = flattenMetrics(card.coscholasticSkills)
  const metrics = flattenMetrics(card.performanceMetrics)
  const draft = card.status !== 'FINALIZED'
  const snapshot = card.signatorySnapshot
  const snapshotText = (key: string) => typeof snapshot?.[key] === 'string' ? snapshot[key] as string : ''
  const snapshotAsset = (key: string) => typeof snapshot?.[key] === 'string' ? snapshot[key] as string : ''
  const teacher = snapshotText('teacherName') || teacherNameOf(card)
  const principal = snapshotText('headTeacherName') || brand.principalName.trim()
  const teacherAssetId = snapshotAsset('teacherSignatureAssetId')
  const headTeacherAssetId = snapshotAsset('headTeacherSignatureAssetId')
  const stampAssetId = snapshotAsset('schoolStampAssetId')
  const teacherTitle = snapshotText('teacherTitle') || 'Class teacher'
  const headTeacherTitle = snapshotText('headTeacherTitle') || 'Principal'
  const issuedAt = snapshotText('finalizedAt') || card.generatedAt
  const present = card.totalPresent ?? 0, absent = card.totalAbsent ?? 0, late = card.totalLate ?? 0, excused = card.totalExcused ?? 0
  const hasAttendance = present + absent + late + excused > 0 || card.attendanceRatePercentage != null

  const s = StyleSheet.create({
    page: { paddingTop: 30, paddingBottom: 46, paddingHorizontal: 32, fontFamily: fonts.body, fontSize: 8.5, color: INK },
    cell: { paddingVertical: 4, paddingHorizontal: 4 },
  })
  const summary = [
    { label: 'Total score', value: formatScore(card.totalScore) },
    { label: 'Average', value: card.averageScore != null ? `${formatScore(card.averageScore)}` : '-' },
    ...(card.gpa != null ? [{ label: 'GPA', value: formatScore(card.gpa) }] : []),
    { label: 'Position', value: card.position != null ? ordinal(card.position) : '-' },
  ]

  return (
    <Document title={`Report card - ${studentName}`} author={schoolName} subject="Terminal report card">
      <Page size="A4" style={s.page}>
        {rc.showWatermark && brand.assets.watermark.trim() !== '' && (
          <View fixed style={{ position: 'absolute', top: 330, left: 0, right: 0, alignItems: 'center' }}>
            <Text style={{ fontSize: 34, fontWeight: 700, color: primary, opacity: 0.07, transform: 'rotate(-30deg)', textAlign: 'center' }}>{brand.assets.watermark}</Text>
          </View>
        )}

        {/* Header */}
        <View style={{ height: 6, backgroundColor: primary, borderRadius: 3, marginBottom: 10 }} />
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 12 }}>
          {rc.showLogo && brand.assets.logo ? <Image src={brand.assets.logo} style={{ width: 54, height: 54, objectFit: 'contain' }} /> : null}
          <View style={{ flex: 1, alignItems: rc.showLogo && brand.assets.logo ? 'flex-start' : 'center' }}>
            <Text style={{ fontSize: 17, fontWeight: 700, color: primary }}>{schoolName}</Text>
            {rc.showSchoolMotto && brand.school.motto ? <Text style={{ fontSize: 8.5, color: MUTED, marginTop: 1.5 }}>{brand.school.motto}</Text> : null}
            {contact ? <Text style={{ fontSize: 7.5, color: MUTED, marginTop: 2 }}>{contact}</Text> : null}
          </View>
        </View>
        <View style={{ marginTop: 10, backgroundColor: primary, borderRadius: 3, paddingVertical: 5, flexDirection: 'row', justifyContent: 'center', alignItems: 'center', gap: 8 }}>
          <Text style={{ color: onPrimary, fontWeight: 700, fontSize: 10, letterSpacing: 1.5 }}>TERMINAL REPORT CARD</Text>
          {(termName || sessionName) && <Text style={{ color: onPrimary, fontSize: 8.5 }}>{[termName, sessionName].filter(Boolean).join('  ·  ')}</Text>}
        </View>
        {draft && <Text style={{ marginTop: 4, textAlign: 'center', color: '#b42318', fontWeight: 700, fontSize: 8 }}>DRAFT. NOT YET FINALIZED. DO NOT ISSUE.</Text>}

        {/* Student */}
        <View style={{ marginTop: 10, flexDirection: 'row', borderWidth: 0.75, borderColor: LINE, borderRadius: 3 }}>
          <View style={{ flex: 1.6, padding: 8, gap: 3 }}>
            <Text style={{ fontSize: 12, fontWeight: 700 }}>{studentName}</Text>
            <Text style={{ color: MUTED }}>Admission no. <Text style={{ color: INK, fontWeight: 600 }}>{card.admissionNumber || student?.admissionNumber || '-'}</Text></Text>
            <Text style={{ color: MUTED }}>Class <Text style={{ color: INK, fontWeight: 600 }}>{className || '-'}</Text></Text>
            <Text style={{ color: MUTED }}>Gender <Text style={{ color: INK, fontWeight: 600 }}>{student?.gender ? student.gender.charAt(0) + student.gender.slice(1).toLowerCase() : '-'}</Text>   Date of birth <Text style={{ color: INK, fontWeight: 600 }}>{formatDate(student?.dateOfBirth, loc)}</Text></Text>
          </View>
          <View style={{ flex: 1.4, flexDirection: 'row', flexWrap: 'wrap', borderLeftWidth: 0.75, borderLeftColor: LINE }}>
            {summary.map((m, i) => (
              <View key={m.label} style={{ width: '50%', padding: 7, borderBottomWidth: i < summary.length - 2 ? 0.75 : 0, borderBottomColor: LINE, borderRightWidth: i % 2 === 0 ? 0.75 : 0, borderRightColor: LINE }}>
                <Text style={{ fontSize: 7, color: MUTED, textTransform: 'uppercase', letterSpacing: 0.6 }}>{m.label}</Text>
                <Text style={{ fontSize: 13, fontWeight: 700, color: primary, marginTop: 1 }}>{m.value}</Text>
              </View>
            ))}
          </View>
        </View>

        {/* Results */}
        <Section title="Academic performance" color={primary}>
          {subjects.length === 0 ? <Text style={{ color: MUTED }}>No subject results have been recorded for this term.</Text> : (
            <View style={{ borderWidth: 0.75, borderColor: LINE, borderRadius: 3 }}>
              <View style={{ flexDirection: 'row', backgroundColor: primary }} fixed>
                <Text style={[s.cell, { flex: 2.4, color: onPrimary, fontWeight: 700 }]}>Subject</Text>
                {columns.map((c) => (
                  <Text key={c.name} style={[s.cell, { flex: 1, color: onPrimary, fontWeight: 700, textAlign: 'center', fontSize: 7.5 }]}>{c.name}{c.weight != null ? `\n(${formatScore(c.weight, 1)}%)` : ''}</Text>
                ))}
                <Text style={[s.cell, { flex: 1.1, color: onPrimary, fontWeight: 700, textAlign: 'center' }]}>Total</Text>
                <Text style={[s.cell, { flex: 0.9, color: onPrimary, fontWeight: 700, textAlign: 'center' }]}>Grade</Text>
              </View>
              {subjects.map((sub, i) => (
                <View key={sub.subjectName ?? i} wrap={false} style={{ flexDirection: 'row', backgroundColor: i % 2 ? SOFT : '#fff', alignItems: 'center' }}>
                  <Text style={[s.cell, { flex: 2.4, fontWeight: 600 }]}>{sub.subjectName ?? '-'}</Text>
                  {columns.map((c) => <Text key={c.name} style={[s.cell, { flex: 1, textAlign: 'center' }]}>{formatScore(scoreFor(sub, c.name)?.scoreEarned, 1)}</Text>)}
                  <Text style={[s.cell, { flex: 1.1, textAlign: 'center', fontWeight: 700 }]}>{formatScore(sub.weightedTotal, 1)}</Text>
                  <Text style={[s.cell, { flex: 0.9, textAlign: 'center', fontWeight: 700, color: primary }]}>{sub.gradeLabel || '-'}</Text>
                </View>
              ))}
            </View>
          )}
        </Section>

        {/* Attendance */}
        {hasAttendance && (
          <Section title="Attendance" color={primary}>
            <View style={{ flexDirection: 'row', gap: 6 }}>
              {[['Present', present], ['Absent', absent], ['Late', late], ['Excused', excused]].map(([label, n]) => (
                <View key={String(label)} style={{ flex: 1, borderWidth: 0.75, borderColor: LINE, borderRadius: 3, padding: 6, alignItems: 'center' }}>
                  <Text style={{ fontSize: 13, fontWeight: 700 }}>{String(n)}</Text><Text style={{ fontSize: 7, color: MUTED, textTransform: 'uppercase' }}>{String(label)}</Text>
                </View>
              ))}
              <View style={{ flex: 1.2, borderRadius: 3, padding: 6, alignItems: 'center', backgroundColor: primary }}>
                <Text style={{ fontSize: 13, fontWeight: 700, color: onPrimary }}>{card.attendanceRatePercentage != null ? `${formatScore(card.attendanceRatePercentage, 1)}%` : '-'}</Text><Text style={{ fontSize: 7, color: onPrimary, textTransform: 'uppercase' }}>Attendance rate</Text>
              </View>
            </View>
          </Section>
        )}

        {/* Skills and statistics: only the sections that have data */}
        {(skills.length > 0 || metrics.length > 0) && (
          <View style={{ flexDirection: 'row', gap: 10 }} wrap={false}>
            {skills.length > 0 && <Section title="Skills and conduct" color={primary} style={{ flex: 1 }}><KeyValueTable rows={skills} color={primary} /></Section>}
            {metrics.length > 0 && <Section title="Class statistics" color={primary} style={{ flex: 1 }}><KeyValueTable rows={metrics} color={primary} /></Section>}
          </View>
        )}

        {/* Remarks */}
        <Section title="Remarks" color={primary}>
          {[["Class teacher's remark", card.teacherRemark], ["Principal's remark", card.principalRemark]].map(([label, text]) => (
            <View key={label} style={{ borderWidth: 0.75, borderColor: LINE, borderRadius: 3, padding: 7, marginBottom: 5, minHeight: 34 }}>
              <Text style={{ fontSize: 7, color: MUTED, textTransform: 'uppercase', letterSpacing: 0.6, marginBottom: 2 }}>{label}</Text>
              <Text style={{ color: text ? INK : MUTED, lineHeight: 1.35 }}>{text || 'No remark recorded.'}</Text>
            </View>
          ))}
        </Section>

        <View style={{ marginTop: 16, flexDirection: 'row', gap: 30 }} wrap={false}>
          {[[teacherTitle, teacher, teacherAssetId], [headTeacherTitle, principal, headTeacherAssetId]].map(([role, name, assetId]) => (
            <View key={role} style={{ flex: 1, alignItems: 'center' }}>
              <View style={{ minHeight: 34, paddingBottom: 2, justifyContent: 'flex-end', alignItems: 'center' }}>
                {assetId && signatoryImages[assetId] ? <Image src={signatoryImages[assetId]} style={{ width: 130, height: 32, objectFit: 'contain' }} /> : name ? <Text style={{ fontFamily: fonts.script, fontSize: name.length > 22 ? 17 : 20, lineHeight: 1.15, color: '#1f2a44', textAlign: 'center' }}>{name}</Text> : null}
              </View>
              <View style={{ alignSelf: 'stretch', borderTopWidth: 0.75, borderTopColor: INK, marginTop: 2, paddingTop: 3, alignItems: 'center' }}>
                <Text style={{ fontWeight: 600 }}>{name || ' '}</Text>
                <Text style={{ fontSize: 7.5, color: MUTED }}>{role}</Text>
              </View>
            </View>
          ))}
        </View>
        {stampAssetId && signatoryImages[stampAssetId] ? <View style={{ alignItems: 'center', marginTop: 8 }}><Image src={signatoryImages[stampAssetId]} style={{ width: 112, height: 86, objectFit: 'contain' }} /></View> : null}

        <View fixed style={{ position: 'absolute', bottom: 20, left: 32, right: 32, flexDirection: 'row', justifyContent: 'space-between', borderTopWidth: 0.5, borderTopColor: LINE, paddingTop: 5 }}>
          <Text style={{ fontSize: 7, color: MUTED }}>{schoolName}  ·  {studentName}  ·  Issued {formatDate(issuedAt, loc)}</Text>
          <Text style={{ fontSize: 7, color: MUTED }} render={({ pageNumber, totalPages }) => `Page ${pageNumber} of ${totalPages}`} />
        </View>
      </Page>
    </Document>
  )
}
