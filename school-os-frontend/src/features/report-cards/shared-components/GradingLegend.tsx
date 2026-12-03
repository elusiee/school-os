import { View } from '@react-pdf/renderer'
import { KeyValueTable } from './KeyValueTable'
import { formatScore } from '../model'
import type { ReportCardConfig, RenderData } from '@/lib/api/report-card-designer'

export interface GradingLegendProps {
  config: ReportCardConfig
  data: RenderData
  primary: string
  accent: string
  baseFont: number
  gap: number
  title?: string
}

export function GradingLegend({ config, data, primary, accent, baseFont, gap, title }: GradingLegendProps) {
  if (!config.gradingLegend?.enabled || data.gradingLegend.length === 0) return null

  const rows = data.gradingLegend.map((g) => ({
    label: g.grade,
    value: [
      config.gradingLegend.showRange ? `${formatScore(g.min, 1)}–${formatScore(g.max, 1)}` : '',
      config.gradingLegend.showDescription ? (g.description || g.name || '') : ''
    ].filter(Boolean).join('  '),
  }))

  const sectionTitle = title || (config.sections.find((s) => s.key === 'GRADING_LEGEND')?.title) || 'Grading scale'

  return (
    <View style={{ marginTop: gap }}>
      <KeyValueTable rows={rows} color={accent} />
    </View>
  )
}