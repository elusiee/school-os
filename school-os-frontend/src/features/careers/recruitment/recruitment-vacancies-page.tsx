import { useCallback, useEffect, useMemo, useState, type ChangeEvent, type FormEvent } from 'react'
import { useNavigate, useSearch } from '@tanstack/react-router'
import { recruitmentApi, type SchoolVacancy } from '../recruitment-api'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Textarea } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { Skeleton } from '@/components/ui/primitives'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { scope } from '@/lib/tenant/scope'
import { useToasts } from '@/stores/toast'
import { ApiError } from '@/lib/api/errors'
import { cn } from '@/lib/utils'

const empty = {
  title: '',
  department: '',
  jobCategory: '',
  employmentType: 'FULL_TIME',
  workMode: 'ON_SITE',
  location: '',
  summary: '',
  description: '',
  requirements: '',
  responsibilities: '',
  closesAtLocal: '' as string,
}

const EMPLOYMENT_TYPES = ['FULL_TIME', 'PART_TIME', 'CONTRACT', 'TEMPORARY', 'INTERNSHIP'] as const
const WORK_MODES = ['ON_SITE', 'HYBRID', 'REMOTE'] as const

type VacStatus = 'ALL' | 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'ARCHIVED'

function statusTone(status: string) {
  if (status === 'PUBLISHED') return 'ok' as const
  if (status === 'DRAFT') return 'warn' as const
  return 'neutral' as const
}

function toLocalInput(iso?: string | null) {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function localToIso(local: string) {
  if (!local) return undefined
  const d = new Date(local)
  if (Number.isNaN(d.getTime())) return undefined
  return d.toISOString()
}

function fieldErrorsMap(err: unknown) {
  if (err instanceof ApiError) return err.fieldErrors
  return {}
}

export function RecruitmentVacanciesPage() {
  const navigate = useNavigate()
  const { hasAny } = usePermissions()
  const canManage = hasAny(['CAREER_VACANCY_MANAGE'])
  const canAllCampuses = hasAny(['CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES'])
  const { push } = useToasts()
  const search = useSearch({ strict: false }) as {
    q?: string
    status?: string
    employmentType?: string
    page?: string
    size?: string
    scope?: string
  }

  const q = typeof search.q === 'string' ? search.q : ''
  const status = (typeof search.status === 'string' && search.status) ? search.status : 'ALL'
  const employmentType = typeof search.employmentType === 'string' ? search.employmentType : 'ALL'
  const page = Math.max(0, parseInt(typeof search.page === 'string' ? search.page : '0', 10) || 0)
  const size = Math.min(50, Math.max(5, parseInt(typeof search.size === 'string' ? search.size : '20', 10) || 20))

  const recruitmentScope = useMemo(() => {
    const s = search.scope === 'ALL_CAMPUSES' ? 'ALL_CAMPUSES' : 'CURRENT_BRANCH'
    return s
  }, [search.scope])

  useEffect(() => {
    scope.setRecruitmentScope(canAllCampuses ? recruitmentScope : 'CURRENT_BRANCH')
    return () => { scope.setRecruitmentScope('CURRENT_BRANCH') }
  }, [recruitmentScope, canAllCampuses])

  const [items, setItems] = useState<SchoolVacancy[]>([])
  const [totalItems, setTotalItems] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<unknown>(null)
  const [form, setForm] = useState<typeof empty>(empty)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [saving, setSaving] = useState(false)
  const [editingId, setEditingId] = useState<string | null>(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const params: Record<string, unknown> = { page, size }
      if (q.trim()) params.q = q.trim()
      if (status !== 'ALL') params.status = status
      // backend may ignore employmentType filter; still pass q+status as supported by list
      const res = await recruitmentApi.listVacancies(params)
      let filtered = res.items
      if (employmentType !== 'ALL') filtered = filtered.filter((v) => v.employmentType === employmentType)
      setItems(filtered)
      setTotalItems(employmentType === 'ALL' ? res.totalItems : filtered.length)
      setTotalPages(employmentType === 'ALL' ? res.totalPages : Math.ceil(filtered.length / size) || 1)
    } catch (e) {
      setError(e)
    } finally {
      setLoading(false)
    }
  }, [page, size, q, status, employmentType])

  useEffect(() => { void load() }, [load])

  const updateSearch = (patch: Record<string, string | undefined>) => {
    navigate({
      to: '.',
      search: (prev: Record<string, unknown>) => {
        const next = { ...prev, ...patch }
        if (next.q === '') delete next.q
        if (next.status === 'ALL' || next.status === undefined) delete next.status
        if (next.employmentType === 'ALL' || next.employmentType === undefined) delete next.employmentType
        if (next.page === '0' || next.page === undefined) delete next.page
        if (next.size === '20' || next.size === undefined) delete next.size
        if (next.scope === 'CURRENT_BRANCH' || next.scope === undefined) delete next.scope
        Object.keys(next).forEach((k) => { if (next[k] === '' || next[k] == null) delete next[k] })
        return next as never
      },
      replace: true,
    })
  }

  const startEdit = (v: SchoolVacancy) => {
    setEditingId(v.id)
    setForm({
      title: v.title ?? '',
      department: v.department ?? '',
      jobCategory: v.jobCategory ?? '',
      employmentType: v.employmentType ?? 'FULL_TIME',
      workMode: v.workMode ?? 'ON_SITE',
      location: v.location ?? '',
      summary: v.summary ?? '',
      description: v.description ?? '',
      requirements: v.requirements ?? '',
      responsibilities: v.responsibilities ?? '',
      closesAtLocal: toLocalInput(v.closesAt),
    })
    setFieldErrors({})
  }

  const cancelEdit = () => {
    setEditingId(null)
    setForm(empty)
    setFieldErrors({})
  }

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (!canManage) return
    setSaving(true)
    setError(null)
    setFieldErrors({})
    try {
      const branchId = scope.getBranchId()
      const payload: Record<string, unknown> = {
        title: form.title.trim(),
        department: form.department.trim() || null,
        jobCategory: form.jobCategory.trim() || null,
        employmentType: form.employmentType,
        workMode: form.workMode || null,
        location: form.location.trim() || null,
        summary: form.summary.trim() || null,
        description: form.description,
        requirements: form.requirements.trim() || null,
        responsibilities: form.responsibilities.trim() || null,
        closesAt: localToIso(form.closesAtLocal) ?? null,
        branchId: branchId || null,
      }
      if (editingId) {
        await recruitmentApi.updateVacancy(editingId, payload)
        push('Vacancy updated.', 'ok')
      } else {
        await recruitmentApi.createVacancy(payload)
        push('Vacancy created as draft.', 'ok')
      }
      cancelEdit()
      await load()
    } catch (err) {
      setError(err)
      if (err instanceof ApiError && Object.keys(err.fieldErrors).length) {
        setFieldErrors(err.fieldErrors)
      }
    } finally {
      setSaving(false)
    }
  }

  const act = async (fn: () => Promise<unknown>, successMessage?: string) => {
    setError(null)
    try {
      await fn()
      if (successMessage) push(successMessage, 'ok')
      await load()
    } catch (e) {
      setError(e)
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Recruitment vacancies"
        description="Create, edit, and manage job vacancies. Use the recruitment scope when viewing whole-school records."
      />

      <Card className="p-5">
        <div className="mb-4 space-y-2">
          <div className="text-sm font-medium text-ink">Recruitment scope</div>
          <p className="text-xs text-ink-3">“All Campuses” is only available with school-wide recruitment permission and never infers access from a cleared branch.</p>
          <div className="flex flex-wrap gap-2">
            <Button
              type="button"
              size="sm"
              variant={recruitmentScope === 'CURRENT_BRANCH' ? 'primary' : 'secondary'}
              onClick={() => updateSearch({ scope: 'CURRENT_BRANCH', page: '0' })}
            >
              Current branch
            </Button>
            {canAllCampuses && (
              <Button
                type="button"
                size="sm"
                variant={recruitmentScope === 'ALL_CAMPUSES' ? 'primary' : 'secondary'}
                onClick={() => updateSearch({ scope: 'ALL_CAMPUSES', page: '0' })}
              >
                All campuses
              </Button>
            )}
          </div>
        </div>
      </Card>

      {canManage ? (
        <Card className="p-5">
          <div className="mb-4">
            <h2 className="text-base font-semibold text-ink">{editingId ? 'Edit vacancy' : 'Create vacancy'}</h2>
            <p className="mt-1 text-sm text-ink-2">
              {editingId ? 'Update draft or published vacancy details as allowed.' : 'New vacancies are saved as drafts until you publish them.'}
            </p>
          </div>
          <form onSubmit={(e) => void onSubmit(e)} className="space-y-4">
            <div className="grid gap-4 md:grid-cols-2">
              <Field id="vac-title" label="Title" required error={fieldErrors.title}>
                {(a) => <Input {...a} placeholder="e.g. Mathematics Teacher" value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} />}
              </Field>
              <Field id="vac-department" label="Department" error={fieldErrors.department}>
                {(a) => <Input {...a} placeholder="e.g. Academics" value={form.department} onChange={(e) => setForm({ ...form, department: e.target.value })} />}
              </Field>
              <Field id="vac-category" label="Job category" error={fieldErrors.jobCategory}>
                {(a) => <Input {...a} placeholder="e.g. Teaching, IT, HR" value={form.jobCategory} onChange={(e) => setForm({ ...form, jobCategory: e.target.value })} />}
              </Field>
              <Field id="vac-employment" label="Employment type" required error={fieldErrors.employmentType}>
                {(a) => (
                  <select {...a} className="h-10 w-full rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={form.employmentType} onChange={(e: ChangeEvent<HTMLSelectElement>) => setForm({ ...form, employmentType: e.target.value })}>
                    {EMPLOYMENT_TYPES.map((t) => <option key={t} value={t}>{t.replace(/_/g, ' ')}</option>)}
                  </select>
                )}
              </Field>
              <Field id="vac-workmode" label="Work mode" error={fieldErrors.workMode}>
                {(a) => (
                  <select {...a} className="h-10 w-full rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={form.workMode} onChange={(e: ChangeEvent<HTMLSelectElement>) => setForm({ ...form, workMode: e.target.value })}>
                    {WORK_MODES.map((t) => <option key={t} value={t}>{t.replace(/_/g, ' ')}</option>)}
                  </select>
                )}
              </Field>
              <Field id="vac-location" label="Location" error={fieldErrors.location}>
                {(a) => <Input {...a} placeholder="e.g. Kigali" value={form.location} onChange={(e) => setForm({ ...form, location: e.target.value })} />}
              </Field>
              <Field id="vac-closes" label="Closes at" error={fieldErrors.closesAt}>
                {(a) => <Input {...a} type="datetime-local" value={form.closesAtLocal} onChange={(e) => setForm({ ...form, closesAtLocal: e.target.value })} />}
              </Field>
            </div>
            <Field id="vac-summary" label="Summary" error={fieldErrors.summary}>
              {(a) => <Input {...a} placeholder="Short summary shown in vacancy listings" value={form.summary} onChange={(e) => setForm({ ...form, summary: e.target.value })} />}
            </Field>
            <Field id="vac-description" label="Description" required error={fieldErrors.description}>
              {(a) => <Textarea {...a} rows={5} placeholder="Describe the role..." value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />}
            </Field>
            <Field id="vac-requirements" label="Requirements" error={fieldErrors.requirements}>
              {(a) => <Textarea {...a} rows={4} placeholder="List qualifications and requirements..." value={form.requirements} onChange={(e) => setForm({ ...form, requirements: e.target.value })} />}
            </Field>
            <Field id="vac-responsibilities" label="Responsibilities" error={fieldErrors.responsibilities}>
              {(a) => <Textarea {...a} rows={4} placeholder="List key responsibilities..." value={form.responsibilities} onChange={(e) => setForm({ ...form, responsibilities: e.target.value })} />}
            </Field>
            <div className="flex flex-wrap justify-end gap-2">
              {editingId && <Button type="button" variant="ghost" onClick={cancelEdit} disabled={saving}>Cancel</Button>}
              <Button type="submit" disabled={saving}>{saving ? 'Saving…' : editingId ? 'Save changes' : 'Create draft vacancy'}</Button>
            </div>
          </form>
        </Card>
      ) : null}

      <Card>
        <div className="border-b border-line px-5 py-4 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-base font-semibold text-ink">Vacancies</h2>
              <p className="mt-1 text-sm text-ink-2">Manage draft, published, closed, and archived vacancies.</p>
            </div>
            <div className="text-sm text-ink-3">{loading ? '…' : `${totalItems} result${totalItems === 1 ? '' : 's'}`}</div>
          </div>
          <div className="grid gap-3 md:grid-cols-4">
            <Input placeholder="Search…" value={q} onChange={(e: ChangeEvent<HTMLInputElement>) => updateSearch({ q: e.target.value || undefined, page: '0' })} aria-label="Search vacancies" />
            <select className="h-10 rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={status} onChange={(e: ChangeEvent<HTMLSelectElement>) => updateSearch({ status: e.target.value === 'ALL' ? undefined : e.target.value, page: '0' })} aria-label="Status filter">
              <option value="ALL">All statuses</option>
              <option value="DRAFT">Draft</option>
              <option value="PUBLISHED">Published</option>
              <option value="CLOSED">Closed</option>
              <option value="ARCHIVED">Archived</option>
            </select>
            <select className="h-10 rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={employmentType} onChange={(e: ChangeEvent<HTMLSelectElement>) => updateSearch({ employmentType: e.target.value === 'ALL' ? undefined : e.target.value, page: '0' })} aria-label="Employment type filter">
              <option value="ALL">All types</option>
              {EMPLOYMENT_TYPES.map((t) => <option key={t} value={t}>{t.replace(/_/g, ' ')}</option>)}
            </select>
            <select className="h-10 rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={String(size)} onChange={(e: ChangeEvent<HTMLSelectElement>) => updateSearch({ size: e.target.value, page: '0' })} aria-label="Page size">
              {[10, 20, 50].map((n) => <option key={n} value={String(n)}>{n} per page</option>)}
            </select>
          </div>
        </div>
        {loading ? (
          <div className="space-y-3 p-5">{[1, 2, 3].map((i) => <Skeleton key={i} className="h-14 w-full rounded-lg" />)}</div>
        ) : error ? (
          <div className="p-5"><ErrorState error={error} onRetry={() => void load()} /></div>
        ) : items.length === 0 ? (
          <div className="p-5"><EmptyState title="No vacancies found" description="Adjust filters or create a draft vacancy." /></div>
        ) : (
          <>
            <div className="divide-y divide-line">
              {items.map((v) => (
                <div key={v.id} className="flex flex-wrap items-center justify-between gap-4 px-5 py-4">
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <div className="font-medium text-ink">{v.title}</div>
                      <Badge tone={statusTone(v.status)}>{v.status}</Badge>
                      {v.branchName && <Badge tone="neutral">{v.branchName}</Badge>}
                      {recruitmentScope === 'ALL_CAMPUSES' && !v.branchId && <Badge tone="neutral">All campuses</Badge>}
                    </div>
                    <div className="text-sm text-ink-2">
                      {v.employmentType.replace(/_/g, ' ')}{v.jobCategory ? ` • ${v.jobCategory}` : ''}{v.location ? ` • ${v.location}` : ''}{v.department ? ` • ${v.department}` : ''}
                    </div>
                    <div className="text-xs text-ink-3">
                      Published: {v.publishedAt ? new Date(v.publishedAt).toLocaleString() : '—'} · Closes: {v.closesAt ? new Date(v.closesAt).toLocaleString() : '—'}
                    </div>
                  </div>
                  <div className="flex flex-wrap gap-2">
                    {canManage && (
                      <Button size="sm" variant="secondary" onClick={() => startEdit(v)}>Edit</Button>
                    )}
                    {canManage && v.status !== 'PUBLISHED' && v.status !== 'ARCHIVED' && (
                      <Button size="sm" variant="secondary" onClick={() => void act(() => recruitmentApi.publishVacancy(v.id), 'Vacancy published.')}>Publish</Button>
                    )}
                    {canManage && v.status === 'PUBLISHED' && (
                      <Button size="sm" variant="secondary" onClick={() => void act(() => recruitmentApi.closeVacancy(v.id), 'Vacancy closed.')}>Close</Button>
                    )}
                    {canManage && v.status !== 'ARCHIVED' && (
                      <Button size="sm" variant="ghost" onClick={() => void act(() => recruitmentApi.archiveVacancy(v.id), 'Vacancy archived.')}>Archive</Button>
                    )}
                  </div>
                </div>
              ))}
            </div>
            <div className={cn('flex flex-wrap items-center justify-between gap-3 border-t border-line px-5 py-4 text-sm text-ink-2')}>
              <span>Page {page + 1} of {Math.max(1, totalPages)}</span>
              <div className="flex gap-2">
                <Button size="sm" variant="secondary" disabled={page <= 0} onClick={() => updateSearch({ page: String(page - 1) })}>Previous</Button>
                <Button size="sm" variant="secondary" disabled={page + 1 >= totalPages} onClick={() => updateSearch({ page: String(page + 1) })}>Next</Button>
              </div>
            </div>
          </>
        )}
      </Card>
    </div>
  )
}
