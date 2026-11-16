import { useMemo } from 'react'
import { AlertTriangle } from 'lucide-react'
import { Badge, Card } from '@/components/ui/primitives'
import { cn } from '@/lib/utils'
import type { TimetableEntryResponse } from '@/lib/api/generated/model'
import { DAYS, clock, type Day, type SnapshotPeriod } from './model'

/** Weekly grid shared by the editor, personal views and public pages. */
export function WeeklyGrid({ periods, entries, days = [...DAYS], onEntryClick, emptyText = 'No periods are configured for this term yet.' }: {
  periods: SnapshotPeriod[]
  entries: TimetableEntryResponse[]
  days?: Day[]
  onEntryClick?: (entry: TimetableEntryResponse) => void
  emptyText?: string
}) {
  const cells = useMemo(() => {
    const map = new Map<string, TimetableEntryResponse[]>()
    for (const entry of entries) {
      const key = `${entry.dayOfWeek}:${entry.startPeriodId}`
      map.set(key, [...(map.get(key) ?? []), entry])
    }
    return map
  }, [entries])

  if (periods.length === 0) {
    return <Card className="px-6 py-10 text-center text-sm text-ink-2">{emptyText}</Card>
  }

  return (
    <Card className="overflow-x-auto">
      <table className="w-full min-w-[720px] border-collapse text-left text-sm">
        <thead>
          <tr className="border-b border-line bg-surface-2 text-xs uppercase tracking-wide text-ink-3">
            <th scope="col" className="sticky left-0 z-10 bg-surface-2 px-3 py-3 font-medium">Day</th>
            {periods.map((period) => (
              <th key={period.id ?? `${period.sequence}`} scope="col" className={cn('px-3 py-3 font-medium', period.isBreak && 'bg-surface-2/60')}>
                <span className="block text-ink-2">{period.name ?? `Period ${period.sequence}`}</span>
                <span className="mt-0.5 block font-normal normal-case text-ink-3">{clock(period.startTime)}–{clock(period.endTime)}</span>
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {days.map((day) => (
            <tr key={day} className="align-top">
              <th scope="row" className="sticky left-0 z-10 bg-surface px-3 py-3 text-left text-xs font-medium uppercase tracking-wide text-ink-3">{day.charAt(0) + day.slice(1).toLowerCase()}</th>
              {periods.map((period) => {
                const items = cells.get(`${day}:${period.id}`) ?? []
                const conflict = items.length > 1
                return (
                  <td key={`${day}-${period.id ?? period.sequence}`} className={cn('h-20 border-l border-line px-2 py-2', period.isBreak && 'bg-surface-2/40', conflict && 'bg-danger-soft/40')}>
                    {items.length === 0 ? <span className="text-xs text-ink-3">{period.isBreak ? 'Break' : ''}</span> : (
                      <div className="space-y-1">
                        {items.map((entry) => (
                          <button
                            key={entry.id} type="button" onClick={() => onEntryClick?.(entry)}
                            className={cn('w-full rounded-lg border px-2 py-1.5 text-left text-xs leading-snug transition-colors', onEntryClick ? 'hover:border-brand' : 'cursor-default', conflict ? 'border-danger bg-surface' : 'border-line bg-surface')}
                          >
                            <span className="block font-semibold text-ink">{entry.subjectName ?? 'Lesson'}</span>
                            {entry.teacherName && <span className="block truncate text-ink-2">{entry.teacherName}</span>}
                            {entry.venueName && <span className="block truncate text-ink-3">{entry.venueName}</span>}
                          </button>
                        ))}
                        {conflict && <Badge tone="danger" className="gap-1"><AlertTriangle className="h-3 w-3" aria-hidden />Conflict</Badge>}
                      </div>
                    )}
                  </td>
                )
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </Card>
  )
}

/** Checkbox list for choosing one or more class sections without a multi-select control. */
export function SectionCheckboxes({ options, value, onChange, disabled }: {
  options: { value: string; label: string }[]
  value: string[]
  onChange: (next: string[]) => void
  disabled?: boolean
}) {
  if (options.length === 0) return <p className="text-sm text-ink-3">No class sections are available.</p>
  return (
    <div className="max-h-48 space-y-1 overflow-y-auto rounded-lg border border-line p-2">
      {options.map((option) => {
        const checked = value.includes(option.value)
        return (
          <label key={option.value} className="flex cursor-pointer items-center gap-2 rounded-md px-2 py-1.5 text-sm text-ink hover:bg-surface-2">
            <input
              type="checkbox" checked={checked} disabled={disabled}
              onChange={(e) => onChange(e.target.checked ? [...value, option.value] : value.filter((id) => id !== option.value))}
              className="h-4 w-4 rounded border-line"
            />
            <span className="truncate">{option.label}</span>
          </label>
        )
      })}
    </div>
  )
}
