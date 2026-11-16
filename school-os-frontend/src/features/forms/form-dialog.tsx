import { useEffect, useState } from 'react'
import { normalizeError } from '@/lib/api/errors'
import { useCreateForm, useUpdateForm } from '@/lib/api/generated/endpoints/form-controller/form-controller'
import type { FormResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Field, Input, Textarea } from '@/components/ui/primitives'
import { Switch } from '@/components/ui/controls'
import { isoToLocalInput, localInputToIso, type FieldErrors } from './field-model'

interface Draft { title: string; description: string; opensAt: string; closesAt: string; allowMultipleSubmissions: boolean }
const blank = (): Draft => ({ title: '', description: '', opensAt: '', closesAt: '', allowMultipleSubmissions: true })

/** Create a form (as a draft) or change its details. Fields are managed separately, on the form's own page. */
export function FormDialog({ form, open, onOpenChange, onSaved }: { form: FormResponse | null; open: boolean; onOpenChange: (o: boolean) => void; onSaved: (f: FormResponse) => void }) {
  const create = useCreateForm(), update = useUpdateForm()
  const editing = !!form
  const [d, setD] = useState<Draft>(blank())
  const [errors, setErrors] = useState<FieldErrors>({})
  const [banner, setBanner] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    if (!open) return
    setD(form ? { title: form.title ?? '', description: form.description ?? '', opensAt: isoToLocalInput(form.opensAt), closesAt: isoToLocalInput(form.closesAt), allowMultipleSubmissions: form.allowMultipleSubmissions !== false } : blank())
    setErrors({}); setBanner(null)
  }, [open, form])

  const set = <K extends keyof Draft>(k: K, v: Draft[K]) => { setD((x) => ({ ...x, [k]: v })); setErrors((e) => ({ ...e, [k]: '' })) }

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!d.title.trim()) return setErrors({ title: 'Enter a title.' })
    const opensAt = localInputToIso(d.opensAt), closesAt = localInputToIso(d.closesAt)
    if (opensAt && closesAt && new Date(closesAt) <= new Date(opensAt)) return setErrors({ closesAt: 'The closing time must be after the opening time.' })
    setBusy(true); setBanner(null)
    try {
      const body = { title: d.title.trim(), description: d.description.trim() || undefined, opensAt, closesAt, allowMultipleSubmissions: d.allowMultipleSubmissions }
      // PUT is a full replacement: an omitted date clears it.
      const saved = form?.id ? await update.mutateAsync({ formId: form.id, data: body }) : await create.mutateAsync({ data: body })
      onSaved(saved)
      onOpenChange(false)
    } catch (err) {
      const n = normalizeError(err)
      const known = new Set(['title', 'description', 'opensAt', 'closesAt', 'allowMultipleSubmissions'])
      const placed: FieldErrors = {}
      for (const [k, v] of Object.entries(n.fieldErrors)) if (known.has(k)) placed[k] = v
      setErrors(placed)
      setBanner(Object.keys(placed).length ? null : n.message)
    } finally { setBusy(false) }
  }

  return (
    <Modal open={open} onOpenChange={(o) => !busy && onOpenChange(o)} title={editing ? 'Edit form details' : 'New form'}
      description={editing ? undefined : 'It starts as a draft. Add fields, then publish it when it is ready.'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={busy}>Cancel</Button><Button form="form-details" type="submit" loading={busy}>{editing ? 'Save changes' : 'Create form'}</Button></>}>
      <form id="form-details" onSubmit={submit} noValidate className="space-y-4">
        {banner && <p role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">{banner}</p>}
        <Field id="fd-title" label="Title" required error={errors.title || undefined}>{(a) => <Input {...a} autoFocus autoComplete="off" value={d.title} onChange={(e) => set('title', e.target.value)} />}</Field>
        <Field id="fd-desc" label="Description" hint="Optional. Shown at the top of the form." error={errors.description || undefined}>{(a) => <Textarea {...a} rows={3} value={d.description} onChange={(e) => set('description', e.target.value)} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="fd-opens" label="Opens" hint="Optional. Empty means as soon as it is published." error={errors.opensAt || undefined}>{(a) => <Input {...a} type="datetime-local" value={d.opensAt} onChange={(e) => set('opensAt', e.target.value)} />}</Field>
          <Field id="fd-closes" label="Closes" hint="Optional. Empty means it stays open until you close it." error={errors.closesAt || undefined}>{(a) => <Input {...a} type="datetime-local" value={d.closesAt} onChange={(e) => set('closesAt', e.target.value)} />}</Field>
        </div>
        <div className="flex items-center justify-between gap-3 rounded-xl bg-surface-2 p-3">
          <div><p className="text-sm font-medium text-ink">Allow more than one response per person</p><p className="text-xs text-ink-3">Turn this off for forms that should be filled in once.</p></div>
          <Switch label="Allow more than one response per person" checked={d.allowMultipleSubmissions} onCheckedChange={(v) => set('allowMultipleSubmissions', v)} />
        </div>
        <p className="text-xs text-ink-3">Times are shown in your time zone.</p>
      </form>
    </Modal>
  )
}
