import { useId } from 'react'
import type { FieldResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Field, Input, Textarea } from '@/components/ui/primitives'
import { Segmented, Select } from '@/components/ui/controls'
import { cn } from '@/lib/utils'
import { isEmptyValue, type FieldErrors, type Values } from './field-model'

interface InputProps {
  field: FieldResponse
  value: unknown
  onChange: (value: unknown) => void
  error?: string
  disabled?: boolean
  /** Keeps element ids unique when the same form is shown twice on a page (builder preview next to a dialog). */
  idPrefix?: string
}

/** A label, help text and error around a group of controls that have no single input to point at. */
function Group({ id, label, required, hint, error, children }: { id: string; label: string; required?: boolean; hint?: string; error?: string; children: React.ReactNode }) {
  return (
    <fieldset className="space-y-1.5" aria-describedby={[hint ? `${id}-hint` : '', error ? `${id}-error` : ''].filter(Boolean).join(' ') || undefined}>
      <legend className="text-sm font-medium text-ink">
        {label}
        {required && <span className="ml-0.5 text-danger" aria-hidden>*</span>}
        {required && <span className="sr-only"> (required)</span>}
      </legend>
      {children}
      {hint && !error && <p id={`${id}-hint`} className="text-xs text-ink-3">{hint}</p>}
      {error && <p id={`${id}-error`} role="alert" className="text-xs font-medium text-danger">{error}</p>}
    </fieldset>
  )
}

/** One control for one field, chosen by its type. Values are held the way the control wants them; field-model turns them into JSON. */
export function DynamicFieldInput({ field, value, onChange, error, disabled, idPrefix = 'cf' }: InputProps) {
  const uid = useId()
  const id = `${idPrefix}-${field.fieldKey}-${uid.replace(/:/g, '')}`
  const label = field.label ?? field.fieldKey ?? ''
  const hint = field.helpText || undefined
  const required = field.required === true
  const str = typeof value === 'string' ? value : value === undefined || value === null ? '' : String(value)

  switch (field.type) {
    case 'TEXTAREA':
      return <Field id={id} label={label} required={required} hint={hint} error={error}>{(a) => <Textarea {...a} rows={4} disabled={disabled} value={str} onChange={(e) => onChange(e.target.value)} />}</Field>
    case 'NUMBER':
      return <Field id={id} label={label} required={required} hint={hint} error={error}>{(a) => <Input {...a} type="number" step="any" inputMode="decimal" min={field.minValue} max={field.maxValue} disabled={disabled} value={str} onChange={(e) => onChange(e.target.value)} />}</Field>
    case 'DATE':
      return <Field id={id} label={label} required={required} hint={hint} error={error}>{(a) => <Input {...a} type="date" min="1900-01-01" max="2200-12-31" disabled={disabled} value={str} onChange={(e) => onChange(e.target.value)} />}</Field>
    case 'EMAIL':
      return <Field id={id} label={label} required={required} hint={hint} error={error}>{(a) => <Input {...a} type="email" inputMode="email" autoComplete="off" disabled={disabled} value={str} onChange={(e) => onChange(e.target.value)} />}</Field>
    case 'PHONE':
      return <Field id={id} label={label} required={required} hint={hint} error={error}>{(a) => <Input {...a} type="tel" inputMode="tel" autoComplete="off" disabled={disabled} value={str} onChange={(e) => onChange(e.target.value)} />}</Field>
    case 'URL':
      return <Field id={id} label={label} required={required} hint={hint} error={error}>{(a) => <Input {...a} type="url" inputMode="url" autoComplete="off" placeholder="https://" disabled={disabled} value={str} onChange={(e) => onChange(e.target.value)} />}</Field>
    case 'SELECT':
      return (
        <Field id={id} label={label} required={required} hint={hint} error={error}>
          {(a) => <Select {...a} placeholder="Choose…" disabled={disabled} value={str} onChange={(e) => onChange(e.target.value)}>{(field.options ?? []).map((o) => <option key={o} value={o}>{o}</option>)}</Select>}
        </Field>
      )
    case 'BOOLEAN': {
      const v: 'yes' | 'no' | '' = value === true ? 'yes' : value === false ? 'no' : ''
      return (
        <Group id={id} label={label} required={required} hint={hint} error={error}>
          <div className="flex items-center gap-3">
            <Segmented<'yes' | 'no' | ''> label={label} value={v} onChange={(x) => !disabled && onChange(x === 'yes')} options={[{ value: 'yes', label: 'Yes' }, { value: 'no', label: 'No' }]} />
            {!required && v !== '' && !disabled && <Button type="button" variant="ghost" size="sm" onClick={() => onChange(undefined)}>Clear</Button>}
          </div>
        </Group>
      )
    }
    case 'MULTI_SELECT': {
      const chosen = Array.isArray(value) ? (value as string[]) : []
      const toggle = (o: string, on: boolean) => onChange(on ? [...chosen, o] : chosen.filter((x) => x !== o))
      return (
        <Group id={id} label={label} required={required} hint={hint} error={error}>
          <div className="space-y-1">
            {(field.options ?? []).map((o) => (
              <label key={o} className={cn('flex items-center gap-2 text-sm text-ink', disabled && 'opacity-60')}>
                <input type="checkbox" className="h-4 w-4 rounded border-line accent-brand" disabled={disabled} checked={chosen.includes(o)} onChange={(e) => toggle(o, e.target.checked)} />
                {o}
              </label>
            ))}
          </div>
        </Group>
      )
    }
    default: // TEXT
      return <Field id={id} label={label} required={required} hint={hint} error={error}>{(a) => <Input {...a} autoComplete="off" disabled={disabled} value={str} onChange={(e) => onChange(e.target.value)} />}</Field>
  }
}

/** All the inputs of a form. The parent owns the values and passes plain `{fieldKey: value}` objects in and out. */
export function DynamicFieldForm({ fields, values, onChange, errors, disabled, idPrefix }: {
  fields: FieldResponse[]
  values: Values
  onChange: (next: Values) => void
  errors?: FieldErrors
  disabled?: boolean
  idPrefix?: string
}) {
  return (
    <div className="space-y-4">
      {fields.map((f) => {
        const key = f.fieldKey!
        return (
          <DynamicFieldInput
            key={f.id ?? key} field={f} idPrefix={idPrefix} disabled={disabled} error={errors?.[key]}
            value={values[key]}
            onChange={(v) => {
              const next = { ...values }
              if (isEmptyValue(v)) delete next[key]
              else next[key] = v
              onChange(next)
            }}
          />
        )
      })}
    </div>
  )
}
