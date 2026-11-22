import { describe, expect, it } from 'vitest'
import { allowedActions, attachmentTypeError, ATTACHMENT_ACCEPT, buildRecipients, describeAudience, emptyForm, FILTERS, formatBytes, isLive, manualTokens, parseRecipients, statusMeta, suffixesFor, toLocalInput, toRequestBody, validateCompose, type ComposeForm } from './broadcast-model'

const form = (over: Partial<ComposeForm> = {}): ComposeForm => ({ ...emptyForm(), title: 'Resumption', message: 'Dear {{school_name}} parents', roles: ['PARENT'], ...over })

describe('status', () => {
  it('gives every known status a label and survives an unknown one', () => {
    for (const s of ['DRAFT', 'SCHEDULED', 'PENDING', 'PROCESSING', 'COMPLETED', 'PARTIALLY_FAILED', 'FAILED']) expect(statusMeta(s).label).not.toBe(s)
    expect(statusMeta('SOMETHING_NEW')).toEqual({ label: 'SOMETHING_NEW', tone: 'neutral' })
    expect(statusMeta(undefined).label).toBe('Unknown')
  })
  it('follows only queued and sending items', () => {
    expect(['PENDING', 'PROCESSING'].every(isLive)).toBe(true)
    for (const s of ['DRAFT', 'SCHEDULED', 'COMPLETED', 'FAILED', 'PARTIALLY_FAILED', undefined]) expect(isLive(s)).toBe(false)
  })
  it('offers actions by status and nothing else', () => {
    expect(allowedActions('DRAFT')).toEqual({ edit: true, send: true, remove: true, retry: false })
    expect(allowedActions('FAILED')).toEqual({ edit: false, send: false, remove: false, retry: true })
    expect(allowedActions('PARTIALLY_FAILED').retry).toBe(true)
    for (const s of ['SCHEDULED', 'PENDING', 'PROCESSING', 'COMPLETED']) expect(Object.values(allowedActions(s)).some(Boolean)).toBe(false)
  })
  it('groups queued and failed into the filters people expect', () => {
    expect(FILTERS.find((f) => f.value === 'QUEUED')!.statuses).toEqual(['PENDING', 'PROCESSING'])
    expect(FILTERS.find((f) => f.value === 'FAILED')!.statuses).toEqual(['FAILED', 'PARTIALLY_FAILED'])
  })
})

describe('recipients', () => {
  it('fits the token suffix to the channel', () => {
    expect(suffixesFor('EMAIL')).toEqual(['EMAIL']); expect(suffixesFor('SMS')).toEqual(['PHONE']); expect(suffixesFor('WHATSAPP')).toEqual(['PHONE'])
    expect(suffixesFor('IN_APP')).toEqual(['IN_APP']); expect(suffixesFor('ALL')).toEqual(['EMAIL', 'PHONE', 'IN_APP'])
  })
  it('builds role, everyone, people and raw tokens', () => {
    expect(buildRecipients('EMAIL', { everyone: false, roles: ['parent', 'TEACHER'], people: ['u1'], manual: ['a@b.com'] })).toEqual(['ROLE:PARENT:EMAIL', 'ROLE:TEACHER:EMAIL', 'USER_ID_EMAIL:u1', 'a@b.com'])
    expect(buildRecipients('SMS', { everyone: true, roles: ['PARENT'], people: ['u1'], manual: [] })).toEqual(['ROLE:ALL_PHONE', 'USER_ID_PHONE:u1'])
    expect(buildRecipients('IN_APP', { everyone: false, roles: ['PARENT'], people: ['u1'], manual: [] })).toEqual(['ROLE:PARENT:IN_APP']) // no in-app by user id on the server
    expect(buildRecipients('ALL', { everyone: false, roles: ['PARENT'], people: [], manual: [] })).toEqual(['ROLE:PARENT:EMAIL', 'ROLE:PARENT:PHONE', 'ROLE:PARENT:IN_APP'])
  })
  it('reads a saved draft back, whichever channel it was saved with', () => {
    expect(parseRecipients(['ROLE:PARENT:EMAIL', 'ROLE:PARENT:PHONE', 'ROLE:TEACHER:EMAIL', 'USER_ID_EMAIL:u1', 'USER_ID_PHONE:u1', 'a@b.com', '08030000000']))
      .toEqual({ everyone: false, roles: ['PARENT', 'TEACHER'], people: ['u1'], manual: ['a@b.com', '08030000000'] })
    expect(parseRecipients(['ROLE:ALL_EMAIL']).everyone).toBe(true)
    expect(parseRecipients(undefined)).toEqual({ everyone: false, roles: [], people: [], manual: [] })
  })
  it('splits typed addresses on commas, lines and semicolons without duplicates', () => {
    expect(manualTokens('a@b.com, c@d.com;\n a@b.com  \n\n0803 000 0000')).toEqual(['a@b.com', 'c@d.com', '0803 000 0000'])
  })
})

describe('validation', () => {
  const now = new Date('2026-10-30T10:00:00')
  it('needs a title, a message and someone to send to', () => {
    expect(validateCompose(form(), now)).toEqual([])
    expect(validateCompose(form({ title: ' ', message: '', roles: [] }), now)).toHaveLength(3)
  })
  it('lets a typed address count as an audience', () => { expect(validateCompose(form({ roles: [], manual: 'a@b.com' }), now)).toEqual([]) })
  it('needs a future time when scheduling', () => {
    expect(validateCompose(form({ scheduleOn: true, scheduledFor: '' }), now)).toEqual(['Pick the date and time to send.'])
    expect(validateCompose(form({ scheduleOn: true, scheduledFor: '2026-10-30T09:00' }), now)).toEqual(['The send time must be in the future.'])
    expect(validateCompose(form({ scheduleOn: true, scheduledFor: '2026-10-31T09:00' }), now)).toEqual([])
  })
  it('rejects duplicate or badly named custom values', () => {
    expect(validateCompose(form({ customVars: [{ key: 'term', value: 'a' }, { key: 'term', value: 'b' }] }), now)).toContain('Each custom value needs its own name.')
    expect(validateCompose(form({ customVars: [{ key: 'my term', value: 'a' }] }), now)).toContain('Custom value names use letters, numbers and underscores only.')
  })
})

describe('request body', () => {
  it('sends the action and keeps placeholders untouched', () => {
    const b = toRequestBody(form(), 'SAVE_DRAFT')
    expect(b).toMatchObject({ action: 'SAVE_DRAFT', channel: 'EMAIL', title: 'Resumption', plainTextMessage: 'Dear {{school_name}} parents', recipients: ['ROLE:PARENT:EMAIL'], emailTemplateName: 'custom-notification' })
    expect(b).not.toHaveProperty('customVariables'); expect(b).not.toHaveProperty('scheduledFor'); expect(b).not.toHaveProperty('templateVariables')
  })
  it('puts the HTML body only where the email template reads it', () => {
    expect(toRequestBody(form({ customHtml: '<p>Hi</p>' }), 'SEND_NOW').templateVariables).toEqual({ customHtmlContent: '<p>Hi</p>' })
    expect(toRequestBody(form({ channel: 'SMS', customHtml: '<p>Hi</p>' }), 'SEND_NOW')).not.toHaveProperty('emailTemplateName')
    expect(toRequestBody(form({ channel: 'SMS', customHtml: '<p>Hi</p>' }), 'SEND_NOW')).not.toHaveProperty('templateVariables')
  })
  it('keeps template variables it does not edit, and drops an emptied HTML body', () => {
    expect(toRequestBody(form({ templateVars: { venue: 'Hall' }, customHtml: '' }), 'SEND_NOW').templateVariables).toEqual({ venue: 'Hall' })
  })
  it('carries custom values and an ISO send time', () => {
    const b = toRequestBody(form({ customVars: [{ key: 'term', value: 'Second Term' }, { key: ' ', value: 'x' }], scheduleOn: true, scheduledFor: '2026-10-31T09:00' }), 'SEND_NOW')
    expect(b.customVariables).toEqual({ term: 'Second Term' })
    expect(b.scheduledFor).toBe(new Date('2026-10-31T09:00').toISOString())
  })
})

describe('attachments', () => {
  it('accepts only document, text and image types the backend can validate', () => {
    expect(attachmentTypeError(new File(['x'], 'notice.PDF'))).toBeNull()
    expect(attachmentTypeError(new File(['x'], 'scores.xlsx'))).toBeNull()
    expect(attachmentTypeError(new File(['x'], 'photo.webp'))).toBeNull()
    expect(attachmentTypeError(new File(['x'], 'malware.exe'))).toContain('Unsupported file type')
    expect(attachmentTypeError(new File(['x'], 'page.html'))).toContain('Unsupported file type')
    expect(attachmentTypeError(new File(['x'], 'script.svg'))).toContain('Unsupported file type')
    expect(ATTACHMENT_ACCEPT).toContain('.pdf')
    expect(ATTACHMENT_ACCEPT).not.toContain('.svg')
  })
})

describe('helpers', () => {
  it('round-trips a send time through the local input', () => {
    const iso = new Date('2026-10-31T09:30').toISOString()
    expect(toLocalInput(iso)).toBe('2026-10-31T09:30'); expect(toLocalInput(null)).toBe(''); expect(toLocalInput('nope')).toBe('')
  })
  it('describes the audience in words', () => {
    expect(describeAudience(form({ roles: ['PARENT', 'TEACHER'], people: [{ id: 'u1', label: 'A' }], manual: 'a@b.com\nc@d.com' }), (r) => r.toLowerCase())).toBe('parent, teacher and 1 chosen person and 2 other addresses')
    expect(describeAudience(form({ roles: [], everyone: true }), (r) => r)).toBe('everyone in the school')
    expect(describeAudience(form({ roles: [] }), (r) => r)).toBe('nobody yet')
  })
  it('formats sizes', () => { expect(formatBytes(2048)).toBe('2 KB'); expect(formatBytes(5 * 1024 * 1024)).toBe('5.0 MB'); expect(formatBytes(0)).toBe('0 KB') })
})
