import { useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useLocale } from '@/features/settings/brand-context'
import { useRefresh, useRun, RowMenu } from '@/features/shared/actions'
import { ArchivedToggle } from '@/features/academics/archived-toggle'
import { getBooksQueryKey, getBookQueryKey, getLoansQueryKey, getReportLibraryQueryKey, useArchiveExplicit, useBooks, useLoans, useReportLibrary, useReturnBook } from '@/lib/api/generated/endpoints/library-controller/library-controller'
import type { BookResponse, LoanResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { BookDialog } from './book-dialog'
import { BookDetailDialog } from './book-detail-dialog'
import { IssueDialog } from './issue-dialog'
import { canIssue, copiesLabel, isOverdue, shelfState } from './library-model'

const PAGE = 20
type LibraryTab = 'books' | 'loans' | 'report'

function ShelfBadge({ book }: { book: BookResponse }) {
  const s = shelfState(book)
  return s === 'archived' ? <Badge>Archived</Badge> : s === 'all-out' ? <Badge tone="warn">All copies out</Badge> : <Badge tone="ok">Available</Badge>
}

function BooksTab() {
  const { has } = usePermissions()
  const run = useRun(), refresh = useRefresh()
  const archive = useArchiveExplicit()
  const [page, setPage] = useState(0), [archived, setArchived] = useState(false)
  const [adding, setAdding] = useState(false), [editing, setEditing] = useState<BookResponse | null>(null)
  const [viewing, setViewing] = useState<string | null>(null), [lending, setLending] = useState<BookResponse | null>(null), [archiving, setArchiving] = useState<BookResponse | null>(null)
  const list = useBooks({ page, size: PAGE, ...(archived ? { includeArchived: true } : {}) }, { query: { placeholderData: keepPreviousData, retry: false } })
  const rows = list.data?.content ?? []
  const canEdit = has('BOOK_UPDATE'), canLend = has('BOOK_ISSUE')

  const columns: Column<BookResponse>[] = [
    { header: 'Title', primary: true, cell: (b) => <span><span className="font-medium text-ink">{b.title}</span>{b.author && <span className="block text-xs text-ink-3">{b.author}</span>}</span> },
    { header: 'Category', cell: (b) => b.category || '-' },
    { header: 'ISBN', cell: (b) => b.isbn || '-' },
    { header: 'Year', cell: (b) => (b.publishedYear == null ? '-' : String(b.publishedYear)) },
    { header: 'Copies', cell: (b) => copiesLabel(b) },
    { header: 'Status', cell: (b) => <ShelfBadge book={b} /> },
    {
      header: '', className: 'w-10 text-right', cell: (b) => (
        <RowMenu label={b.title ?? 'book'} actions={[
          { label: 'View details', onSelect: () => setViewing(b.id ?? null) },
          { label: 'Lend book', onSelect: () => setLending(b), hidden: !(has('BOOK_ISSUE') && canIssue(b)) },
          { label: 'Edit', onSelect: () => setEditing(b), hidden: !(has('BOOK_UPDATE') && !b.archived) },
          { label: 'Archive', onSelect: () => setArchiving(b), danger: true, separatorBefore: true, hidden: !(has('BOOK_DELETE') && !b.archived) },
        ]} />
      ),
    },
  ]

  return (
    <>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <ArchivedToggle checked={archived} onChange={(v) => { setArchived(v); setPage(0) }} id="show-archived-books" />
        {has('BOOK_CREATE') && <Button onClick={() => setAdding(true)}><Plus className="h-4 w-4" aria-hidden />Add book</Button>}
      </div>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title={archived ? 'No books at all yet' : 'No books yet'} description={has('BOOK_CREATE') ? 'Add the first book to start the library.' : 'Books will appear here once the library has some.'} />
        : (
          <div className={list.isPlaceholderData ? 'opacity-60' : undefined}>
            <DataTable columns={columns} rows={rows} rowKey={(b) => b.id ?? ''} loading={list.isPending} onRowClick={(b) => setViewing(b.id ?? null)} rowLabel={(b) => `Open ${b.title}`} />
            <Pagination page={page} meta={list.data?.page} size={PAGE} onPage={setPage} />
          </div>
        )}
      <BookDialog open={adding || !!editing} onOpenChange={(o) => { if (!o) { setAdding(false); setEditing(null) } }} book={editing} />
      <IssueDialog open={!!lending} onOpenChange={(o) => !o && setLending(null)} book={lending} />
      <BookDetailDialog bookId={viewing} onClose={() => setViewing(null)} canEdit={canEdit} canLend={canLend}
        onEdit={() => { const b = rows.find((r) => r.id === viewing); setViewing(null); if (b) setEditing(b) }}
        onIssue={() => { const b = rows.find((r) => r.id === viewing); setViewing(null); if (b) setLending(b) }} />
      <ConfirmDialog open={!!archiving} onOpenChange={(o) => !o && setArchiving(null)} title={`Archive "${archiving?.title ?? ''}"?`} confirmLabel="Archive book" danger
        description="Archived books are hidden from the list unless you choose Show archived."
        onConfirm={async () => { const b = archiving; if (!b?.id) return; await run(async () => { await archive.mutateAsync({ id: b.id! }); await refresh(getBooksQueryKey(), getBookQueryKey(b.id!), getReportLibraryQueryKey()) }, 'Book archived.') }} />
    </>
  )
}

function LoansTab() {
  const { has } = usePermissions()
  const { date, dateTime } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const giveBack = useReturnBook()
  const [page, setPage] = useState(0), [returning, setReturning] = useState<LoanResponse | null>(null)
  const list = useLoans({ page, size: PAGE }, { query: { placeholderData: keepPreviousData, retry: false } })
  const rows = list.data?.content ?? []
  const columns: Column<LoanResponse>[] = [
    { header: 'Book', primary: true, cell: (l) => <span className="font-medium text-ink">{l.bookTitle}</span> },
    { header: 'Borrower', cell: (l) => l.borrowerName || '-' },
    { header: 'Lent', cell: (l) => dateTime(l.issuedAt) },
    { header: 'Due', cell: (l) => date(l.dueDate) },
    { header: 'Status', cell: (l) => l.status === 'RETURNED' ? <Badge tone="ok">Returned {date(l.returnedAt)}</Badge> : isOverdue(l) ? <Badge tone="danger">Overdue</Badge> : <Badge tone="brand">Out</Badge> },
    { header: '', className: 'w-10 text-right', cell: (l) => <RowMenu label={l.bookTitle ?? 'loan'} actions={[{ label: 'Mark as returned', onSelect: () => setReturning(l), hidden: !(has('BOOK_RETURN') && l.status === 'ISSUED') }]} /> },
  ]
  return (
    <>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="No loans yet" description="Books that are lent out show up here." />
        : (
          <div className={list.isPlaceholderData ? 'opacity-60' : undefined}>
            <DataTable columns={columns} rows={rows} rowKey={(l) => l.id ?? ''} loading={list.isPending} />
            <Pagination page={page} meta={list.data?.page} size={PAGE} onPage={setPage} />
          </div>
        )}
      <ConfirmDialog open={!!returning} onOpenChange={(o) => !o && setReturning(null)} title="Mark this book as returned?" confirmLabel="Mark as returned"
        description={returning ? `"${returning.bookTitle}" borrowed by ${returning.borrowerName ?? 'this borrower'} will go back on the shelf.` : ''}
        onConfirm={async () => { const l = returning; if (!l?.id) return; await run(async () => { await giveBack.mutateAsync({ id: l.id! }); await refresh(getLoansQueryKey(), getBooksQueryKey(), getReportLibraryQueryKey()) }, 'Book returned.') }} />
    </>
  )
}

function Stat({ label, value, tone }: { label: string; value?: number; tone?: 'danger' }) {
  return (
    <Card className="p-4">
      <p className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</p>
      <p className={`mt-1 text-2xl font-semibold tabular-nums ${tone === 'danger' && (value ?? 0) > 0 ? 'text-danger' : 'text-ink'}`}>{(value ?? 0).toLocaleString()}</p>
    </Card>
  )
}

function ReportTab() {
  const { dateTime } = useLocale()
  const q = useReportLibrary({ query: { retry: false } })
  if (q.isError) return <ErrorState error={q.error} onRetry={() => q.refetch()} />
  if (q.isPending) return <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">{[0, 1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-20 w-full" />)}</div>
  const r = q.data
  return (
    <>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <Stat label="Titles" value={r.totalBooks} />
        <Stat label="Copies in total" value={r.totalCopies} />
        <Stat label="Copies on the shelf" value={r.availableCopies} />
        <Stat label="Books out now" value={r.activeLoans} />
        <Stat label="Overdue" value={r.overdueLoans} tone="danger" />
      </div>
      <p className="mt-4 text-xs text-ink-3">Counted for the active branch · {dateTime(r.generatedAt)}</p>
    </>
  )
}

export function LibraryPage() {
  const { has } = usePermissions()
  const tabs: { value: LibraryTab; label: string }[] = [
    ...(has('BOOK_VIEW') ? [{ value: 'books' as const, label: 'Books' }, { value: 'loans' as const, label: 'Loans' }] : []),
    ...(has('LIBRARY_REPORT_VIEW') ? [{ value: 'report' as const, label: 'Report' }] : []),
  ]
  const [picked, setPicked] = useState<LibraryTab | null>(null)
  const tab = tabs.find((t) => t.value === picked)?.value ?? tabs[0]?.value
  return (
    <>
      <PageHeader title="Library" description="Books on the shelf, who has borrowed them, and how the library is doing." />
      {tabs.length > 1 && <Tabs label="Library" value={tab!} onChange={setPicked} tabs={tabs} />}
      {tab === 'books' ? <BooksTab /> : tab === 'loans' ? <LoansTab /> : tab === 'report' ? <ReportTab /> : null}
    </>
  )
}
