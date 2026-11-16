import { useMemo, useState } from 'react'
import { Link, useParams } from '@tanstack/react-router'
import { keepPreviousData } from '@tanstack/react-query'
import { ArrowLeft, Download, Lock } from 'lucide-react'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useToasts } from '@/stores/toast'
import { downloadFile } from '@/lib/download'
import { normalizeError } from '@/lib/api/errors'
import { fullName } from '@/lib/format'
import { useGetForm } from '@/lib/api/generated/endpoints/form-controller/form-controller'
import { useGetFormSubmission, useListFormSubmission } from '@/lib/api/generated/endpoints/form-submission-controller/form-submission-controller'
import { useGetUserProfile } from '@/lib/api/generated/endpoints/user-controller/user-controller'
import type { FieldResponse, SubmissionResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Skeleton } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { formatAnswer, sortedFields } from './field-model'

const PAGE_SIZE = 20

/** The submitter's name when we are allowed to look it up, otherwise a short, stable reference. */
function Submitter({ id }: { id?: string }) {
  const { has } = usePermissions()
  const q = useGetUserProfile(id ?? '', { query: { enabled: !!id && has('USER_VIEW'), staleTime: 5 * 60_000, retry: false } })
  if (!id) return <>-</>
  if (q.data) return <>{fullName(q.data) || q.data.email || id.slice(0, 8)}</>
  return <span className="font-mono text-xs text-ink-3" title={id}>{id.slice(0, 8)}</span>
}

const Cell = ({ children }: { children: string }) => <span className="line-clamp-3 whitespace-pre-line break-words">{children}</span>

export function SubmissionsPage() {
  const { formId } = useParams({ strict: false }) as { formId: string }
  const slug = useAuth((s) => s.tenantSlug)!
  const { has } = usePermissions()
  const { dateTime } = useLocale()
  const toast = useToasts((s) => s.push)
  const [page, setPage] = useState(0)
  const [openId, setOpenId] = useState<string | null>(null)
  const [exporting, setExporting] = useState(false)
  const form = useGetForm(formId, { query: { retry: false } })
  const list = useListFormSubmission(formId, { page, size: PAGE_SIZE }, { query: { placeholderData: keepPreviousData } })
  const rows = list.data?.content ?? []
  const canSeeSensitive = has('FORM_SENSITIVE_VIEW')

  // One column per field, in the school's order, including switched-off fields as history. Without the definition, fall back to the keys we can see.
  const fields: FieldResponse[] = useMemo(() => {
    if (form.data?.fields) return sortedFields(form.data.fields)
    const keys = [...new Set(rows.flatMap((r) => Object.keys(r.answers ?? {})))]
    return keys.map((k) => ({ fieldKey: k, label: k }))
  }, [form.data, rows])
  const shown = fields.filter((f) => canSeeSensitive || !f.sensitive)
  const hidden = fields.length - shown.length

  const columns: Column<SubmissionResponse>[] = useMemo(() => {
    const used = new Set<string>(['Submitted', 'Submitted by'])
    const head = (f: FieldResponse) => {
      let h = `${f.label ?? f.fieldKey}${f.active === false ? ' (inactive)' : ''}`
      if (used.has(h)) h = `${h} [${f.fieldKey}]`
      used.add(h)
      return h
    }
    return [
      { header: 'Submitted', primary: true, cell: (r) => dateTime(r.createdAt) },
      { header: 'Submitted by', cell: (r) => <Submitter id={r.submittedBy} /> },
      ...shown.map((f): Column<SubmissionResponse> => ({ header: head(f), cell: (r) => <Cell>{formatAnswer(f, r.answers?.[f.fieldKey!])}</Cell> })),
    ]
  }, [shown, dateTime])

  const exportIt = async () => {
    setExporting(true)
    try { await downloadFile(`/forms/${formId}/submissions/export`, 'form-responses') } catch (e) { toast(normalizeError(e).message, 'danger') } finally { setExporting(false) }
  }

  return (
    <>
      <Link to={`/${slug}/forms/${formId}` as never} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-ink"><ArrowLeft className="h-4 w-4" aria-hidden />Back to form</Link>
      <PageHeader title={form.data?.title ? `Responses to ${form.data.title}` : 'Responses'} description="Responses are read-only."
        actions={has('FORM_SUBMISSION_EXPORT') ? <Button variant="secondary" loading={exporting} onClick={exportIt}><Download className="h-4 w-4" aria-hidden />Export to Excel</Button> : undefined} />
      {hidden > 0 && <p className="mb-3 flex items-center gap-1.5 text-xs text-ink-3"><Lock className="h-3.5 w-3.5" aria-hidden />{hidden} sensitive column{hidden === 1 ? ' is' : 's are'} hidden because your access does not include sensitive fields.</p>}
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="No responses yet" description="Responses will be listed here as people submit the form." />
        : <>
            <div className={list.isPlaceholderData ? 'opacity-60 transition-opacity' : ''}><DataTable columns={columns} rows={rows} rowKey={(r) => r.id ?? ''} loading={list.isPending} onRowClick={(r) => setOpenId(r.id ?? null)} rowLabel={(r) => `Open response from ${dateTime(r.createdAt)}`} /></div>
            <Pagination page={page} meta={list.data?.page} size={PAGE_SIZE} onPage={setPage} />
          </>}
      <SubmissionDetail formId={formId} submissionId={openId} fields={shown} onClose={() => setOpenId(null)} />
    </>
  )
}

function SubmissionDetail({ formId, submissionId, fields, onClose }: { formId: string; submissionId: string | null; fields: FieldResponse[]; onClose: () => void }) {
  const { dateTime } = useLocale()
  const q = useGetFormSubmission(formId, submissionId ?? '', { query: { enabled: !!submissionId, retry: false } })
  const s = q.data
  const known = new Set(fields.map((f) => f.fieldKey))
  const extra = Object.keys(s?.answers ?? {}).filter((k) => !known.has(k))
  return (
    <Modal open={!!submissionId} onOpenChange={(o) => !o && onClose()} size="lg" title="Response" description={s ? `Submitted ${dateTime(s.createdAt)}` : undefined}
      footer={<Button variant="secondary" onClick={onClose}>Close</Button>}>
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : !s ? <div className="space-y-3"><Skeleton className="h-5 w-1/3" /><Skeleton className="h-10 w-full" /><Skeleton className="h-10 w-full" /></div>
        : (
          <dl className="space-y-3 text-sm">
            <div><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">Submitted by</dt><dd className="text-ink"><Submitter id={s.submittedBy} /></dd></div>
            {fields.map((f) => (
              <div key={f.id ?? f.fieldKey}>
                <dt className="text-xs font-medium uppercase tracking-wide text-ink-3">{f.label}{f.active === false ? ' (inactive)' : ''}</dt>
                <dd className="whitespace-pre-line break-words text-ink">{formatAnswer(f, s.answers?.[f.fieldKey!])}</dd>
              </div>
            ))}
            {extra.map((k) => (
              <div key={k}><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">{k}</dt><dd className="whitespace-pre-line break-words text-ink">{formatAnswer({}, s.answers?.[k])}</dd></div>
            ))}
          </dl>
        )}
    </Modal>
  )
}
