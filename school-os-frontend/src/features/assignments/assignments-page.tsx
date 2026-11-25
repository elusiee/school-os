import { useEffect, useMemo, useState } from 'react'
import { keepPreviousData, useMutation, useQuery } from '@tanstack/react-query'
import { useNavigate } from '@tanstack/react-router'
import { Plus } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useLocale } from '@/features/settings/brand-context'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { Button } from '@/components/ui/button'
import { Badge, Card, Input, Skeleton } from '@/components/ui/primitives'
import { Segmented } from '@/components/ui/controls'
import { Pagination } from '@/components/ui/data-table'
import { ConfirmDialog } from '@/components/ui/dialog'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { useAuth } from '@/stores/auth'
import {
  assignmentKeys, archiveAssignment, audienceLabel, createAssignment, getAssignment, getAssignmentOverview,
  listAssignments, publishAssignment, typeLabel, updateAssignment,
  type AssignmentDetail, type AssignmentFormValues, type AssignmentSummary,
} from '@/lib/api/assignments'
import { AssignmentDialog } from './assignment-dialog'

const PAGE = 20
const STATUS: Record<string, { label: string; tone: 'neutral' | 'brand' | 'ok' | 'warn' | 'danger' }> = {
  DRAFT: { label: 'Draft', tone: 'warn' },
  PUBLISHED: { label: 'Published', tone: 'ok' },
  ARCHIVED: { label: 'Archived', tone: 'neutral' },
}

export function AssignmentsPage() {
  const { has } = usePermissions()
  const { date } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const navigate = useNavigate()
  const slug = useAuth((s) => s.tenantSlug) ?? ''
  const [page, setPage] = useState(0)
  const [tab, setTab] = useState<'ALL' | 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'>('ALL')
  const [search, setSearch] = useState('')
  const [dialog, setDialog] = useState<{ item: AssignmentDetail | null } | null>(null)
  const [archiving, setArchiving] = useState<AssignmentSummary | null>(null)
  const [detailId, setDetailId] = useState<string | null>(null)

  const params = useMemo(() => ({
    page, size: PAGE, search: search.trim() || undefined,
    status: tab === 'ALL' ? undefined : tab,
  }), [page, tab, search])
  const q = useQuery({
    queryKey: assignmentKeys.list(params),
    queryFn: () => listAssignments(params),
    placeholderData: keepPreviousData,
  })
  const overviewQ = useQuery({
    queryKey: assignmentKeys.overview,
    queryFn: getAssignmentOverview,
    enabled: has('ASSIGNMENT_VIEW_REPORTS'),
    retry: false,
  })

  const detailQ = useQuery({
    queryKey: assignmentKeys.detail(detailId ?? ''),
    queryFn: () => getAssignment(detailId!),
    enabled: !!detailId,
    retry: false,
  })
  useEffect(() => {
    if (detailId && detailQ.data) {
      setDialog({ item: detailQ.data })
      setDetailId(null)
    }
  }, [detailId, detailQ.data])

  const publish = useMutation({ mutationFn: publishAssignment })
  const archive = useMutation({ mutationFn: archiveAssignment })
  const reload = () => refresh(assignmentKeys.all)

  const open = (id?: string) => { if (id) navigate({ to: `/${slug}/assignments/${id}` as never }) }
  const save = async (values: AssignmentFormValues) => {
    const item = dialog?.item
    return run(async () => {
      if (item?.id && has('ASSIGNMENT_UPDATE')) await updateAssignment(item.id, values)
      else await createAssignment(values)
      await reload()
    }, item ? 'Draft saved.' : 'Draft saved. Publish it when you are ready.')
  }

  const rows = q.data?.content ?? []
  return (
    <>
      <PageHeader title="Assignments" description="Create work for your classes, record who submitted it, and keep marks and feedback in one place."
        actions={has('ASSIGNMENT_CREATE') ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New assignment</Button> : undefined} />

      {overviewQ.data && (
        <div className="mb-5 grid grid-cols-2 gap-3 sm:grid-cols-4">
          {[
            { label: 'Published', value: overviewQ.data.published },
            { label: 'Drafts', value: overviewQ.data.drafts },
            { label: 'Students tracked', value: overviewQ.data.recipients },
            { label: 'Submitted', value: `${overviewQ.data.submitted} (${overviewQ.data.pending} pending)` },
          ].map((s) => <Card key={s.label} className="p-4"><p className="text-xs uppercase tracking-wide text-ink-3">{s.label}</p><p className="mt-1 text-xl font-semibold text-ink">{s.value}</p></Card>)}
        </div>
      )}

      <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <Segmented label="Status" value={tab} onChange={(v) => { setTab(v); setPage(0) }} options={[
          { value: 'ALL', label: 'All' }, { value: 'DRAFT', label: 'Drafts' },
          { value: 'PUBLISHED', label: 'Published' }, { value: 'ARCHIVED', label: 'Archived' },
        ]} />
        <Input aria-label="Search assignments" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0) }} placeholder="Search title or instructions…" className="sm:max-w-xs" />
      </div>

      {q.isError ? <ErrorState error={q.error} onRetry={() => void q.refetch()} />
        : q.isPending ? <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-24 w-full" />)}</div>
          : rows.length === 0 ? <EmptyState title="No assignments yet" description={tab === 'ALL' ? 'Create a draft, then publish it when it is ready for students and parents.' : 'Nothing with this status on this page.'}
            action={tab === 'ALL' && has('ASSIGNMENT_CREATE') ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New assignment</Button> : undefined} />
            : (
              <div className={q.isPlaceholderData ? 'space-y-3 opacity-60' : 'space-y-3'}>
                {rows.map((a) => {
                  const s = STATUS[a.status] ?? STATUS.DRAFT
                  return (
                    <Card key={a.id} className="p-4">
                      <div className="flex items-start gap-3">
                        <div className="min-w-0 flex-1">
                          <div className="flex flex-wrap items-center gap-2">
                            <button type="button" className="text-left font-medium text-ink hover:underline" onClick={() => open(a.id)}>{a.title}</button>
                            <Badge tone={s.tone}>{s.label}</Badge>
                            <Badge>{typeLabel(a.assignmentType)}</Badge>
                            <Badge>{audienceLabel(a.audience)}</Badge>
                          </div>
                          <p className="mt-1 text-sm text-ink-2">
                            {[a.subjectName, a.branchName].filter(Boolean).join(' · ') || 'Whole school'}
                            {' · '}Assigned {date(a.assignedDate)}
                            {a.dueDate ? ` · Due ${date(a.dueDate)}` : ''}
                          </p>
                          {a.status === 'PUBLISHED' && (
                            <p className="mt-1 text-xs text-ink-3">{a.submittedCount} of {a.recipientCount} submitted</p>
                          )}
                        </div>
                        <RowMenu label={a.title} actions={[
                          { label: 'Open', onSelect: () => open(a.id) },
                          { label: 'Edit draft', hidden: !has('ASSIGNMENT_UPDATE') || a.status !== 'DRAFT', onSelect: () => setDetailId(a.id) },
                          { label: 'Publish', hidden: !has('ASSIGNMENT_PUBLISH') || a.status !== 'DRAFT', onSelect: () => void run(async () => { await publish.mutateAsync(a.id); await reload() }, 'Assignment published. Parents can now see it.') },
                          { label: 'Archive', danger: true, separatorBefore: true, hidden: !has('ASSIGNMENT_ARCHIVE') || a.status === 'ARCHIVED', onSelect: () => setArchiving(a) },
                        ]} />
                      </div>
                    </Card>
                  )
                })}
                <Pagination page={page} meta={q.data?.page} size={PAGE} onPage={setPage} />
              </div>
            )}

      <AssignmentDialog item={dialog?.item ?? null} open={!!dialog} onOpenChange={(o) => !o && setDialog(null)} onSave={save} />
      <ConfirmDialog open={!!archiving} onOpenChange={(o) => !o && setArchiving(null)} danger
        title={`Archive "${archiving?.title}"?`} confirmLabel="Archive"
        description="It stops being current, but the completion record is kept."
        onConfirm={async () => { if (archiving?.id) await run(async () => { await archive.mutateAsync(archiving.id); await reload() }, 'Assignment archived.') }} />
    </>
  )
}
