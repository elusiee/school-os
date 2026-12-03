import { View, Text } from '@react-pdf/renderer'
import type { ReportCardConfig } from '@/lib/api/report-card-designer'

export interface FooterProps {
  config: ReportCardConfig
  schoolName: string
  studentName: string
  secondary: string
  baseFont: number
}

export function Footer({ config, schoolName, studentName, secondary, baseFont }: FooterProps) {
  if (config.footer?.enabled === false) return null

  return (
    <View fixed style={{ position: 'absolute', bottom: 20, left: 32, right: 32, flexDirection: 'row', justifyContent: 'space-between', borderTopWidth: 0.5, borderTopColor: secondary, paddingTop: 5 }}>
      <Text style={{ fontSize: baseFont * 0.8, color: '#6b7280' }}>{[config.footer?.text, schoolName, studentName].filter(Boolean).join('  ·  ')}</Text>
      {config.footer?.showPageNumber !== false ? (
        <Text style={{ fontSize: baseFont * 0.8, color: '#6b7280' }} render={({ pageNumber, totalPages }) => `Page ${pageNumber} of ${totalPages}`} />
      ) : null}
    </View>
  )
}