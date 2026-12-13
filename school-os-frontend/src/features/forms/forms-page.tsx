import { useState } from 'react'
import { useNavigate } from '@tanstack/react-router'
import { ClipboardList, Plus } from 'lucide-react'
import { RowMenu } from '@/features/shared/actions'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { useToasts } from '@/stores/toast'
import { useAvailable, useListForm } from '@/lib/api/generated/endpoints/form-controller/form-controller'
import type { FormSummaryResponse } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { Card, Skeleton } from '@/components/ui/primitives'
import { Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { FormDialog } from './form-dialog'
import { FormAccessBadge, FormStatusBadge } from './status-badge'
import { audienceLabel, formSharePath } from './field-model'

export function FormsPage() {
  const { has } = usePermissions()
  const canManage = has('FORM_VIEW'), canFill = has('FORM_SUBMIT')
  const [tab, setTab] = useState<'manage' | 'available'>(canManage ? 'manage' : 'available')
  const [creating, setCreating] = useState(false)
  const slug = useAuth((s) => s.tenantSlug)!
  const navigate = useNavigate()
  const open = (id?: string) => id && navigate({ to: `/${slug}/forms/${id}` as never })
  const active = canManage && canFill ? tab : canManage ? 'manage' : 'available'

  return (
    <>
      <PageHeader title="Forms" description={canManage ? 'Surveys, event sign-ups and other forms people fill in.' : 'Forms your school would like you to fill in.'}
        actions={canManage && has('FORM_CREATE') ? <Button onClick={() => setCreating(true)}><Plus className="h-4 w-4" aria-hidden />New form</Button> : undefined} />
      {canManage && canFill && <div className="mb-4"><Tabs label="Forms" value={tab} onChange={setTab} tabs={[{ value: 'manage', label: 'All forms' }, { value: 'available', label: 'Available to fill in' }]} /></div>}
      {active === 'manage' ? <ManageList onOpen={open} /> : <AvailableList />}
      <FormDialog form={null} open={creating} onOpenChange={setCreating} onSaved={(f) => open(f.id)} />
    </>
  )
}

function ManageList({ onOpen }: { onOpen: (id?: string) => void }) {
  const { has } = usePermissions()
  const { dateTime } = useLocale()
  const slug = useAuth((s) => s.tenantSlug)!
  const branchId = useWorkspace((s) => s.activeBranchId)
  const toast = useToasts((s) => s.push)
  const navigate = useNavigate()
  const list = useListForm()
  const rows = list.data ?? []
  const go = (path: string) => navigate({ to: `/${slug}/${path}` as never })
  const copyShareLink = async (f: FormSummaryResponse) => {
    if (!f.id) return
    const isPublic = f.accessMode === 'PUBLIC'
    const url = `${window.location.origin}${formSharePath(slug, f.id, f.accessMode, branchId)}`
    try {
      await navigator.clipboard.writeText(url)
      toast(isPublic ? 'Public form link copied.' : 'Private form link copied. Respondents must sign in.', 'ok')
      return
    } catch {}
    window.prompt(isPublic ? 'Copy public link' : 'Copy private link (sign-in required)', url)
  }

  const columns: Column<FormSummaryResponse>[] = [
    { header: 'Form', primary: true, cell: (f) => <div><p className="font-medium text-ink">{f.title}</p>{f.description && <p className="line-clamp-1 text-xs text-ink-3">{f.description}</p>}</div> },
    { header: 'Status', cell: (f) => <FormStatusBadge status={f.status} /> },
    { header: 'Access & audience', cell: (f) => (
      <div className="space-y-0.5">
        <div className="flex flex-wrap items-center gap-1.5">
          <FormAccessBadge accessMode={f.accessMode} />
          <span className="text-xs text-ink-2">{audienceLabel(f)}</span>
        </div>
        {f.accessMode === 'PUBLIC' && f.audienceMode === 'SELECTED' && (
          <p className="text-[11px] text-ink-3">Public link overrides role restrictions</p>
        )}
      </div>
    ) },
    { header: 'Opens', cell: (f) => (f.opensAt ? dateTime(f.opensAt) : '-') },
    { header: 'Closes', cell: (f) => (f.closesAt ? dateTime(f.closesAt) : '-') },
    { header: '', className: 'w-10 text-right', cell: (f) => (
      <RowMenu label={f.title ?? 'form'} actions={[
        { label: 'Open', onSelect: () => onOpen(f.id) },
        { label: f.accessMode === 'PUBLIC' ? 'Copy public link' : 'Copy private link', onSelect: () => void copyShareLink(f) },
        { label: 'View responses', hidden: !has('FORM_SUBMISSION_VIEW'), onSelect: () => go(`forms/${f.id}/submissions`) },
        { label: 'Fill in', hidden: !has('FORM_SUBMIT') || f.status !== 'PUBLISHED', onSelect: () => go(`forms/${f.id}/fill`) },
      ]} />
    ) },
  ]
  if (list.isError) return <ErrorState error={list.error} onRetry={() => list.refetch()} />
  if (!list.isPending && rows.length === 0) return <EmptyState title="No forms yet" description={has('FORM_CREATE') ? 'Create your first form. It starts as a draft, so nobody sees it until you publish it.' : undefined} />
  return <DataTable columns={columns} rows={rows} rowKey={(f) => f.id ?? f.slug ?? ''} loading={list.isPending} onRowClick={(f) => onOpen(f.id)} rowLabel={(f) => `Open ${f.title}`} />
}

function AvailableList() {
  const { dateTime } = useLocale()
  const slug = useAuth((s) => s.tenantSlug)!
  const navigate = useNavigate()
  const list = useAvailable()
  const rows = list.data ?? []
  if (list.isError) return <ErrorState error={list.error} onRetry={() => list.refetch()} />
  if (list.isPending) return <div className="space-y-3"><Skeleton className="h-20 w-full" /><Skeleton className="h-20 w-full" /></div>
  if (rows.length === 0) return <EmptyState title="Nothing to fill in right now" description="When your school opens a form for you, it will show up here." />
  return (
    <ul className="space-y-3">
      {rows.map((f) => (
        <li key={f.id}>
          <Card className="flex flex-wrap items-center gap-3 p-4">
            <div className="rounded-full bg-surface-2 p-2.5 text-ink-3"><ClipboardList className="h-5 w-5" aria-hidden /></div>
            <div className="min-w-0 flex-1">
              <p className="font-medium text-ink">{f.title}</p>
              {f.description && <p className="line-clamp-2 text-sm text-ink-2">{f.description}</p>}
              {f.closesAt && <p className="mt-0.5 text-xs text-ink-3">Open until {dateTime(f.closesAt)}</p>}
            </div>
            <Button onClick={() => navigate({ to: `/${slug}/forms/${f.id}/fill` as never })}>Fill in</Button>
          </Card>
        </li>
      ))}
    </ul>
  )
}
