import { View, Text, Image } from '@react-pdf/renderer'
import { formatDate } from '@/lib/format'
import type { ReportCardConfig, RenderData } from '@/lib/api/report-card-designer'

export interface StudentProfileProps {
  config: ReportCardConfig
  card: RenderData['base']
  baseFont: number
  secondary: string
  photoDataUrl?: string
  gap: number
  localization: BrandConfig['localization']
}

import type { BrandConfig } from '@/features/settings/brand'

export interface StudentProfileProps {
  config: ReportCardConfig
  card: RenderData['base']
  baseFont: number
  secondary: string
  photoDataUrl?: string
  gap: number
  localization: BrandConfig['localization']
}

export function StudentProfile({ config, card, baseFont, secondary, photoDataUrl, gap, localization }: StudentProfileProps) {
  const student = card.studentProfile
  const studentName = card.studentName || [student?.firstName, student?.lastName].filter(Boolean).join(' ') || '-'
  const classNameText = [card.classSection?.className, card.classSection?.sectionName].filter(Boolean).join(' ') || '-'
  const term = card.term?.name ?? '-'
  const session = card.academicSession?.name ?? '-'

  return (
    <View style={{ marginTop: gap, flexDirection: 'row', borderWidth: 1, borderColor: secondary }}>
      <View style={{ flex: 1.6, padding: 8, gap: 3 }}>
        {config.studentFields.includes('NAME') && <Text style={{ fontSize: baseFont * 1.4, fontWeight: 700 }}>{studentName}</Text>}
        {config.studentFields.includes('ADMISSION_NUMBER') && <Text style={{ color: '#6b7280' }}>Admission no. <Text style={{ color: '#0B1F1C', fontWeight: 600 }}>{card.admissionNumber || student?.admissionNumber || '-'}</Text></Text>}
        {config.studentFields.includes('CLASS') && <Text style={{ color: '#6b7280' }}>Class <Text style={{ color: '#0B1F1C', fontWeight: 600 }}>{classNameText}</Text></Text>}
        {config.studentFields.includes('SECTION') && <Text style={{ color: '#6b7280' }}>Section <Text style={{ color: '#0B1F1C', fontWeight: 600 }}>{card.classSection?.sectionName || '-'}</Text></Text>}
        {config.studentFields.includes('GENDER') && <Text style={{ color: '#6b7280' }}>Gender <Text style={{ color: '#0B1F1C', fontWeight: 600 }}>{student?.gender ? student.gender.charAt(0) + student.gender.slice(1).toLowerCase() : '-'}</Text></Text>}
        {config.studentFields.includes('DATE_OF_BIRTH') && <Text style={{ color: '#6b7280' }}>Date of birth <Text style={{ color: '#0B1F1C', fontWeight: 600 }}>{formatDate(student?.dateOfBirth, localization)}</Text></Text>}
        {config.studentFields.includes('AGE') && student?.dateOfBirth && <Text style={{ color: '#6b7280' }}>Age <Text style={{ color: '#0B1F1C', fontWeight: 600 }}>{calculateAge(student.dateOfBirth)}</Text></Text>}
        {config.studentFields.includes('SESSION') && <Text style={{ color: '#6b7280' }}>Session <Text style={{ color: '#0B1F1C', fontWeight: 600 }}>{session}</Text></Text>}
        {config.studentFields.includes('TERM') && <Text style={{ color: '#6b7280' }}>Term <Text style={{ color: '#0B1F1C', fontWeight: 600 }}>{term}</Text></Text>}
      </View>
      {photoDataUrl ? <Image src={photoDataUrl} style={{ width: 58, height: 70, objectFit: 'cover', margin: 6 }} /> : null}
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