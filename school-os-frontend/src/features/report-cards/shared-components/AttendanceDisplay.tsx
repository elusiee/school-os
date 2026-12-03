import { View, Text } from '@react-pdf/renderer'
import { formatScore } from '../model'
import type { ReportCardConfig, RenderData } from '@/lib/api/report-card-designer'

export interface AttendanceDisplayProps {
  config: ReportCardConfig
  card: RenderData['base']
  primary: string
  secondary: string
  onPrimary: string
  baseFont: number
  gap: number
  title?: string
}

export function AttendanceDisplay({ config, card, primary, secondary, onPrimary, baseFont, gap, title }: AttendanceDisplayProps) {
  if (!config.attendance?.enabled) return null

  const present = card.totalPresent ?? 0
  const absent = card.totalAbsent ?? 0
  const late = card.totalLate ?? 0
  const excused = card.totalExcused ?? 0
  const hasAttendance = present + absent + late + excused > 0 || card.attendanceRatePercentage != null

  if (!hasAttendance) return null

  const sectionTitle = title || (config.sections.find((s) => s.key === 'ATTENDANCE')?.title) || 'Attendance'

  const cells = [
    ...(config.attendance.showDays ? [['Present', present], ['Absent', absent], ['Late', late], ['Excused', excused]] : []),
  ]

  return (
    <View style={{ marginTop: gap }}>
      <View style={{ flexDirection: 'row', gap: 8 }}>
        {cells.map(([label, n]) => (
          <View key={String(label)} style={{ flex: 1, borderWidth: 0.75, borderColor: secondary, padding: 6, alignItems: 'center' }}>
            <Text style={{ fontSize: baseFont * 1.5, fontWeight: 700 }}>{String(n)}</Text>
            <Text style={{ fontSize: baseFont * 0.8, color: '#6b7280', textTransform: 'uppercase', letterSpacing: 0.5 }}>{String(label)}</Text>
          </View>
        ))}
        {config.attendance.showRate && <View style={{ flex: 1.2, borderRadius: 3, padding: 6, alignItems: 'center', backgroundColor: primary }}>
          <Text style={{ fontSize: baseFont * 1.5, fontWeight: 700, color: onPrimary }}>{card.attendanceRatePercentage != null ? `${formatScore(card.attendanceRatePercentage, 1)}%` : '-'}</Text>
          <Text style={{ fontSize: baseFont * 0.8, color: onPrimary }}>Attendance rate</Text>
        </View>}
      </View>
    </View>
  )
}