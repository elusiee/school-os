import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Badge, Skeleton } from '@/components/ui/primitives'
import { ErrorState } from '@/components/ui/states'
import { useLocale } from '@/features/settings/brand-context'
import { useBook } from '@/lib/api/generated/endpoints/library-controller/library-controller'
import { canIssue, copiesLabel, shelfState } from './library-model'

function Fact({ label, children }: { label: string; children: React.ReactNode }) {
  return <div><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</dt><dd className="mt-0.5 text-sm text-ink">{children || '-'}</dd></div>
}

/** One book, read fresh from the server (GET /library/books/{id}). */
export function BookDetailDialog({ bookId, onClose, onEdit, onIssue, canEdit, canLend }: { bookId: string | null; onClose: () => void; onEdit: () => void; onIssue: () => void; canEdit: boolean; canLend: boolean }) {
  const { dateTime } = useLocale()
  const q = useBook(bookId ?? '', { query: { enabled: !!bookId, retry: false } })
  const b = q.data
  const state = b ? shelfState(b) : null
  return (
    <Modal open={!!bookId} onOpenChange={(o) => !o && onClose()} size="md" title={b?.title ?? 'Book'}
      footer={<>
        <Button variant="secondary" onClick={onClose}>Close</Button>
        {b && !b.archived && canEdit && <Button variant="secondary" onClick={onEdit}>Edit</Button>}
        {b && canLend && canIssue(b) && <Button onClick={onIssue}>Lend book</Button>}
      </>}>
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : !b ? <div className="space-y-2"><Skeleton className="h-4 w-1/2" /><Skeleton className="h-4 w-full" /><Skeleton className="h-4 w-2/3" /></div>
        : (
          <dl className="grid gap-4 sm:grid-cols-2">
            <Fact label="Author">{b.author}</Fact>
            <Fact label="Category">{b.category}</Fact>
            <Fact label="ISBN">{b.isbn}</Fact>
            <Fact label="Year published">{b.publishedYear}</Fact>
            <Fact label="Copies">{copiesLabel(b)}</Fact>
            <Fact label="Status">{state === 'archived' ? <Badge>Archived</Badge> : state === 'all-out' ? <Badge tone="warn">All copies out</Badge> : <Badge tone="ok">Available</Badge>}</Fact>
            <Fact label="Added">{dateTime(b.createdAt)}</Fact>
            <Fact label="Last changed">{dateTime(b.updatedAt)}</Fact>
          </dl>
        )}
    </Modal>
  )
}
