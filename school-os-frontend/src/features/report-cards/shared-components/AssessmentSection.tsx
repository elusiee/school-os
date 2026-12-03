import { View } from '@react-pdf/renderer'
import { Section } from './Section'
import { KeyValueTable } from './KeyValueTable'
import type { RenderData } from '@/lib/api/report-card-designer'
import type { ReportCardConfig } from '@/lib/api/report-card-designer'

export interface AssessmentSectionProps {
  data: RenderData
  kind: 'AFFECTIVE' | 'PSYCHOMOTOR'
  sectionKey: 'AFFECTIVE_ASSESSMENT' | 'PSYCHOMOTOR_ASSESSMENT'
  config: ReportCardConfig
  primary: string
  baseFont: number
  gap: number
}

export function AssessmentSection({ data, kind, sectionKey, config, primary, baseFont, gap }: AssessmentSectionProps) {
  const enabled = (k: string) => config.sections.find((s) => s.key === k)?.enabled !== false

  if (!enabled(sectionKey)) return null

  const categories = data.assessments.filter((a) => a.kind === kind)
  if (!categories.length) return null

  const title = (config.sections.find((s) => s.key === sectionKey)?.title) || (kind === 'AFFECTIVE' ? 'Affective assessment' : 'Psychomotor assessment')

  return categories.map((category) => (
    <Section key={category.id} title={category.name} color={primary} style={{ marginTop: gap }}>
      <KeyValueTable
        rows={category.traits.map((t) => ({ label: t.name, value: t.label || t.rating || '-' }))}
        color={primary}
      />
    </Section>
  ))
}