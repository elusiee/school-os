import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  createGateDismissalRestriction,
  disableGateDismissalRestriction,
  listGateParentRelationshipReconciliations,
  listGateDismissalRestrictions,
  previewGateDismissalRestriction,
  resolveGateParentRelationship,
  updateGateDismissalRestriction,
  type GateDismissalRestrictionResponse,
  type GateDismissalRestrictionPreviewResponse,
  type GateDismissalRestrictionRequest,
  type GatePolicyTargetRequest,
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
import { Pagination } from '@/components/ui/data-table'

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

function parseRuleNode(value: unknown): RuleNode | null {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return null
  const node = value as Record<string, unknown>
  if (node.op === 'AND' || node.op === 'OR') {
    if (!Array.isArray(node.children)) return null
    const children = node.children.map(parseRuleNode)
    if (children.some((child) => child === null)) return null
    return { kind: 'group', op: node.op, children: children as RuleNode[] }
  }
  if (typeof node.type !== 'string' || !(node.type in conditionLabels)) return null
  const type = node.type as ConditionType
  if (type === 'WEEKDAY') {
    const values = Array.isArray(node.values)
      ? node.values.filter((value): value is number => typeof value === 'number' && Number.isInteger(value))
      : []
    return { kind: 'condition', type, values }
  }
  if (type === 'SPECIFIC_DATE') {
    return { kind: 'condition', type, date: typeof node.date === 'string' ? node.date : '' }
  }
  if (type === 'DATE_RANGE' || type === 'TIME_RANGE') {
    return {
      kind: 'condition',
      type,
      start: typeof node.start === 'string' ? node.start : '',
      end: typeof node.end === 'string' ? node.end : '',
    }
  }
  if (type === 'AGE_RANGE') {
    return {
      kind: 'condition',
      type,
      minimumAge: typeof node.min === 'number' ? node.min : undefined,
      maximumAge: typeof node.max === 'number' ? node.max : undefined,
    }
  }
  if (type === 'WHOLE_SCHOOL') return { kind: 'condition', type }
  return { kind: 'condition', type, id: typeof node.id === 'string' ? node.id : '' }
}

function parseRuleExpression(expression: Record<string, unknown>): GroupNode | null {
  const root = parseRuleNode(expression.root)
  return root?.kind === 'group' ? root : null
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
  const [activeTab, setActiveTab] = useState<'rules' | 'editor' | 'parents'>('rules')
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
  const [reconciliationPage, setReconciliationPage] = useState(0)
  const reconciliations = useQuery({
    queryKey: ['gate', 'parent-reconciliations', branchId, reconciliationPage],
    queryFn: () => listGateParentRelationshipReconciliations(reconciliationPage),
    enabled: canViewParents && !!branchId,
  })
  const [resolvedParents, setResolvedParents] = useState<Record<string, string>>({})
  const [resolutionReasons, setResolutionReasons] = useState<Record<string, string>>({})
  const [scope, setScope] = useState<'WHOLE_SCHOOL' | 'BRANCH'>('BRANCH')
  const [reason, setReason] = useState('')
  const [root, setRoot] = useState<GroupNode>(defaultRule)
  const [error, setError] = useState('')
  const [editingRule, setEditingRule] = useState<GateDismissalRestrictionResponse | null>(null)
  const [effectiveStartDate, setEffectiveStartDate] = useState('')
  const [effectiveEndDate, setEffectiveEndDate] = useState('')
  const [disablingRuleId, setDisablingRuleId] = useState('')
  const [disableReason, setDisableReason] = useState('')
  const [disableSuccess, setDisableSuccess] = useState(false)
  const [previewStudentId, setPreviewStudentId] = useState('')
  const [previewResult, setPreviewResult] = useState<{
    fingerprint: string
    result: GateDismissalRestrictionPreviewResponse
  } | null>(null)
  const resetEditor = () => {
    setEditingRule(null)
    setReason('')
    setRoot(defaultRule())
    setEffectiveStartDate('')
    setEffectiveEndDate('')
    setError('')
  }
  const create = useMutation({
    mutationFn: (data: GateDismissalRestrictionRequest) => createGateDismissalRestriction(data),
    onSuccess: () => {
      resetEditor()
      setActiveTab('rules')
      void queryClient.invalidateQueries({ queryKey: ['gate', 'dismissal-restrictions', branchId] })
    },
    onError: () => setError('The dismissal restriction could not be created. Check the conditions and try again.'),
  })
  const update = useMutation({
    mutationFn: ({ id, data }: { id: string; data: GateDismissalRestrictionRequest }) =>
      updateGateDismissalRestriction(id, data),
    onSuccess: () => {
      resetEditor()
      setActiveTab('rules')
    },
    onSettled: () => void queryClient.invalidateQueries({ queryKey: ['gate', 'dismissal-restrictions', branchId] }),
    onError: () => setError('The dismissal restriction could not be updated. Check the conditions and try again.'),
  })
  const disable = useMutation({
    mutationFn: ({ id, reason: disableReason }: { id: string; reason: string }) =>
      disableGateDismissalRestriction(id, disableReason),
    onSuccess: () => {
      setDisablingRuleId('')
      setDisableReason('')
      setDisableSuccess(true)
      void queryClient.invalidateQueries({ queryKey: ['gate', 'dismissal-restrictions', branchId] })
    },
  })
  const preview = useMutation({
    mutationFn: previewGateDismissalRestriction,
    onSuccess: (result, request) => setPreviewResult({
      fingerprint: JSON.stringify(request),
      result,
    }),
  })
  const resolveParent = useMutation({
    mutationFn: ({ studentId, parentId, reason }: { studentId: string; parentId: string; reason: string }) =>
      resolveGateParentRelationship(studentId, parentId, reason),
    onSuccess: (_result, request) => {
      setResolvedParents((current) => ({ ...current, [request.studentId]: '' }))
      setResolutionReasons((current) => ({ ...current, [request.studentId]: '' }))
      void queryClient.invalidateQueries({ queryKey: ['gate', 'parent-reconciliations', branchId] })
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
    if (effectiveStartDate && effectiveEndDate && effectiveStartDate > effectiveEndDate) {
      setError('The effective start date must be on or before the end date.')
      return
    }
    const data: GateDismissalRestrictionRequest = {
      reason: reason.trim(),
      active: true,
      effectiveStartDate: effectiveStartDate || undefined,
      effectiveEndDate: effectiveEndDate || undefined,
      expression: { schemaVersion: 2, root: serialize(root) },
      targets: editingRule?.targets ?? (scope === 'WHOLE_SCHOOL'
        ? [{ targetType: 'WHOLE_SCHOOL' as GatePolicyTargetType }]
        : [{ targetType: 'BRANCH' as GatePolicyTargetType, targetId: branchId }]),
    }
    if (editingRule) {
      update.mutate({ id: editingRule.id, data })
    } else {
      create.mutate(data)
    }
  }

  const beginEdit = (rule: GateDismissalRestrictionResponse) => {
    const parsed = parseRuleExpression(rule.expression)
    if (!parsed) {
      setError('This rule uses a condition format that cannot be edited here.')
      setActiveTab('editor')
      return
    }
    setError('')
    setEditingRule(rule)
    setActiveTab('editor')
    setScope(rule.scope)
    setReason(rule.reason ?? '')
    setRoot(parsed)
    setEffectiveStartDate(rule.effectiveStartDate ?? '')
    setEffectiveEndDate(rule.effectiveEndDate ?? '')
  }

  const updateRule = (path: number[], update: (node: RuleNode) => RuleNode) => {
    setRoot((current) => {
      const updated = replaceAtPath(current, path, update)
      return updated.kind === 'group' ? updated : current
    })
  }
  const previewRequest = previewStudentId
    ? {
      studentProfileId: previewStudentId,
      expression: { schemaVersion: 2, root: serialize(root) },
      effectiveStartDate: effectiveStartDate || undefined,
      effectiveEndDate: effectiveEndDate || undefined,
    }
    : null
  const previewFingerprint = previewRequest ? JSON.stringify(previewRequest) : ''

  return (
    <Card className="mt-4 space-y-4 p-5">
      <div>
        <h3 className="text-sm font-semibold text-ink">School dismissal restrictions</h3>
        <p className="mt-1 text-xs text-ink-3">These rules can block independent departure and ordinary verified pickup.</p>
      </div>
      <div className="flex flex-wrap gap-1 rounded-lg bg-surface-2 p-1" role="tablist" aria-label="Dismissal restriction settings">
        {([
          { id: 'rules', label: 'Active rules' },
          { id: 'editor', label: editingRule ? 'Edit rule' : 'Create rule' },
          { id: 'parents', label: 'Parent accounts' },
        ] as const).map((tab) => (
          <button
            key={tab.id}
            id={`dismissal-tab-${tab.id}`}
            type="button"
            role="tab"
            aria-selected={activeTab === tab.id}
            aria-controls={`dismissal-panel-${tab.id}`}
            tabIndex={activeTab === tab.id ? 0 : -1}
            onClick={() => setActiveTab(tab.id)}
            className={`rounded-md px-3 py-2 text-sm font-medium transition-colors ${
              activeTab === tab.id
                ? 'bg-surface text-ink shadow-sm'
                : 'text-ink-2 hover:text-ink'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>
      {activeTab === 'rules' && (
      <section id="dismissal-panel-rules" role="tabpanel" aria-labelledby="dismissal-tab-rules" className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="text-sm text-ink-2">Only active rules are shown here. Disabling a rule removes it from this list.</p>
          <Button
            variant="secondary"
            type="button"
            onClick={() => {
              resetEditor()
              setActiveTab('editor')
            }}
          >
            Create restriction
          </Button>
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
                  <div className="flex flex-wrap items-center gap-2">
                    <Button variant="secondary" onClick={() => beginEdit(rule)}>Edit</Button>
                    {disablingRuleId === rule.id
                      ? (
                      <div className="flex flex-wrap items-end gap-2">
                        <p className="w-full text-xs text-ink-3">This rule stays active until you enter a reason and confirm below.</p>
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
                      : <Button variant="secondary" type="button" onClick={() => {
                        setDisableSuccess(false)
                        setDisablingRuleId(rule.id)
                        setDisableReason('')
                      }}>Disable</Button>}
                  </div>
                )}
              </div>
            )) : <p className="text-sm text-ink-3">No dismissal restrictions are configured.</p>}
          </div>}
      {disable.isError && <p role="alert" className="text-sm text-danger">The restriction was not disabled. Check the reason and your permission, then retry.</p>}
      {disableSuccess && <p role="status" className="text-sm text-ink-2">Restriction disabled and removed from the active rules.</p>}
      </section>
      )}

      {activeTab === 'parents' && <section id="dismissal-panel-parents" role="tabpanel" aria-labelledby="dismissal-tab-parents" className="space-y-3">
        <div>
          <h4 className="font-semibold text-ink">Parent account issues</h4>
          <p className="mt-1 text-sm text-ink-2">Review students with no linked parent account or more than one link. Resolving an issue updates the student’s parent link.</p>
        </div>
        {!canViewParents ? (
          <p className="text-sm text-ink-3">Parent View permission is needed to review or update parent account links.</p>
        ) : reconciliations.isPending ? <Skeleton className="h-24 w-full" /> :
          reconciliations.isError ? <ErrorState error={reconciliations.error} onRetry={() => void reconciliations.refetch()} /> :
            reconciliations.data?.content.length ? (
              <>
                <div className="space-y-3">
                  {reconciliations.data.content.map((item) => (
                    <div key={item.studentProfileId} className="space-y-3 rounded-lg border border-line p-3">
                      <div>
                        <p className="text-sm font-medium text-ink">{item.firstName} {item.lastName}</p>
                        <p className="text-xs text-ink-3">
                          {item.admissionNumber ? `ID ${item.admissionNumber} · ` : ''}
                          {item.status === 'ZERO_PARENT_LINK' ? 'No parent account is linked' : 'More than one parent account is linked'}
                        </p>
                      </div>
                      {item.candidates.length ? (
                        <div className="grid gap-3 sm:grid-cols-[1fr_1fr_auto] sm:items-end">
                          <Field id={`parent-reconciliation-candidate-${item.studentProfileId}`} label="Parent account">
                            {(aria) => (
                              <Select
                                {...aria}
                                value={resolvedParents[item.studentProfileId] ?? ''}
                                onChange={(event) => setResolvedParents((current) => ({
                                  ...current, [item.studentProfileId]: event.target.value,
                                }))}
                              >
                                <option value="">Choose a parent account</option>
                                {item.candidates.map((candidate) => (
                                  <option key={candidate.userId} value={candidate.userId}>
                                    {candidate.firstName} {candidate.lastName}
                                  </option>
                                ))}
                              </Select>
                            )}
                          </Field>
                          <Field id={`parent-reconciliation-reason-${item.studentProfileId}`} label="Reason for resolving">
                            {(aria) => (
                              <Input
                                {...aria}
                                value={resolutionReasons[item.studentProfileId] ?? ''}
                                onChange={(event) => setResolutionReasons((current) => ({
                                  ...current, [item.studentProfileId]: event.target.value,
                                }))}
                              />
                            )}
                          </Field>
                          <Button
                            variant="secondary"
                            loading={resolveParent.isPending}
                            disabled={!resolvedParents[item.studentProfileId] || !resolutionReasons[item.studentProfileId]?.trim()}
                            onClick={() => resolveParent.mutate({
                              studentId: item.studentProfileId,
                              parentId: resolvedParents[item.studentProfileId],
                              reason: resolutionReasons[item.studentProfileId].trim(),
                            })}
                          >
                            Resolve
                          </Button>
                        </div>
                      ) : (
                        <p className="text-sm text-ink-3">No eligible parent account is available in this branch.</p>
                      )}
                    </div>
                  ))}
                </div>
                <Pagination
                  page={reconciliationPage}
                  meta={reconciliations.data.page}
                  size={20}
                  onPage={setReconciliationPage}
                />
              </>
            ) : <p className="text-sm text-ink-3">There are no unresolved parent account issues in this branch.</p>}
        {resolveParent.isError && (
          <p role="alert" className="text-sm text-danger">The parent account issue could not be resolved. Confirm the selected account is eligible and try again.</p>
        )}
      </section>
      }

      {activeTab === 'editor' && <section id="dismissal-panel-editor" role="tabpanel" aria-labelledby="dismissal-tab-editor" className="space-y-4">
        <div>
          <h4 className="font-semibold text-ink">{editingRule ? 'Edit restriction' : 'Create a restriction'}</h4>
          <p className="mt-1 text-sm text-ink-2">Choose who it applies to and build the rule using plain-language conditions. Times use this branch’s timezone.</p>
        </div>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id="restriction-scope" label="Applies to">
            {(aria) => (
              <Select {...aria} value={scope} disabled={!!editingRule} onChange={(event) => setScope(event.target.value as 'WHOLE_SCHOOL' | 'BRANCH')}>
                <option value="BRANCH">Active branch</option>
                <option value="WHOLE_SCHOOL">Whole school</option>
              </Select>
            )}
          </Field>
          <Field id="restriction-reason" label="Reason">
            {(aria) => <Input {...aria} value={reason} onChange={(event) => setReason(event.target.value)} />}
          </Field>
        </div>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id="restriction-effective-start" label="Effective from (optional)">
            {(aria) => <Input {...aria} type="date" value={effectiveStartDate} onChange={(event) => setEffectiveStartDate(event.target.value)} />}
          </Field>
          <Field id="restriction-effective-end" label="Effective through (optional)">
            {(aria) => <Input {...aria} type="date" value={effectiveEndDate} onChange={(event) => setEffectiveEndDate(event.target.value)} />}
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
        {canViewStudents && (
          <div className="space-y-3 rounded-lg border border-line bg-surface-2 p-4">
            <div>
              <h5 className="text-sm font-semibold text-ink">Preview this rule</h5>
              <p className="mt-1 text-xs text-ink-3">Check whether the current rule matches one student using the branch's current date and time. This does not save the rule.</p>
            </div>
            <Field id="restriction-preview-student" label="Student to check">
              {(aria) => <StudentPicker {...aria} value={previewStudentId} onChange={setPreviewStudentId} />}
            </Field>
            <Button
              type="button"
              variant="secondary"
              loading={preview.isPending}
              disabled={!previewRequest || !!validateRule(root)}
              onClick={() => {
                if (!previewRequest) return
                setError('')
                preview.mutate(previewRequest)
              }}
            >
              Preview rule
            </Button>
            {preview.isError && <p role="alert" className="text-sm text-danger">The rule preview could not be evaluated. Check the student and conditions, then retry.</p>}
            {previewResult?.fingerprint === previewFingerprint && (
              <p className={`text-sm ${previewResult.result.matches ? 'text-danger' : 'text-ink-2'}`} role="status">
                {previewResult.result.studentName}: {previewResult.result.explanation}
              </p>
            )}
          </div>
        )}
        <div className="flex flex-wrap gap-2">
          <Button loading={create.isPending || update.isPending} disabled={!reason.trim()} onClick={submit}>
            {editingRule ? 'Save changes' : 'Create restriction'}
          </Button>
          {editingRule && <Button variant="secondary" type="button" disabled={update.isPending} onClick={() => {
            resetEditor()
            setActiveTab('rules')
          }}>Cancel editing</Button>}
        </div>
      </section>
      }
    </Card>
  )
}
