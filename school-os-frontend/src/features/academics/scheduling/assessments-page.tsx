import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus, Share2 } from 'lucide-react'
import { useSectionOptions, useSessionTerm } from '../options'
import { SectionCheckboxes } from './components'
import { ASSESSMENT_TYPES, isoDate, label, prettyDate, publicationLabel, publicationTone } from './model'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { useToasts } from '@/stores/toast'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import {
  getListAssessmentsQueryKey, useCreateAssessment, useDeleteAssessment, useListAssessments,
} from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import type { AssessmentSummaryResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Badge, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { DataTable, type Column } from '@/components/ui/data-table'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const today = () => new Date().toISOString().slice(0, 10)

const schema = z.object({
  name: z.string().trim().min(1, 'Name this assessment, like Mid-term examinations'),
  assessmentType: z.enum(ASSESSMENT_TYPES),
  academicSessionId: z.string().min(1, 'Choose a session'),
  termId: z.string().min(1, 'Choose a term'),
  startDate: z.string().min(1, 'Choose a start date'),
  endDate: z.string().min(1, 'Choose an end date'),
  classSectionIds: z.array(z.string()),
}).refine((v) => !v.startDate || !v.endDate || v.endDate >= v.startDate, { path: ['endDate'], message: 'The end date must be on or after the start date' })
type Values = z.infer<typeof schema>

function CreateDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateAssessment()
  const run = useRun()
  const refresh = useRefresh()
  const st = useSessionTerm(open)
  const { options: sectionOptions } = useSectionOptions(open)
  const { register, handleSubmit, reset, watch, setValue, formState: { errors, isSubmitting } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      name: '', assessmentType: 'MID_TERM_EXAMINATION', academicSessionId: '', termId: '',
      startDate: today(), endDate: today(), classSectionIds: [],
    },
  })
  const classSectionIds = watch('classSectionIds')
  const startDate = watch('startDate')
  useEffect(() => {
    if (!open) return
    reset({
      name: '', assessmentType: 'MID_TERM_EXAMINATION', academicSessionId: st.sessionId, termId: st.termId,
      startDate: today(), endDate: today(), classSectionIds: [],
    })
  }, [open, st.sessionId, st.termId, reset])
  const submit = handleSubmit(async (values) => {
    const ok = await run(async () => {
      await create.mutateAsync({ data: values })
      await refresh(getListAssessmentsQueryKey())
    }, 'Assessment created.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title="New assessment"
      description="Quizzes, tests and examinations share one schedule. Sessions are added to the first draft version."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="assessment-form" type="submit" loading={isSubmitting}>Create assessment</Button></>}>
      <form id="assessment-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="as-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="as-type" label="Type" required error={errors.assessmentType?.message}>
            {(a) => <Select {...a} {...register('assessmentType')}>{ASSESSMENT_TYPES.map((t) => <option key={t} value={t}>{label(t)}</option>)}</Select>}
          </Field>
          <div className="grid grid-cols-2 gap-4">
            <Field id="as-start" label="Starts" required error={errors.startDate?.message}>
              {(a) => <Input {...a} type="date" {...register('startDate', { onChange: (e) => { if (!watch('endDate') || watch('endDate') < e.target.value) setValue('endDate', e.target.value) } })} />}
            </Field>
            <Field id="as-end" label="Ends" required error={errors.endDate?.message}>
              {(a) => <Input {...a} type="date" min={startDate || undefined} {...register('endDate')} />}
            </Field>
          </div>
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="as-session" label="Session" required error={errors.academicSessionId?.message}>
            {(a) => <Select {...a} value={st.sessionId} onChange={(e) => { st.setSessionId(e.target.value); setValue('academicSessionId', e.target.value); setValue('termId', '') }}>{st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}
          </Field>
          <Field id="as-term" label="Term" required error={errors.termId?.message}>
            {(a) => <Select {...a} value={st.termId} onChange={(e) => { st.setTermId(e.target.value); setValue('termId', e.target.value) }}>{st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}
          </Field>
        </div>
        <Field id="as-classes" label="Classes taking part" hint="Candidates can be derived from these classes, with individual overrides added later.">
          {() => <SectionCheckboxes options={sectionOptions} value={classSectionIds} onChange={(next) => setValue('classSectionIds', next)} />}
        </Field>
      </form>
    </Modal>
  )
}

export function AssessmentsPage() {
  const slug = useAuth((s) => s.tenantSlug)!
  const { has } = usePermissions()
  const run = useRun()
  const refresh = useRefresh()
  const navigate = useNavigate()
  const toast = useToasts((s) => s.push)
  const branchId = useWorkspace((s) => s.activeBranchId)
  const copyPublicLink = async () => {
    const qs = branchId ? `?branchId=${encodeURIComponent(branchId)}` : ''
    const url = `${window.location.origin}/${slug}/public/assessments${qs}`
    try { await navigator.clipboard.writeText(url); toast('Public assessment link copied.', 'ok'); return } catch {}
    window.prompt('Copy public link', url)
  }
  const st = useSessionTerm()
  const { options: sectionOptions } = useSectionOptions()
  const [academicSessionId, setAcademicSessionId] = useState('')
  const [termId, setTermId] = useState('')
  const [type, setType] = useState('')
  const [status, setStatus] = useState('')
  const [classSectionId, setClassSectionId] = useState('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [search, setSearch] = useState('')
  const [createOpen, setCreateOpen] = useState(false)
  const [toDelete, setToDelete] = useState<AssessmentSummaryResponse | null>(null)
  const remove = useDeleteAssessment()

  useEffect(() => { setAcademicSessionId(st.sessionId) }, [st.sessionId])
  useEffect(() => { setTermId(st.termId) }, [st.termId])

  const params = { ...(academicSessionId ? { academicSessionId } : {}), ...(termId ? { termId } : {}) }
  const list = useListAssessments(params)
  const rows = useMemo(() => {
    const q = search.trim().toLowerCase()
    return [...(list.data ?? [])]
      .filter((a) => !type || a.assessmentType === type)
      .filter((a) => !status || (status === 'PUBLISHED' ? !!a.activeVersionId : status === 'DRAFT' ? !!a.draftVersionId && !a.activeVersionId : !a.activeVersionId && !a.draftVersionId))
      .filter((a) => !classSectionId || (a.classSections ?? []).some((c) => c.id === classSectionId))
      .filter((a) => !from || isoDate(a.endDate) >= from)
      .filter((a) => !to || isoDate(a.startDate) <= to)
      .filter((a) => !q || (a.name ?? '').toLowerCase().includes(q))
      .sort((a, b) => isoDate(b.startDate).localeCompare(isoDate(a.startDate)))
  }, [list.data, type, status, classSectionId, from, to, search])

  const copyAssessmentLink = async (a: AssessmentSummaryResponse) => {
    const qs = new URLSearchParams()
    if (branchId) qs.set('branchId', branchId)
    if (a.academicSessionId) qs.set('sessionId', a.academicSessionId)
    if (a.termId) qs.set('termId', a.termId)
    if (a.id) qs.set('assessmentId', a.id)
    const url = `${window.location.origin}/${slug}/public/assessments${qs.toString() ? `?${qs}` : ''}`
    try { await navigator.clipboard.writeText(url); toast('Public assessment link copied.', 'ok'); return } catch {}
    window.prompt('Copy public link', url)
  }

  const columns: Column<AssessmentSummaryResponse>[] = [
    {
      header: 'Assessment', primary: true,
      cell: (a) => (
        <div>
          <Link to={`/${slug}/academics/assessments/${a.id}` as never} className="font-medium text-ink hover:text-brand">{a.name ?? 'Assessment'}</Link>
          <p className="text-xs text-ink-3">{label(a.assessmentType)} · {a.academicSessionName ?? '-'} · {a.termName ?? '-'}</p>
        </div>
      ),
    },
    { header: 'Dates', cell: (a) => <span className="whitespace-nowrap">{prettyDate(a.startDate)}{isoDate(a.endDate) !== isoDate(a.startDate) ? ` – ${prettyDate(a.endDate)}` : ''}</span> },
    { header: 'Classes', cell: (a) => <span className="line-clamp-2 max-w-[16rem] text-ink-2">{(a.classSections ?? []).map((c) => c.name).filter(Boolean).join(', ') || '-'}</span> },
    { header: 'Status', cell: (a) => <Badge tone={publicationTone(a.activeVersionId, a.draftVersionId)}>{publicationLabel(a.activeVersionId, a.draftVersionId)}</Badge> },
    {
      header: '', className: 'w-10 text-right',
      cell: (a) => <RowMenu label={a.name ?? 'assessment'} actions={[
        { label: 'Open assessment', onSelect: () => void navigate({ to: `/${slug}/academics/assessments/${a.id}` as never }) },
        { label: 'Copy public link', onSelect: () => void copyAssessmentLink(a) },
        { label: 'Delete assessment', danger: true, separatorBefore: true, hidden: !has('ASSESSMENT_DELETE') || !!a.activeVersionId, onSelect: () => setToDelete(a) },
      ]} />,
    },
  ]

  return (
    <>
      <PageHeader title="Assessments & examinations" description="Quizzes, tests and examinations with their sessions, candidates and invigilators."
        actions={<div className="flex items-center gap-2"><Button variant="secondary" onClick={() => void copyPublicLink()}><Share2 className="h-4 w-4" aria-hidden />Copy public link</Button>{has('ASSESSMENT_CREATE') ? <Button onClick={() => setCreateOpen(true)}><Plus className="h-4 w-4" aria-hidden />New assessment</Button> : null}</div>} />

      <div className="mb-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <div><label htmlFor="as-filter-session" className="mb-1 block text-xs font-medium text-ink-2">Session</label>
          <Select id="as-filter-session" value={academicSessionId} onChange={(e) => { setAcademicSessionId(e.target.value); st.setSessionId(e.target.value) }}>
            <option value="">All sessions</option>
            {st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
          </Select></div>
        <div><label htmlFor="as-filter-term" className="mb-1 block text-xs font-medium text-ink-2">Term</label>
          <Select id="as-filter-term" value={termId} onChange={(e) => { setTermId(e.target.value); st.setTermId(e.target.value) }}>
            <option value="">All terms</option>
            {st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
          </Select></div>
        <div><label htmlFor="as-filter-type" className="mb-1 block text-xs font-medium text-ink-2">Type</label>
          <Select id="as-filter-type" value={type} onChange={(e) => setType(e.target.value)}>
            <option value="">Any type</option>
            {ASSESSMENT_TYPES.map((t) => <option key={t} value={t}>{label(t)}</option>)}
          </Select></div>
        <div><label htmlFor="as-filter-status" className="mb-1 block text-xs font-medium text-ink-2">Publication</label>
          <Select id="as-filter-status" value={status} onChange={(e) => setStatus(e.target.value)}>
            <option value="">Any status</option>
            <option value="PUBLISHED">Published</option>
            <option value="DRAFT">Draft only</option>
            <option value="NONE">No version</option>
          </Select></div>
        <div><label htmlFor="as-filter-class" className="mb-1 block text-xs font-medium text-ink-2">Class section</label>
          <Select id="as-filter-class" value={classSectionId} onChange={(e) => setClassSectionId(e.target.value)}>
            <option value="">All classes</option>
            {sectionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
          </Select></div>
        <div><label htmlFor="as-filter-from" className="mb-1 block text-xs font-medium text-ink-2">On or after</label>
          <Input id="as-filter-from" type="date" value={from} onChange={(e) => setFrom(e.target.value)} /></div>
        <div><label htmlFor="as-filter-to" className="mb-1 block text-xs font-medium text-ink-2">On or before</label>
          <Input id="as-filter-to" type="date" value={to} onChange={(e) => setTo(e.target.value)} /></div>
        <div><label htmlFor="as-filter-search" className="mb-1 block text-xs font-medium text-ink-2">Search</label>
          <Input id="as-filter-search" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Assessment name" /></div>
      </div>

      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title={list.data?.length ? 'No assessments match these filters' : 'No assessments yet'} description={list.data?.length ? 'Try clearing a filter.' : 'Create an assessment, then add its sessions.'} />
        : <DataTable columns={columns} rows={rows} rowKey={(a) => a.id ?? ''} loading={list.isPending} />}

      <CreateDialog open={createOpen} onOpenChange={setCreateOpen} />
      <ConfirmDialog
        open={!!toDelete} onOpenChange={(o) => !o && setToDelete(null)} danger
        title={`Delete ${toDelete?.name ?? 'this assessment'}?`}
        description="Its draft sessions and candidate lists are removed. Assessments with published versions are kept for history and cannot be deleted."
        confirmLabel="Delete assessment"
        onConfirm={async () => {
          if (!toDelete?.id) return
          await run(async () => { await remove.mutateAsync({ assessmentId: toDelete.id! }); await refresh(getListAssessmentsQueryKey()) }, 'Assessment deleted.')
        }}
      />
    </>
  )
}
