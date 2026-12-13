import { useEffect, useMemo, useState } from 'react'
import { Globe2, Lock, Search, X } from 'lucide-react'
import { normalizeError } from '@/lib/api/errors'
import { useCreateForm, useListAudienceRoles, useUpdateForm } from '@/lib/api/generated/endpoints/form-controller/form-controller'
import type { FormResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Badge, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Switch } from '@/components/ui/controls'
import { cn } from '@/lib/utils'
import {
  formatFormRoleName, isoToLocalInput, localInputToIso,
  type FieldErrors, type FormAccessMode, type FormAudienceMode,
} from './field-model'

interface Draft {
  title: string
  description: string
  opensAt: string
  closesAt: string
  allowMultipleSubmissions: boolean
  accessMode: FormAccessMode
  audienceMode: FormAudienceMode
  targetRoleIds: string[]
}

const blank = (): Draft => ({
  title: '',
  description: '',
  opensAt: '',
  closesAt: '',
  allowMultipleSubmissions: true,
  accessMode: 'PRIVATE',
  audienceMode: 'ALL',
  targetRoleIds: [],
})

/** Create a form (as a draft) or change its details, access mode and audience targeting. */
export function FormDialog({ form, open, onOpenChange, onSaved }: { form: FormResponse | null; open: boolean; onOpenChange: (o: boolean) => void; onSaved: (f: FormResponse) => void }) {
  const create = useCreateForm(), update = useUpdateForm()
  const editing = !!form
  const [d, setD] = useState<Draft>(blank())
  const [roleQuery, setRoleQuery] = useState('')
  const [errors, setErrors] = useState<FieldErrors>({})
  const [banner, setBanner] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const rolesQuery = useListAudienceRoles({ query: { enabled: open, staleTime: 60_000, retry: false } })
  const availableRoles = useMemo(() => {
    const map = new Map<string, { id: string; name: string; description?: string; systemRole?: boolean }>()
    for (const r of rolesQuery.data ?? []) {
      if (r.id && r.name) map.set(r.id, { id: r.id, name: r.name, description: r.description, systemRole: r.systemRole })
    }
    for (const r of form?.targetRoles ?? []) {
      if (r.id && r.name && !map.has(r.id)) {
        map.set(r.id, { id: r.id, name: r.name, description: r.description, systemRole: r.systemRole })
      }
    }
    return [...map.values()]
  }, [rolesQuery.data, form?.targetRoles])

  const filteredRoles = useMemo(() => {
    const q = roleQuery.trim().toLowerCase()
    if (!q) return availableRoles
    return availableRoles.filter((r) =>
      r.name.toLowerCase().includes(q)
      || formatFormRoleName(r.name).toLowerCase().includes(q)
      || (r.description ?? '').toLowerCase().includes(q),
    )
  }, [availableRoles, roleQuery])

  const selectedRoles = useMemo(
    () => d.targetRoleIds.map((id) => availableRoles.find((r) => r.id === id)).filter((r): r is NonNullable<typeof r> => !!r),
    [d.targetRoleIds, availableRoles],
  )

  useEffect(() => {
    if (!open) return
    setD(form ? {
      title: form.title ?? '',
      description: form.description ?? '',
      opensAt: isoToLocalInput(form.opensAt),
      closesAt: isoToLocalInput(form.closesAt),
      allowMultipleSubmissions: form.allowMultipleSubmissions !== false,
      accessMode: form.accessMode === 'PUBLIC' ? 'PUBLIC' : 'PRIVATE',
      audienceMode: form.audienceMode === 'SELECTED' ? 'SELECTED' : 'ALL',
      targetRoleIds: (form.targetRoles ?? []).map((r) => r.id).filter((id): id is string => !!id),
    } : blank())
    setRoleQuery('')
    setErrors({})
    setBanner(null)
  }, [open, form])

  const set = <K extends keyof Draft>(k: K, v: Draft[K]) => {
    setD((x) => ({ ...x, [k]: v }))
    setErrors((e) => ({ ...e, [k]: '' }))
  }

  const toggleRole = (roleId: string) => {
    setD((x) => {
      const exists = x.targetRoleIds.includes(roleId)
      return { ...x, targetRoleIds: exists ? x.targetRoleIds.filter((id) => id !== roleId) : [...x.targetRoleIds, roleId] }
    })
    setErrors((e) => ({ ...e, targetRoleIds: '' }))
  }

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!d.title.trim()) return setErrors({ title: 'Enter a title.' })
    const opensAt = localInputToIso(d.opensAt), closesAt = localInputToIso(d.closesAt)
    if (opensAt && closesAt && new Date(closesAt) <= new Date(opensAt)) return setErrors({ closesAt: 'The closing time must be after the opening time.' })
    if (d.audienceMode === 'SELECTED' && d.targetRoleIds.length === 0) {
      return setErrors({ targetRoleIds: 'Select at least one role.' })
    }
    setBusy(true); setBanner(null)
    try {
      const body = {
        title: d.title.trim(),
        description: d.description.trim() || undefined,
        opensAt,
        closesAt,
        allowMultipleSubmissions: d.allowMultipleSubmissions,
        accessMode: d.accessMode,
        audienceMode: d.audienceMode,
        targetRoleIds: d.audienceMode === 'SELECTED' ? d.targetRoleIds : [],
      }
      // PUT is a full replacement: an omitted date clears it.
      const saved = form?.id ? await update.mutateAsync({ formId: form.id, data: body }) : await create.mutateAsync({ data: body })
      onSaved(saved)
      onOpenChange(false)
    } catch (err) {
      const n = normalizeError(err)
      const known = new Set(['title', 'description', 'opensAt', 'closesAt', 'allowMultipleSubmissions', 'accessMode', 'audienceMode', 'targetRoleIds'])
      const placed: FieldErrors = {}
      for (const [k, v] of Object.entries(n.fieldErrors)) if (known.has(k)) placed[k] = v
      setErrors(placed)
      setBanner(Object.keys(placed).length ? null : n.message)
    } finally { setBusy(false) }
  }

  return (
    <Modal open={open} onOpenChange={(o) => !busy && onOpenChange(o)} size="lg" title={editing ? 'Edit form details' : 'New form'}
      description={editing ? undefined : 'It starts as a draft. Add fields, then publish it when it is ready.'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={busy}>Cancel</Button><Button form="form-details" type="submit" loading={busy}>{editing ? 'Save changes' : 'Create form'}</Button></>}>
      <form id="form-details" onSubmit={submit} noValidate className="space-y-4">
        {banner && <p role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">{banner}</p>}
        <Field id="fd-title" label="Title" required error={errors.title || undefined}>{(a) => <Input {...a} autoFocus autoComplete="off" value={d.title} onChange={(e) => set('title', e.target.value)} />}</Field>
        <Field id="fd-desc" label="Description" hint="Optional. Shown at the top of the form." error={errors.description || undefined}>{(a) => <Textarea {...a} rows={3} value={d.description} onChange={(e) => set('description', e.target.value)} />}</Field>

        <section aria-label="Access and audience" className="space-y-4 rounded-xl border border-line bg-surface-2/40 p-4">
          <div>
            <h3 className="text-sm font-semibold text-ink">Access & audience</h3>
            <p className="text-xs text-ink-3">Control who can open this link and which school roles qualify when sign-in is required.</p>
          </div>

          <fieldset>
            <legend className="mb-2 text-xs font-medium uppercase tracking-wide text-ink-3">Access mode</legend>
            <div role="radiogroup" aria-label="Access mode" className="grid gap-2 sm:grid-cols-2">
              <button
                type="button"
                role="radio"
                aria-checked={d.accessMode === 'PUBLIC'}
                onClick={() => set('accessMode', 'PUBLIC')}
                className={cn(
                  'flex items-start gap-2.5 rounded-xl border p-3 text-left transition-colors',
                  d.accessMode === 'PUBLIC' ? 'border-brand bg-brand-soft/60 text-ink' : 'border-line bg-surface text-ink-2 hover:bg-surface-2',
                )}
              >
                <Globe2 className={cn('mt-0.5 h-4 w-4 shrink-0', d.accessMode === 'PUBLIC' ? 'text-brand' : 'text-ink-3')} aria-hidden />
                <span>
                  <span className="block text-sm font-medium text-ink">Public</span>
                  <span className="block text-xs text-ink-3">Anyone with the link can access and submit.</span>
                </span>
              </button>
              <button
                type="button"
                role="radio"
                aria-checked={d.accessMode === 'PRIVATE'}
                onClick={() => set('accessMode', 'PRIVATE')}
                className={cn(
                  'flex items-start gap-2.5 rounded-xl border p-3 text-left transition-colors',
                  d.accessMode === 'PRIVATE' ? 'border-brand bg-brand-soft/60 text-ink' : 'border-line bg-surface text-ink-2 hover:bg-surface-2',
                )}
              >
                <Lock className={cn('mt-0.5 h-4 w-4 shrink-0', d.accessMode === 'PRIVATE' ? 'text-brand' : 'text-ink-3')} aria-hidden />
                <span>
                  <span className="block text-sm font-medium text-ink">Private</span>
                  <span className="block text-xs text-ink-3">Only authenticated and eligible school users can access and submit.</span>
                </span>
              </button>
            </div>
          </fieldset>

          <fieldset>
            <legend className="mb-2 text-xs font-medium uppercase tracking-wide text-ink-3">Audience</legend>
            <div role="radiogroup" aria-label="Audience" className="grid gap-2 sm:grid-cols-2">
              <button
                type="button"
                role="radio"
                aria-checked={d.audienceMode === 'ALL'}
                onClick={() => { set('audienceMode', 'ALL'); setErrors((e) => ({ ...e, targetRoleIds: '' })) }}
                className={cn(
                  'rounded-xl border px-3 py-2.5 text-left transition-colors',
                  d.audienceMode === 'ALL' ? 'border-brand bg-brand-soft/60 text-ink' : 'border-line bg-surface text-ink-2 hover:bg-surface-2',
                )}
              >
                <span className="block text-sm font-medium text-ink">Everyone</span>
                <span className="block text-xs text-ink-3">All eligible school users can respond.</span>
              </button>
              <button
                type="button"
                role="radio"
                aria-checked={d.audienceMode === 'SELECTED'}
                onClick={() => set('audienceMode', 'SELECTED')}
                className={cn(
                  'rounded-xl border px-3 py-2.5 text-left transition-colors',
                  d.audienceMode === 'SELECTED' ? 'border-brand bg-brand-soft/60 text-ink' : 'border-line bg-surface text-ink-2 hover:bg-surface-2',
                )}
              >
                <span className="block text-sm font-medium text-ink">Selected Roles</span>
                <span className="block text-xs text-ink-3">Limit private access to chosen roles.</span>
              </button>
            </div>
            {d.accessMode === 'PUBLIC' && d.audienceMode === 'SELECTED' && (
              <p className="mt-2 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2 text-xs text-warn">
                Public link overrides role restrictions: anyone with the public link can open and submit without signing in.
              </p>
            )}
          </fieldset>

          {d.audienceMode === 'SELECTED' && (
            <div className="space-y-2">
              <div className="flex items-center justify-between gap-2">
                <label htmlFor="fd-role-search" className="text-sm font-medium text-ink">Target roles <span className="text-danger">*</span></label>
                <span className="text-xs text-ink-3">{d.targetRoleIds.length} selected</span>
              </div>

              {selectedRoles.length > 0 && (
                <ul className="flex flex-wrap gap-1.5" aria-label="Selected target roles">
                  {selectedRoles.map((r) => (
                    <li key={r.id} className="inline-flex items-center gap-1 rounded-full border border-brand/30 bg-brand-soft px-2.5 py-1 text-xs font-medium text-brand">
                      <span>{formatFormRoleName(r.name)}</span>
                      <button
                        type="button"
                        aria-label={`Remove ${formatFormRoleName(r.name)}`}
                        onClick={() => toggleRole(r.id)}
                        className="rounded-full p-0.5 hover:bg-brand/15"
                      >
                        <X className="h-3 w-3" aria-hidden />
                      </button>
                    </li>
                  ))}
                </ul>
              )}

              <div className="relative">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-3" aria-hidden />
                <Input
                  id="fd-role-search"
                  placeholder="Search roles..."
                  value={roleQuery}
                  onChange={(e) => setRoleQuery(e.target.value)}
                  className="pl-9"
                />
              </div>

              {rolesQuery.isPending ? (
                <Skeleton className="h-24 w-full" />
              ) : rolesQuery.isError ? (
                <p className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-xs text-danger">
                  Could not load roles right now.
                </p>
              ) : filteredRoles.length === 0 ? (
                <p className="rounded-lg border border-line bg-surface px-3 py-3 text-xs text-ink-3">
                  No matching roles found.
                </p>
              ) : (
                <div className="max-h-44 divide-y divide-line overflow-y-auto rounded-lg border border-line bg-surface">
                  {filteredRoles.map((r) => {
                    const checked = d.targetRoleIds.includes(r.id)
                    return (
                      <label
                        key={r.id}
                        className="flex cursor-pointer items-start gap-2.5 px-3 py-2 text-sm hover:bg-surface-2/60"
                      >
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() => toggleRole(r.id)}
                          className="mt-1 h-4 w-4 rounded border-line text-brand"
                        />
                        <span className="min-w-0 flex-1">
                          <span className="flex flex-wrap items-center gap-1.5 font-medium text-ink">
                            <span>{formatFormRoleName(r.name)}</span>
                            {r.systemRole === false && <Badge tone="neutral">Custom</Badge>}
                          </span>
                          {r.description && <span className="block text-xs text-ink-3">{r.description}</span>}
                        </span>
                      </label>
                    )
                  })}
                </div>
              )}

              {errors.targetRoleIds && (
                <p role="alert" className="text-xs font-medium text-danger">{errors.targetRoleIds}</p>
              )}
            </div>
          )}
        </section>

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
