import { useEffect, useState } from 'react'
import { ArrowDown, ArrowUp, Lock, Plus, Trash2 } from 'lucide-react'
import { RowMenu, useRun } from '@/features/shared/actions'
import { normalizeError } from '@/lib/api/errors'
import { useActivateField, useAddField, useDeactivateField, useReorderFields, useUpdateField } from '@/lib/api/generated/endpoints/form-controller/form-controller'
import type { FieldResponse, FormResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Textarea } from '@/components/ui/primitives'
import { Select, Switch } from '@/components/ui/controls'
import { EmptyState } from '@/components/ui/states'
import { cn } from '@/lib/utils'
import {
  draftErrors, draftFromField, emptyDraft, FIELD_TYPES, moveItem, settingsFor, sortedFields, suggestKey, toFieldCreate, toFieldUpdate, typeLabel,
  type FieldDraft, type FieldErrors, type FieldType,
} from './field-model'

type Editing = { mode: 'add' } | { mode: 'edit'; field: FieldResponse } | null

/**
 * Add, edit, switch off and reorder the fields of one form.
 * Every call returns the whole updated form, which replaces what the page holds (onForm), so the screen never drifts from the server.
 */
export function FieldManager({ form, onForm, editable, readOnlyReason }: { form: FormResponse; onForm: (f: FormResponse) => void; editable: boolean; readOnlyReason?: string }) {
  const run = useRun()
  const formId = form.id!
  const [editing, setEditing] = useState<Editing>(null)
  const [deactivating, setDeactivating] = useState<FieldResponse | null>(null)
  const activate = useActivateField(), deactivate = useDeactivateField(), reorder = useReorderFields()
  const list = sortedFields(form.fields)
  const busy = activate.isPending || deactivate.isPending || reorder.isPending

  const move = async (index: number, delta: -1 | 1) => {
    const ids = list.map((f) => f.id!)
    const next = moveItem(ids, index, delta)
    if (next === ids) return
    await run(async () => onForm(await reorder.mutateAsync({ formId, data: { fieldIds: next } })))
  }

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm text-ink-2">{list.length === 0 ? 'No fields yet.' : `${list.length} field${list.length === 1 ? '' : 's'}. People see the active ones, in this order.`}</p>
        {editable && <Button size="sm" onClick={() => setEditing({ mode: 'add' })} disabled={list.length >= 100}><Plus className="h-4 w-4" aria-hidden />Add field</Button>}
      </div>
      {!editable && readOnlyReason && <p className="rounded-lg bg-surface-2 p-3 text-sm text-ink-2">{readOnlyReason}</p>}
      {list.length === 0 ? (
        <EmptyState title="No fields yet" description={editable ? 'Add the first question or piece of information to collect.' : undefined} action={editable ? <Button onClick={() => setEditing({ mode: 'add' })}><Plus className="h-4 w-4" aria-hidden />Add field</Button> : undefined} />
      ) : (
        <Card className="divide-y divide-line">
          {list.map((f, i) => (
            <div key={f.id ?? f.fieldKey} className={cn('flex items-center gap-3 px-3 py-3', f.active === false && 'bg-surface-2/60')}>
              {editable && (
                <div className="flex flex-col">
                  <button type="button" aria-label={`Move ${f.label} up`} disabled={busy || i === 0} onClick={() => move(i, -1)} className="rounded p-0.5 text-ink-3 hover:bg-surface-2 hover:text-ink disabled:opacity-30"><ArrowUp className="h-4 w-4" aria-hidden /></button>
                  <button type="button" aria-label={`Move ${f.label} down`} disabled={busy || i === list.length - 1} onClick={() => move(i, 1)} className="rounded p-0.5 text-ink-3 hover:bg-surface-2 hover:text-ink disabled:opacity-30"><ArrowDown className="h-4 w-4" aria-hidden /></button>
                </div>
              )}
              <div className="min-w-0 flex-1">
                <p className={cn('truncate font-medium text-ink', f.active === false && 'text-ink-3 line-through')}>{f.label}</p>
                <p className="text-xs text-ink-3"><span className="font-mono">{f.fieldKey}</span> · {typeLabel(f.type)}</p>
              </div>
              <div className="flex flex-wrap justify-end gap-1">
                {f.required && <Badge tone="brand">Required</Badge>}
                {f.sensitive && <Badge tone="warn"><Lock className="mr-1 h-3 w-3" aria-hidden />Sensitive</Badge>}
                {f.active === false && <Badge>Inactive</Badge>}
              </div>
              {editable && (
                <RowMenu label={f.label ?? 'field'} actions={[
                  { label: 'Edit field', onSelect: () => setEditing({ mode: 'edit', field: f }) },
                  f.active === false
                    ? { label: 'Activate', onSelect: () => void run(async () => onForm(await activate.mutateAsync({ formId, fieldId: f.id! })), 'Field activated.') }
                    : { label: 'Deactivate', danger: true, onSelect: () => setDeactivating(f) },
                ]} />
              )}
            </div>
          ))}
        </Card>
      )}

      <FieldDialog open={!!editing} editing={editing} formId={formId} onClose={() => setEditing(null)} onSaved={(f) => { onForm(f); setEditing(null) }} />
      <ConfirmDialog open={!!deactivating} onOpenChange={(o) => !o && setDeactivating(null)} danger title={`Deactivate "${deactivating?.label ?? ''}"?`} confirmLabel="Deactivate"
        description="Existing answers are kept, but the field will no longer appear or accept values. You can activate it again later."
        onConfirm={async () => { if (deactivating?.id) await run(async () => onForm(await deactivate.mutateAsync({ formId, fieldId: deactivating.id! })), 'Field deactivated.') }} />
    </div>
  )
}

// ------------------------------------------------------------------ one field

function FieldDialog({ open, editing, formId, onClose, onSaved }: { open: boolean; editing: Editing; formId: string; onClose: () => void; onSaved: (f: FormResponse) => void }) {
  const add = useAddField(), update = useUpdateField()
  const creating = editing?.mode !== 'edit'
  const [draft, setDraft] = useState<FieldDraft>(emptyDraft())
  const [keyTouched, setKeyTouched] = useState(false)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [banner, setBanner] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    if (!open) return
    setDraft(editing?.mode === 'edit' ? draftFromField(editing.field) : emptyDraft())
    setKeyTouched(false); setErrors({}); setBanner(null)
  }, [open, editing])

  const set = <K extends keyof FieldDraft>(k: K, v: FieldDraft[K]) => { setDraft((d) => ({ ...d, [k]: v })); setErrors((e) => { if (!(k in e)) return e; const c = { ...e }; delete c[k]; return c }) }
  const setLabel = (label: string) => {
    setDraft((d) => ({ ...d, label, ...(creating && !keyTouched ? { fieldKey: suggestKey(label) } : {}) }))
    setErrors((e) => ({ ...e, label: '', ...(creating && !keyTouched ? { fieldKey: '' } : {}) }))
  }
  const s = settingsFor(draft.type)

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    const local = draftErrors(draft, creating)
    setErrors(local)
    if (Object.keys(local).length) return
    setBusy(true); setBanner(null)
    try {
      const saved = editing?.mode === 'edit'
        ? await update.mutateAsync({ formId, fieldId: editing.field.id!, data: toFieldUpdate(draft) })
        : await add.mutateAsync({ formId, data: toFieldCreate(draft) })
      onSaved(saved)
    } catch (err) {
      const n = normalizeError(err)
      const known = new Set(['fieldKey', 'label', 'helpText', 'options', 'pattern', 'minLength', 'maxLength', 'minValue', 'maxValue', 'type'])
      const placed: FieldErrors = {}
      const rest: string[] = []
      for (const [path, msg] of Object.entries(n.fieldErrors)) (known.has(path) ? (placed[path] = msg) : rest.push(msg))
      setErrors(placed)
      setBanner(rest.length ? rest.join(' ') : Object.keys(placed).length ? null : n.message)
    } finally { setBusy(false) }
  }

  return (
    <Modal open={open} onOpenChange={(o) => !busy && !o && onClose()} size="lg" title={creating ? 'Add a field' : 'Edit field'}
      description={creating ? undefined : 'The key and type are fixed once a field is saved.'}
      footer={<><Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button><Button form="field-form" type="submit" loading={busy}>{creating ? 'Add field' : 'Save field'}</Button></>}>
      <form id="field-form" onSubmit={submit} noValidate className="space-y-4">
        {banner && <p role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">{banner}</p>}
        <Field id="f-label" label="Label" required hint="What people see above the input." error={errors.label || undefined}>
          {(a) => <Input {...a} autoFocus autoComplete="off" value={draft.label} onChange={(e) => setLabel(e.target.value)} />}
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="f-key" label="Key" required={creating} hint={creating ? 'Used in files and exports. Lowercase letters, digits and underscores. It cannot be changed after saving.' : 'Fixed after saving.'} error={errors.fieldKey || undefined}>
            {(a) => <Input {...a} className="font-mono" autoComplete="off" spellCheck={false} disabled={!creating} value={draft.fieldKey} onChange={(e) => { setKeyTouched(true); set('fieldKey', e.target.value) }} />}
          </Field>
          <Field id="f-type" label="Type" required hint={creating ? FIELD_TYPES.find((t) => t.value === draft.type)?.hint : 'Fixed after saving.'} error={errors.type || undefined}>
            {(a) => <Select {...a} disabled={!creating} value={draft.type} onChange={(e) => set('type', e.target.value as FieldType)}>{FIELD_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}</Select>}
          </Field>
        </div>
        <Field id="f-help" label="Help text" hint="Optional. A short line shown under the input." error={errors.helpText || undefined}>
          {(a) => <Textarea {...a} rows={2} value={draft.helpText} onChange={(e) => set('helpText', e.target.value)} />}
        </Field>

        {s.length && (
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="f-minlen" label="Shortest length" error={errors.minLength || undefined}>{(a) => <Input {...a} type="number" min={0} step={1} inputMode="numeric" value={draft.minLength} onChange={(e) => set('minLength', e.target.value)} />}</Field>
            <Field id="f-maxlen" label="Longest length" error={errors.maxLength || undefined}>{(a) => <Input {...a} type="number" min={0} step={1} inputMode="numeric" value={draft.maxLength} onChange={(e) => set('maxLength', e.target.value)} />}</Field>
          </div>
        )}
        {s.pattern && (
          <Field id="f-pattern" label="Pattern" hint="Optional. A regular expression the WHOLE value must match. Some patterns are not allowed, and the server will say why." error={errors.pattern || undefined}>
            {(a) => <Input {...a} className="font-mono" autoComplete="off" spellCheck={false} value={draft.pattern} onChange={(e) => set('pattern', e.target.value)} />}
          </Field>
        )}
        {s.range && (
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="f-minval" label="Smallest value" error={errors.minValue || undefined}>{(a) => <Input {...a} type="number" step="any" inputMode="decimal" value={draft.minValue} onChange={(e) => set('minValue', e.target.value)} />}</Field>
            <Field id="f-maxval" label="Largest value" error={errors.maxValue || undefined}>{(a) => <Input {...a} type="number" step="any" inputMode="decimal" value={draft.maxValue} onChange={(e) => set('maxValue', e.target.value)} />}</Field>
          </div>
        )}
        {s.options && <OptionsEditor options={draft.options} onChange={(o) => set('options', o)} error={errors.options} />}

        <div className="space-y-3 rounded-xl bg-surface-2 p-3">
          <div className="flex items-center justify-between gap-3">
            <div><p className="text-sm font-medium text-ink">Required</p><p className="text-xs text-ink-3">People must give an answer.</p></div>
            <Switch label="Required" checked={draft.required} onCheckedChange={(v) => set('required', v)} />
          </div>
          <div className="flex items-center justify-between gap-3">
            <div><p className="text-sm font-medium text-ink">Sensitive</p><p className="text-xs text-ink-3">Only people with the View Sensitive Fields permission can see the values.</p></div>
            <Switch label="Sensitive" checked={draft.sensitive} onCheckedChange={(v) => set('sensitive', v)} />
          </div>
        </div>
      </form>
    </Modal>
  )
}

function OptionsEditor({ options, onChange, error }: { options: string[]; onChange: (o: string[]) => void; error?: string }) {
  const edit = (i: number, v: string) => onChange(options.map((o, j) => (j === i ? v : o)))
  return (
    <fieldset className="space-y-2" aria-describedby={error ? 'f-options-error' : undefined}>
      <legend className="text-sm font-medium text-ink">Options <span className="ml-0.5 text-danger" aria-hidden>*</span></legend>
      <p className="text-xs text-ink-3">Up to 50 options, each different. People pick from these.</p>
      {options.map((o, i) => (
        <div key={i} className="flex items-center gap-1.5">
          <Input aria-label={`Option ${i + 1}`} autoComplete="off" value={o} onChange={(e) => edit(i, e.target.value)} />
          <Button type="button" variant="ghost" size="icon" aria-label={`Move option ${i + 1} up`} disabled={i === 0} onClick={() => onChange(moveItem(options, i, -1))}><ArrowUp className="h-4 w-4" aria-hidden /></Button>
          <Button type="button" variant="ghost" size="icon" aria-label={`Move option ${i + 1} down`} disabled={i === options.length - 1} onClick={() => onChange(moveItem(options, i, 1))}><ArrowDown className="h-4 w-4" aria-hidden /></Button>
          <Button type="button" variant="ghost" size="icon" aria-label={`Remove option ${i + 1}`} onClick={() => onChange(options.filter((_, j) => j !== i))}><Trash2 className="h-4 w-4" aria-hidden /></Button>
        </div>
      ))}
      <Button type="button" variant="secondary" size="sm" disabled={options.length >= 50} onClick={() => onChange([...options, ''])}><Plus className="h-4 w-4" aria-hidden />Add option</Button>
      {error && <p id="f-options-error" role="alert" className="text-xs font-medium text-danger">{error}</p>}
    </fieldset>
  )
}
