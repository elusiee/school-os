import { z } from 'zod'
import type { BookRequest, BookResponse, LoanResponse } from '@/lib/api/generated/model'

/** Today as YYYY-MM-DD in the browser's own calendar, the same shape the API uses for due dates. */
export function todayISO(now: Date = new Date()): string {
  const m = String(now.getMonth() + 1).padStart(2, '0'), d = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${m}-${d}`
}

/** A loan is overdue when it is still out and its due date is before today. */
export const isOverdue = (loan: Pick<LoanResponse, 'status' | 'dueDate'>, today: string = todayISO()): boolean =>
  loan.status === 'ISSUED' && !!loan.dueDate && loan.dueDate < today

export type ShelfState = 'archived' | 'all-out' | 'available'
export function shelfState(b: Pick<BookResponse, 'archived' | 'availableCopies'>): ShelfState {
  if (b.archived) return 'archived'
  return (b.availableCopies ?? 0) <= 0 ? 'all-out' : 'available'
}
export const copiesLabel = (b: Pick<BookResponse, 'availableCopies' | 'totalCopies'>) => `${b.availableCopies ?? 0} of ${b.totalCopies ?? 0} in`

/** A book can be lent only while it is not archived and a copy is on the shelf. */
export const canIssue = (b: Pick<BookResponse, 'archived' | 'availableCopies'>) => shelfState(b) === 'available'

/** A Library scan is treated only as an identifier. The backend resolves scope and identity. */
export const normalizeLibraryStudentIdentifier = (value: string): string =>
  value.trim().slice(0, 2048)

// Mirrors BookRequest: title up to 255 (required), author 100, ISBN 30, category 100, year 0 to 3000, copies 1 to 100000.
export const bookSchema = z.object({
  title: z.string().trim().min(1, 'Enter the title').max(255, 'Use 255 characters or fewer'),
  author: z.string().trim().max(100, 'Use 100 characters or fewer'),
  isbn: z.string().trim().max(30, 'Use 30 characters or fewer'),
  category: z.string().trim().max(100, 'Use 100 characters or fewer'),
  publishedYear: z.string().trim().refine((v) => v === '' || (/^\d{1,4}$/.test(v) && Number(v) <= 3000), 'Enter a year from 0 to 3000'),
  totalCopies: z.string().trim().refine((v) => /^\d+$/.test(v) && Number(v) >= 1 && Number(v) <= 100000, 'Enter a whole number from 1 to 100,000'),
})
export type BookFormValues = z.infer<typeof bookSchema>

export const emptyBook: BookFormValues = { title: '', author: '', isbn: '', category: '', publishedYear: '', totalCopies: '1' }

export const bookToForm = (b: BookResponse): BookFormValues => ({
  title: b.title ?? '', author: b.author ?? '', isbn: b.isbn ?? '', category: b.category ?? '',
  publishedYear: b.publishedYear == null ? '' : String(b.publishedYear), totalCopies: String(b.totalCopies ?? 1),
})

/** Empty optional boxes are left out of the request instead of being sent as empty text. */
export const toBookRequest = (v: BookFormValues): BookRequest => ({
  title: v.title.trim(),
  author: v.author.trim() || undefined,
  isbn: v.isbn.trim() || undefined,
  category: v.category.trim() || undefined,
  publishedYear: v.publishedYear.trim() === '' ? undefined : Number(v.publishedYear),
  totalCopies: Number(v.totalCopies),
})
