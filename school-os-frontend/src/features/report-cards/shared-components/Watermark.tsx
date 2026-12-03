import { View, Text } from '@react-pdf/renderer'
import type { ReportCardConfig } from '@/lib/api/report-card-designer'
import type { BrandConfig } from '@/features/settings/brand'

export interface WatermarkProps {
  config: ReportCardConfig
  brand: BrandConfig
  primary: string
  orientation: 'PORTRAIT' | 'LANDSCAPE'
}

export function Watermark({ config, brand, primary, orientation }: WatermarkProps) {
  const templateWatermarkText = config.watermark?.text?.trim()
  const watermarkText = templateWatermarkText || brand.assets.watermark.trim()
  const watermarkEnabled = templateWatermarkText
    ? config.watermark.enabled
    : brand.documents.reportCard.showWatermark

  if (!watermarkEnabled || !watermarkText) return null

  const watermarkOpacity = Math.max(0.12, config.watermark.opacity ?? 0.12)
  const watermarkTop = config.watermark.placement === 'TOP_RIGHT'
    ? 48
    : orientation === 'LANDSCAPE' ? 230 : 340

  return (
    <View fixed style={{ position: 'absolute', top: watermarkTop, left: 0, right: 0, alignItems: config.watermark.placement === 'TOP_RIGHT' ? 'flex-end' : 'center', paddingHorizontal: 20 }}>
      <Text style={{ fontSize: 56, fontWeight: 700, color: primary, opacity: watermarkOpacity, transform: 'rotate(-30deg)', textAlign: 'center', letterSpacing: 1.5 }}>{watermarkText.toUpperCase()}</Text>
    </View>
  )
}