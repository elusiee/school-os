import { useMemo, useState } from 'react'
import { useDebounced } from '@/hooks/use-debounced'
import { fullName } from '@/lib/format'
import { useListUsersInCurrentBranch } from '@/lib/api/generated/endpoints/user-controller/user-controller'
import { Combobox, type ComboOption } from '@/components/ui/controls'

/** Search people in the branch by name or email. Needs USER_VIEW. */
export function PersonPicker({ id, value, onChange, invalid }: { id?: string; value: string; onChange: (id: string, label: string) => void; invalid?: boolean }) {
  const [q, setQ] = useState(''), [chosen, setChosen] = useState<ComboOption | null>(null)
  const search = useDebounced(q)
  const users = useListUsersInCurrentBranch({ search: search.trim() || undefined, page: 0, size: 15 }, { query: { retry: false } })
  const options = useMemo<ComboOption[]>(() => {
    const list = (users.data?.content ?? []).filter((u) => u.id).map((u) => ({ value: u.id!, label: fullName(u), hint: u.email }))
    return chosen && !list.some((o) => o.value === chosen.value) ? [chosen, ...list] : list
  }, [users.data, chosen])
  return <Combobox id={id} invalid={invalid} value={value} onChange={(v) => { const hit = options.find((o) => o.value === v) ?? null; setChosen(hit); onChange(v, hit?.label ?? '') }} options={options} loading={users.isFetching} onQueryChange={setQ} placeholder="Search by name or email…" clearable />
}
