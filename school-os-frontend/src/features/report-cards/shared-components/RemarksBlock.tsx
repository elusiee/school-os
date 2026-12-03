import { View, Text } from '@react-pdf/renderer'
import type { ReportCardConfig, RenderData } from '@/lib/api/report-card-designer'

export interface RemarksBlockProps {
  config: ReportCardConfig
  card: RenderData['base']
  sectionKey: 'TEACHER_REMARKS' | 'PRINCIPAL_REMARKS'
  label: string
  text?: string | null
  secondary: string
  baseFont: number
  gap: number
  title?: string
}

export function RemarksBlock({ config, card, sectionKey, label, text, secondary, baseFont, gap, title }: RemarksBlockProps) {
  const enabled = (k: string) => config.sections.find((s) => s.key === k)?.enabled !== false

  if (!enabled(sectionKey)) return null
  if (sectionKey === 'TEACHER_REMARKS' && !config.teacherRemarks?.enabled) return null
  if (sectionKey === 'PRINCIPAL_REMARKS' && !config.principalRemarks?.enabled) return null

  const sectionTitle = title || (config.sections.find((s) => s.key === sectionKey)?.title) || label

  return (
    <View style={{ marginTop: gap, borderWidth: 0.75, borderColor: secondary, borderRadius: 3, padding: 7, minHeight: 34 }}>
      <Text style={{ fontSize: baseFont * 0.8, color: '#6b7280', textTransform: 'uppercase', letterSpacing: 0.5, marginBottom: 2 }}>{sectionTitle}</Text>
      <Text style={{ lineHeight: 1.35 }}>{text || 'No remark recorded.'}</Text>
    </View>
  )
}