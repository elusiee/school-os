import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Field, Input } from '@/components/ui/primitives'
import { useRefresh, useRun } from '@/features/shared/actions'
import { getBookQueryKey, getBooksQueryKey, getReportLibraryQueryKey, useCreateLibrary, useUpdateLibrary } from '@/lib/api/generated/endpoints/library-controller/library-controller'
import type { BookResponse } from '@/lib/api/generated/model'
import { bookSchema, bookToForm, emptyBook, toBookRequest, type BookFormValues } from './library-model'

/** Add a book (no `book`) or change one. */
export function BookDialog({ open, onOpenChange, book }: { open: boolean; onOpenChange: (o: boolean) => void; book?: BookResponse | null }) {
  const create = useCreateLibrary(), update = useUpdateLibrary(), run = useRun(), refresh = useRefresh()
  const editing = !!book?.id
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<BookFormValues>({ resolver: zodResolver(bookSchema), defaultValues: emptyBook })
  useEffect(() => { if (open) reset(book ? bookToForm(book) : emptyBook) }, [open, book, reset])

  const submit = handleSubmit(async (v) => {
    const data = toBookRequest(v)
    const ok = await run(async () => {
      if (editing) await update.mutateAsync({ id: book!.id!, data })
      else await create.mutateAsync({ data })
      await refresh(getBooksQueryKey(), getReportLibraryQueryKey(), ...(editing ? [getBookQueryKey(book!.id!)] : []))
    }, editing ? 'Book updated.' : 'Book added.')
    if (ok) onOpenChange(false)
  })

  return (
    <Modal open={open} onOpenChange={(o) => !isSubmitting && onOpenChange(o)} size="lg" title={editing ? 'Edit book' : 'Add a book'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={isSubmitting}>Cancel</Button><Button form="book-form" type="submit" loading={isSubmitting}>{editing ? 'Save changes' : 'Add book'}</Button></>}>
      <form id="book-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="bk-title" label="Title" required error={errors.title?.message}>{(a) => <Input {...a} autoFocus maxLength={255} {...register('title')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="bk-author" label="Author" error={errors.author?.message}>{(a) => <Input {...a} maxLength={100} {...register('author')} />}</Field>
          <Field id="bk-category" label="Category" error={errors.category?.message}>{(a) => <Input {...a} maxLength={100} {...register('category')} />}</Field>
          <Field id="bk-isbn" label="ISBN" error={errors.isbn?.message}>{(a) => <Input {...a} maxLength={30} {...register('isbn')} />}</Field>
          <Field id="bk-year" label="Year published" error={errors.publishedYear?.message}>{(a) => <Input {...a} inputMode="numeric" {...register('publishedYear')} />}</Field>
        </div>
        <Field id="bk-copies" label="Number of copies" required error={errors.totalCopies?.message}>
          {(a) => <Input {...a} inputMode="numeric" {...register('totalCopies')} />}
        </Field>
      </form>
    </Modal>
  )
}
