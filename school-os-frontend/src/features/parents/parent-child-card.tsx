import { Link } from '@tanstack/react-router'
import { ArrowRight, Baby, CalendarDays, Phone, Sparkles, Trophy, UserRound, Wallet } from 'lucide-react'
import { useAuth } from '@/stores/auth'
import { useLocale } from '@/features/settings/brand-context'
import { fullName } from '@/lib/format'
import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'
import { Badge, Card } from '@/components/ui/primitives'
import { attendanceRate, feeStatus, initials, isFirstPlace, isRestrictedReport, positionText } from './parent-summary-model'

const RIBBONS = [
  { x: '-74px', y: '-54px', r: '-38deg', c: '#ff5d8f', d: '0ms' },
  { x: '-52px', y: '-76px', r: '24deg', c: '#ffd166', d: '40ms' },
  { x: '-16px', y: '-90px', r: '-12deg', c: '#4cc9f0', d: '80ms' },
  { x: '26px', y: '-82px', r: '48deg', c: '#80ed99', d: '20ms' },
  { x: '66px', y: '-58px', r: '-28deg', c: '#c77dff', d: '100ms' },
  { x: '84px', y: '-12px', r: '62deg', c: '#ff8f3f', d: '60ms' },
  { x: '-86px', y: '-8px', r: '-58deg', c: '#4cc9f0', d: '120ms' },
  { x: '-62px', y: '46px', r: '32deg', c: '#80ed99', d: '90ms' },
  { x: '58px', y: '48px', r: '-42deg', c: '#ff5d8f', d: '30ms' },
]

function FirstPlaceCelebration({ name }: { name: string }) {
  return (
    <div className="first-place-celebration" aria-hidden>
      <span className="first-place-pop"><Sparkles className="h-5 w-5" /> Champagne moment!</span>
      {RIBBONS.map((ribbon, i) => (
        <i
          key={i}
          style={{
            ['--x' as string]: ribbon.x,
            ['--y' as string]: ribbon.y,
            ['--r' as string]: ribbon.r,
            ['--c' as string]: ribbon.c,
            ['--d' as string]: ribbon.d,
          }}
        />
      ))}
      <span className="sr-only">Celebrating {name} finishing first.</span>
    </div>
  )
}

function Detail({ icon: Icon, label, value, href }: {
  icon: typeof UserRound
  label: string
  value?: string | null
  href?: string
}) {
  return (
    <div className="flex items-start gap-2 text-sm">
      <Icon className="mt-0.5 h-4 w-4 shrink-0 text-ink-3" aria-hidden />
      <div className="min-w-0">
        <p className="text-xs text-ink-3">{label}</p>
        {href ? (
          <a href={href} className="truncate font-medium text-brand hover:underline">{value}</a>
        ) : (
          <p className="truncate font-medium text-ink-2">{value || 'Not available'}</p>
        )}
      </div>
    </div>
  )
}

/** One linked child, with the details a guardian actually needs in one place. */
export function ParentChildCard({ child, showScheduleLink = true }: {
  child: ParentChildSummaryResponse
  showScheduleLink?: boolean
}) {
  const slug = useAuth((s) => s.tenantSlug)!
  const { money } = useLocale()
  const name = fullName(child) || 'Your child'
  const fee = feeStatus(child)
  const present = child.presentCount ?? 0
  const absent = child.absentCount ?? 0
  const rate = attendanceRate(child)
  const published = child.reportStatus?.toUpperCase() === 'FINALIZED'
  const restricted = isRestrictedReport(child)

  return (
    <Card className="relative flex flex-col overflow-hidden p-5">
      {isFirstPlace(child) && <FirstPlaceCelebration name={name} />}

      <div className="flex items-start gap-3">
        <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-brand-soft text-sm font-semibold text-brand" aria-hidden>
          {initials(child)}
        </div>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <p className="truncate font-semibold text-ink">{name}</p>
            {child.isPrimaryContact && <Badge tone="brand">Primary contact</Badge>}
            {isFirstPlace(child) && <Badge tone="ok"><Trophy className="mr-1 h-3 w-3" aria-hidden />1st place</Badge>}
          </div>
          <p className="font-mono text-xs text-ink-3">{child.admissionNumber || 'No admission number'}</p>
        </div>
      </div>

      <div className="mt-4 grid grid-cols-2 gap-x-3 gap-y-3 border-y border-line py-4">
        <Detail icon={Baby} label="Class" value={child.classSectionName} />
        <Detail icon={Baby} label="Campus" value={child.branchName} />
        <Detail icon={UserRound} label="Class teacher" value={child.classTeacherName} />
        <Detail icon={Phone} label="Teacher phone" value={child.classTeacherPhone} href={child.classTeacherPhone ? `tel:${child.classTeacherPhone}` : undefined} />
      </div>

      <div className="mt-4 grid grid-cols-2 gap-2.5">
        <div className="rounded-lg bg-surface-2 p-3">
          <p className="flex items-center gap-1.5 text-xs text-ink-3"><Trophy className="h-3.5 w-3.5" aria-hidden />Position</p>
          <p className="mt-1 text-lg font-semibold text-ink">{positionText(child)}</p>
          <p className="truncate text-xs text-ink-3">{published ? child.reportTermName || 'Latest report' : 'Report not published'}</p>
        </div>
        <div className="rounded-lg bg-surface-2 p-3">
          <p className="flex items-center gap-1.5 text-xs text-ink-3"><CalendarDays className="h-3.5 w-3.5" aria-hidden />Attendance</p>
          <p className="mt-1 text-lg font-semibold tabular-nums text-ink">{present} <span className="text-xs font-normal text-ink-3">present</span> · {absent} <span className="text-xs font-normal text-ink-3">absent</span></p>
          <p className="text-xs text-ink-3">{rate === undefined ? 'No records this term' : `${rate}% attendance`}</p>
        </div>
        <div className="rounded-lg bg-surface-2 p-3">
          <p className="flex items-center gap-1.5 text-xs text-ink-3"><Wallet className="h-3.5 w-3.5" aria-hidden />Fees</p>
          <p className="mt-1 text-lg font-semibold text-ink">{fee.label}</p>
          <p className="truncate text-xs text-ink-3">{(child.feeBalanceDue ?? 0) > 0 ? `${money(child.feeBalanceDue)} due` : child.feeTermName || 'No balance'}</p>
        </div>
        <div className="rounded-lg bg-surface-2 p-3">
          <p className="flex items-center gap-1.5 text-xs text-ink-3"><Sparkles className="h-3.5 w-3.5" aria-hidden />Average</p>
          <p className="mt-1 text-lg font-semibold tabular-nums text-ink">{restricted ? 'Locked' : (child.reportAverageScore ?? '-')}{!restricted && child.reportGradeLabel ? ` · ${child.reportGradeLabel}` : ''}</p>
          <p className="truncate text-xs text-ink-3">{restricted
            ? 'Clear outstanding fees to view'
            : published
            ? [child.reportTermName, child.reportSessionName].filter(Boolean).join(' · ') || 'Latest report'
            : 'Not available'}</p>
        </div>
      </div>

      {showScheduleLink && (
        <Link
          to={`/${slug}/child-schedule?child=${encodeURIComponent(child.studentProfileId ?? '')}` as never}
          className="mt-4 inline-flex items-center gap-1 self-start text-sm font-medium text-brand hover:underline"
        >
          Timetable &amp; assessments <ArrowRight className="h-4 w-4" aria-hidden />
        </Link>
      )}
    </Card>
  )
}
