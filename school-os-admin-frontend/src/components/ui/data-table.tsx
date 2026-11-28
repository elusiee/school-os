import { Fragment, type ReactNode } from 'react'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import { Button } from './button'
import { Card, Skeleton } from './primitives'

export interface Column<T> {
  header: string
  cell: (row: T) => ReactNode
  className?: string
  primary?: boolean
}

export function DataTable<T>({
  columns,
  rows,
  rowKey,
  loading,
  onRowClick,
  rowLabel,
  fixed,
  compact,
}: {
  columns: Column<T>[]
  rows: T[]
  rowKey: (row: T) => string
  loading?: boolean
  onRowClick?: (row: T) => void
  rowLabel?: (row: T) => string
  /** Use table-fixed so wide cell editors cannot push action columns off screen. */
  fixed?: boolean
  /** Tighter cell padding for dense settings tables. */
  compact?: boolean
}) {
  const pad = compact ? 'px-2 py-2' : 'px-4 py-3'
  const padDense = compact ? 'px-2 py-2' : 'px-4 py-3.5'
  const primary = columns.find((c) => c.primary) ?? columns[0]
  const rest = columns.filter((c) => c !== primary)

  return (
    <Card className="overflow-hidden">
      <table className={fixed ? 'hidden w-full text-left text-sm table-fixed md:table' : 'hidden w-full text-left text-sm md:table'}>
        <thead className="border-b border-line bg-surface-2 text-xs uppercase tracking-wide text-ink-3">
          <tr>
            {columns.map((c) => (
              <th key={c.header} scope="col" className={`${pad} font-medium ${c.className ?? ''}`}>
                {c.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {loading &&
            Array.from({ length: 6 }, (_, i) => (
              <tr key={i}>
                {columns.map((c) => (
                  <td key={c.header} className={padDense}>
                    <Skeleton className="h-4 w-3/4" />
                  </td>
                ))}
              </tr>
            ))}
          {!loading &&
            rows.map((r) => (
              <tr
                key={rowKey(r)}
                onClick={onRowClick ? () => onRowClick(r) : undefined}
                onKeyDown={onRowClick ? (e) => { if (e.key === 'Enter') onRowClick(r) } : undefined}
                tabIndex={onRowClick ? 0 : undefined}
                aria-label={onRowClick ? rowLabel?.(r) : undefined}
                className={onRowClick ? 'cursor-pointer hover:bg-surface-2' : undefined}
              >
                {columns.map((c) => (
                  <td key={c.header} className={`${pad} text-ink ${c.className ?? ''}`}>
                    {c.cell(r)}
                  </td>
                ))}
              </tr>
            ))}
        </tbody>
      </table>
      <ul className="divide-y divide-line md:hidden">
        {loading &&
          Array.from({ length: 4 }, (_, i) => (
            <li key={i} className="space-y-2 p-4">
              <Skeleton className="h-4 w-1/2" />
              <Skeleton className="h-3 w-3/4" />
            </li>
          ))}
        {!loading &&
          rows.map((r) => (
            <li key={rowKey(r)} className="p-4">
              <div
                onClick={onRowClick ? () => onRowClick(r) : undefined}
                onKeyDown={onRowClick ? (e) => { if (e.target === e.currentTarget && e.key === 'Enter') onRowClick(r) } : undefined}
                tabIndex={onRowClick ? 0 : undefined}
                aria-label={onRowClick ? rowLabel?.(r) : undefined}
                className={onRowClick ? 'block w-full cursor-pointer text-left' : 'block w-full text-left'}
              >
                <div className="font-medium text-ink">{primary.cell(r)}</div>
                <dl className="mt-1.5 grid grid-cols-[auto_1fr] gap-x-3 gap-y-1 text-sm">
                  {rest.map((c) => (
                    <Fragment key={c.header}>
                      <dt className="text-ink-3">{c.header}</dt>
                      <dd className="text-ink-2">{c.cell(r)}</dd>
                    </Fragment>
                  ))}
                </dl>
              </div>
            </li>
          ))}
      </ul>
    </Card>
  )
}

export interface PageMeta {
  size?: number
  number?: number
  totalElements?: number
  totalPages?: number
}

export function Pagination({
  page,
  meta,
  size,
  onPage,
}: {
  page: number
  meta?: PageMeta
  size: number
  onPage: (p: number) => void
}) {
  const totalPages = meta?.totalPages ?? 0
  const totalElements = meta?.totalElements ?? 0
  if (totalElements === 0) return null
  const from = page * size + 1
  const to = Math.min((page + 1) * size, totalElements)

  return (
    <nav aria-label="Pagination" className="mt-4 flex items-center justify-between gap-3 text-sm text-ink-2">
      <p aria-live="polite">
        Showing {from}–{to} of {totalElements.toLocaleString()}
      </p>
      <div className="flex items-center gap-2">
        <Button variant="secondary" size="sm" disabled={page <= 0} onClick={() => onPage(page - 1)} aria-label="Previous page">
          <ChevronLeft className="h-4 w-4" />
          Prev
        </Button>
        <span className="tabular-nums">
          Page {page + 1} of {Math.max(totalPages, 1)}
        </span>
        <Button variant="secondary" size="sm" disabled={page + 1 >= totalPages} onClick={() => onPage(page + 1)} aria-label="Next page">
          Next
          <ChevronRight className="h-4 w-4" />
        </Button>
      </div>
    </nav>
  )
}

