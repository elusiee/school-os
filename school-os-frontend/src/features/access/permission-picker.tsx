import { useEffect, useMemo, useRef } from 'react'
import { Search } from 'lucide-react'
import { humanizeKey } from '@/features/report-cards/model'
import type { PermissionResponse } from '@/lib/api/generated/model'
import { Input } from '@/components/ui/primitives'

function ModuleBox({ checked, indeterminate, onChange, label }: { checked: boolean; indeterminate: boolean; onChange: (v: boolean) => void; label: string }) {
  const ref = useRef<HTMLInputElement>(null)
  useEffect(() => { if (ref.current) ref.current.indeterminate = indeterminate }, [indeterminate])
  return <input ref={ref} type="checkbox" aria-label={label} checked={checked} onChange={(e) => onChange(e.target.checked)} onClick={(e) => e.stopPropagation()} className="h-4 w-4 accent-[color:var(--brand)]" />
}

/** Permissions grouped by area, searchable, with select-all per area. Codes the catalogue does not know are kept, not dropped. */
export function PermissionPicker({ catalogue, value, onChange, readOnly, query, onQuery }: {
  catalogue: PermissionResponse[]
  value: string[]
  onChange: (codes: string[]) => void
  readOnly?: boolean
  query: string
  onQuery: (q: string) => void
}) {
  const selected = useMemo(() => new Set(value), [value])
  const groups = useMemo(() => {
    const q = query.trim().toLowerCase()
    const map = new Map<string, PermissionResponse[]>()
    for (const p of catalogue) {
      if (!p.code) continue
      if (q && !`${p.name ?? ''} ${p.code} ${p.description ?? ''} ${p.module ?? ''}`.toLowerCase().includes(q)) continue
      const m = p.module ?? 'OTHER'
      map.set(m, [...(map.get(m) ?? []), p])
    }
    return [...map.entries()].sort(([a], [b]) => a.localeCompare(b))
  }, [catalogue, query])
  const known = useMemo(() => new Set(catalogue.map((p) => p.code)), [catalogue])
  const unknown = value.filter((c) => !known.has(c))
  const toggle = (codes: string[], on: boolean) => {
    const next = new Set(selected)
    codes.forEach((c) => (on ? next.add(c) : next.delete(c)))
    onChange([...next])
  }

  return (
    <div>
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div className="relative min-w-52 flex-1">
          <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-ink-3" aria-hidden />
          <Input aria-label="Search permissions" placeholder="Search permissions" className="pl-9" value={query} onChange={(e) => onQuery(e.target.value)} />
        </div>
        <p className="text-sm text-ink-2" aria-live="polite">{value.length} selected{!readOnly && value.length > 0 && <button type="button" onClick={() => onChange([])} className="ml-2 font-medium text-brand hover:underline">Clear</button>}</p>
      </div>
      {groups.length === 0 && <p className="rounded-lg bg-surface-2 p-4 text-sm text-ink-2">No permissions match “{query}”.</p>}
      <div className="space-y-2">
        {groups.map(([module, perms]) => {
          const codes = perms.map((p) => p.code!)
          const count = codes.filter((c) => selected.has(c)).length
          return (
            <details key={module} open={!!query.trim() || count > 0} className="group rounded-xl border border-line bg-surface">
              <summary className="flex cursor-pointer list-none items-center gap-3 px-3 py-2.5">
                {!readOnly && <ModuleBox label={`Select all ${humanizeKey(module)} permissions`} checked={count === codes.length} indeterminate={count > 0 && count < codes.length} onChange={(v) => toggle(codes, v)} />}
                <span className="flex-1 text-sm font-medium text-ink">{humanizeKey(module)}</span>
                <span className="text-xs tabular-nums text-ink-3">{count} of {codes.length}</span>
              </summary>
              <ul className="divide-y divide-line border-t border-line">
                {perms.map((p) => (
                  <li key={p.code}>
                    <label className="flex cursor-pointer items-start gap-3 px-3 py-2.5 hover:bg-surface-2">
                      <input type="checkbox" disabled={readOnly} checked={selected.has(p.code!)} onChange={(e) => toggle([p.code!], e.target.checked)} className="mt-0.5 h-4 w-4 accent-[color:var(--brand)]" />
                      <span className="min-w-0"><span className="block text-sm text-ink">{p.name ?? p.code}</span>{p.description && <span className="block text-xs text-ink-3">{p.description}</span>}<span className="block font-mono text-[11px] text-ink-3">{p.code}</span></span>
                    </label>
                  </li>
                ))}
              </ul>
            </details>
          )
        })}
      </div>
      {unknown.length > 0 && <p className="mt-3 text-xs text-ink-3">This role also has {unknown.length} permission{unknown.length > 1 ? 's' : ''} that are not in the catalogue ({unknown.join(', ')}). {readOnly ? '' : 'They are kept when you save.'}</p>}
    </div>
  )
}
