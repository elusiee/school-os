import { View } from '@react-pdf/renderer'
import { KeyValueTable } from './KeyValueTable'
import { formatScore, ordinal } from '../model'
import type { ReportCardConfig, RenderData } from '@/lib/api/report-card-designer'

export interface AcademicSummaryProps {
  config: ReportCardConfig
  card: RenderData['base']
  data: RenderData
  primary: string
  accent: string
  baseFont: number
  gap: number
  title?: string
}

export function AcademicSummary({ config, card, data, primary, accent, baseFont, gap, title }: AcademicSummaryProps) {
  const summary = config.summaryFields
  const subjects = card.subjects ?? []

  const rows: { label: string; value: string }[] = []
  if (summary.includes('TOTAL')) rows.push({ label: 'Total score', value: formatScore(card.totalScore) })
  if (summary.includes('AVERAGE')) rows.push({ label: 'Average', value: formatScore(card.averageScore) })
  if (summary.includes('PERCENTAGE') && card.averageScore != null) rows.push({ label: 'Percentage', value: `${formatScore(card.averageScore, 1)}%` })
  if (summary.includes('POSITION')) rows.push({ label: 'Position', value: card.position != null ? ordinal(card.position) : '-' })
  if (summary.includes('CLASS_SIZE') && data.classSize != null) rows.push({ label: 'Class size', value: String(data.classSize) })
  if (summary.includes('SUBJECT_COUNT')) rows.push({ label: 'Subjects', value: String(subjects.length) })
  if (summary.includes('GPA') && card.gpa != null) rows.push({ label: 'GPA', value: formatScore(card.gpa) })

  const sectionTitle = title || (config.sections.find((s) => s.key === 'ACADEMIC_SUMMARY')?.title) || 'Academic summary'

  return rows.length ? (
    <View style={{ marginTop: gap }}>
      <KeyValueTable rows={rows} color={accent} />
    </View>
  ) : null
}