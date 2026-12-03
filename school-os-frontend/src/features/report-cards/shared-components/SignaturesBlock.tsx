import { View, Text, Image } from '@react-pdf/renderer'
import type { ReportCardConfig, RenderData } from '@/lib/api/report-card-designer'

export interface SignaturesBlockProps {
  config: ReportCardConfig
  card: RenderData['base']
  brand: BrandConfig
  snapshot: Record<string, unknown> | null
  fonts: { body: string | string[]; script: string | string[] }
  signatoryImages: Record<string, string>
  primary: string
  baseFont: number
  gap: number
}

import type { BrandConfig } from '@/features/settings/brand'

export interface SignaturesBlockProps {
  config: ReportCardConfig
  card: RenderData['base']
  brand: BrandConfig
  snapshot: Record<string, unknown> | null
  fonts: { body: string | string[]; script: string | string[] }
  signatoryImages: Record<string, string>
  primary: string
  baseFont: number
  gap: number
}

export function SignaturesBlock({ config, card, brand, snapshot, fonts, signatoryImages, primary, baseFont, gap }: SignaturesBlockProps) {
  const enabled = (k: string) => config.sections.find((s) => s.key === k)?.enabled !== false

  if (!enabled('SIGNATURES')) return null

  const signatures = config.signatures.filter((s) => s.enabled !== false)

  const snapshotText = (key: string) => typeof snapshot?.[key] === 'string' ? snapshot[key] as string : ''

  const teacher = snapshotText('teacherName') || card.classTeacherName?.trim() || ''
  const principal = snapshotText('headTeacherName') || brand.principalName.trim()

  return (
    <View style={{ marginTop: gap + 6, flexDirection: config.signatureLayout === 'STACKED' ? 'column' : 'row', gap: 24 }} wrap={false}>
      {signatures.map((sig) => {
        const isTeacher = sig.role === 'CLASS_TEACHER'
        const isPrincipal = sig.role === 'PRINCIPAL' || sig.role === 'HEAD_TEACHER'
        const name = isTeacher ? teacher : isPrincipal ? principal : ''
        const assetId = isTeacher ? snapshotText('teacherSignatureAssetId') : isPrincipal ? snapshotText('headTeacherSignatureAssetId') : ''
        const scriptSize = name.length > 22 ? 16 : 19
        return (
          <View key={sig.role} style={{ flex: 1, alignItems: 'center' }}>
            <View style={{ minHeight: 34, paddingBottom: 2, justifyContent: 'flex-end', alignItems: 'center' }}>
              {assetId && signatoryImages[assetId] ? (
                <Image src={signatoryImages[assetId]} style={{ width: 120, height: 30, objectFit: 'contain' }} />
              ) : name ? (
                <Text style={{ fontFamily: fonts.script, fontSize: scriptSize, lineHeight: 1.15, textAlign: 'center' }}>{name}</Text>
              ) : null}
            </View>
            <View style={{ alignSelf: 'stretch', borderTopWidth: 0.75, borderTopColor: '#0B1F1C', marginTop: 2, paddingTop: 3, alignItems: 'center' }}>
              <Text style={{ fontWeight: 600 }}>{name || ' '}</Text>
              <Text style={{ fontSize: baseFont * 0.85, color: '#6b7280' }}>{sig.label}</Text>
            </View>
          </View>
        )
      })}
    </View>
  )
}