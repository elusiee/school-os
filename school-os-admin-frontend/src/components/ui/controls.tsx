import * as React from 'react'
import { Check, ChevronDown, Loader2, Search, X } from 'lucide-react'
import { cn } from '@/lib/utils'

export const Select = React.forwardRef<HTMLSelectElement, React.SelectHTMLAttributes<HTMLSelectElement> & { placeholder?: string }>(
  ({ className, children, placeholder, ...props }, ref) => (
    <div className="relative">
      <select
        ref={ref}
        className={cn(
          'h-10 w-full appearance-none rounded-lg border border-line bg-surface pl-3 pr-9 text-sm text-ink hover:border-ink-3 aria-[invalid=true]:border-danger disabled:bg-surface-2 disabled:text-ink-3',
          className
        )}
        {...props}
      >
        {placeholder !== undefined && <option value="">{placeholder}</option>}
        {children}
      </select>
      <ChevronDown className="pointer-events-none absolute right-3 top-3 h-4 w-4 text-ink-3" aria-hidden />
    </div>
  ),
)
Select.displayName = 'Select'

export function Switch({
  checked,
  onCheckedChange,
  label,
  id,
  disabled,
}: {
  checked: boolean
  onCheckedChange: (v: boolean) => void
  label: string
  id?: string
  disabled?: boolean
}) {
  return (
    <button
      type="button"
      role="switch"
      id={id}
      aria-checked={checked}
      aria-label={label}
      disabled={disabled}
      onClick={() => onCheckedChange(!checked)}
      className={cn('relative h-6 w-11 shrink-0 rounded-full transition-colors disabled:opacity-60', checked ? 'bg-brand' : 'bg-line')}
    >
      <span className={cn('absolute left-0.5 top-0.5 h-5 w-5 rounded-full bg-white shadow transition-transform', checked && 'translate-x-5')} />
    </button>
  )
}

export function Segmented<T extends string>({
  value,
  onChange,
  options,
  label,
}: {
  value: T
  onChange: (v: T) => void
  options: { value: T; label: string }[]
  label: string
}) {
  return (
    <div role="radiogroup" aria-label={label} className="inline-flex rounded-lg border border-line bg-surface-2 p-0.5">
      {options.map((o) => (
        <button
          key={o.value}
          type="button"
          role="radio"
          aria-checked={value === o.value}
          onClick={() => onChange(o.value)}
          className={cn(
            'rounded-md px-3 py-1.5 text-sm font-medium transition-colors',
            value === o.value ? 'bg-surface text-ink shadow-sm' : 'text-ink-2 hover:text-ink'
          )}
        >
          {o.label}
        </button>
      ))}
    </div>
  )
}

export interface ComboOption {
  value: string
  label: string
  hint?: string
}

export function Combobox({
  id,
  value,
  onChange,
  options,
  placeholder = 'Select…',
  loading,
  onQueryChange,
  disabled,
  invalid,
  clearable,
  emptyText = 'No matches',
}: {
  id?: string
  value: string
  onChange: (value: string) => void
  options: ComboOption[]
  placeholder?: string
  loading?: boolean
  onQueryChange?: (q: string) => void
  disabled?: boolean
  invalid?: boolean
  clearable?: boolean
  emptyText?: string
}) {
  const [open, setOpen] = React.useState(false)
  const [query, setQuery] = React.useState('')
  const [active, setActive] = React.useState(0)
  const root = React.useRef<HTMLDivElement>(null)
  const listId = React.useId()
  const selected = options.find((o) => o.value === value)

  const shown = React.useMemo(() => {
    if (onQueryChange || !query.trim()) return options
    const q = query.toLowerCase()
    return options.filter((o) => `${o.label} ${o.hint ?? ''}`.toLowerCase().includes(q))
  }, [options, query, onQueryChange])

  React.useEffect(() => {
    const close = (e: MouseEvent) => {
      if (!root.current?.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('mousedown', close)
    return () => document.removeEventListener('mousedown', close)
  }, [])

  const choose = (o: ComboOption) => {
    onChange(o.value)
    setOpen(false)
    setQuery('')
    onQueryChange?.('')
  }

  const onKey = (e: React.KeyboardEvent) => {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      setOpen(true)
      setActive((a) => Math.min(a + 1, shown.length - 1))
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      setActive((a) => Math.max(a - 1, 0))
    } else if (e.key === 'Enter' && open && shown[active]) {
      e.preventDefault()
      choose(shown[active])
    } else if (e.key === 'Escape') {
      setOpen(false)
    }
  }

  return (
    <div ref={root} className="relative">
      <div className="relative">
        <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-ink-3" aria-hidden />
        <input
          id={id}
          role="combobox"
          aria-expanded={open}
          aria-controls={listId}
          aria-autocomplete="list"
          aria-invalid={invalid || undefined}
          disabled={disabled}
          autoComplete="off"
          value={open ? query : selected?.label ?? ''}
          placeholder={selected ? selected.label : placeholder}
          onFocus={() => setOpen(true)}
          onChange={(e) => {
            setQuery(e.target.value)
            setActive(0)
            setOpen(true)
            onQueryChange?.(e.target.value)
          }}
          onKeyDown={onKey}
          className={cn(
            'h-10 w-full rounded-lg border border-line bg-surface pl-9 pr-16 text-sm text-ink placeholder:text-ink-3 hover:border-ink-3 aria-[invalid=true]:border-danger disabled:bg-surface-2',
            selected && !open && 'font-medium'
          )}
        />
        <div className="absolute right-2 top-2 flex items-center gap-1">
          {loading && <Loader2 className="h-4 w-4 animate-spin text-ink-3" aria-hidden />}
          {clearable && value && !disabled && (
            <button
              type="button"
              aria-label="Clear selection"
              onClick={() => onChange('')}
              className="rounded p-0.5 text-ink-3 hover:text-ink"
            >
              <X className="h-4 w-4" />
            </button>
          )}
          <ChevronDown className="h-4 w-4 text-ink-3" aria-hidden />
        </div>
      </div>
      {open && (
        <ul id={listId} role="listbox" className="absolute z-40 mt-1 max-h-64 w-full overflow-auto rounded-xl border border-line bg-surface p-1 shadow-lg">
          {shown.length === 0 && <li className="px-3 py-2 text-sm text-ink-3">{loading ? 'Searching…' : emptyText}</li>}
          {shown.map((o, i) => (
            <li
              key={o.value}
              role="option"
              aria-selected={o.value === value}
              onMouseEnter={() => setActive(i)}
              onMouseDown={(e) => {
                e.preventDefault()
                choose(o)
              }}
              className={cn('flex cursor-pointer items-center justify-between gap-2 rounded-lg px-3 py-2 text-sm', i === active && 'bg-surface-2')}
            >
              <span className="min-w-0">
                <span className="block truncate text-ink">{o.label}</span>
                {o.hint && <span className="block truncate text-xs text-ink-3">{o.hint}</span>}
              </span>
              {o.value === value && <Check className="h-4 w-4 shrink-0 text-brand" aria-hidden />}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

