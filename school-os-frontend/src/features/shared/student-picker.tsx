import { useMemo, useState } from 'react'
import { useDebounced } from '@/hooks/use-debounced'
import { fullName } from '@/lib/format'
import { useLoadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { Combobox, type ComboOption } from '@/components/ui/controls'

/** Pick a student by typing part of their name or admission number. Ids stay hidden. */
export function StudentPicker({ id, value, onChange, invalid, enabled = true, classId, classSectionId }: { id?: string; value: string; onChange: (id: string, label: string) => void; invalid?: boolean; enabled?: boolean; classId?: string; classSectionId?: string }) {
  const [q, setQ] = useState('')
  const [chosen, setChosen] = useState<ComboOption | null>(null)
  const search = useDebounced(q)
  const students = useLoadDirectory({
    criteria: {
      nameOrId: search.trim() || undefined,
      classId: classId || undefined,
      classSectionId: classSectionId || undefined,
    },
    page: 0, size: 15,
  }, { query: { enabled } })
  const options = useMemo<ComboOption[]>(() => {
    const list = (students.data?.content ?? []).filter((s) => s.id).map((s) => ({ value: s.id!, label: fullName(s), hint: s.admissionNumber }))
    return chosen && !list.some((o) => o.value === chosen.value) ? [chosen, ...list] : list
  }, [students.data, chosen])
  return <Combobox id={id} invalid={invalid} value={value} onChange={(v) => { const o = options.find((x) => x.value === v) ?? null; setChosen(o); onChange(v, o?.label ?? '') }} options={options} loading={students.isFetching} onQueryChange={setQ} placeholder="Search by name or number…" clearable />
}
