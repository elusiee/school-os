import { View, Text } from '@react-pdf/renderer'
import { Section } from './Section'
import { buildColumns, formatScore, scoreFor } from '../model'
import type { ReportCardConfig, RenderData } from '@/lib/api/report-card-designer'

export interface AcademicResultsTableProps {
  config: ReportCardConfig
  card: RenderData['base']
  baseFont: number
  primary: string
  secondary: string
  onPrimary: string
  striped: boolean
  bordered: boolean
  gap: number
  title?: string
}

export function AcademicResultsTable({ config, card, baseFont, primary, secondary, onPrimary, striped, bordered, gap, title }: AcademicResultsTableProps) {
  const subjects = card.subjects ?? []
  const columns = buildColumns(subjects)

  const sectionTitle = title || (config.sections.find((s) => s.key === 'ACADEMIC_RESULTS')?.title) || 'Academic performance'

  return (
    <Section title={sectionTitle} color={primary} style={{ marginTop: gap }}>
      {subjects.length === 0 ? (
        <Text style={{ color: '#6b7280' }}>No subject results have been recorded for this term.</Text>
      ) : (
        <View style={{ borderWidth: bordered ? 1 : 0.75, borderColor: secondary }}>
          <View style={{ flexDirection: 'row', backgroundColor: primary }} fixed>
            <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 2.4, color: onPrimary, fontWeight: 700 }}>Subject</Text>
            {config.academicResults?.showAssessments !== false && columns.map((c) => (
              <Text key={c.name} style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1, color: onPrimary, fontWeight: 700, textAlign: 'center', fontSize: baseFont * 0.88 }}>{c.name}</Text>
            ))}
            {config.academicResults?.showTotal !== false && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1.1, color: onPrimary, fontWeight: 700, textAlign: 'center' }}>Total</Text>}
            {config.academicResults?.showGrade !== false && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 0.9, color: onPrimary, fontWeight: 700, textAlign: 'center' }}>Grade</Text>}
            {config.academicResults?.showRemark && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1.3, color: onPrimary, fontWeight: 700, textAlign: 'center' }}>Remark</Text>}
            {config.academicResults?.showTeacher && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1.2, color: onPrimary, fontWeight: 700, textAlign: 'center', fontSize: baseFont * 0.88 }}>Teacher</Text>}
          </View>
          {subjects.map((sub, i) => (
            <View key={`${sub.subjectName}-${i}`} wrap={false} style={{ flexDirection: 'row', backgroundColor: striped && i % 2 ? '#F4FAF9' : '#fff' }}>
              <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 2.4, fontWeight: 600 }}>{sub.subjectName ?? '-'}</Text>
              {config.academicResults?.showAssessments !== false && columns.map((c) => (
                <Text key={c.name} style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1, textAlign: 'center' }}>{formatScore(scoreFor(sub, c.name)?.scoreEarned, 1)}</Text>
              ))}
              {config.academicResults?.showTotal !== false && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1.1, textAlign: 'center', fontWeight: 700 }}>{formatScore(sub.weightedTotal, 1)}</Text>}
              {config.academicResults?.showGrade !== false && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 0.9, textAlign: 'center', fontWeight: 700, color: primary }}>{sub.gradeLabel || '-'}</Text>}
              {config.academicResults?.showRemark && <Text style={{ paddingVertical: 4, paddingHorizontal: 4, flex: 1.3 }}>{formatGradeRemark(sub.gradeLabel)}</Text>}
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