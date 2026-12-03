import { Link } from '@tanstack/react-router'
import { AlertTriangle, PenTool } from 'lucide-react'
import type { BrandConfig } from '@/features/settings/brand'
import { useAuth } from '@/stores/auth'
import { Badge, Card } from '@/components/ui/primitives'
import { teacherNameOf } from './model'
import type { ReportCardWithSignatories } from './report-card-document'

function signatureModeLabel(name: string, hasCustomImage: boolean): string {
  if (!name) return 'Not configured'
  return hasCustomImage ? 'Custom uploaded image' : 'Generated cursive signature'
}

export function ReportCardSignatorySummary({ card, brand }: {
  card: ReportCardWithSignatories
  brand: BrandConfig
}) {
  const slug = useAuth((s) => s.tenantSlug)
  const snapshot = card.signatorySnapshot
  const snapshotText = (key: string) => (typeof snapshot?.[key] === 'string' ? (snapshot[key] as string).trim() : '')

  const teacherName = snapshotText('teacherName') || teacherNameOf(card)
  const hasTeacherImage = Boolean(snapshotText('teacherSignatureAssetId'))

  const principalName = snapshotText('headTeacherName') || brand.principalName.trim()
  const principalTitle = snapshotText('headTeacherTitle') || 'Principal'
  const hasPrincipalImage = Boolean(snapshotText('headTeacherSignatureAssetId'))

  const missingAny = !teacherName || !principalName

  return (
    <Card className="p-4">
      <div className="mb-3 flex items-center justify-between gap-2">
        <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-ink-3">
          <PenTool className="h-3.5 w-3.5" aria-hidden />Signatories on this card
        </p>
        {missingAny && <Badge tone="warn">Action needed</Badge>}
      </div>

      <div className="space-y-3 text-sm">
        <div className="rounded-lg border border-line p-2.5">
          <p className="text-xs font-medium text-ink-3">Class teacher</p>
          {teacherName ? (
            <>
              <p className="font-medium text-ink">{teacherName}</p>
              <p className="text-xs text-ink-3">{signatureModeLabel(teacherName, hasTeacherImage)}</p>
            </>
          ) : (
            <div className="mt-1 space-y-1">
              <p className="flex items-center gap-1 text-xs font-medium text-warn">
                <AlertTriangle className="h-3.5 w-3.5 shrink-0" aria-hidden />No class teacher assigned
              </p>
              {slug && (
                <Link to={`/${slug}/academics/classes` as never} className="inline-block text-xs font-medium text-brand hover:underline">
                  Assign in Academics → Classes
                </Link>
              )}
            </div>
          )}
        </div>

        <div className="rounded-lg border border-line p-2.5">
          <p className="text-xs font-medium text-ink-3">{principalTitle}</p>
          {principalName ? (
            <>
              <p className="font-medium text-ink">{principalName}</p>
              <p className="text-xs text-ink-3">{signatureModeLabel(principalName, hasPrincipalImage)}</p>
            </>
          ) : (
            <div className="mt-1 space-y-1">
              <p className="flex items-center gap-1 text-xs font-medium text-warn">
                <AlertTriangle className="h-3.5 w-3.5 shrink-0" aria-hidden />No principal / head teacher set
              </p>
              {slug && (
                <Link to={`/${slug}/admin/organization?tab=documents` as never} className="inline-block text-xs font-medium text-brand hover:underline">
                  Configure in Organization Settings → Documents
                </Link>
              )}
            </div>
          )}
        </div>
      </div>
    </Card>
  )
}
