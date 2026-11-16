import { Plus, X } from 'lucide-react'
import { useState } from 'react'
import { useSectionOptions } from '@/features/academics/options'
import { useListClasses, useListSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useLoadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { useDebounced } from '@/hooks/use-debounced'
import { fullName } from '@/lib/format'
import { Combobox, Select, type ComboOption } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'

/** The kinds of restriction a person can pick. The contract also lists RESULT and ASSESSMENT_CONFIG, which have no sensible picker. */
export const SCOPE_TYPES = [
  { value: 'CLASS_SECTION', label: 'A class section' },
  { value: 'CLASS', label: 'A whole class' },
  { value: 'SUBJECT', label: 'A subject' },
  { value: 'STUDENT', label: 'A student' },
] as const
export type ScopeType = (typeof SCOPE_TYPES)[number]['value']
export interface ScopeRow { resourceType: ScopeType; resourceId: string; label?: string }

function Picker({ type, value, onChange }: { type: ScopeType; value: string; onChange: (id: string, label: string) => void }) {
  const [q, setQ] = useState('')
  const search = useDebounced(q)
  const sections = useSectionOptions(type === 'CLASS_SECTION')
  const classes = useListClasses(undefined, { query: { enabled: type === 'CLASS' } })
  const subjects = useListSubjects(undefined, { query: { enabled: type === 'SUBJECT' } })
  const students = useLoadDirectory({ criteria: { nameOrId: search.trim() || undefined }, page: 0, size: 15 }, { query: { enabled: type === 'STUDENT' } })
  const options: ComboOption[] =
    type === 'CLASS_SECTION' ? sections.options
    : type === 'CLASS' ? (classes.data ?? []).filter((c) => c.id).map((c) => ({ value: c.id!, label: c.name ?? 'Class' }))
    : type === 'SUBJECT' ? (subjects.data ?? []).filter((s) => s.id).map((s) => ({ value: s.id!, label: s.name ?? 'Subject', hint: s.code }))
    : (students.data?.content ?? []).filter((s) => s.id).map((s) => ({ value: s.id!, label: fullName(s), hint: s.admissionNumber }))
  const loading = type === 'CLASS_SECTION' ? sections.loading : type === 'CLASS' ? classes.isPending : type === 'SUBJECT' ? subjects.isPending : students.isFetching
  return <Combobox value={value} onChange={(id) => onChange(id, options.find((o) => o.value === id)?.label ?? '')} options={options} loading={loading} onQueryChange={type === 'STUDENT' ? setQ : undefined} placeholder={type === 'STUDENT' ? 'Search by name or number…' : 'Choose…'} />
}

/**
 * Optional restrictions on a role assignment. With none, the role applies to everything in its scope.
 * With some, the person only gets the role's permissions for those classes, subjects or students.
 */
export function ResourceScopeEditor({ rows, onChange }: { rows: ScopeRow[]; onChange: (rows: ScopeRow[]) => void }) {
  const set = (i: number, patch: Partial<ScopeRow>) => onChange(rows.map((r, j) => (j === i ? { ...r, ...patch } : r)))
  return (
    <div className="space-y-2">
      {rows.length === 0 && <p className="text-sm text-ink-3">No restrictions. This applies to everything in the chosen scope.</p>}
      {rows.map((r, i) => (
        <div key={i} className="grid grid-cols-[9rem_1fr_auto] items-start gap-2 max-sm:grid-cols-1">
          <Select aria-label={`Restriction ${i + 1} type`} value={r.resourceType} onChange={(e) => set(i, { resourceType: e.target.value as ScopeType, resourceId: '', label: undefined })}>{SCOPE_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}</Select>
          <Picker type={r.resourceType} value={r.resourceId} onChange={(id, label) => set(i, { resourceId: id, label })} />
          <Button type="button" variant="ghost" size="icon" aria-label={`Remove restriction ${i + 1}`} onClick={() => onChange(rows.filter((_, j) => j !== i))}><X className="h-4 w-4" /></Button>
        </div>
      ))}
      <Button type="button" variant="secondary" size="sm" onClick={() => onChange([...rows, { resourceType: 'CLASS_SECTION', resourceId: '' }])}><Plus className="h-4 w-4" aria-hidden />Limit to a class, subject or student</Button>
    </div>
  )
}
