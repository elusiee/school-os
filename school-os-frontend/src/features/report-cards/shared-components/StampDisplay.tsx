import { View, Image } from '@react-pdf/renderer'
import type { ReportCardConfig, RenderData } from '@/lib/api/report-card-designer'

export interface StampDisplayProps {
  config: ReportCardConfig
  data: RenderData
  signatoryImages: Record<string, string>
}

export function StampDisplay({ config, data, signatoryImages }: StampDisplayProps) {
  const enabled = (k: string) => config.sections.find((s) => s.key === k)?.enabled !== false

  if (!enabled('STAMP')) return null
  if (config.stamp?.enabled === false) return null
  if (config.stamp?.showImage === false) return null

  const snapshot = data.base.signatorySnapshot
  const snapshotText = (key: string) => typeof snapshot?.[key] === 'string' ? snapshot[key] as string : ''
  const id = snapshotText('schoolStampAssetId') || data.schoolStampAssetId

  if (!id || !signatoryImages[id]) return null

  return (
    <View style={{ alignItems: 'center', marginTop: 10 }}>
      <Image src={signatoryImages[id]} style={{ width: 112, height: 86, objectFit: 'contain' }} />
    </View>
  )
}