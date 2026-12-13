// Pure logic behind custom fields and forms. No React in here, so every rule can be tested on its own.
// The server is the single source of truth for validation: these helpers only decide what to SHOW and what to SEND.
import type { FieldCreateRequest, FieldResponse, FieldUpdateRequest, FormResponse } from '@/lib/api/generated/model'
import { normalizeError } from '@/lib/api/errors'

export type FieldType = NonNullable<FieldResponse['type']>
export type Values = Record<string, unknown>
export type FieldErrors = Record<string, string>

export const FIELD_TYPES: { value: FieldType; label: string; hint: string }[] = [
  { value: 'TEXT', label: 'Short text', hint: 'One line of text' },
  { value: 'TEXTAREA', label: 'Long text', hint: 'Several lines of text' },
  { value: 'NUMBER', label: 'Number', hint: 'Whole or decimal numbers' },
  { value: 'DATE', label: 'Date', hint: 'A calendar date' },
  { value: 'BOOLEAN', label: 'Yes / No', hint: 'A single yes or no answer' },
  { value: 'SELECT', label: 'Choose one', hint: 'Pick one option from a list' },
  { value: 'MULTI_SELECT', label: 'Choose several', hint: 'Pick any number of options from a list' },
  { value: 'EMAIL', label: 'Email address', hint: 'A valid email address' },
  { value: 'PHONE', label: 'Phone number', hint: 'A phone number' },
  { value: 'URL', label: 'Web link', hint: 'An http or https address' },
]
export const typeLabel = (t?: string) => FIELD_TYPES.find((x) => x.value === t)?.label ?? t ?? ''

/** Which optional settings make sense for a type. The server rejects the others with a 400. */
export function settingsFor(type?: string) {
  return {
    length: type === 'TEXT' || type === 'TEXTAREA',
    pattern: type === 'TEXT' || type === 'TEXTAREA',
    range: type === 'NUMBER',
    options: type === 'SELECT' || type === 'MULTI_SELECT',
  }
}

// ---------------------------------------------------------------- which fields to show

/** Active fields only, in the order the school chose. */
export function activeFields(fields?: FieldResponse[] | null): FieldResponse[] {
  return (fields ?? [])
    .filter((f) => f.active === true && !!f.fieldKey)
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || (a.label ?? '').localeCompare(b.label ?? ''))
}

/** Every field, active or not, in the order the school chose. Used by the builder, reordering and the submissions table. */
export function sortedFields(fields?: FieldResponse[] | null): FieldResponse[] {
  return [...(fields ?? [])].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || (a.label ?? '').localeCompare(b.label ?? ''))
}

/**
 * The fields to render on a registration or onboarding screen.
 * A sensitive field the person may not see is skipped when editing (we never saw its value, so we must not send one),
 * but is still offered when creating, because the server requires it there.
 */
export function visibleFields(fields: FieldResponse[] | null | undefined, opts: { canSeeSensitive: boolean; editing: boolean }): FieldResponse[] {
  return activeFields(fields).filter((f) => !(f.sensitive && !opts.canSeeSensitive && opts.editing))
}

// ---------------------------------------------------------------- values

export const isEmptyValue = (v: unknown): boolean =>
  v === undefined || v === null || (typeof v === 'string' && v.trim() === '') || (Array.isArray(v) && v.length === 0)

/** Turns whatever the input holds into the JSON value the server expects, or undefined when the field is empty. */
export function toJsonValue(field: FieldResponse, raw: unknown): unknown {
  if (isEmptyValue(raw)) return undefined
  switch (field.type) {
    case 'NUMBER': {
      if (typeof raw === 'number') return Number.isFinite(raw) ? raw : undefined
      const n = Number(String(raw).trim())
      return Number.isFinite(n) ? n : undefined
    }
    case 'BOOLEAN': return typeof raw === 'boolean' ? raw : raw === 'true' ? true : raw === 'false' ? false : undefined
    case 'MULTI_SELECT': return Array.isArray(raw) ? raw.map(String) : [String(raw)]
    case 'TEXTAREA': return String(raw).trim()
    default: return String(raw).trim()
  }
}

const same = (a: unknown, b: unknown): boolean => {
  if (Array.isArray(a) && Array.isArray(b)) return a.length === b.length && [...a].sort().every((x, i) => x === [...b].sort()[i])
  return a === b
}

/** What a stored value looks like inside an input, so it can be edited. */
export function toInputValue(field: FieldResponse, stored: unknown): unknown {
  if (stored === undefined || stored === null) return undefined
  if (field.type === 'MULTI_SELECT') return Array.isArray(stored) ? stored.map(String) : [String(stored)]
  if (field.type === 'NUMBER') return String(stored)
  if (field.type === 'BOOLEAN') return typeof stored === 'boolean' ? stored : undefined
  return String(stored)
}

/** Starting values for the inputs, taken from the saved record (or nothing, when creating). */
export function initialValues(fields: FieldResponse[], saved?: Values | null): Values {
  const out: Values = {}
  for (const f of fields) {
    const v = toInputValue(f, saved?.[f.fieldKey!])
    if (v !== undefined) out[f.fieldKey!] = v
  }
  return out
}

/** Create: only active keys, empty values left out. */
export function buildCreatePayload(fields: FieldResponse[], values: Values): Values | undefined {
  const out: Values = {}
  for (const f of activeFields(fields)) {
    const v = toJsonValue(f, values[f.fieldKey!])
    if (v !== undefined) out[f.fieldKey!] = v
  }
  return Object.keys(out).length ? out : undefined
}

/**
 * Edit: only what changed. Clearing a value that was saved sends null; a value that was never saved and is still empty is left out.
 * `saved` is the record's customFields as loaded.
 */
export function buildUpdatePayload(fields: FieldResponse[], values: Values, saved?: Values | null): Values | undefined {
  const out: Values = {}
  for (const f of activeFields(fields)) {
    const key = f.fieldKey!
    const was = toJsonValue(f, toInputValue(f, saved?.[key]))
    const now = toJsonValue(f, values[key])
    if (same(was, now)) continue
    out[key] = now === undefined ? null : now
  }
  return Object.keys(out).length ? out : undefined
}

/** Checks done before sending, so the person gets an instant answer. The server still has the final say. */
export function localErrors(fields: FieldResponse[], values: Values, mode: 'create' | 'edit', saved?: Values | null): FieldErrors {
  const errs: FieldErrors = {}
  for (const f of activeFields(fields)) {
    const key = f.fieldKey!
    const raw = values[key]
    if (f.type === 'NUMBER' && !isEmptyValue(raw) && toJsonValue(f, raw) === undefined) { errs[key] = 'Enter a number.'; continue }
    if (!f.required) continue
    const now = toJsonValue(f, raw)
    if (now !== undefined) continue
    // When editing, a required field that never had a value is the server's business: it only complains when we send something.
    if (mode === 'create' || toJsonValue(f, toInputValue(f, saved?.[key])) !== undefined) errs[key] = 'This field is required.'
  }
  return errs
}

/** Shows an answer for people to read. Missing keys show a dash. */
export function formatAnswer(field: Pick<FieldResponse, 'type'>, value: unknown): string {
  if (value === undefined || value === null || value === '' || (Array.isArray(value) && value.length === 0)) return '-'
  if (Array.isArray(value)) return value.map(String).join(', ')
  if (typeof value === 'boolean') return value ? 'Yes' : 'No'
  return String(value)
}

// ---------------------------------------------------------------- server errors

export interface MappedErrors {
  /** Messages that belong under a specific input, by field key. */
  byKey: FieldErrors
  /** Everything else the server said, by property path. */
  rest: FieldErrors
  /** The definition we used is out of date (a field was deactivated). Reload it. */
  stale: boolean
  /** Messages about the whole custom-fields payload (too many values, too large). */
  whole?: string
}

/** Sorts a 400's `errors` map into per-input messages (`customFields.<key>` or `answers.<key>`) and the rest. */
export function mapServerErrors(error: unknown, prefix: 'customFields' | 'answers'): MappedErrors {
  const err = normalizeError(error)
  const byKey: FieldErrors = {}
  const rest: FieldErrors = {}
  let stale = false
  let whole: string | undefined
  for (const [path, message] of Object.entries(err.fieldErrors)) {
    if (path === prefix) { whole = message; continue }
    if (path.startsWith(`${prefix}.`)) {
      const key = path.slice(prefix.length + 1)
      if (/^unknown field/i.test(message)) stale = true
      else byKey[key] = message
    } else rest[path] = message
  }
  if (/^unknown field/i.test(err.message)) stale = true
  return { byKey, rest, stale, whole }
}

export const STALE_MESSAGE = 'This form was changed while you were filling it in. We reloaded it and kept what you typed. Please check it and try again.'
export const isDuplicateRequest = (e: unknown) => /duplicate request/i.test(normalizeError(e).message)

// ---------------------------------------------------------------- builder

/** `Blood group` becomes `blood_group`: lowercase, letters and digits, starting with a letter. */
export function suggestKey(label: string): string {
  let k = label.normalize('NFKD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '')
  if (!k) return ''
  if (!/^[a-z]/.test(k)) k = `field_${k}`
  return k.slice(0, 64).replace(/_+$/, '')
}
export const KEY_PATTERN = /^[a-z][a-z0-9_]{0,63}$/

/** What the field editor holds. Numbers are kept as text so half-typed values do not jump around. */
export interface FieldDraft {
  fieldKey: string
  label: string
  helpText: string
  type: FieldType
  required: boolean
  sensitive: boolean
  minLength: string
  maxLength: string
  minValue: string
  maxValue: string
  pattern: string
  options: string[]
}

export const emptyDraft = (): FieldDraft => ({ fieldKey: '', label: '', helpText: '', type: 'TEXT', required: false, sensitive: false, minLength: '', maxLength: '', minValue: '', maxValue: '', pattern: '', options: [] })

export function draftFromField(f: FieldResponse): FieldDraft {
  const n = (v?: number) => (v === undefined || v === null ? '' : String(v))
  return {
    fieldKey: f.fieldKey ?? '', label: f.label ?? '', helpText: f.helpText ?? '', type: (f.type ?? 'TEXT') as FieldType,
    required: f.required === true, sensitive: f.sensitive === true,
    minLength: n(f.minLength), maxLength: n(f.maxLength), minValue: n(f.minValue), maxValue: n(f.maxValue),
    pattern: f.pattern ?? '', options: [...(f.options ?? [])],
  }
}

const num = (s: string): number | undefined => {
  const t = s.trim()
  if (!t) return undefined
  const n = Number(t)
  return Number.isFinite(n) ? n : undefined
}

/** Only the settings that apply to the type are included. */
function settingsPayload(d: FieldDraft) {
  const s = settingsFor(d.type)
  return {
    ...(s.length ? { minLength: num(d.minLength), maxLength: num(d.maxLength) } : {}),
    ...(s.range ? { minValue: num(d.minValue), maxValue: num(d.maxValue) } : {}),
    ...(s.pattern && d.pattern.trim() ? { pattern: d.pattern.trim() } : {}),
    ...(s.options ? { options: d.options.map((o) => o.trim()).filter(Boolean) } : {}),
  }
}

export const toFieldCreate = (d: FieldDraft, sortOrder?: number): FieldCreateRequest => ({
  fieldKey: d.fieldKey.trim(), label: d.label.trim(), helpText: d.helpText.trim() || undefined, type: d.type,
  required: d.required, sensitive: d.sensitive, ...(sortOrder === undefined ? {} : { sortOrder }), ...settingsPayload(d),
})

/** PUT replaces the editable settings, so anything not sent is cleared. */
export const toFieldUpdate = (d: FieldDraft): FieldUpdateRequest => ({
  label: d.label.trim(), helpText: d.helpText.trim() || undefined, required: d.required, sensitive: d.sensitive, ...settingsPayload(d),
})

/** Quick checks for the field editor. Everything else is left to the server's messages. */
export function draftErrors(d: FieldDraft, creating: boolean): FieldErrors {
  const e: FieldErrors = {}
  if (!d.label.trim()) e.label = 'Enter a label.'
  if (creating) {
    if (!d.fieldKey.trim()) e.fieldKey = 'Enter a key.'
    else if (!KEY_PATTERN.test(d.fieldKey.trim())) e.fieldKey = 'Start with a lowercase letter, then use lowercase letters, digits or underscores (up to 64).'
  }
  const s = settingsFor(d.type)
  if (s.options) {
    const opts = d.options.map((o) => o.trim()).filter(Boolean)
    if (opts.length === 0) e.options = 'Add at least one option.'
    else if (new Set(opts).size !== opts.length) e.options = 'Each option must be different.'
  }
  for (const k of ['minLength', 'maxLength', 'minValue', 'maxValue'] as const) {
    if (d[k].trim() && num(d[k]) === undefined) e[k] = 'Enter a number.'
  }
  return e
}

/** Moves one id up or down by one place. Returns the same array when it cannot move. */
export function moveItem<T>(list: T[], index: number, delta: -1 | 1): T[] {
  const to = index + delta
  if (to < 0 || to >= list.length || index < 0 || index >= list.length) return list
  const next = [...list]
  ;[next[index], next[to]] = [next[to]!, next[index]!]
  return next
}

/** What the person may do with a form right now. Built-in forms keep their fields editable but cannot change state. */
export function formActions(form: Pick<FormResponse, 'purpose' | 'status' | 'fields'> | undefined) {
  const builtIn = !!form && form.purpose !== 'STANDALONE'
  const archived = form?.status === 'ARCHIVED'
  const hasActive = activeFields(form?.fields).length > 0
  return {
    builtIn, archived,
    canEditFields: !!form && !archived,
    canEditDetails: !!form && !builtIn && !archived,
    canPublish: !!form && !builtIn && (form.status === 'DRAFT' || form.status === 'CLOSED'),
    publishBlocked: !hasActive,
    publishLabel: form?.status === 'CLOSED' ? 'Reopen' : 'Publish',
    canClose: !!form && !builtIn && form.status === 'PUBLISHED',
    canArchive: !!form && !builtIn && !archived,
  }
}

export const STATUS_LABEL: Record<string, string> = { DRAFT: 'Draft', PUBLISHED: 'Published', CLOSED: 'Closed', ARCHIVED: 'Archived' }
export const STATUS_TONE: Record<string, 'ok' | 'warn' | 'neutral'> = { DRAFT: 'neutral', PUBLISHED: 'ok', CLOSED: 'warn', ARCHIVED: 'neutral' }

export type FormAccessMode = 'PUBLIC' | 'PRIVATE'
export type FormAudienceMode = 'ALL' | 'SELECTED'

export const ACCESS_LABEL: Record<FormAccessMode, string> = { PUBLIC: 'Public', PRIVATE: 'Private' }
export const ACCESS_TONE: Record<FormAccessMode, 'ok' | 'neutral'> = { PUBLIC: 'ok', PRIVATE: 'neutral' }

/** Turns a stored role name (e.g. SCHOOL_ADMINISTRATOR) into readable UI text without changing custom casing needlessly. */
export function formatFormRoleName(name?: string | null): string {
  if (!name) return ''
  if (name === name.toUpperCase() && name.includes('_')) {
    return name
      .split('_')
      .filter(Boolean)
      .map((part) => part.charAt(0) + part.slice(1).toLowerCase())
      .join(' ')
  }
  if (name === name.toUpperCase()) {
    return name.charAt(0) + name.slice(1).toLowerCase()
  }
  return name
}

export function audienceLabel(
  form: Pick<FormResponse, 'accessMode' | 'audienceMode' | 'targetRoles'> | undefined,
): string {
  if (!form) return 'Everyone'
  if (form.audienceMode !== 'SELECTED') return 'Everyone'
  if (form.accessMode === 'PUBLIC') return 'Selected Roles'
  const names = (form.targetRoles ?? []).map((r) => formatFormRoleName(r.name)).filter(Boolean)
  return names.length > 0 ? names.join(', ') : 'Selected Roles'
}

export function accessAudienceSummary(
  form: Pick<FormResponse, 'accessMode' | 'audienceMode' | 'targetRoles'> | undefined,
): string {
  const access = form?.accessMode === 'PUBLIC' ? 'Public' : 'Private'
  return `${access} · ${audienceLabel(form)}`
}

export function formSharePath(
  slug: string,
  formId: string,
  accessMode?: FormAccessMode,
  branchId?: string | null,
): string {
  if (accessMode === 'PUBLIC') {
    const qs = new URLSearchParams()
    if (branchId) qs.set('branchId', branchId)
    return `/${slug}/public/forms/${formId}${qs.toString() ? `?${qs}` : ''}`
  }
  return `/${slug}/forms/${formId}/fill`
}

// ---------------------------------------------------------------- dates

const p2 = (n: number) => String(n).padStart(2, '0')
/** An ISO instant as the value of a `datetime-local` input, in the viewer's time zone. */
export function isoToLocalInput(iso?: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return ''
  return `${d.getFullYear()}-${p2(d.getMonth() + 1)}-${p2(d.getDate())}T${p2(d.getHours())}:${p2(d.getMinutes())}`
}
/** The other way round: a `datetime-local` value as an ISO instant. Empty stays empty. */
export function localInputToIso(local: string): string | undefined {
  if (!local) return undefined
  const d = new Date(local)
  return Number.isNaN(d.getTime()) ? undefined : d.toISOString()
}
