import { useEffect, useMemo, useState } from 'react'
import { useDebounced } from '@/hooks/use-debounced'
import { fullName } from '@/lib/format'
import { useLoadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { Combobox, type ComboOption } from '@/components/ui/controls'

/** Pick a student by typing part of their name or admission number. Ids stay hidden. */
export function StudentPicker({ id, value, onChange, invalid, enabled = true, classId, classSectionId, excludeStudentIds }: { id?: string; value: string; onChange: (id: string, label: string) => void; invalid?: boolean; enabled?: boolean; classId?: string; classSectionId?: string; excludeStudentIds?: ReadonlySet<string> }) {
  const [q, setQ] = useState('')
  const [chosen, setChosen] = useState<ComboOption | null>(null)
  const search = useDebounced(q)
  const students = useLoadDirectory({
    criteria: {
      nameOrId: search.trim() || undefined,
      classId: classId || undefined,
      classSectionId: classSectionId || undefined,
    },
    page: 0, size: excludeStudentIds ? 100 : 15,
  }, { query: { enabled } })
  const options = useMemo<ComboOption[]>(() => {
    const list = (students.data?.content ?? [])
      .filter((student) => student.id && !excludeStudentIds?.has(student.id))
      .map((student) => ({ value: student.id!, label: fullName(student), hint: student.admissionNumber }))
    return chosen && !excludeStudentIds?.has(chosen.value) && !list.some((option) => option.value === chosen.value)
      ? [chosen, ...list]
      : list
  }, [students.data, chosen, excludeStudentIds])

  useEffect(() => {
    if (!value || !excludeStudentIds?.has(value)) return
    setChosen(null)
    onChange('', '')
  }, [value, excludeStudentIds, onChange])

  return <Combobox id={id} invalid={invalid} value={value} onChange={(v) => { const o = options.find((x) => x.value === v) ?? null; setChosen(o); onChange(v, o?.label ?? '') }} options={options} loading={students.isFetching} onQueryChange={setQ} placeholder="Search by name or number…" clearable />
}
