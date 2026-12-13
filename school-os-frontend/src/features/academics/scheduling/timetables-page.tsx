import { useEffect, useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus, Share2 } from 'lucide-react'
import { useSessionTerm } from '../options'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { useToasts } from '@/stores/toast'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import {
  getListTimetablesQueryKey, useCreateTimetable, useDeleteTimetable, useListTimetables,
} from '@/lib/api/generated/endpoints/timetable-controller/timetable-controller'
import type { TimetableSummaryResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Badge, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { DataTable, type Column } from '@/components/ui/data-table'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const schema = z.object({
  name: z.string().trim().min(1, 'Give this timetable a name, like Term 1 timetable'),
  academicSessionId: z.string().min(1, 'Choose a session'),
  termId: z.string().min(1, 'Choose a term'),
})
type Values = z.infer<typeof schema>

function CreateDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateTimetable()
  const run = useRun()
  const refresh = useRefresh()
  const st = useSessionTerm(open)
  const { register, handleSubmit, reset, setValue, formState: { errors, isSubmitting } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { name: '', academicSessionId: '', termId: '' },
  })
  useEffect(() => {
    if (!open) return
    reset({ name: '', academicSessionId: st.sessionId, termId: st.termId })
  }, [open, st.sessionId, st.termId, reset])
  const submit = handleSubmit(async (values) => {
    const ok = await run(async () => {
      await create.mutateAsync({ data: values })
      await refresh(getListTimetablesQueryKey())
    }, 'Timetable created.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title="New timetable" description="One timetable per branch, session and term. Lessons are added to a draft version."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="timetable-form" type="submit" loading={isSubmitting}>Create timetable</Button></>}>
      <form id="timetable-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="tt-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="tt-session" label="Session" required error={errors.academicSessionId?.message}>
            {(a) => <Select {...a} value={st.sessionId} onChange={(e) => { st.setSessionId(e.target.value); setValue('academicSessionId', e.target.value) }}>{st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}
          </Field>
          <Field id="tt-term" label="Term" required error={errors.termId?.message}>
            {(a) => <Select {...a} value={st.termId} onChange={(e) => { st.setTermId(e.target.value); setValue('termId', e.target.value) }}>{st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}
          </Field>
        </div>
      </form>
    </Modal>
  )
}

export function TimetablesPage() {
  const slug = useAuth((s) => s.tenantSlug)!
  const { has } = usePermissions()
  const run = useRun()
  const refresh = useRefresh()
  const navigate = useNavigate()
  const toast = useToasts((s) => s.push)
  const branchId = useWorkspace((s) => s.activeBranchId)
  const copyPublicLink = async () => {
    const qs = branchId ? `?branchId=${encodeURIComponent(branchId)}` : ''
    const url = `${window.location.origin}/${slug}/public/timetable${qs}`
    try { await navigator.clipboard.writeText(url); toast('Public timetable link copied.', 'ok'); return } catch {}
    window.prompt('Copy public link', url)
  }
  const st = useSessionTerm()
  const [academicSessionId, setAcademicSessionId] = useState('')
  const [termId, setTermId] = useState('')
  const [createOpen, setCreateOpen] = useState(false)
  const [toDelete, setToDelete] = useState<TimetableSummaryResponse | null>(null)
  const remove = useDeleteTimetable()

  useEffect(() => { setAcademicSessionId(st.sessionId) }, [st.sessionId])
  useEffect(() => { setTermId(st.termId) }, [st.termId])

  const params = { ...(academicSessionId ? { academicSessionId } : {}), ...(termId ? { termId } : {}) }
  const list = useListTimetables(params)

  const copyTimetableLink = async (t: TimetableSummaryResponse) => {
    const qs = new URLSearchParams()
    if (branchId) qs.set('branchId', branchId)
    if (t.academicSessionId) qs.set('sessionId', t.academicSessionId)
    if (t.termId) qs.set('termId', t.termId)
    const url = `${window.location.origin}/${slug}/public/timetable${qs.toString() ? `?${qs}` : ''}`
    try { await navigator.clipboard.writeText(url); toast('Public timetable link copied.', 'ok'); return } catch {}
    window.prompt('Copy public link', url)
  }

  const columns: Column<TimetableSummaryResponse>[] = [
    {
      header: 'Timetable', primary: true,
      cell: (t) => (
        <div>
          <Link to={`/${slug}/academics/timetables/${t.id}` as never} className="font-medium text-ink hover:text-brand">{t.name ?? 'Timetable'}</Link>
          <p className="text-xs text-ink-3">{t.academicSessionName ?? '-'} · {t.termName ?? '-'}</p>
        </div>
      ),
    },
    { header: 'Versions', cell: (t) => <span className="tabular-nums">{t.versionCount ?? 0}</span> },
    { header: 'Published', cell: (t) => t.activeVersionId ? <Badge tone="ok">Published</Badge> : <span className="text-ink-3">Not yet</span> },
    { header: 'Draft', cell: (t) => t.draftVersionId ? <Badge tone="brand">Open</Badge> : <span className="text-ink-3">None</span> },
    {
      header: '', className: 'w-10 text-right',
      cell: (t) => (
        <RowMenu label={t.name ?? 'timetable'} actions={[
          { label: 'Open timetable', onSelect: () => void navigate({ to: `/${slug}/academics/timetables/${t.id}` as never }) },
          { label: 'Copy public link', onSelect: () => void copyTimetableLink(t) },
          { label: 'Delete timetable', danger: true, separatorBefore: true, hidden: !has('TIMETABLE_DELETE'), onSelect: () => setToDelete(t) },
        ]} />
      ),
    },
  ]

  return (
    <>
      <PageHeader title="Timetables" description="Weekly lessons for each class section, reviewed as a draft before publication."
        actions={<div className="flex items-center gap-2"><Button variant="secondary" onClick={() => void copyPublicLink()}><Share2 className="h-4 w-4" aria-hidden />Copy public link</Button>{has('TIMETABLE_CREATE') ? <Button onClick={() => setCreateOpen(true)}><Plus className="h-4 w-4" aria-hidden />New timetable</Button> : null}</div>} />

      <div className="mb-5 flex flex-wrap items-end gap-3">
        <div className="w-52">
          <label htmlFor="tt-filter-session" className="mb-1 block text-xs font-medium text-ink-2">Session</label>
          <Select id="tt-filter-session" value={academicSessionId} onChange={(e) => { setAcademicSessionId(e.target.value); st.setSessionId(e.target.value) }}>
            <option value="">All sessions</option>
            {st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
          </Select>
        </div>
        <div className="w-44">
          <label htmlFor="tt-filter-term" className="mb-1 block text-xs font-medium text-ink-2">Term</label>
          <Select id="tt-filter-term" value={termId} onChange={(e) => { setTermId(e.target.value); st.setTermId(e.target.value) }}>
            <option value="">All terms</option>
            {st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
          </Select>
        </div>
      </div>

      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && (list.data ?? []).length === 0
          ? <EmptyState title="No timetables yet" description="Create one for a term, then add lessons to its first draft version." />
          : <DataTable columns={columns} rows={list.data ?? []} rowKey={(t) => t.id ?? ''} loading={list.isPending} />}

      <CreateDialog open={createOpen} onOpenChange={setCreateOpen} />
      <ConfirmDialog
        open={!!toDelete} onOpenChange={(o) => !o && setToDelete(null)} danger
        title={`Delete ${toDelete?.name ?? 'this timetable'}?`}
        description="Its draft and published versions are removed too. This cannot be undone."
        confirmLabel="Delete timetable"
        onConfirm={async () => {
          if (!toDelete?.id) return
          await run(async () => { await remove.mutateAsync({ timetableId: toDelete.id! }); await refresh(getListTimetablesQueryKey()) }, 'Timetable deleted.')
        }}
      />
    </>
  )
}
