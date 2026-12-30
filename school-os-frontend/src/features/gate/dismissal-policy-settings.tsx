import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  createGateDismissalRestriction,
  disableGateDismissalRestriction,
  listGateDismissalRestrictions,
  type GateDismissalRestrictionRequest,
  type GatePolicyTargetType,
} from '@/lib/api/gate'
import { useListParents } from '@/lib/api/generated/endpoints/user-controller/user-controller'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useSectionOptions } from '@/features/academics/options'
import { StudentPicker } from '@/features/shared/student-picker'
import { Button } from '@/components/ui/button'
import { Select } from '@/components/ui/controls'
import { Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { ErrorState } from '@/components/ui/states'

type Operator = 'AND' | 'OR'
type ConditionType = 'WEEKDAY' | 'SPECIFIC_DATE' | 'DATE_RANGE' | 'TIME_RANGE' | 'AGE_RANGE' |
  'WHOLE_SCHOOL' | 'BRANCH' | 'CLASS' | 'SECTION' | 'STUDENT' | 'GUARDIAN'

type ConditionNode = {
  kind: 'condition'
  type: ConditionType
  values?: number[]
  date?: string
  start?: string
  end?: string
  minimumAge?: number
  maximumAge?: number
  id?: string
}

type GroupNode = {
  kind: 'group'
  op: Operator
  children: RuleNode[]
}

type RuleNode = ConditionNode | GroupNode

const weekdays = [
  { value: 1, label: 'Mon' },
  { value: 2, label: 'Tue' },
  { value: 3, label: 'Wed' },
  { value: 4, label: 'Thu' },
  { value: 5, label: 'Fri' },
  { value: 6, label: 'Sat' },
  { value: 7, label: 'Sun' },
]

const conditionLabels: Record<ConditionType, string> = {
  WEEKDAY: 'Day of week',
  SPECIFIC_DATE: 'Specific date',
  DATE_RANGE: 'Date range',
  TIME_RANGE: 'Time range',
  AGE_RANGE: 'Student age',
  WHOLE_SCHOOL: 'Whole school',
  BRANCH: 'Active branch',
  CLASS: 'Class',
  SECTION: 'Section',
  STUDENT: 'Student',
  GUARDIAN: 'Guardian',
}

function newCondition(type: ConditionType, branchId: string): ConditionNode {
  switch (type) {
    case 'WEEKDAY':
      return { kind: 'condition', type, values: [1, 2, 3, 4, 5] }
    case 'TIME_RANGE':
      return { kind: 'condition', type, start: '14:00', end: '18:00' }
    case 'BRANCH':
      return { kind: 'condition', type, id: branchId }
    default:
      return { kind: 'condition', type }
  }
}

function defaultRule(): GroupNode {
  return { kind: 'group', op: 'AND', children: [] }
}

function serialize(node: RuleNode): Record<string, unknown> {
  if (node.kind === 'group') {
    return { op: node.op, children: node.children.map(serialize) }
  }
  switch (node.type) {
    case 'WEEKDAY':
      return { type: node.type, values: node.values ?? [] }
    case 'SPECIFIC_DATE':
      return { type: node.type, date: node.date ?? '' }
    case 'DATE_RANGE':
    case 'TIME_RANGE':
      return { type: node.type, start: node.start ?? '', end: node.end ?? '' }
    case 'AGE_RANGE':
      return {
        type: node.type,
        ...(node.minimumAge === undefined ? {} : { min: node.minimumAge }),
        ...(node.maximumAge === undefined ? {} : { max: node.maximumAge }),
      }
    case 'WHOLE_SCHOOL':
      return { type: node.type }
    default:
      return { type: node.type, id: node.id ?? '' }
  }
}

function validateRule(node: RuleNode, depth = 1): string | null {
  if (depth > 6) return 'Rules can be nested up to five groups below the root.'
  if (node.kind === 'group') {
    if (!node.children.length) return 'Every AND/OR group needs at least one condition.'
    if (node.children.length > 32) return 'A group can contain up to 32 conditions.'
    for (const child of node.children) {
      const error = validateRule(child, depth + 1)
      if (error) return error
    }
    return null
  }
  if (node.type === 'WEEKDAY' && !node.values?.length) return 'Choose at least one day of the week.'
  if (node.type === 'SPECIFIC_DATE' && !node.date) return 'Choose a specific date.'
  if (node.type === 'DATE_RANGE') {
    if (!node.start || !node.end) return 'Choose both dates for the date range.'
    if (node.start > node.end) return 'The start date must be on or before the end date.'
  }
  if (node.type === 'TIME_RANGE') {
    if (!node.start || !node.end) return 'Choose both times for the time range.'
    if (node.start === node.end) return 'Start and end times must be different.'
  }
  if (node.type === 'AGE_RANGE') {
    if (node.minimumAge === undefined && node.maximumAge === undefined) return 'Enter a minimum age, maximum age, or both.'
    if (node.minimumAge !== undefined && (!Number.isInteger(node.minimumAge) || node.minimumAge < 0 || node.minimumAge > 120)) return 'Minimum age must be a whole number from 0 to 120.'
    if (node.maximumAge !== undefined && (!Number.isInteger(node.maximumAge) || node.maximumAge < 0 || node.maximumAge > 120)) return 'Maximum age must be a whole number from 0 to 120.'
    if (node.minimumAge !== undefined && node.maximumAge !== undefined && node.minimumAge > node.maximumAge) {
      return 'Minimum age must not exceed maximum age.'
    }
  }
  if (['BRANCH', 'CLASS', 'SECTION', 'STUDENT', 'GUARDIAN'].includes(node.type) && !node.id) {
    return `Choose a ${conditionLabels[node.type].toLowerCase()}.`
  }
  return null
}

function countNodes(node: RuleNode): number {
  return 1 + (node.kind === 'group' ? node.children.reduce((count, child) => count + countNodes(child), 0) : 0)
}

function replaceAtPath(
  node: RuleNode,
  path: number[],
  update: (current: RuleNode) => RuleNode,
): RuleNode {
  if (!path.length) return update(node)
  if (node.kind !== 'group') return node
  const [index, ...rest] = path
  return {
    ...node,
    children: node.children.map((child, childIndex) =>
      childIndex === index ? replaceAtPath(child, rest, update) : child),
  }
}

function parseClock(value: string) {
  const [rawHour = '14', minute = '00'] = value.split(':')
  const hour24 = Number(rawHour)
  return {
    hour: String(hour24 % 12 || 12),
    minute,
    period: hour24 >= 12 ? 'PM' : 'AM',
  }
}

function formatClock(hour: string, minute: string, period: string) {
  let hour24 = Number(hour) % 12
  if (period === 'PM') hour24 += 12
  return `${String(hour24).padStart(2, '0')}:${minute}`
}

function TimeInput({ id, label, value, onChange }: {
  id: string
  label: string
  value: string
  onChange: (value: string) => void
}) {
  const clock = parseClock(value)
  return (
    <Field id={`${id}-hour`} label={label}>
      {(aria) => (
        <div className="grid grid-cols-3 gap-2">
          <Select {...aria} aria-label={`${label} hour`} value={clock.hour} onChange={(event) =>
            onChange(formatClock(event.target.value, clock.minute, clock.period))}>
            {Array.from({ length: 12 }, (_, index) => String(index + 1)).map((hour) =>
              <option key={hour} value={hour}>{hour}</option>)}
          </Select>
          <Select aria-label={`${label} minute`} value={clock.minute} onChange={(event) =>
            onChange(formatClock(clock.hour, event.target.value, clock.period))}>
            {Array.from({ length: 60 }, (_, minute) => String(minute).padStart(2, '0')).map((minute) =>
              <option key={minute} value={minute}>{minute}</option>)}
          </Select>
          <Select aria-label={`${label} AM or PM`} value={clock.period} onChange={(event) =>
            onChange(formatClock(clock.hour, clock.minute, event.target.value))}>
            <option value="AM">AM</option>
            <option value="PM">PM</option>
          </Select>
        </div>
      )}
    </Field>
  )
}

function ConditionEditor({ node, path, branchId, conditionTypes, sections, parents, onChange, onRemove }: {
  node: ConditionNode
  path: number[]
  branchId: string
  conditionTypes: ConditionType[]
  sections: ReturnType<typeof useSectionOptions>['sections']
  parents: Array<{ id?: string; firstName?: string; lastName?: string; otherNames?: string }>
  onChange: (node: ConditionNode) => void
  onRemove: () => void
}) {
  const sectionOptions = sections
    .filter((section) => section.id && section.isActive !== false)
    .map((section) => ({ value: section.id!, label: [section.className, section.name].filter(Boolean).join(' ') }))
  const classOptions = Array.from(new Map(sections
    .filter((section) => section.classId)
    .map((section) => [section.classId!, { value: section.classId!, label: section.className ?? 'Class' }])).values())

  const update = (patch: Partial<ConditionNode>) => onChange({ ...node, ...patch })
  const fieldId = `rule-${path.join('-') || 'root'}`

  return (
    <div className="space-y-3 rounded-lg border border-line bg-surface p-3">
      <div className="flex items-end gap-3">
        <Field id={`${fieldId}-type`} label="Condition">
          {(aria) => (
            <Select {...aria} value={node.type} onChange={(event) =>
              onChange(newCondition(event.target.value as ConditionType, branchId))}>
              {conditionTypes.map((type) => <option key={type} value={type}>{conditionLabels[type]}</option>)}
            </Select>
          )}
        </Field>
        <Button type="button" variant="secondary" onClick={onRemove}>Remove</Button>
      </div>

      {node.type === 'WEEKDAY' && (
        <div>
          <p className="mb-2 text-sm font-medium text-ink">Applies on</p>
          <div className="flex flex-wrap gap-2">
            {weekdays.map((day) => {
              const selected = node.values?.includes(day.value) ?? false
              return (
                <Button
                  key={day.value}
                  type="button"
                  variant={selected ? 'primary' : 'secondary'}
                  aria-pressed={selected}
                  onClick={() => update({
                    values: selected
                      ? (node.values ?? []).filter((value) => value !== day.value)
                      : [...(node.values ?? []), day.value].sort(),
                  })}
                >
                  {day.label}
                </Button>
              )
            })}
          </div>
        </div>
      )}

      {node.type === 'SPECIFIC_DATE' && (
        <Field id={`${fieldId}-date`} label="Date">
          {(aria) => <Input {...aria} type="date" value={node.date ?? ''} onChange={(event) => update({ date: event.target.value })} />}
        </Field>
      )}

      {node.type === 'DATE_RANGE' && (
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id={`${fieldId}-start-date`} label="Start date">
            {(aria) => <Input {...aria} type="date" value={node.start ?? ''} onChange={(event) => update({ start: event.target.value })} />}
          </Field>
          <Field id={`${fieldId}-end-date`} label="End date">
            {(aria) => <Input {...aria} type="date" value={node.end ?? ''} onChange={(event) => update({ end: event.target.value })} />}
          </Field>
        </div>
      )}

      {node.type === 'TIME_RANGE' && (
        <>
          <div className="grid gap-3 sm:grid-cols-2">
            <TimeInput id={`${fieldId}-start`} label="Start time" value={node.start ?? '14:00'} onChange={(start) => update({ start })} />
            <TimeInput id={`${fieldId}-end`} label="End time" value={node.end ?? '18:00'} onChange={(end) => update({ end })} />
          </div>
          <p className="text-xs text-ink-3">Uses the branch’s local time. Start is inclusive; end is exclusive. Overnight ranges are supported.</p>
        </>
      )}

      {node.type === 'AGE_RANGE' && (
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id={`${fieldId}-min-age`} label="Minimum age">
            {(aria) => <Input {...aria} type="number" min={0} max={120} step={1} value={node.minimumAge ?? ''} onChange={(event) =>
              update({ minimumAge: event.target.value === '' ? undefined : Number(event.target.value) })} />}
          </Field>
          <Field id={`${fieldId}-max-age`} label="Maximum age">
            {(aria) => <Input {...aria} type="number" min={0} max={120} step={1} value={node.maximumAge ?? ''} onChange={(event) =>
              update({ maximumAge: event.target.value === '' ? undefined : Number(event.target.value) })} />}
          </Field>
        </div>
      )}

      {node.type === 'BRANCH' && (
        <Field id={`${fieldId}-branch`} label="Branch">
          {(aria) => (
            <Select {...aria} value={node.id ?? ''} onChange={(event) => update({ id: event.target.value })}>
              {branchId && <option value={branchId}>Active branch</option>}
            </Select>
          )}
        </Field>
      )}

      {node.type === 'CLASS' && (
        <Field id={`${fieldId}-class`} label="Class">
          {(aria) => (
            <Select {...aria} value={node.id ?? ''} onChange={(event) => update({ id: event.target.value })}>
              <option value="">Choose a class</option>
              {classOptions.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
            </Select>
          )}
        </Field>
      )}

      {node.type === 'SECTION' && (
        <Field id={`${fieldId}-section`} label="Section">
          {(aria) => (
            <Select {...aria} value={node.id ?? ''} onChange={(event) => update({ id: event.target.value })}>
              <option value="">Choose a section</option>
              {sectionOptions.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
            </Select>
          )}
        </Field>
      )}

      {node.type === 'STUDENT' && (
        <Field id={`${fieldId}-student`} label="Student">
          {(aria) => <StudentPicker {...aria} value={node.id ?? ''} onChange={(id) => update({ id })} />}
        </Field>
      )}

      {node.type === 'GUARDIAN' && (
        <Field id={`${fieldId}-guardian`} label="Guardian">
          {(aria) => (
            <Select {...aria} value={node.id ?? ''} onChange={(event) => update({ id: event.target.value })}>
              <option value="">Choose a guardian</option>
              {parents.map((parent) => {
                const name = [parent.firstName, parent.otherNames, parent.lastName].filter(Boolean).join(' ')
                return parent.id ? <option key={parent.id} value={parent.id}>{name || 'Parent account'}</option> : null
              })}
            </Select>
          )}
        </Field>
      )}

      {node.type === 'WHOLE_SCHOOL' && (
        <p className="text-sm text-ink-2">Matches every student in the school, subject to the group’s other conditions.</p>
      )}
    </div>
  )
}

function GroupEditor({ node, path, depth, totalNodes, branchId, conditionTypes, sections, parents, onUpdate, onRemove }: {
  node: GroupNode
  path: number[]
  depth: number
  totalNodes: number
  branchId: string
  conditionTypes: ConditionType[]
  sections: ReturnType<typeof useSectionOptions>['sections']
  parents: Array<{ id?: string; firstName?: string; lastName?: string; otherNames?: string }>
  onUpdate: (path: number[], update: (node: RuleNode) => RuleNode) => void
  onRemove?: () => void
}) {
  return (
    <Card className={depth ? 'space-y-3 border border-line bg-surface-2 p-3' : 'space-y-3 border border-line p-4'}>
      <div className="flex flex-wrap items-end gap-3">
        <Field id={`group-${path.join('-') || 'root'}-operator`} label="Match">
          {(aria) => (
            <Select {...aria} value={node.op} onChange={(event) =>
              onUpdate(path, (current) => current.kind === 'group'
                ? { ...current, op: event.target.value as Operator }
                : current)}>
              <option value="AND">All conditions (AND)</option>
              <option value="OR">Any condition (OR)</option>
            </Select>
          )}
        </Field>
        {onRemove && <Button type="button" variant="secondary" onClick={onRemove}>Remove group</Button>}
      </div>

      <div className="space-y-3">
        {!node.children.length && (
          <p className="rounded-lg border border-dashed border-line p-3 text-sm text-ink-3">
            This group has no conditions yet. Add a condition or a nested group to define when the restriction applies.
          </p>
        )}
        {node.children.map((child, index) => {
          const childPath = [...path, index]
          const remove = () => onUpdate(path, (current) => current.kind === 'group'
            ? { ...current, children: current.children.filter((_, childIndex) => childIndex !== index) }
            : current)
          return child.kind === 'group'
            ? (
              <GroupEditor
                key={childPath.join('-')}
                node={child}
                path={childPath}
                depth={depth + 1}
                totalNodes={totalNodes}
                branchId={branchId}
                conditionTypes={conditionTypes}
                sections={sections}
                parents={parents}
                onUpdate={onUpdate}
                onRemove={remove}
              />
            )
            : (
              <ConditionEditor
                key={childPath.join('-')}
                node={child}
                path={childPath}
                branchId={branchId}
                conditionTypes={conditionTypes}
                sections={sections}
                parents={parents}
                onChange={(updated) => onUpdate(childPath, () => updated)}
                onRemove={remove}
              />
            )
        })}
      </div>

      <div className="flex flex-wrap gap-2">
        <Button
          type="button"
          variant="secondary"
          disabled={node.children.length >= 32 || totalNodes >= 128}
          onClick={() => onUpdate(path, (current) => current.kind === 'group'
            ? { ...current, children: [...current.children, newCondition('WEEKDAY', branchId)] }
            : current)}
        >
          Add condition
        </Button>
        <Button
          type="button"
          variant="secondary"
          disabled={depth >= 5 || node.children.length >= 32 || totalNodes > 126}
          onClick={() => onUpdate(path, (current) => current.kind === 'group'
            ? {
                ...current,
                children: [...current.children, {
                  kind: 'group',
                  op: 'AND',
                  children: [],
                }],
              }
            : current)}
        >
          Add nested group
        </Button>
      </div>
    </Card>
  )
}

export function DismissalPolicySettings({ branchId }: { branchId: string }) {
  const queryClient = useQueryClient()
  const { has } = usePermissions()
  const canViewClasses = has('CLASS_VIEW')
  const canViewStudents = has('STUDENT_VIEW')
  const canViewParents = has('PARENT_VIEW')
  const sections = useSectionOptions(canViewClasses)
  const parentsQuery = useListParents(
    { branchId, page: 0, size: 200 },
    { query: { enabled: canViewParents && !!branchId, retry: false } },
  )
  const parents = parentsQuery.data?.content ?? []
  const rules = useQuery({
    queryKey: ['gate', 'dismissal-restrictions', branchId],
    queryFn: listGateDismissalRestrictions,
  })
  const [scope, setScope] = useState<'WHOLE_SCHOOL' | 'BRANCH'>('BRANCH')
  const [reason, setReason] = useState('')
  const [root, setRoot] = useState<GroupNode>(defaultRule)
  const [error, setError] = useState('')
  const [disablingRuleId, setDisablingRuleId] = useState('')
  const [disableReason, setDisableReason] = useState('')
  const create = useMutation({
    mutationFn: (data: GateDismissalRestrictionRequest) => createGateDismissalRestriction(data),
    onSuccess: () => {
      setReason('')
      setRoot(defaultRule())
      setError('')
      void queryClient.invalidateQueries({ queryKey: ['gate', 'dismissal-restrictions', branchId] })
    },
    onError: () => setError('The dismissal restriction could not be created. Check the conditions and try again.'),
  })
  const disable = useMutation({
    mutationFn: ({ id, reason: disableReason }: { id: string; reason: string }) =>
      disableGateDismissalRestriction(id, disableReason),
    onSuccess: () => {
      setDisablingRuleId('')
      setDisableReason('')
      void queryClient.invalidateQueries({ queryKey: ['gate', 'dismissal-restrictions', branchId] })
    },
  })

  const conditionTypes: ConditionType[] = [
    'WEEKDAY', 'SPECIFIC_DATE', 'DATE_RANGE', 'TIME_RANGE', 'AGE_RANGE',
    'WHOLE_SCHOOL', 'BRANCH',
    ...(canViewClasses ? ['CLASS', 'SECTION'] as const : []),
    ...(canViewStudents ? ['STUDENT'] as const : []),
    ...(canViewParents ? ['GUARDIAN'] as const : []),
  ]

  const submit = () => {
    setError('')
    if (!reason.trim()) {
      setError('Enter a reason for this restriction.')
      return
    }
    if (scope === 'BRANCH' && !branchId) {
      setError('Select an active branch before creating a branch restriction.')
      return
    }
    const validationError = validateRule(root)
    if (validationError) {
      setError(validationError)
      return
    }
    void create.mutate({
      reason: reason.trim(),
      active: true,
      expression: { schemaVersion: 2, root: serialize(root) },
      targets: scope === 'WHOLE_SCHOOL'
        ? [{ targetType: 'WHOLE_SCHOOL' as GatePolicyTargetType }]
        : [{ targetType: 'BRANCH' as GatePolicyTargetType, targetId: branchId }],
    })
  }

  const updateRule = (path: number[], update: (node: RuleNode) => RuleNode) => {
    setRoot((current) => {
      const updated = replaceAtPath(current, path, update)
      return updated.kind === 'group' ? updated : current
    })
  }

  return (
    <Card className="mt-4 space-y-5 p-5">
      <div>
        <h3 className="text-sm font-semibold text-ink">School dismissal restrictions</h3>
        <p className="mt-1 text-xs text-ink-3">Restrictions block both independent departure and ordinary verified pickup. Only an authorized exceptional release can proceed.</p>
      </div>
      {rules.isPending ? <Skeleton className="h-32 w-full" /> :
        rules.isError ? <ErrorState error={rules.error} onRetry={() => void rules.refetch()} /> :
          <div className="space-y-2">
            {rules.data?.length ? rules.data.map((rule) => (
              <div key={rule.id} className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-line p-3">
                <div>
                  <p className="text-sm font-medium text-ink">{rule.scope === 'WHOLE_SCHOOL' ? 'Whole school' : 'This branch'} restriction</p>
                  <p className="text-xs text-ink-3">{rule.status} · {rule.reason ?? 'No reason provided'}</p>
                </div>
                {rule.status === 'ACTIVE' && (
                  disablingRuleId === rule.id
                    ? (
                      <div className="flex flex-wrap items-end gap-2">
                        <Field id={`disable-reason-${rule.id}`} label="Reason for disabling">
                          {(aria) => <Input {...aria} value={disableReason} onChange={(event) => setDisableReason(event.target.value)} />}
                        </Field>
                        <Button
                          variant="secondary"
                          loading={disable.isPending}
                          disabled={!disableReason.trim()}
                          onClick={() => disable.mutate({ id: rule.id, reason: disableReason.trim() })}
                        >
                          Confirm disable
                        </Button>
                        <Button variant="secondary" disabled={disable.isPending} onClick={() => setDisablingRuleId('')}>Cancel</Button>
                      </div>
                    )
                    : <Button variant="secondary" onClick={() => { setDisablingRuleId(rule.id); setDisableReason('') }}>Disable</Button>
                )}
              </div>
            )) : <p className="text-sm text-ink-3">No dismissal restrictions are configured.</p>}
          </div>}
      {disable.isError && <p role="alert" className="text-sm text-danger">The restriction could not be disabled. Review the reason and retry.</p>}

      <section className="space-y-4 border-t border-line pt-5">
        <div>
          <h4 className="font-semibold text-ink">Create a restriction</h4>
          <p className="mt-1 text-sm text-ink-2">Choose who it applies to and build the rule using plain-language conditions. Times use this branch’s timezone.</p>
        </div>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id="restriction-scope" label="Applies to">
            {(aria) => (
              <Select {...aria} value={scope} onChange={(event) => setScope(event.target.value as 'WHOLE_SCHOOL' | 'BRANCH')}>
                <option value="BRANCH">Active branch</option>
                <option value="WHOLE_SCHOOL">Whole school</option>
              </Select>
            )}
          </Field>
          <Field id="restriction-reason" label="Reason">
            {(aria) => <Input {...aria} value={reason} onChange={(event) => setReason(event.target.value)} />}
          </Field>
        </div>
        <GroupEditor
          node={root}
          path={[]}
          depth={0}
          totalNodes={countNodes(root)}
          branchId={branchId}
          conditionTypes={conditionTypes}
          sections={sections.sections}
          parents={parents}
          onUpdate={updateRule}
        />
        {canViewClasses && sections.error && <ErrorState error={sections.error} onRetry={() => void sections.refetch()} />}
        {canViewParents && parentsQuery.isError && <p role="alert" className="text-sm text-danger">Guardian options could not be loaded. Try again before creating a guardian-targeted rule.</p>}
        {(!canViewClasses || !canViewStudents || !canViewParents) && (
          <p className="text-xs text-ink-3">Class, section, student, and guardian conditions appear when your account has the corresponding view permission.</p>
        )}
        {error && <p role="alert" className="text-sm text-danger">{error}</p>}
        <Button loading={create.isPending} disabled={!reason.trim()} onClick={submit}>Create restriction</Button>
      </section>
    </Card>
  )
}
