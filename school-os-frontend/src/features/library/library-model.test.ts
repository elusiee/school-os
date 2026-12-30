import { describe, expect, it } from 'vitest'
import { bookSchema, bookToForm, canIssue, copiesLabel, emptyBook, isOverdue, normalizeLibraryStudentIdentifier, shelfState, todayISO, toBookRequest } from './library-model'

describe('library rules', () => {
  it('writes today as the API writes dates', () => {
    expect(todayISO(new Date(2026, 10, 5))).toBe('2026-11-05')
    expect(todayISO(new Date(2026, 0, 9))).toBe('2026-01-09')
  })
  it('flags a loan overdue only while it is out and past its due date', () => {
    expect(isOverdue({ status: 'ISSUED', dueDate: '2026-11-04' }, '2026-11-05')).toBe(true)
    expect(isOverdue({ status: 'ISSUED', dueDate: '2026-11-05' }, '2026-11-05')).toBe(false)
    expect(isOverdue({ status: 'RETURNED', dueDate: '2020-01-01' }, '2026-11-05')).toBe(false)
    expect(isOverdue({ status: 'ISSUED' }, '2026-11-05')).toBe(false)
  })
  it('lends only unarchived books with a copy in', () => {
    expect(canIssue({ archived: false, availableCopies: 1 })).toBe(true)
    expect(canIssue({ archived: false, availableCopies: 0 })).toBe(false)
    expect(canIssue({ archived: true, availableCopies: 3 })).toBe(false)
    expect(shelfState({ archived: true, availableCopies: 0 })).toBe('archived')
    expect(shelfState({ archived: false, availableCopies: 0 })).toBe('all-out')
    expect(copiesLabel({ availableCopies: 3, totalCopies: 5 })).toBe('3 of 5 in')
  })
  it('checks the book form against the API limits', () => {
    expect(bookSchema.safeParse({ ...emptyBook, title: 'A' }).success).toBe(true)
    expect(bookSchema.safeParse({ ...emptyBook, title: ' ' }).success).toBe(false)
    expect(bookSchema.safeParse({ ...emptyBook, title: 'x'.repeat(256) }).success).toBe(false)
    expect(bookSchema.safeParse({ ...emptyBook, title: 'A', totalCopies: '0' }).success).toBe(false)
    expect(bookSchema.safeParse({ ...emptyBook, title: 'A', totalCopies: '100001' }).success).toBe(false)
    expect(bookSchema.safeParse({ ...emptyBook, title: 'A', totalCopies: '2.5' }).success).toBe(false)
    expect(bookSchema.safeParse({ ...emptyBook, title: 'A', publishedYear: '3000' }).success).toBe(true)
    expect(bookSchema.safeParse({ ...emptyBook, title: 'A', publishedYear: '3001' }).success).toBe(false)
    expect(bookSchema.safeParse({ ...emptyBook, title: 'A', isbn: '1'.repeat(31) }).success).toBe(false)
  })
  it('leaves empty optional boxes out of the request', () => {
    expect(toBookRequest({ ...emptyBook, title: ' Kintu ', totalCopies: '3' })).toEqual({ title: 'Kintu', totalCopies: 3 })
    expect(toBookRequest(bookToForm({ title: 'T', author: 'A', isbn: 'I', category: 'C', publishedYear: 0, totalCopies: 2 }))).toEqual({ title: 'T', author: 'A', isbn: 'I', category: 'C', publishedYear: 0, totalCopies: 2 })
  })
  it('normalizes a scanned student identifier without interpreting it as a transaction', () => {
    expect(normalizeLibraryStudentIdentifier('  AD-2026-001  ')).toBe('AD-2026-001')
    expect(normalizeLibraryStudentIdentifier('SCHOOL-OS-ID:' + 'A'.repeat(44))).toBe('SCHOOL-OS-ID:' + 'A'.repeat(44))
  })
})
