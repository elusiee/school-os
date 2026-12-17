import { useEffect, useMemo, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, Download, Paperclip, Plus, Send, Trash2, X } from 'lucide-react'
import { useRun } from '@/features/shared/actions'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { downloadFile } from '@/lib/download'
import { api } from '@/lib/api/client'
import { useListRole } from '@/lib/api/generated/endpoints/role-controller/role-controller'
import { useBroadcastSystemAlert, useDeleteAttachment, useGetBroadcast, useGetTemplateVariables, useUpdateDraft } from '@/lib/api/generated/endpoints/notification-controller/notification-controller'
import type { AttachmentInfo, AttachmentPayload, GlobalDispatchRequest } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Select, Switch } from '@/components/ui/controls'
import { ErrorState } from '@/components/ui/states'
import { cn } from '@/lib/utils'
import { AUDIENCES, audienceLabel } from './audience'
import { PersonPicker } from './person-picker'
import {
  ATTACHMENT_ACCEPT, CHANNELS, CUSTOM_TEMPLATE, MAX_ATTACHMENTS, MAX_ATTACHMENT_BYTES, attachmentTypeError,
  channelLabel, describeAudience, emptyForm, formatBytes, parseRecipients,
  recipientsOf, toLocalInput, toRequestBody, usesEmail, validateCompose, type Channel, type ComposeForm,
} from './broadcast-model'

/** Email templates the server ships. The first reads a free-text HTML body, the others read named values from "Custom values". */
const TEMPLATES = [
  { value: CUSTOM_TEMPLATE, label: 'Plain message (recommended)' },
  { value: 'school-event-announcement', label: 'School event' },
  { value: 'school-closure-alert', label: 'School closure' },
  { value: 'emergency-alert', label: 'Emergency alert' },
  { value: 'parent-meeting-invitation', label: 'Parent meeting invitation' },
]

const fileToBase64 = (file: Blob) =>
  new Promise<string>((resolve, reject) => {
    const r = new FileReader()
    r.onload = () => resolve(String(r.result).split(',').pop() ?? '')
    r.onerror = () => reject(new Error('Could not read the file'))
    r.readAsDataURL(file)
  })

async function existingAsBase64(broadcastId: string, a: AttachmentInfo): Promise<AttachmentPayload> {
  const res = await api.get(`/notifications/broadcasts/${broadcastId}/attachments/${a.id}`, { responseType: 'blob' })
  return { fileName: a.fileName, contentType: a.contentType, base64Content: await fileToBase64(res.data as Blob) }
}

export type ComposeResult = { to: 'list' } | { to: 'detail'; id: string }

export function BroadcastCompose({ draftId, onDone, onCancel }: { draftId?: string; onDone: (r: ComposeResult) => void; onCancel: () => void }) {
  const { has, hasSchoolWide } = usePermissions()
  const { dateTime } = useLocale()
  const run = useRun(), qc = useQueryClient()
  const create = useBroadcastSystemAlert(), update = useUpdateDraft(), delAttachment = useDeleteAttachment()

  // A reopened draft is always read from the server, never from what this session remembers.
  const draft = useGetBroadcast(draftId ?? '', { query: { enabled: !!draftId, staleTime: 0, gcTime: 0, refetchOnWindowFocus: false } })
  const [form, setForm] = useState<ComposeForm>(emptyForm())
  const [hydrated, setHydrated] = useState(!draftId)
  const [existing, setExisting] = useState<AttachmentInfo[]>([])
  const [added, setAdded] = useState<File[]>([])
  const [touched, setTouched] = useState(false)
  const [confirmSend, setConfirmSend] = useState(false)
  const [removing, setRemoving] = useState<AttachmentInfo | null>(null)
  const [busy, setBusy] = useState(false)
  const set = <K extends keyof ComposeForm>(k: K, v: ComposeForm[K]) => setForm((f) => ({ ...f, [k]: v }))

  useEffect(() => {
    const d = draft.data
    if (!d || hydrated) return
    const aud = parseRecipients(d.recipients)
    const tv = { ...((d.templateVariables ?? {}) as Record<string, unknown>) }
    const html = typeof tv.customHtmlContent === 'string' ? tv.customHtmlContent : ''
    delete tv.customHtmlContent
    setForm({
      channel: (d.channel as Channel) ?? 'EMAIL', title: d.title ?? '', message: d.plainTextMessage ?? d.message ?? '',
      template: d.emailTemplateName || CUSTOM_TEMPLATE, customHtml: html, templateVars: tv,
      everyone: aud.everyone, roles: aud.roles, people: aud.people.map((id) => ({ id, label: 'Chosen person' })), manual: aud.manual.join('\n'),
      scheduleOn: !!d.scheduledFor && new Date(d.scheduledFor).getTime() > Date.now(), scheduledFor: toLocalInput(d.scheduledFor),
      customVars: Object.entries((d.customVariables ?? {}) as Record<string, unknown>).map(([key, value]) => ({ key, value: String(value ?? '') })),
    })
    setExisting(d.attachments ?? [])
    setHydrated(true)
  }, [draft.data, hydrated])

  // Roles: the school's own when this person may list them, otherwise the standard set.
  const roles = useListRole({ query: { enabled: has('ROLE_VIEW'), staleTime: 60_000, retry: false } })
  const roleOptions = useMemo(() => {
    const own = (roles.data ?? []).filter((r) => r.name && r.active !== false).map((r) => r.name!.toUpperCase())
    const base = own.length ? own : AUDIENCES.map((a) => a.value)
    return [...new Set([...base, ...form.roles])].sort((a, b) => roleLabel(a).localeCompare(roleLabel(b)))
  }, [roles.data, form.roles])

  const vars = useGetTemplateVariables({ query: { staleTime: 5 * 60_000, retry: false } })
  const messageRef = useRef<HTMLTextAreaElement>(null)
  const fileInput = useRef<HTMLInputElement>(null)
  const insert = (name: string) => {
    if (!name) return
    const token = `{{${name}}}`
    const el = messageRef.current
    const at = el?.selectionStart ?? form.message.length, end = el?.selectionEnd ?? at
    set('message', form.message.slice(0, at) + token + form.message.slice(end))
    requestAnimationFrame(() => { el?.focus(); el?.setSelectionRange(at + token.length, at + token.length) })
  }

  const errors = validateCompose(form)
  const totalFiles = existing.length + added.length
  const attachmentTypeErrorFound = added.map(attachmentTypeError).find((e) => e !== null)
  const attachmentProblem = attachmentTypeErrorFound
    ?? (added.find((f) => f.size > MAX_ATTACHMENT_BYTES)
      ? 'Each file must be 10 MB or smaller.'
      : totalFiles > MAX_ATTACHMENTS ? `At most ${MAX_ATTACHMENTS} attachments.` : null)
  const canSubmit = errors.length === 0 && !attachmentProblem

  const pickFiles = (list: FileList | null) => { if (list) setAdded((a) => [...a, ...Array.from(list)]) }

  async function submit(action: 'SAVE_DRAFT' | 'SEND_NOW') {
    setTouched(true)
    if (!canSubmit) return
    setBusy(true)
    let savedId = draftId ?? ''
    const body = toRequestBody(form, action) as GlobalDispatchRequest
    const ok = await run(async () => {
      // New files replace the whole set on the server, so the ones already saved are fetched and sent along with them.
      let attachments: AttachmentPayload[] | undefined
      if (added.length) {
        const kept = draftId ? await Promise.all(existing.map((a) => existingAsBase64(draftId, a))) : []
        const fresh = await Promise.all(added.map(async (f) => ({ fileName: f.name, contentType: f.type || 'application/octet-stream', base64Content: await fileToBase64(f) })))
        attachments = [...kept, ...fresh]
      }
      const data = { ...body, ...(attachments ? { attachments } : {}) }
      if (draftId) await update.mutateAsync({ broadcastId: draftId, data })
      else savedId = String(await create.mutateAsync({ data }))
    }, action === 'SAVE_DRAFT' ? 'Draft saved.' : form.scheduleOn ? `Scheduled for ${dateTime(new Date(form.scheduledFor).toISOString())}.` : 'Queued for sending.')
    setBusy(false)
    await qc.invalidateQueries({ predicate: (q) => typeof q.queryKey[0] === 'string' && (q.queryKey[0] as string).startsWith('/notifications/broadcasts') })
    if (!ok) return
    onDone(action === 'SEND_NOW' && savedId ? { to: 'detail', id: savedId } : { to: 'list' })
  }

  if (draftId && draft.isError) return <><BackBar onBack={onCancel} /><ErrorState error={draft.error} onRetry={() => draft.refetch()} /></>
  if (!hydrated) return <><BackBar onBack={onCancel} /><Skeleton className="h-64 w-full" /></>

  const isEmail = usesEmail(form.channel)
  const aud = describeAudience(form, roleLabel)
  const customNames = form.customVars.map((v) => v.key.trim()).filter(Boolean)

  return (
    <>
      <BackBar onBack={onCancel} title={draftId ? 'Edit draft' : 'New announcement'} />
      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <div className="space-y-5">
          <Card className="space-y-4 p-5">
            <h2 className="font-medium text-ink">1. How should it be sent?</h2>
            <div role="radiogroup" aria-label="Channel" className="flex flex-wrap gap-2">
              {CHANNELS.map((c) => (
                <button key={c.value} type="button" role="radio" aria-checked={form.channel === c.value} onClick={() => set('channel', c.value)}
                  className={cn('rounded-lg border px-3 py-2 text-sm font-medium transition-colors', form.channel === c.value ? 'border-brand bg-brand-soft text-brand' : 'border-line text-ink-2 hover:bg-surface-2')}>{c.label}</button>
              ))}
            </div>
            <p className="text-xs text-ink-3">{CHANNELS.find((c) => c.value === form.channel)?.hint}</p>
          </Card>

          <Card className="space-y-4 p-5">
            <h2 className="font-medium text-ink">2. Who is it for?</h2>
            {hasSchoolWide('ANNOUNCEMENT_PUBLISH') && (
              <label className="flex items-center justify-between gap-3 rounded-lg border border-line p-3 text-sm">
                <span><span className="font-medium text-ink">Everyone in the school</span><span className="block text-xs text-ink-3">Every group, including parents, staff and students.</span></span>
                <Switch label="Everyone in the school" checked={form.everyone} onCheckedChange={(v) => set('everyone', v)} />
              </label>
            )}
            {!form.everyone && (
              <fieldset>
                <legend className="mb-2 text-sm font-medium text-ink">Groups</legend>
                <div className="flex flex-wrap gap-2">
                  {roleOptions.map((r) => {
                    const on = form.roles.includes(r)
                    return <button key={r} type="button" role="checkbox" aria-checked={on} onClick={() => set('roles', on ? form.roles.filter((x) => x !== r) : [...form.roles, r])}
                      className={cn('rounded-full border px-3 py-1.5 text-sm transition-colors', on ? 'border-brand bg-brand-soft text-brand' : 'border-line text-ink-2 hover:bg-surface-2')}>{roleLabel(r)}</button>
                  })}
                </div>
                {!has('ROLE_VIEW') && <p className="mt-2 text-xs text-ink-3">Showing the standard groups. Groups your school added need permission to list roles.</p>}
              </fieldset>
            )}
            {has('USER_VIEW') && (
              <Field id="bc-people" label="Specific people" hint={form.channel === 'IN_APP' ? 'People cannot be picked for in-app alerts. Pick a group instead.' : 'Added on top of the groups.'}>
                {(a) => <PersonPicker id={a.id} value="" onChange={(id, label) => { if (id && !form.people.some((p) => p.id === id)) set('people', [...form.people, { id, label: label || 'Chosen person' }]) }} />}
              </Field>
            )}
            {form.people.length > 0 && (
              <ul className="flex flex-wrap gap-2" aria-label="Chosen people">
                {form.people.map((p) => <li key={p.id} className="inline-flex items-center gap-1 rounded-full bg-surface-2 py-1 pl-3 pr-1 text-sm text-ink"><span>{p.label}</span><button type="button" aria-label={`Remove ${p.label}`} className="rounded-full p-1 hover:bg-line" onClick={() => set('people', form.people.filter((x) => x.id !== p.id))}><X className="h-3 w-3" aria-hidden /></button></li>)}
              </ul>
            )}
            <Field id="bc-manual" label="Other addresses" hint="Email addresses or phone numbers, separated by commas or new lines.">
              {(a) => <Textarea {...a} rows={2} value={form.manual} onChange={(e) => set('manual', e.target.value)} />}
            </Field>
          </Card>

          <Card className="space-y-4 p-5">
            <h2 className="font-medium text-ink">3. What does it say?</h2>
            <Field id="bc-title" label="Title" required error={touched && !form.title.trim() ? 'Add a title' : undefined}>{(a) => <Input {...a} value={form.title} onChange={(e) => set('title', e.target.value)} />}</Field>
            <Field id="bc-message" label="Message" required hint="Placeholders like {{school_name}} are filled in when it is sent, so you will see them as typed here." error={touched && !form.message.trim() ? 'Write the message' : undefined}>
              {(a) => (
                <div className="space-y-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <Select aria-label="Insert a placeholder" className="w-64" value="" onChange={(e) => insert(e.target.value)} placeholder="Insert a placeholder…">
                      {(vars.data?.system?.length ?? 0) > 0 && <optgroup label="School">{vars.data!.system!.map((v) => <option key={v.name} value={v.name}>{v.label ?? v.name}</option>)}</optgroup>}
                      {(vars.data?.recipient?.length ?? 0) > 0 && <optgroup label="The person receiving it">{vars.data!.recipient!.map((v) => <option key={v.name} value={v.name}>{v.label ?? v.name}</option>)}</optgroup>}
                      {customNames.length > 0 && <optgroup label="Your custom values">{customNames.map((n) => <option key={n} value={n}>{n}</option>)}</optgroup>}
                    </Select>
                    {vars.isError && <span className="text-xs text-ink-3">The placeholder list is not available right now.</span>}
                  </div>
                  <Textarea {...a} ref={messageRef} rows={7} value={form.message} onChange={(e) => set('message', e.target.value)} />
                </div>
              )}
            </Field>
            {vars.data?.customVariablesSupported !== false && (
              <div>
                <div className="mb-2 flex items-center justify-between"><p className="text-sm font-medium text-ink">Custom values</p>
                  <Button variant="ghost" onClick={() => set('customVars', [...form.customVars, { key: '', value: '' }])}><Plus className="h-4 w-4" aria-hidden />Add a value</Button></div>
                {form.customVars.length === 0 ? <p className="text-xs text-ink-3">Optional. A value like term = Second Term can then be used as {'{{term}}'} in the message.</p> : form.customVars.map((v, i) => (
                  <div key={i} className="mt-2 grid grid-cols-[1fr_1.5fr_2.25rem] gap-2">
                    <Input aria-label={`Custom value ${i + 1} name`} placeholder="term" value={v.key} onChange={(e) => set('customVars', form.customVars.map((x, k) => (k === i ? { ...x, key: e.target.value } : x)))} />
                    <Input aria-label={`Custom value ${i + 1}`} placeholder="Second Term" value={v.value} onChange={(e) => set('customVars', form.customVars.map((x, k) => (k === i ? { ...x, value: e.target.value } : x)))} />
                    <Button variant="ghost" aria-label={`Remove custom value ${i + 1}`} onClick={() => set('customVars', form.customVars.filter((_, k) => k !== i))}><Trash2 className="h-4 w-4" aria-hidden /></Button>
                  </div>
                ))}
              </div>
            )}
            {isEmail && (
              <div className="space-y-4 rounded-lg border border-line p-4">
                <p className="text-sm font-medium text-ink">Email options</p>
                <Field id="bc-template" label="Email design">{(a) => <Select {...a} value={form.template} onChange={(e) => set('template', e.target.value)}>{TEMPLATES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}</Select>}</Field>
                {form.template === CUSTOM_TEMPLATE
                  ? <Field id="bc-html" label="Formatted email body (HTML)" hint="Optional. If you leave this empty the email shows the message above.">{(a) => <Textarea {...a} rows={5} className="font-mono text-xs" value={form.customHtml} onChange={(e) => set('customHtml', e.target.value)} />}</Field>
                  : <p className="text-xs text-ink-3">This design reads its details from the custom values above. If the server says a value is missing, add it there.</p>}
              </div>
            )}
          </Card>

          <Card className="space-y-3 p-5">
            <div className="flex items-center justify-between"><h2 className="font-medium text-ink">4. Attachments</h2>
              <Button variant="secondary" disabled={totalFiles >= MAX_ATTACHMENTS} onClick={() => fileInput.current?.click()}><Paperclip className="h-4 w-4" aria-hidden />Add files</Button></div>
            <input ref={fileInput} type="file" multiple hidden accept={ATTACHMENT_ACCEPT} aria-label="Choose attachments" onChange={(e) => { pickFiles(e.target.files); e.target.value = '' }} />
            <p className="text-xs text-ink-3">Up to {MAX_ATTACHMENTS} files, 10 MB each. PDF, Office documents, CSV, TXT and common images only. {isEmail ? '' : 'Attachments only go out with email.'}</p>
            {totalFiles === 0 && <p className="text-sm text-ink-3">No attachments.</p>}
            <ul className="divide-y divide-line">
              {existing.map((a) => (
                <li key={a.id} className="flex items-center gap-3 py-2 text-sm"><Paperclip className="h-4 w-4 text-ink-3" aria-hidden /><span className="min-w-0 flex-1 truncate text-ink">{a.fileName}</span><span className="text-xs text-ink-3">{formatBytes(a.sizeBytes)}</span>
                  <Button variant="ghost" aria-label={`Download ${a.fileName}`} onClick={() => run(() => downloadFile(`/notifications/broadcasts/${draftId}/attachments/${a.id}`, a.fileName ?? 'attachment'))}><Download className="h-4 w-4" aria-hidden /></Button>
                  <Button variant="ghost" aria-label={`Remove ${a.fileName}`} onClick={() => setRemoving(a)}><Trash2 className="h-4 w-4" aria-hidden /></Button></li>
              ))}
              {added.map((f, i) => (
                <li key={`${f.name}-${i}`} className="flex items-center gap-3 py-2 text-sm"><Paperclip className="h-4 w-4 text-brand" aria-hidden /><span className={cn('min-w-0 flex-1 truncate', attachmentTypeError(f) ? 'text-danger' : 'text-ink')}>{f.name} <span className="text-xs text-ink-3">(new)</span></span><span className={cn('text-xs', f.size > MAX_ATTACHMENT_BYTES ? 'text-danger' : 'text-ink-3')}>{formatBytes(f.size)}</span>
                  <Button variant="ghost" aria-label={`Remove ${f.name}`} onClick={() => setAdded(added.filter((_, k) => k !== i))}><X className="h-4 w-4" aria-hidden /></Button></li>
              ))}
            </ul>
            {attachmentProblem && <p role="alert" className="text-sm text-danger">{attachmentProblem}</p>}
          </Card>
        </div>

        <aside className="space-y-4 lg:sticky lg:top-4 lg:self-start">
          <Card className="space-y-4 p-5">
            <h2 className="font-medium text-ink">When?</h2>
            <label className="flex items-center justify-between gap-3 text-sm"><span className="text-ink">Send at a set time</span><Switch label="Send at a set time" checked={form.scheduleOn} onCheckedChange={(v) => set('scheduleOn', v)} /></label>
            {form.scheduleOn && <Field id="bc-when" label="Send on" required>{(a) => <Input {...a} type="datetime-local" value={form.scheduledFor} onChange={(e) => set('scheduledFor', e.target.value)} />}</Field>}
            <dl className="space-y-1 border-t border-line pt-3 text-sm">
              <div className="flex justify-between gap-3"><dt className="text-ink-3">By</dt><dd className="text-right text-ink">{channelLabel(form.channel)}</dd></div>
              <div className="flex justify-between gap-3"><dt className="text-ink-3">To</dt><dd className="text-right text-ink">{aud}</dd></div>
              <div className="flex justify-between gap-3"><dt className="text-ink-3">Addresses</dt><dd className="text-right text-ink">{recipientsOf(form).length} rule{recipientsOf(form).length === 1 ? '' : 's'}</dd></div>
            </dl>
            {touched && (errors.length > 0) && <ul role="alert" className="list-disc rounded-lg border border-danger/30 bg-danger-soft py-2 pl-7 pr-3 text-sm text-danger">{errors.map((e) => <li key={e}>{e}</li>)}</ul>}
            <div className="flex flex-col gap-2">
              <Button onClick={() => { setTouched(true); if (canSubmit) setConfirmSend(true) }} disabled={busy} loading={busy}><Send className="h-4 w-4" aria-hidden />{form.scheduleOn ? 'Schedule' : 'Send now'}</Button>
              <Button variant="secondary" onClick={() => submit('SAVE_DRAFT')} disabled={busy}>Save as draft</Button>
              <Button variant="ghost" onClick={onCancel} disabled={busy}>Cancel</Button>
            </div>
            <p className="text-xs text-ink-3">Sending is queued. The server delivers in the background and retries on its own, so the next screen follows the progress.</p>
          </Card>
        </aside>
      </div>

      <ConfirmDialog open={confirmSend} onOpenChange={setConfirmSend} title={form.scheduleOn ? 'Schedule this announcement?' : 'Send this announcement now?'} confirmLabel={form.scheduleOn ? 'Schedule' : 'Send now'}
        description={`It will go out by ${channelLabel(form.channel)} to ${aud}${form.scheduleOn && form.scheduledFor ? `, on ${dateTime(new Date(form.scheduledFor).toISOString())}` : ''}. You cannot recall it once it is sent.`}
        onConfirm={async () => { setConfirmSend(false); await submit('SEND_NOW') }} />
      <ConfirmDialog open={!!removing} onOpenChange={(o) => !o && setRemoving(null)} danger title={`Remove ${removing?.fileName}?`} confirmLabel="Remove file" description="It is taken off this draft straight away."
        onConfirm={async () => { if (removing?.id && draftId && await run(async () => { await delAttachment.mutateAsync({ broadcastId: draftId, attachmentId: removing.id! }) }, 'Attachment removed.')) setExisting((x) => x.filter((a) => a.id !== removing.id)) }} />
    </>
  )
}

function roleLabel(role: string) {
  const known = audienceLabel(role)
  if (known !== role) return known
  return role.replace(/_/g, ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase())
}

function BackBar({ onBack, title }: { onBack: () => void; title?: string }) {
  return (
    <div className="mb-5 flex items-center gap-3">
      <Button variant="ghost" onClick={onBack} aria-label="Back to announcements"><ArrowLeft className="h-4 w-4" aria-hidden />Back</Button>
      {title && <h1 className="text-xl font-semibold text-ink">{title}</h1>}
    </div>
  )
}
