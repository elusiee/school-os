import { useEffect, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Field, Input } from '@/components/ui/primitives'
import { Segmented } from '@/components/ui/controls'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useRefresh, useRun } from '@/features/shared/actions'
import { StudentPicker } from '@/features/shared/student-picker'
import { PersonPicker } from '@/features/communication/person-picker'
import { getBooksQueryKey, getBookQueryKey, getLoansQueryKey, getReportLibraryQueryKey, useIssue } from '@/lib/api/generated/endpoints/library-controller/library-controller'
import type { BookResponse } from '@/lib/api/generated/model'
import { todayISO } from './library-model'

type Kind = 'STUDENT' | 'USER'

/** Lend one copy to a student or a member of staff. */
export function IssueDialog({ open, onOpenChange, book }: { open: boolean; onOpenChange: (o: boolean) => void; book: BookResponse | null }) {
  const { has } = usePermissions()
  const issue = useIssue(), run = useRun(), refresh = useRefresh()
  const kinds = [...(has('STUDENT_VIEW') ? [{ value: 'STUDENT' as Kind, label: 'Student' }] : []), ...(has('USER_VIEW') ? [{ value: 'USER' as Kind, label: 'Staff member' }] : [])]
  const [kind, setKind] = useState<Kind>('STUDENT'), [borrowerId, setBorrowerId] = useState(''), [due, setDue] = useState(''), [touched, setTouched] = useState(false), [busy, setBusy] = useState(false)
  useEffect(() => { if (open) { setKind(kinds[0]?.value ?? 'STUDENT'); setBorrowerId(''); setDue(''); setTouched(false) } }, [open]) // eslint-disable-line react-hooks/exhaustive-deps
  const today = todayISO()
  const dueError = due && due < today ? 'Pick today or a later date' : undefined
  const borrowerError = touched && !borrowerId ? 'Choose who is borrowing the book' : undefined

  const submit = async () => {
    setTouched(true)
    if (!book?.id || !borrowerId || dueError) return
    setBusy(true)
    const ok = await run(async () => {
      await issue.mutateAsync({ id: book.id!, data: { borrowerId, borrowerType: kind, dueDate: due || undefined } })
      await refresh(getBooksQueryKey(), getBookQueryKey(book.id!), getLoansQueryKey(), getReportLibraryQueryKey())
    }, `"${book.title}" lent out.`)
    setBusy(false)
    if (ok) onOpenChange(false)
  }

  return (
    <Modal open={open} onOpenChange={(o) => !busy && onOpenChange(o)} size="md" title="Lend this book" description={book ? `${book.title} · ${book.availableCopies ?? 0} of ${book.totalCopies ?? 0} copies in` : undefined}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={busy}>Cancel</Button><Button onClick={submit} loading={busy} disabled={kinds.length === 0}>Lend book</Button></>}>
      {kinds.length === 0 ? (
        <p className="text-sm text-ink-2">To choose who borrows a book you need permission to view students or staff. Ask a school administrator.</p>
      ) : (
        <div className="space-y-4">
          {kinds.length > 1 && <Segmented label="Borrower type" value={kind} onChange={(k) => { setKind(k); setBorrowerId('') }} options={kinds} />}
          <Field id="loan-borrower" label={kind === 'STUDENT' ? 'Student' : 'Staff member'} required error={borrowerError}>
            {(a) => kind === 'STUDENT'
              ? <StudentPicker id={a.id} value={borrowerId} onChange={(id) => setBorrowerId(id)} invalid={!!borrowerError} />
              : <PersonPicker id={a.id} value={borrowerId} onChange={(id) => setBorrowerId(id)} invalid={!!borrowerError} />}
          </Field>
          <Field id="loan-due" label="Due date (optional)" error={dueError}>{(a) => <Input {...a} type="date" min={today} value={due} onChange={(e) => setDue(e.target.value)} />}</Field>
        </div>
      )}
    </Modal>
  )
}
