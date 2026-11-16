import { describe, expect, it } from 'vitest'
import { attachmentsOf, canReopenTicket, canReplyTo, dayBoundary, describeHistory, formatBytes, newMessageId, statusInfo, visibleMessages } from './support-model'

describe('support ticket rules', () => {
  it('only resolved and closed tickets can be reopened, and only open ones take replies', () => {
    for (const s of ['OPEN', 'IN_PROGRESS', 'WAITING_FOR_CUSTOMER', 'WAITING_FOR_SUPPORT']) { expect(canReplyTo(s)).toBe(true); expect(canReopenTicket(s)).toBe(false) }
    for (const s of ['RESOLVED', 'CLOSED']) { expect(canReplyTo(s)).toBe(false); expect(canReopenTicket(s)).toBe(true) }
  })
  it('names statuses in plain words and survives an unknown one', () => {
    expect(statusInfo('WAITING_FOR_CUSTOMER').label).toBe('Waiting for you')
    expect(statusInfo('SOMETHING_NEW').label).toBe('SOMETHING_NEW')
  })
  it('never shows internal notes, and orders the thread oldest first', () => {
    const t = { messages: [{ id: 'b', message: 'second', createdAt: '2026-01-02' }, { id: 'x', message: 'secret', internal: true, createdAt: '2026-01-01' }, { id: 'a', message: 'first', createdAt: '2026-01-01' }] }
    expect(visibleMessages(t).map((m) => m.id)).toEqual(['a', 'b'])
  })
  it('splits ticket files from message files', () => {
    const t = { attachments: [{ id: '1' }, { id: '2', messageId: 'm1' }] }
    expect(attachmentsOf(t, null).map((a) => a.id)).toEqual(['1'])
    expect(attachmentsOf(t, 'm1').map((a) => a.id)).toEqual(['2'])
  })
  it('finds the new message after a reply only when it is certain', () => {
    const before = { messages: [{ id: 'm1' }] }
    expect(newMessageId(before, { messages: [{ id: 'm1' }, { id: 'm2' }] })).toBe('m2')
    expect(newMessageId(before, { messages: [{ id: 'm1' }] })).toBeNull()
    expect(newMessageId(before, { messages: [{ id: 'm1' }, { id: 'm2' }, { id: 'm3' }] })).toBeNull()
    expect(newMessageId(before, { messages: [{ id: 'm1' }, { id: 'm2', internal: true }] })).toBeNull()
  })
  it('describes history without showing raw ids', () => {
    expect(describeHistory({ action: 'STATUS_CHANGED', oldValue: 'OPEN', newValue: 'RESOLVED' })).toBe('Status changed from Open to Resolved')
    expect(describeHistory({ action: 'ASSIGNED', newValue: '3f2c0a9e-0000-0000-0000-000000000000' })).toBe('Assigned to a support team member')
    expect(describeHistory({ action: 'REOPENED' })).toBe('Reopened')
  })
  it('turns a calendar day into the start or end of that day', () => {
    expect(dayBoundary('', 'start')).toBeUndefined()
    expect(dayBoundary('not-a-date', 'end')).toBeUndefined()
    const start = new Date(dayBoundary('2026-11-05', 'start')!), end = new Date(dayBoundary('2026-11-05', 'end')!)
    expect(start.getHours()).toBe(0)
    expect(end.getHours()).toBe(23)
    expect(end.getTime()).toBeGreaterThan(start.getTime())
  })
  it('formats file sizes', () => {
    expect(formatBytes(500)).toBe('500 B')
    expect(formatBytes(2048)).toBe('2 KB')
    expect(formatBytes(1048576)).toBe('1.0 MB')
    expect(formatBytes(undefined)).toBe('')
  })
})
