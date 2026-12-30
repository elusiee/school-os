import { useEffect, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Info } from 'lucide-react'
import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'
import {
  getParentPickupPreferences,
  updateParentPickupPreferences,
  type ParentPickupPreferenceRequest,
  type ParentPickupPreferencesResponse,
} from '@/lib/api/gate'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Textarea } from '@/components/ui/primitives'
import { Select, Tabs } from '@/components/ui/controls'
import { normalizeError } from '@/lib/api/errors'
import { fullName } from '@/lib/format'

const PICKUP_RESTRICTION_CONFLICT_PREFIX = 'PICKUP_PREFERENCE_RESTRICTION_CONFLICT:'
const PICKUP_POLICY_UNAVAILABLE_PREFIX = 'PICKUP_POLICY_UNAVAILABLE:'

const WEEKDAYS = [
  { value: 1, label: 'Monday' },
  { value: 2, label: 'Tuesday' },
  { value: 3, label: 'Wednesday' },
  { value: 4, label: 'Thursday' },
  { value: 5, label: 'Friday' },
  { value: 6, label: 'Saturday' },
  { value: 7, label: 'Sunday' },
]

function toClock(hour: string, minute: string, period: string) {
  let hour24 = Number(hour) % 12
  if (period === 'PM') hour24 += 12
  return `${String(hour24).padStart(2, '0')}:${minute}`
}

function fromClock(value: string) {
  const [rawHour = '14', minute = '00'] = value.split(':')
  const hour24 = Number(rawHour)
  return {
    hour: String(hour24 % 12 || 12),
    minute,
    period: hour24 >= 12 ? 'PM' : 'AM',
  }
}

function formatClock(value: string) {
  const clock = fromClock(value)
  return `${clock.hour}:${clock.minute} ${clock.period}`
}

function describeRule(expression: Record<string, unknown>) {
  const root = expression.root
  if (!root || typeof root !== 'object') return 'Saved pickup rule'
  const group = root as { op?: string; children?: Array<Record<string, unknown>> }
  const details = (group.children ?? []).map((condition) => {
    if (condition.type === 'WEEKDAY' && Array.isArray(condition.values)) {
      return `Days: ${condition.values.map((value) =>
        WEEKDAYS.find((day) => day.value === value)?.label ?? String(value)).join(', ')}`
    }
    if (condition.type === 'TIME_RANGE') {
      return `${formatClock(String(condition.start))}-${formatClock(String(condition.end))}`
    }
    if (condition.type === 'DATE_RANGE') {
      return `Dates: ${String(condition.start)} to ${String(condition.end)}`
    }
    return 'Schedule condition'
  })
  return details.length ? details.join(` ${group.op ?? 'AND'} `) : 'Saved pickup rule'
}

function TimeControl({
  id,
  label,
  value,
  onChange,
}: {
  id: string
  label: string
  value: string
  onChange: (value: string) => void
}) {
  const clock = fromClock(value)
  return (
    <Field id={`${id}-hour`} label={label}>
      {(aria) => (
        <div className="grid grid-cols-3 gap-2">
          <Select
            {...aria}
            aria-label={`${label} hour`}
            value={clock.hour}
            onChange={(event) => onChange(toClock(event.target.value, clock.minute, clock.period))}
          >
            {Array.from({ length: 12 }, (_, index) => String(index + 1)).map((hour) =>
              <option key={hour} value={hour}>{hour}</option>)}
          </Select>
          <Select
            aria-label={`${label} minute`}
            value={clock.minute}
            onChange={(event) => onChange(toClock(clock.hour, event.target.value, clock.period))}
          >
            {Array.from({ length: 60 }, (_, minute) => String(minute).padStart(2, '0')).map((minute) =>
              <option key={minute} value={minute}>{minute}</option>)}
          </Select>
          <Select
            aria-label={`${label} AM or PM`}
            value={clock.period}
            onChange={(event) => onChange(toClock(clock.hour, clock.minute, event.target.value))}
          >
            <option value="AM">AM</option>
            <option value="PM">PM</option>
          </Select>
        </div>
      )}
    </Field>
  )
}

type ApplyTo = 'current' | 'all' | 'choose'
type PreferenceView = 'edit' | 'saved'
type ChildPickupStatus = ParentPickupPreferencesResponse['children'][number]
type PickupRestrictionNotice = { title: string; description: string; reason: string }

function PickupStatusIndicator({
  status,
  onShowRestriction,
}: {
  status?: ChildPickupStatus
  onShowRestriction: (reason: string) => void
}) {
  if (!status) return <Badge tone="neutral">Checking status</Badge>
  return (
    <span className="inline-flex flex-wrap items-center gap-1.5">
      {status.policyEvaluationAvailable
        ? <Badge tone={status.effectivePickupRequired ? 'warn' : 'neutral'}>
            {status.effectivePickupRequired ? 'Pickup verification on' : 'Off (default)'}
          </Badge>
        : <Badge tone="warn">Status needs review</Badge>}
      {status.ordinaryReleaseBlocked && (
        <span className="inline-flex items-center gap-1">
          <Badge tone="danger">Restricted to leave by School</Badge>
          <button
            type="button"
            className="rounded p-1 text-ink-3 hover:bg-surface-2"
            title={status.schoolRestrictionReason || status.policyExplanation}
            aria-label={`School restriction details: ${status.schoolRestrictionReason || status.policyExplanation}`}
            onClick={() => onShowRestriction(status.schoolRestrictionReason || status.policyExplanation)}
          >
            <Info className="h-4 w-4" aria-hidden="true" />
          </button>
        </span>
      )}
    </span>
  )
}

export function ParentPickupPreferencePanel({
  children,
  currentChildId,
}: {
  children: ParentChildSummaryResponse[]
  currentChildId: string
}) {
  const queryClient = useQueryClient()
  const [preferenceView, setPreferenceView] = useState<PreferenceView>('edit')
  const preferences = useQuery({
    queryKey: ['parent-gate', 'pickup-preferences'],
    queryFn: getParentPickupPreferences,
  })
  const [applyTo, setApplyTo] = useState<ApplyTo>('current')
  const [selectedIds, setSelectedIds] = useState<string[]>([])
  const [weekdays, setWeekdays] = useState<number[]>([1, 2, 3, 4, 5])
  const [conditionOperator, setConditionOperator] = useState<'AND' | 'OR'>('AND')
  const [startTime, setStartTime] = useState('14:00')
  const [endTime, setEndTime] = useState('18:00')
  const [useDateRange, setUseDateRange] = useState(false)
  const [startDate, setStartDate] = useState('')
  const [endDate, setEndDate] = useState('')
  const [reason, setReason] = useState('')
  const [pendingRequest, setPendingRequest] = useState<ParentPickupPreferenceRequest | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [restrictionNotice, setRestrictionNotice] = useState<PickupRestrictionNotice | null>(null)
  useEffect(() => {
    setApplyTo('current')
    setSelectedIds([])
    setError('')
    setSuccess('')
    setRestrictionNotice(null)
  }, [currentChildId])
  const childIds = children.map((child) => child.studentProfileId).filter((id): id is string => !!id)
  const currentChild = children.find((child) => child.studentProfileId === currentChildId)
  const targetIds = applyTo === 'current'
    ? childIds.includes(currentChildId) ? [currentChildId] : []
    : applyTo === 'all'
      ? childIds
      : selectedIds.filter((id) => childIds.includes(id))
  const statusByChild = new Map(
    (preferences.data?.children ?? []).map((item) => [item.studentProfileId, item]),
  )
  const currentChildRules = statusByChild.get(currentChildId)?.rules ?? []

  const toggleChild = (id: string, checked: boolean) => {
    setSelectedIds((current) => checked
      ? current.includes(id) ? current : [...current, id]
      : current.filter((item) => item !== id))
  }

  const toggleWeekday = (day: number, checked: boolean) => {
    setWeekdays((current) => checked
      ? current.includes(day) ? current : [...current, day].sort((a, b) => a - b)
      : current.filter((item) => item !== day))
  }

  const buildRequest = (enabled: boolean): ParentPickupPreferenceRequest | null => {
    if (!targetIds.length) {
      setError('Choose at least one child.')
      return null
    }
    if (targetIds.some((id) => statusByChild.get(id)?.canManage === false)) {
      setError('Ask the school to update the child’s account link before changing this preference.')
      return null
    }
    if (!reason.trim()) {
      setError('Enter a reason for this preference change.')
      return null
    }
    if (enabled && !weekdays.length) {
      setError('Choose at least one day of the week.')
      return null
    }
    if (enabled && startTime === endTime) {
      setError('Start and end times must be different.')
      return null
    }
    if (enabled && useDateRange && (!startDate || !endDate || startDate > endDate)) {
      setError('Choose a valid date range with the start date on or before the end date.')
      return null
    }
    const conditions: Record<string, unknown>[] = enabled
      ? [
          { type: 'WEEKDAY', values: weekdays },
          { type: 'TIME_RANGE', start: startTime, end: endTime },
        ]
      : [
          { type: 'WEEKDAY', values: weekdays.length ? weekdays : [1, 2, 3, 4, 5, 6, 7] },
          { type: 'TIME_RANGE', start: '00:00', end: '23:59' },
        ]
    if (enabled && useDateRange) conditions.push({ type: 'DATE_RANGE', start: startDate, end: endDate })
    return {
      operationId: crypto.randomUUID(),
      enabled,
      studentIds: [...targetIds],
      reason: reason.trim(),
      expression: { schemaVersion: 2, root: { op: conditionOperator, children: conditions } },
    }
  }

  const submit = async (enabled: boolean) => {
    const request = buildRequest(enabled)
    if (!request) return
    setPendingRequest(request)
    await send(request)
  }

  const send = async (request: ParentPickupPreferenceRequest) => {
    setBusy(true)
    setError('')
    setSuccess('')
    try {
      await updateParentPickupPreferences(request)
      await queryClient.invalidateQueries({ queryKey: ['parent-gate', 'pickup-preferences'] })
      setPendingRequest(null)
      setSuccess(request.enabled ? 'Pickup preference saved.' : 'Pickup preference disabled for the selected children.')
      if (request.studentIds.includes(currentChildId)) setPreferenceView('saved')
    } catch (cause) {
      const apiError = normalizeError(cause)
      const conflictIndex = apiError.message.indexOf(PICKUP_RESTRICTION_CONFLICT_PREFIX)
      if (apiError.status === 409 && conflictIndex >= 0) {
        setPendingRequest(null)
        setRestrictionNotice({
          title: 'Restricted to leave by School',
          description: 'Your pickup preference was not changed.',
          reason: apiError.message.slice(conflictIndex + PICKUP_RESTRICTION_CONFLICT_PREFIX.length).trim(),
        })
      } else if (apiError.status === 409 && apiError.message.includes(PICKUP_POLICY_UNAVAILABLE_PREFIX)) {
        setPendingRequest(null)
        setRestrictionNotice({
          title: 'Pickup preference not changed',
          description: 'School pickup rules could not be checked, so this change was blocked.',
          reason: 'Try again later or contact the school.',
        })
      } else {
        setError('Could not save the pickup preference. Retry the same request or review your selection.')
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <Card className="space-y-4 p-5">
      <div>
        <h2 className="font-semibold text-ink">Pickup preference</h2>
        <p className="mt-1 text-sm text-ink-2">
          Choose when you want the school to ask an authorized adult to pick up your child or children. The school may require pickup at other times.
        </p>
      </div>
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-surface-2 p-3">
        <span className="text-sm font-medium text-ink">Current pickup status for {fullName(currentChild) || 'this child'}</span>
        <PickupStatusIndicator
          status={statusByChild.get(currentChildId)}
          onShowRestriction={(message) => {
            setRestrictionNotice({
              title: 'Restricted to leave by School',
              description: 'This school rule is active for this child.',
              reason: message,
            })
          }}
        />
      </div>

      <Tabs
        label="Pickup preference options"
        value={preferenceView}
        onChange={setPreferenceView}
        tabs={[
          { value: 'edit', label: 'Set preference' },
          { value: 'saved', label: `Saved rules (${currentChildRules.length})` },
        ]}
      />
      {preferences.isError && (
        <p role="alert" className="text-sm text-danger">
          Could not load saved preferences. <button type="button" className="underline" onClick={() => void preferences.refetch()}>Retry</button>
        </p>
      )}
      {success && <p role="status" className="text-sm text-ink">{success}</p>}
      <div
        role="tabpanel"
        id="panel-edit"
        aria-labelledby="tab-edit"
        hidden={preferenceView !== 'edit'}
        className="space-y-4"
      >
      <Field id="parent-pickup-scope" label="Who is this for?">
        {(aria) => (
          <Select {...aria} value={applyTo} onChange={(event) => setApplyTo(event.target.value as ApplyTo)}>
            <option value="current">This child: {fullName(currentChild) || 'Selected child'}</option>
            <option value="all">All children linked to my account</option>
            <option value="choose">Choose children</option>
          </Select>
        )}
      </Field>
      {applyTo === 'choose' && (
        <fieldset className="space-y-2">
          <legend className="text-sm font-medium text-ink">Choose one or more children</legend>
          {children.map((child) => {
            const id = child.studentProfileId
            if (!id) return null
            const status = statusByChild.get(id)
            return (
              <label key={id} className="flex items-center gap-2 rounded-lg border border-line p-3 text-sm text-ink">
                <input
                  type="checkbox"
                  className="h-4 w-4 rounded border-line accent-[color:var(--brand)]"
                  checked={selectedIds.includes(id)}
                  onChange={(event) => toggleChild(id, event.target.checked)}
                />
                <span>{fullName(child) || 'Student'}</span>
                <span className="ml-auto flex flex-col items-end gap-1 text-xs text-ink-3">
                  {status?.canManage === false
                    ? 'Relationship needs reconciliation'
                    : status?.pickupRequired ? 'Your pickup preference is active' : 'No parent rule'}
                  <PickupStatusIndicator
                    status={status}
                    onShowRestriction={(message) => {
                      setRestrictionNotice({
                        title: 'Restricted to leave by School',
                        description: 'This school rule is active for this child.',
                        reason: message,
                      })
                    }}
                  />
                </span>
              </label>
            )
          })}
        </fieldset>
      )}
      {applyTo === 'all' && (
        <p className="rounded-lg bg-surface-2 p-3 text-sm text-ink-2">
          This will apply to {childIds.length} {childIds.length === 1 ? 'child' : 'children'} linked to your account now. Children linked later will not be added automatically.
        </p>
      )}

      {(preferences.data?.children ?? []).some((item) => item.canManage === false) && (
        <p className="text-sm text-ink-2">
          A child whose relationship is unresolved must be reconciled by the school before you can manage that child’s preference.
        </p>
      )}

      <div className="space-y-3 rounded-lg border border-line p-4">
        <h3 className="text-sm font-semibold text-ink">When should this apply?</h3>
        <fieldset className="grid gap-2 sm:grid-cols-2">
          <legend className="sr-only">Days of the week</legend>
          {WEEKDAYS.map((day) => (
            <label key={day.value} className="flex items-center gap-2 text-sm text-ink">
              <input
                type="checkbox"
                className="h-4 w-4 rounded border-line accent-[color:var(--brand)]"
                checked={weekdays.includes(day.value)}
                onChange={(event) => toggleWeekday(day.value, event.target.checked)}
              />
              {day.label}
            </label>
          ))}
        </fieldset>
        <div className="grid gap-3 sm:grid-cols-2">
          <TimeControl id="parent-pickup-start" label="Start time" value={startTime} onChange={setStartTime} />
          <TimeControl id="parent-pickup-end" label="End time" value={endTime} onChange={setEndTime} />
        </div>
        <Field id="parent-pickup-operator" label="When more than one condition is selected">
          {(aria) => (
            <Select {...aria} value={conditionOperator} onChange={(event) =>
              setConditionOperator(event.target.value as 'AND' | 'OR')}>
              <option value="AND">All must match</option>
              <option value="OR">Any one can match</option>
            </Select>
          )}
        </Field>
        <label className="flex items-center gap-2 text-sm text-ink">
          <input
            type="checkbox"
            className="h-4 w-4 rounded border-line accent-[color:var(--brand)]"
            checked={useDateRange}
            onChange={(event) => setUseDateRange(event.target.checked)}
          />
          Limit this rule to a date range
        </label>
        {useDateRange && (
          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="parent-pickup-start-date" label="Start date">
              {(aria) => <Input {...aria} type="date" value={startDate} onChange={(event) => setStartDate(event.target.value)} />}
            </Field>
            <Field id="parent-pickup-end-date" label="End date">
              {(aria) => <Input {...aria} type="date" value={endDate} onChange={(event) => setEndDate(event.target.value)} />}
            </Field>
          </div>
        )}
        <p className="text-xs text-ink-3">Times are interpreted in each child’s school branch timezone. Separate saved rules combine using OR.</p>
      </div>

      <Field id="parent-pickup-reason" label="Why are you changing this?">
        {(aria) => <Textarea {...aria} value={reason} onChange={(event) => setReason(event.target.value)} maxLength={2000} />}
      </Field>
      <div className="flex flex-wrap gap-2">
        <Button type="button" loading={busy} onClick={() => void submit(true)}>Turn on pickup preference</Button>
        <Button type="button" variant="secondary" loading={busy} onClick={() => void submit(false)}>Turn off for selected children</Button>
        {pendingRequest && (
          <Button type="button" variant="ghost" loading={busy} onClick={() => void send(pendingRequest)}>
            Retry same request
          </Button>
        )}
      </div>
      <p className="text-xs text-ink-3">Your rules combine with each other. The school can always require pickup for safety.</p>
      {error && <p role="alert" className="text-sm text-danger">{error}</p>}
      </div>
      <div
        role="tabpanel"
        id="panel-saved"
        aria-labelledby="tab-saved"
        hidden={preferenceView !== 'saved'}
      >
        <h3 className="text-sm font-semibold text-ink">
          Saved rules for {fullName(currentChild) || 'this child'}
        </h3>
        {preferences.isPending ? (
          <p className="mt-2 text-sm text-ink-2">Loading saved rules…</p>
        ) : currentChildRules.length ? (
          <ul className="mt-3 space-y-2">
            {currentChildRules.map((rule, index) => (
              <li key={rule.ruleId} className="rounded-lg border border-line bg-surface-2 p-3 text-sm">
                <p className="font-medium text-ink">{rule.reason || `Saved rule ${index + 1}`}</p>
                <p className="mt-1 text-ink-2">{describeRule(rule.expression)}</p>
                {(rule.effectiveStartDate || rule.effectiveEndDate) && (
                  <p className="mt-1 text-xs text-ink-3">
                    Applies {rule.effectiveStartDate ? `from ${rule.effectiveStartDate}` : ''}
                    {rule.effectiveStartDate && rule.effectiveEndDate ? ' ' : ''}
                    {rule.effectiveEndDate ? `through ${rule.effectiveEndDate}` : ''}
                  </p>
                )}
              </li>
            ))}
          </ul>
        ) : (
          <p className="mt-2 rounded-lg bg-surface-2 p-3 text-sm text-ink-2">
            No saved pickup rules for this child.
          </p>
        )}
        <p className="mt-3 text-xs text-ink-3">
          Rules for other children stay with their profiles. Switch the child at the top of the page to view them.
        </p>
      </div>
      <Modal
        open={restrictionNotice !== null}
        onOpenChange={(open) => !open && setRestrictionNotice(null)}
        size="sm"
        title={restrictionNotice?.title ?? ''}
        description={restrictionNotice?.description}
      >
        <p className="text-sm text-ink-2">{restrictionNotice?.reason}</p>
        <div className="mt-4 flex justify-end">
          <Button type="button" variant="secondary" onClick={() => setRestrictionNotice(null)}>Close</Button>
        </div>
      </Modal>
    </Card>
  )
}
