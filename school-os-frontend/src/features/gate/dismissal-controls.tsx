import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import type { DismissalHistoryItem, DismissalTimeWindow, DismissalEvaluation } from '@/lib/api/gate'

const DAYS = [
  'Monday',
  'Tuesday',
  'Wednesday',
  'Thursday',
  'Friday',
  'Saturday',
  'Sunday',
]

export function dismissalWindowsError(windows: DismissalTimeWindow[], required: boolean, parentFriendly = false) {
  if (required && !windows.length) return parentFriendly ? 'Add at least one day and time.' : 'Add at least one permitted time window.'
  if (windows.some((window) =>
    !/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(window.startTime)
    || !/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(window.endTime)
    || window.startTime >= window.endTime)) {
    return parentFriendly
      ? 'For each day, choose a start and end time. The end time must be later.'
      : 'Each window needs a day, a start time, and an end time after its start.'
  }
  const sorted = [...windows].sort((a, b) => a.dayOfWeek - b.dayOfWeek || a.startTime.localeCompare(b.startTime))
  for (let index = 1; index < sorted.length; index++) {
    const previous = sorted[index - 1]
    const current = sorted[index]
    if (previous.dayOfWeek === current.dayOfWeek && current.startTime < previous.endTime) {
      return parentFriendly
        ? 'These times overlap. Change them so only one time is set for each part of the day.'
        : 'Time windows on the same day cannot overlap.'
    }
  }
  return ''
}

export function DismissalWindowsEditor({
  idPrefix,
  windows,
  onChange,
  disabled = false,
  parentFriendly = false,
}: {
  idPrefix: string
  windows: DismissalTimeWindow[]
  onChange: (windows: DismissalTimeWindow[]) => void
  disabled?: boolean
  parentFriendly?: boolean
}) {
  const patchWindow = (index: number, patch: Partial<DismissalTimeWindow>) =>
    onChange(windows.map((window, current) => current === index ? { ...window, ...patch } : window))

  return (
    <div className="space-y-3">
      <div>
        <h3 className="text-sm font-medium text-ink">{parentFriendly ? 'Days and times' : 'Permitted time windows'}</h3>
        <p className="mt-1 text-xs text-ink-3">{parentFriendly ? "Use your school's local time." : 'Weekdays and times use the branch timezone.'}</p>
      </div>
      {windows.length === 0 && <p className="text-sm text-ink-3">{parentFriendly ? 'No days or times added yet.' : 'No time windows configured.'}</p>}
      {windows.map((window, index) => (
        <div key={`${idPrefix}-${index}`} className="grid gap-3 rounded-lg border border-line bg-surface-2 p-3 sm:grid-cols-[1fr_1fr_1fr_auto] sm:items-end">
          <Field id={`${idPrefix}-day-${index}`} label={`Day ${index + 1}`}>
            {(aria) => <Select {...aria} value={window.dayOfWeek} disabled={disabled} onChange={(event) => patchWindow(index, { dayOfWeek: Number(event.target.value) })}>
              {DAYS.map((day, dayIndex) => <option key={day} value={dayIndex + 1}>{day}</option>)}
            </Select>}
          </Field>
          <Field id={`${idPrefix}-start-${index}`} label="Starts">
            {(aria) => <Input {...aria} type="time" value={window.startTime} disabled={disabled} onChange={(event) => patchWindow(index, { startTime: event.target.value })} />}
          </Field>
          <Field id={`${idPrefix}-end-${index}`} label="Ends">
            {(aria) => <Input {...aria} type="time" value={window.endTime} disabled={disabled} onChange={(event) => patchWindow(index, { endTime: event.target.value })} />}
          </Field>
          <Button type="button" variant="secondary" disabled={disabled} aria-label={parentFriendly ? `Remove day and time ${index + 1}` : `Remove time window ${index + 1}`} onClick={() => onChange(windows.filter((_, current) => current !== index))}>
            Remove
          </Button>
        </div>
      ))}
      <Button type="button" variant="secondary" disabled={disabled || windows.length >= 28} onClick={() => onChange([...windows, { dayOfWeek: 1, startTime: '', endTime: '' }])}>
        {parentFriendly ? 'Add day and time' : 'Add time window'}
      </Button>
    </div>
  )
}

const PARENT_DECISION_EXPLANATIONS: Record<string, string> = {
  ALLOWED_TO_LEAVE: 'Your child may go home alone now. A school staff member must still confirm and record that your child has left.',
  INVALID_EVALUATION_INPUT: 'The school could not check this request. Please try again.',
  INVALID_BRANCH_TIMEZONE: 'The school has not set its local time correctly. Please contact the school office.',
  INVALID_STUDENT: "The school could not confirm your child's student record. Please contact the school office.",
  STUDENT_CARD_REQUIRED: 'Your child must show their school ID card.',
  NOT_ON_CAMPUS: 'Your child is not recorded as being at school right now.',
  INVALID_AUTHORIZATION_STATE: 'The school needs to review this permission before your child can go home alone.',
  SELF_DISMISSAL_DISABLED: 'The school has not allowed children to go home alone.',
  SUSPENDED: 'The school has temporarily paused this permission.',
  AGE_INELIGIBLE: "Your child does not meet the school's age rule.",
  CLASS_INELIGIBLE: "Your child's class is not included in the school's rule.",
  SCHOOL_REVOKED: 'The school has cancelled permission for your child to go home alone.',
  SCHOOL_RESTRICTION: 'The school has placed a restriction on your child going home alone.',
  PARENT_DISABLED: 'You have turned off permission for your child to go home alone.',
  PICKUP_REQUIRED: 'An adult must pick up your child. No permission to go home alone is active.',
  NOT_YET_EFFECTIVE: 'This permission has not started yet.',
  EXPIRED: 'This permission has expired. Ask the school how to renew it.',
  POLICY_TIME_NOT_CONFIGURED: 'The school has not set the days and times when children may go home alone.',
  DECISION_TIME_NOT_CONFIGURED: 'No days or times are set for this permission.',
  OUTSIDE_ALLOWED_DAYS: 'Today is not one of the days this permission allows.',
  OUTSIDE_ALLOWED_TIME: 'It is outside the times allowed by this permission.',
}

const PARENT_HISTORY_ACTIONS: Record<string, string> = {
  PARENT_ENABLED: 'You allowed your child to go home alone.',
  PARENT_DISABLED: 'You turned off permission for your child to go home alone.',
  SCHOOL_GRANTED: 'The school allowed your child to go home alone.',
  SCHOOL_DISABLED: 'The school turned off permission for your child to go home alone.',
  SCHOOL_REVOKED: 'The school cancelled permission for your child to go home alone.',
  SUSPENDED: 'The school temporarily paused permission.',
  REINSTATED: 'The school restored permission.',
  SUSPENSION_EXPIRED: 'The temporary school restriction ended.',
}

export function DismissalEvaluation({
  decision,
  parentFriendly = false,
}: {
  decision: DismissalEvaluation
  parentFriendly?: boolean
}) {
  return (
    <Card className="space-y-2 border-line bg-surface-2 p-4">
      <div className="flex flex-wrap items-center gap-2">
        <p className="text-sm font-medium text-ink">{parentFriendly ? 'Can your child go home alone?' : 'Effective dismissal decision'}</p>
        <Badge tone={decision.allowed ? 'ok' : 'warn'}>{decision.allowed ? 'Allowed' : 'Not allowed'}</Badge>
        {!parentFriendly && <span className="text-xs text-ink-3">{decision.code}</span>}
      </div>
      <p className="text-sm text-ink-2">
        {parentFriendly
          ? PARENT_DECISION_EXPLANATIONS[decision.code] ?? 'The school could not confirm that your child may go home alone. Please contact the school office.'
          : decision.explanation}
      </p>
    </Card>
  )
}

function formatRecordedAt(value: string, timeZone?: string | null) {
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: 'medium',
    timeStyle: 'short',
    ...(timeZone ? { timeZone } : {}),
  }).format(new Date(value))
}

export function DismissalHistory({
  history,
  timeZone,
  parentFriendly = false,
}: {
  history: DismissalHistoryItem[]
  timeZone?: string | null
  parentFriendly?: boolean
}) {
  if (!history.length) {
    return <p className="text-sm text-ink-3">{parentFriendly ? 'No permission changes yet.' : 'No dismissal authorization history yet.'}</p>
  }

  return (
    <ol className="space-y-3">
      {history.map((item) => (
        <li key={item.id} className="rounded-lg border border-line p-3">
          <div className="flex flex-wrap items-center gap-2">
            <Badge tone="neutral">{parentFriendly ? item.source === 'PARENT' ? 'You' : 'School' : item.source}</Badge>
            <p className="font-medium text-ink">{parentFriendly
              ? PARENT_HISTORY_ACTIONS[item.action] ?? (item.source === 'PARENT' ? 'You changed this permission.' : 'The school changed this permission.')
              : item.action.replaceAll('_', ' ')}</p>
            <span className="text-xs text-ink-3">{formatRecordedAt(item.recordedAt, timeZone)}</span>
          </div>
          {item.reason && <p className="mt-2 text-sm text-ink-2">{parentFriendly ? `Note: ${item.reason}` : item.reason}</p>}
          {!parentFriendly && item.actorUserId && <p className="mt-1 text-xs text-ink-3">Actor ID: {item.actorUserId}</p>}
          {!parentFriendly && (item.beforeState || item.afterState) && (
            <details className="mt-2 text-xs text-ink-2">
              <summary className="cursor-pointer">Recorded state changes</summary>
              <div className="mt-2 grid gap-2 sm:grid-cols-2">
                {item.beforeState && <div><p className="font-medium">Before</p><pre className="mt-1 overflow-x-auto whitespace-pre-wrap rounded bg-surface-2 p-2">{JSON.stringify(item.beforeState, null, 2)}</pre></div>}
                {item.afterState && <div><p className="font-medium">After</p><pre className="mt-1 overflow-x-auto whitespace-pre-wrap rounded bg-surface-2 p-2">{JSON.stringify(item.afterState, null, 2)}</pre></div>}
              </div>
            </details>
          )}
        </li>
      ))}
    </ol>
  )
}
