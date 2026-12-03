import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from '@tanstack/react-router'
import { keepPreviousData } from '@tanstack/react-query'
import { Filter, Plus, Search, Upload, X } from 'lucide-react'
import { EnrollDialog } from './enroll-dialog'
import { BulkUploadDialog } from './bulk-upload-dialog'
import { ENROLLMENT_STATUSES, EnrollmentBadge, FEE_STATUSES, statusLabel } from './status'
import { useSectionOptions } from '@/features/academics/options'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { api } from '@/lib/api/client'
import { usePlan } from '@/lib/api/subscription'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { useAuth } from '@/stores/auth'
import { useDebounced } from '@/hooks/use-debounced'
import { fullName } from '@/lib/format'
import { getLoadDirectoryQueryKey, useLoadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import type { StudentProfileResponse as StudentProfile, StudentSearchCriteria } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { ConfirmDialog } from '@/components/ui/dialog'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'

const PAGE_SIZE = 20
interface Filters { search: string; classSectionId: string; enrollmentStatus: string; financialStatus: string; hasLinkedParent: '' | 'true' | 'false'; admissionDateFrom: string; admissionDateTo: string }
const EMPTY: Filters = { search: '', classSectionId: '', enrollmentStatus: '', financialStatus: '', hasLinkedParent: '', admissionDateFrom: '', admissionDateTo: '' }
type StudentRow = StudentProfile & { isArchived?: boolean }

export function StudentsPage() {
  const slug = useAuth((s) => s.tenantSlug)!
  const navigate = useNavigate()
  const { has } = usePermissions()
  const plan = usePlan()
  const { date } = useLocale()
  const [filters, setFilters] = useState<Filters>(EMPTY)
  const [page, setPage] = useState(0)
  const [more, setMore] = useState(false)
  const [enrollOpen, setEnrollOpen] = useState(false)
  const [bulkOpen, setBulkOpen] = useState(false)
  const [archiving, setArchiving] = useState<{ kind: 'archive' | 'restore'; student: StudentRow } | null>(null)
  const run = useRun(), refresh = useRefresh()
  const sections = useSectionOptions()
  const debouncedSearch = useDebounced(filters.search)

  useEffect(() => setPage(0), [debouncedSearch, filters.classSectionId, filters.enrollmentStatus, filters.financialStatus, filters.hasLinkedParent, filters.admissionDateFrom, filters.admissionDateTo])

  const criteria = useMemo<StudentSearchCriteria>(() => ({
    nameOrId: debouncedSearch.trim() || undefined,
    classSectionId: filters.classSectionId || undefined,
    enrollmentStatus: filters.enrollmentStatus || undefined,
    financialStatus: filters.financialStatus || undefined,
    hasLinkedParent: filters.hasLinkedParent === '' ? undefined : filters.hasLinkedParent === 'true',
    admissionDateFrom: filters.admissionDateFrom || undefined,
    admissionDateTo: filters.admissionDateTo || undefined,
  }), [debouncedSearch, filters])

  const q = useLoadDirectory({ criteria, page, size: PAGE_SIZE }, { query: { placeholderData: keepPreviousData } })
  const set = <K extends keyof Filters>(k: K, v: Filters[K]) => setFilters((f) => ({ ...f, [k]: v }))
  const active = Object.entries(filters).filter(([k, v]) => k !== 'search' && v !== '')
  const filtered = active.length > 0 || filters.search.trim() !== ''
  const sectionName = (id: string) => sections.options.find((o) => o.value === id)?.label ?? 'Selected class'

  const columns: Column<StudentRow>[] = [
    { header: 'Student', primary: true, cell: (s) => <div><p className="font-medium text-ink">{fullName(s)}</p><p className="font-mono text-xs text-ink-3">{s.admissionNumber}</p></div> },
    { header: 'Gender', cell: (s) => (s.gender ? statusLabel(s.gender) : '-') },
    { header: 'Status', cell: (s) => <div className="flex gap-1"><EnrollmentBadge status={s.enrollmentStatus} />{s.isArchived && <span className="rounded-full bg-surface-2 px-2 py-0.5 text-xs text-ink-3">Archived</span>}</div> },
    { header: 'Admitted', cell: (s) => date(s.admissionDate) },
    { header: '', className: 'w-10 text-right', cell: (s) => <RowMenu label={fullName(s)} actions={[
      { label: 'Archive student', danger: true, hidden: !has('STUDENT_DELETE') || !!s.isArchived, onSelect: () => setArchiving({ kind: 'archive', student: s }) },
      { label: 'Restore student', hidden: !has('STUDENT_UPDATE') || !s.isArchived, onSelect: () => setArchiving({ kind: 'restore', student: s }) },
    ]} /> },
  ]

  return (
    <>
      <PageHeader
        title="Students" description="Everyone enrolled in this branch. Search, filter and open a student to see their profile."
        actions={<>
          {has('STUDENT_CREATE') && plan.allows(ENTITLEMENTS.STUDENT_BULK_IMPORT) && !plan.atLimit(ENTITLEMENTS.MAX_STUDENTS) && <Button variant="secondary" onClick={() => setBulkOpen(true)}><Upload className="h-4 w-4" aria-hidden />Bulk upload</Button>}
          {has('STUDENT_CREATE') && plan.allows(ENTITLEMENTS.ADMISSIONS) && !plan.atLimit(ENTITLEMENTS.MAX_STUDENTS) && <Button onClick={() => setEnrollOpen(true)}><Plus className="h-4 w-4" aria-hidden />Enroll student</Button>}
        </>}
      />
      {has('STUDENT_CREATE') && (plan.atLimit(ENTITLEMENTS.MAX_STUDENTS) || !plan.allows(ENTITLEMENTS.STUDENT_BULK_IMPORT) || !plan.allows(ENTITLEMENTS.ADMISSIONS)) && (
        <p className="mb-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">
          {plan.atLimit(ENTITLEMENTS.MAX_STUDENTS)
            ? 'Your plan’s student limit has been reached. Upgrade to enroll more students.'
            : !plan.allows(ENTITLEMENTS.ADMISSIONS)
              ? 'Admissions are not included in your plan. Upgrade to enroll new students.'
              : 'Bulk student import is not included in your plan. Upgrade to unlock it.'}
        </p>
      )}

      <form role="search" aria-label="Filter students" onSubmit={(e) => e.preventDefault()} className="mb-4 space-y-3">
        <div className="grid gap-3 md:grid-cols-[1.5fr_1fr_1fr_1fr_auto]">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-ink-3" aria-hidden />
            <Input aria-label="Search by name or admission number" placeholder="Search name or admission number" className="pl-9" value={filters.search} onChange={(e) => set('search', e.target.value)} />
          </div>
          <Select aria-label="Class section" value={filters.classSectionId} onChange={(e) => set('classSectionId', e.target.value)} placeholder="All classes">{sections.options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>
          <Select aria-label="Enrollment status" value={filters.enrollmentStatus} onChange={(e) => set('enrollmentStatus', e.target.value)} placeholder="Any status">{ENROLLMENT_STATUSES.map((s) => <option key={s} value={s}>{statusLabel(s)}</option>)}</Select>
          <Select aria-label="Fee status" value={filters.financialStatus} onChange={(e) => set('financialStatus', e.target.value)} placeholder="Any fee status">{FEE_STATUSES.map((s) => <option key={s} value={s}>{statusLabel(s)}</option>)}</Select>
          <Button type="button" variant="secondary" aria-expanded={more} onClick={() => setMore((m) => !m)}><Filter className="h-4 w-4" aria-hidden />More</Button>
        </div>
        {more && (
          <div className="grid gap-3 rounded-xl border border-line bg-surface p-3 sm:grid-cols-3">
            <label className="text-sm text-ink-2">Parent linked<Select className="mt-1" value={filters.hasLinkedParent} onChange={(e) => set('hasLinkedParent', e.target.value as Filters['hasLinkedParent'])} placeholder="Either"><option value="true">Has a linked parent</option><option value="false">No linked parent</option></Select></label>
            <label className="text-sm text-ink-2">Admitted from<Input className="mt-1" type="date" value={filters.admissionDateFrom} max={filters.admissionDateTo || undefined} onChange={(e) => set('admissionDateFrom', e.target.value)} /></label>
            <label className="text-sm text-ink-2">Admitted to<Input className="mt-1" type="date" value={filters.admissionDateTo} min={filters.admissionDateFrom || undefined} onChange={(e) => set('admissionDateTo', e.target.value)} /></label>
          </div>
        )}
        {filtered && (
          <div className="flex flex-wrap items-center gap-2 text-sm" aria-label="Active filters">
            <span className="text-ink-3">Filtering by:</span>
            {filters.search.trim() && <Chip onClear={() => set('search', '')}>“{filters.search.trim()}”</Chip>}
            {filters.classSectionId && <Chip onClear={() => set('classSectionId', '')}>{sectionName(filters.classSectionId)}</Chip>}
            {filters.enrollmentStatus && <Chip onClear={() => set('enrollmentStatus', '')}>{statusLabel(filters.enrollmentStatus)}</Chip>}
            {filters.financialStatus && <Chip onClear={() => set('financialStatus', '')}>Fees: {statusLabel(filters.financialStatus)}</Chip>}
            {filters.hasLinkedParent && <Chip onClear={() => set('hasLinkedParent', '')}>{filters.hasLinkedParent === 'true' ? 'Parent linked' : 'No parent linked'}</Chip>}
            {(filters.admissionDateFrom || filters.admissionDateTo) && <Chip onClear={() => setFilters((f) => ({ ...f, admissionDateFrom: '', admissionDateTo: '' }))}>Admitted {filters.admissionDateFrom ? date(filters.admissionDateFrom) : '…'} to {filters.admissionDateTo ? date(filters.admissionDateTo) : '…'}</Chip>}
            <button type="button" onClick={() => setFilters(EMPTY)} className="font-medium text-brand hover:underline">Clear all</button>
          </div>
        )}
      </form>

      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : !q.isPending && (q.data?.content?.length ?? 0) === 0 ? (
          <EmptyState title={filtered ? 'No students match these filters' : 'No students yet'} description={filtered ? 'Try removing a filter or searching for something else.' : 'Enroll your first student, or upload a whole class at once.'}
            action={filtered ? <Button variant="secondary" onClick={() => setFilters(EMPTY)}>Clear filters</Button> : has('STUDENT_CREATE') && plan.allows(ENTITLEMENTS.ADMISSIONS) && !plan.atLimit(ENTITLEMENTS.MAX_STUDENTS) ? <Button onClick={() => setEnrollOpen(true)}><Plus className="h-4 w-4" aria-hidden />Enroll student</Button> : undefined} />
        ) : (
          <>
            <div className={q.isPlaceholderData ? 'opacity-60 transition-opacity' : ''} aria-busy={q.isFetching}>
              <DataTable columns={columns} rows={(q.data?.content ?? []) as StudentRow[]} rowKey={(s) => s.id ?? s.admissionNumber ?? ''} loading={q.isPending}
                onRowClick={(s) => s.id && navigate({ to: `/${slug}/students/${s.id}` as never })} rowLabel={(s) => `Open ${fullName(s)}`} />
            </div>
            <Pagination page={page} meta={q.data?.page} size={PAGE_SIZE} onPage={setPage} />
          </>
        )}

      <EnrollDialog open={enrollOpen} onOpenChange={setEnrollOpen} onEnrolled={(id) => id && navigate({ to: `/${slug}/students/${id}` as never })} />
      <BulkUploadDialog open={bulkOpen} onOpenChange={setBulkOpen} />
      <ConfirmDialog open={!!archiving} onOpenChange={(o) => !o && setArchiving(null)} danger={archiving?.kind === 'archive'}
        title={archiving?.kind === 'archive' ? `Archive ${archiving ? fullName(archiving.student) : ''}?` : `Restore ${archiving ? fullName(archiving.student) : ''}?`}
        confirmLabel={archiving?.kind === 'archive' ? 'Archive student' : 'Restore student'}
        description="Archived students are hidden from active lists. Their enrollment history, results and bills are kept."
        onConfirm={async () => {
          if (!archiving?.student.id) return
          await run(async () => {
            if (archiving.kind === 'archive') await api.post(`/students/${archiving.student.id}/archive`)
            else await api.post(`/students/${archiving.student.id}/restore`)
            await refresh(getLoadDirectoryQueryKey({ criteria, page, size: PAGE_SIZE }))
          }, archiving.kind === 'archive' ? 'Student archived.' : 'Student restored.')
        }} />
    </>
  )
}

function Chip({ children, onClear }: { children: React.ReactNode; onClear: () => void }) {
  return <span className="inline-flex items-center gap-1 rounded-full bg-brand-soft py-0.5 pl-2.5 pr-1 text-xs font-medium text-brand">{children}<button type="button" onClick={onClear} aria-label="Remove filter" className="rounded-full p-0.5 hover:bg-brand/10"><X className="h-3 w-3" /></button></span>
}
