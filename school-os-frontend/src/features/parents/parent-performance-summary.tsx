import { BookOpenCheck, CalendarCheck2, Quote, TrendingUp } from 'lucide-react'
import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'
import { fullName } from '@/lib/format'
import { formatScore } from '@/features/report-cards/model'
import { Badge, Card } from '@/components/ui/primitives'
import { EmptyState } from '@/components/ui/states'
import { attendanceRate, feeStatus, isFirstPlace, isPublishedReport, isRestrictedReport, positionText } from './parent-summary-model'

function AttendanceBar({ value }: { value?: number }) {
  const pct = Math.max(0, Math.min(100, value ?? 0))
  return (
    <div className="flex items-center gap-2">
      <div className="h-1.5 w-24 overflow-hidden rounded-full bg-surface-2" role="img" aria-label={value === undefined ? 'No attendance recorded' : `${value}% attendance`}>
        <div className="h-full rounded-full bg-brand" style={{ width: `${pct}%` }} />
      </div>
      <span className="text-xs tabular-nums text-ink-2">{value === undefined ? '-' : `${value}%`}</span>
    </div>
  )
}

/** A compact, one-row-per-child view of how the term is going. */
export function ParentPerformanceSummary({ children }: { children: ParentChildSummaryResponse[] }) {
  if (children.length === 0) {
    return <EmptyState title="No performance yet" description="Once children are linked, their published results and attendance appear here." />
  }

  return (
    <Card className="divide-y divide-line">
      {children.map((child) => {
        const published = isPublishedReport(child)
        const restricted = isRestrictedReport(child)
        const rate = attendanceRate(child)
        const fee = feeStatus(child)
        return (
          <div key={child.studentProfileId} className="grid gap-4 p-4 sm:grid-cols-[1.4fr_1fr_1fr] sm:items-center">
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <p className="truncate font-semibold text-ink">{fullName(child) || 'Your child'}</p>
                {isFirstPlace(child) && <Badge tone="ok">First place</Badge>}
                {restricted && <Badge tone="warn">Fee clearance required</Badge>}
              </div>
              <p className="truncate text-xs text-ink-3">{child.classSectionName || 'Class not set'}{child.branchName ? ` · ${child.branchName}` : ''}</p>
              <p className="mt-2 flex items-center gap-1.5 text-xs text-ink-2"><Quote className="h-3.5 w-3.5 shrink-0 text-ink-3" aria-hidden />{restricted ? 'Report card restricted until applicable fees are cleared.' : child.reportTeacherRemark || 'No teacher remark published yet.'}</p>
            </div>

            <dl className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-3">
              <div>
                <dt className="flex items-center gap-1 text-xs text-ink-3"><TrendingUp className="h-3.5 w-3.5" aria-hidden />Position</dt>
                <dd className="font-semibold text-ink">{positionText(child)}</dd>
              </div>
              <div>
                <dt className="flex items-center gap-1 text-xs text-ink-3"><BookOpenCheck className="h-3.5 w-3.5" aria-hidden />Average</dt>
                <dd className="font-semibold tabular-nums text-ink">{published ? formatScore(child.reportAverageScore) : '-'}</dd>
              </div>
              <div>
                <dt className="flex items-center gap-1 text-xs text-ink-3"><CalendarCheck2 className="h-3.5 w-3.5" aria-hidden />Fees</dt>
                <dd className="font-semibold text-ink">{fee.label}</dd>
              </div>
            </dl>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between gap-2 text-xs text-ink-3">
                <span>Attendance this term</span>
                <span>{(child.presentCount ?? 0)} present · {(child.absentCount ?? 0)} absent</span>
              </div>
              <AttendanceBar value={rate} />
              <p className="truncate text-xs text-ink-3">{restricted
                ? 'Restricted pending fee clearance'
                : published
                ? [child.reportTermName, child.reportSessionName].filter(Boolean).join(' · ') || 'Latest published report'
                : 'Report not published yet'}</p>
            </div>
          </div>
        )
      })}
    </Card>
  )
}
