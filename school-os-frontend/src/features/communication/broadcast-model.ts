/**
 * Announcements (the backend calls them broadcasts): the rules that do not depend on the screen.
 * Sending is queued: the server saves, a background worker delivers and retries (up to 5 times).
 * DRAFT -> PENDING -> PROCESSING -> COMPLETED, or back to PENDING for a retry, ending in PARTIALLY_FAILED / FAILED.
 * A future send time makes it SCHEDULED until the worker picks it up.
 */
export type Channel = 'IN_APP' | 'EMAIL' | 'SMS' | 'WHATSAPP' | 'ALL'
export const CHANNELS: { value: Channel; label: string; hint: string }[] = [
  { value: 'EMAIL', label: 'Email', hint: 'Needs an email address on the person\'s account.' },
  { value: 'SMS', label: 'SMS', hint: 'Needs a phone number on the person\'s account.' },
  { value: 'WHATSAPP', label: 'WhatsApp', hint: 'Needs a phone number on the person\'s account.' },
  { value: 'IN_APP', label: 'In the app', hint: 'Shows in the person\'s alerts.' },
  { value: 'ALL', label: 'Every channel', hint: 'Email, phone and in-app, for everyone who has them.' },
]
export const channelLabel = (c?: string) => CHANNELS.find((x) => x.value === c)?.label ?? c ?? ''

export const MAX_ATTEMPTS = 5
export const MAX_ATTACHMENTS = 5
export const MAX_ATTACHMENT_BYTES = 10 * 1024 * 1024
/** Must stay in sync with AnnouncementAttachmentValidator on the backend. */
export const ALLOWED_ATTACHMENT_EXTENSIONS = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'csv', 'txt', 'png', 'jpg', 'jpeg', 'webp', 'gif'] as const
export const ATTACHMENT_ACCEPT = ALLOWED_ATTACHMENT_EXTENSIONS.map((e) => `.${e}`).join(',')

export function attachmentTypeError(file: File): string | null {
  const extension = file.name.includes('.') ? file.name.split('.').pop()!.toLowerCase() : ''
  return ALLOWED_ATTACHMENT_EXTENSIONS.includes(extension as typeof ALLOWED_ATTACHMENT_EXTENSIONS[number])
    ? null
    : `Unsupported file type: ${file.name}`
}

export type Tone = 'neutral' | 'ok' | 'warn' | 'danger' | 'brand'
export const STATUS: Record<string, { label: string; tone: Tone }> = {
  DRAFT: { label: 'Draft', tone: 'neutral' },
  SCHEDULED: { label: 'Scheduled', tone: 'brand' },
  PENDING: { label: 'Queued', tone: 'brand' },
  PROCESSING: { label: 'Sending', tone: 'brand' },
  COMPLETED: { label: 'Delivered', tone: 'ok' },
  PARTIALLY_FAILED: { label: 'Partly failed', tone: 'warn' },
  FAILED: { label: 'Failed', tone: 'danger' },
}
export const statusMeta = (s?: string) => STATUS[s ?? ''] ?? { label: s ?? 'Unknown', tone: 'neutral' as Tone } // a future status never breaks the screen

/** Still moving: the detail screen follows these every few seconds and stops on anything else. */
export const isLive = (s?: string) => s === 'PENDING' || s === 'PROCESSING'

/** Which buttons a status allows. Nothing else is ever offered. */
export function allowedActions(status?: string) {
  return {
    edit: status === 'DRAFT',
    send: status === 'DRAFT',
    remove: status === 'DRAFT',
    retry: status === 'FAILED' || status === 'PARTIALLY_FAILED',
  }
}

export const FILTERS: { value: string; label: string; statuses: (string | undefined)[] }[] = [
  { value: 'ALL', label: 'All', statuses: [undefined] },
  { value: 'DRAFT', label: 'Drafts', statuses: ['DRAFT'] },
  { value: 'SCHEDULED', label: 'Scheduled', statuses: ['SCHEDULED'] },
  { value: 'QUEUED', label: 'Queued', statuses: ['PENDING', 'PROCESSING'] },
  { value: 'COMPLETED', label: 'Delivered', statuses: ['COMPLETED'] },
  { value: 'FAILED', label: 'Failed', statuses: ['FAILED', 'PARTIALLY_FAILED'] },
]

/* ----------------------------------------------------------------------- audience */
const PHONE_CHANNELS: Channel[] = ['SMS', 'WHATSAPP']

/** The kinds of address the chosen channel can use: the token suffix the server matches against. */
export function suffixesFor(channel: Channel): ('EMAIL' | 'PHONE' | 'IN_APP')[] {
  if (channel === 'EMAIL') return ['EMAIL']
  if (PHONE_CHANNELS.includes(channel)) return ['PHONE']
  if (channel === 'IN_APP') return ['IN_APP']
  return ['EMAIL', 'PHONE', 'IN_APP']
}

export interface Audience { everyone: boolean; roles: string[]; people: string[]; manual: string[] }

/** "a@b.com, 0803 000 0000" or one per line -> clean unique tokens. */
export function manualTokens(text: string): string[] {
  return [...new Set(text.split(/[\n,;]+/).map((t) => t.trim()).filter(Boolean))]
}

/**
 * ROLE:PARENT:EMAIL, ROLE:ALL_PHONE, USER_ID_EMAIL:<id>, a raw email or a raw phone.
 * The suffix has to fit the channel or the server ignores the token, so it is built from the channel, never typed.
 */
export function buildRecipients(channel: Channel, a: Audience): string[] {
  const out: string[] = []
  for (const suf of suffixesFor(channel)) {
    if (a.everyone) out.push(`ROLE:ALL_${suf}`)
    else for (const r of a.roles) out.push(`ROLE:${r.toUpperCase()}:${suf}`)
    if (suf === 'EMAIL') for (const id of a.people) out.push(`USER_ID_EMAIL:${id}`)
    if (suf === 'PHONE') for (const id of a.people) out.push(`USER_ID_PHONE:${id}`)
  }
  return [...out, ...a.manual]
}

/** The reverse, to refill the form from a saved draft whatever channel it was saved with. */
export function parseRecipients(tokens: string[] = []): Audience {
  const roles = new Set<string>(), people = new Set<string>(), manual: string[] = []
  let everyone = false
  for (const raw of tokens) {
    const t = raw.trim(), u = t.toUpperCase()
    if (u.startsWith('ROLE:ALL_')) everyone = true
    else if (u.startsWith('ROLE:')) { const role = u.split(':')[1]; if (role) roles.add(role) }
    else if (u.startsWith('USER_ID_EMAIL:') || u.startsWith('USER_ID_PHONE:')) people.add(t.slice(t.indexOf(':') + 1).trim())
    else if (t) manual.push(t)
  }
  return { everyone, roles: [...roles], people: [...people], manual: [...new Set(manual)] }
}

/* ----------------------------------------------------------------------- form */
export interface ComposeForm {
  channel: Channel; title: string; message: string
  template: string; customHtml: string; templateVars: Record<string, unknown>
  everyone: boolean; roles: string[]; people: { id: string; label: string }[]; manual: string
  scheduleOn: boolean; scheduledFor: string // <input type="datetime-local"> value
  customVars: { key: string; value: string }[]
}
export const CUSTOM_TEMPLATE = 'custom-notification'
export const emptyForm = (): ComposeForm => ({
  channel: 'EMAIL', title: '', message: '', template: CUSTOM_TEMPLATE, customHtml: '', templateVars: {},
  everyone: false, roles: [], people: [], manual: '', scheduleOn: false, scheduledFor: '', customVars: [],
})

export const usesEmail = (c: Channel) => c === 'EMAIL' || c === 'ALL'

export function recipientsOf(f: ComposeForm): string[] {
  return buildRecipients(f.channel, { everyone: f.everyone, roles: f.roles, people: f.people.map((p) => p.id), manual: manualTokens(f.manual) })
}

export function validateCompose(f: ComposeForm, now = new Date()): string[] {
  const errors: string[] = []
  if (!f.title.trim()) errors.push('Add a title.')
  if (!f.message.trim()) errors.push('Write the message.')
  if (recipientsOf(f).length === 0) errors.push('Choose who it is for: a group, people, or an address.')
  if (f.scheduleOn) {
    const at = f.scheduledFor ? new Date(f.scheduledFor) : null
    if (!at || Number.isNaN(at.getTime())) errors.push('Pick the date and time to send.')
    else if (at.getTime() <= now.getTime()) errors.push('The send time must be in the future.')
  }
  const keys = f.customVars.map((v) => v.key.trim()).filter(Boolean)
  if (new Set(keys).size !== keys.length) errors.push('Each custom value needs its own name.')
  if (f.customVars.some((v) => v.key.trim() && !/^[A-Za-z_][A-Za-z0-9_]*$/.test(v.key.trim()))) errors.push('Custom value names use letters, numbers and underscores only.')
  return errors
}

/** Words for the confirm box, since the server does not tell us how many people it will reach until it has resolved the audience. */
export function describeAudience(f: ComposeForm, roleLabel: (r: string) => string): string {
  const parts: string[] = []
  if (f.everyone) parts.push('everyone in the school')
  else if (f.roles.length) parts.push(f.roles.map(roleLabel).join(', '))
  if (f.people.length) parts.push(`${f.people.length} chosen ${f.people.length === 1 ? 'person' : 'people'}`)
  const manual = manualTokens(f.manual).length
  if (manual) parts.push(`${manual} other ${manual === 1 ? 'address' : 'addresses'}`)
  return parts.join(' and ') || 'nobody yet'
}

/** The request body. customVariables and templateVariables are left out when empty so they never overwrite with noise. */
export function toRequestBody(f: ComposeForm, action: 'SAVE_DRAFT' | 'SEND_NOW') {
  const customVariables = Object.fromEntries(f.customVars.filter((v) => v.key.trim()).map((v) => [v.key.trim(), v.value]))
  const templateVariables: Record<string, unknown> = { ...f.templateVars }
  if (usesEmail(f.channel) && f.template === CUSTOM_TEMPLATE) { if (f.customHtml.trim()) templateVariables.customHtmlContent = f.customHtml; else delete templateVariables.customHtmlContent }
  return {
    action, channel: f.channel, title: f.title.trim(), plainTextMessage: f.message,
    recipients: recipientsOf(f),
    ...(usesEmail(f.channel) ? { emailTemplateName: f.template } : {}),
    ...(Object.keys(templateVariables).length ? { templateVariables } : {}),
    ...(Object.keys(customVariables).length ? { customVariables } : {}),
    ...(f.scheduleOn && f.scheduledFor ? { scheduledFor: new Date(f.scheduledFor).toISOString() } : {}),
  }
}

/** ISO instant -> the value a datetime-local input wants, in the person's own time zone. */
export function toLocalInput(iso?: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return ''
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`
}

export function formatBytes(n?: number) {
  if (!n) return '0 KB'
  return n < 1024 * 1024 ? `${Math.max(1, Math.round(n / 1024))} KB` : `${(n / 1024 / 1024).toFixed(1)} MB`
}
