import { View, Text, Image } from '@react-pdf/renderer'
import type { BrandConfig } from '@/features/settings/brand'
import type { ReportCardConfig } from '@/lib/api/report-card-designer'

export interface SchoolHeaderProps {
  config: ReportCardConfig
  brand: BrandConfig
  schoolName: string
  baseFont: number
  primary: string
  gap: number
  address?: string
  phone?: string
  email?: string
}

export function SchoolHeader({ config, brand, schoolName, baseFont, primary, gap, address, phone, email }: SchoolHeaderProps) {
  const logoNode = brand.documents.reportCard.showLogo && config.schoolIdentity?.showLogo !== false && config.logoPlacement !== 'NONE' && brand.assets.logo
    ? <Image src={brand.assets.logo} style={{ width: 54, height: 54, objectFit: 'contain' }} />
    : null
  const centered = config.logoPlacement === 'CENTER'
  const contact = [phone, email].filter(Boolean).join('  ·  ')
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
        <View style={{ flexDirection: 'row', gap: 10, alignItems: config.headerStyle === 'CENTERED' ? 'center' : 'flex-start' }}>
          {config.logoPlacement === 'RIGHT' ? null : logoNode}
          {identityBlock}
          {config.logoPlacement === 'RIGHT' ? logoNode : null}
        </View>
      )}
    </>
  )
}