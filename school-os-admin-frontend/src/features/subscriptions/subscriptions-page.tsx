import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  Plus,
  Search,
  XCircle,
  PauseCircle,
  PlayCircle,
  Eye,
  CheckCircle2,
} from 'lucide-react'
import {
  useProvisionSubscription,
  useActivateSubscription,
  useSuspendSubscription,
  useResumeSubscription,
  useCancelSubscription,
  useGetById,
} from '@/lib/api/generated/endpoints/platform-subscription-manager-controller/platform-subscription-manager-controller'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import { useGetAllPlans } from '@/lib/api/generated/endpoints/platform-plan-manager-controller/platform-plan-manager-controller'
import { useGetByOrganizationId1 } from '@/lib/api/generated/endpoints/platform-payment-manager-controller/platform-payment-manager-controller'
import { useGetPlatformLogs } from '@/lib/api/generated/endpoints/platform-audit-log-controller/platform-audit-log-controller'
import { useGetUsageByOrganization } from '@/lib/api/generated/endpoints/platform-usage-analytics-controller/platform-usage-analytics-controller'
import type { PlatformSubscriptionCreateRequest } from '@/lib/api/generated/model'
import {
  invalidateCommercial,
  useAdminSubscriptions,
  useInstalments,
  useOverrides,
  commercialKeys,
  type AdminSubscription,
} from '@/lib/api/commercial'
import { listPlanResources } from '@/lib/api/subscription-billing'
import { useQueryClient } from '@tanstack/react-query'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { useCurrency } from '@/stores/currency'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'

const PAGE_SIZE = 20
const STATUSES = ['TRIAL', 'ACTIVE', 'PAST_DUE', 'SUSPENDED', 'CANCELLED', 'EXPIRED']

function statusTone(status?: string): 'ok' | 'warn' | 'danger' | 'neutral' | 'brand' {
  switch (status) {
    case 'ACTIVE': return 'ok'
    case 'TRIAL': return 'brand'
    case 'SUSPENDED':
    case 'PAST_DUE': return 'warn'
    case 'CANCELLED':
    case 'EXPIRED': return 'danger'
    default: return 'neutral'
  }
}

interface DetailSectionProps {
  title: string
  children: React.ReactNode
}

function DetailSection({ title, children }: DetailSectionProps) {
  return (
    <section className="space-y-2">
      <h4 className="text-xs font-semibold uppercase tracking-wide text-ink-3">{title}</h4>
      <div className="rounded-xl border border-line bg-surface-2 p-3 text-sm text-ink-2">{children}</div>
    </section>
  )
}

function Fact({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <div>
      <dt className="text-xs text-ink-3">{label}</dt>
      <dd className="text-sm text-ink">{value || '-'}</dd>
    </div>
  )
}

export function SubscriptionsPage() {
  const queryClient = useQueryClient()
  const formatCurrency = useCurrency((s) => s.format)
  const { has } = useAdminPermissions()
  const canManage = has('SUBSCRIPTION_MANAGE')
  const { push: toast } = useToasts()
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('ALL')
  const [planFilter, setPlanFilter] = useState('ALL')
  const [selectedOrgId, setSelectedOrgId] = useState(() => new URLSearchParams(window.location.search).get('organizationId') ?? 'ALL')
  const [page, setPage] = useState(0)
  const [provisionOpen, setProvisionOpen] = useState(false)
  const [detailSubId, setDetailSubId] = useState<string | null>(null)
  const [actionTarget, setActionTarget] = useState<{ sub: AdminSubscription; action: 'activate' | 'suspend' | 'resume' | 'cancel' } | null>(null)

  const filters = useMemo(() => ({
    ...(selectedOrgId !== 'ALL' ? { organizationId: selectedOrgId } : {}),
    ...(statusFilter !== 'ALL' ? { status: statusFilter } : {}),
    ...(planFilter !== 'ALL' ? { planId: planFilter } : {}),
  }), [selectedOrgId, statusFilter, planFilter])

  const listQuery = useAdminSubscriptions(filters)
  const { data: orgs } = useGetAll()
  const { data: plans } = useGetAllPlans()
  const orgMap = useMemo(() => new Map((orgs ?? []).map((o) => [o.id, o.name])), [orgs])
  const planMap = useMemo(() => new Map((plans ?? []).map((p) => [p.id, p.name])), [plans])

  const provisionMutation = useProvisionSubscription()
  const activateMutation = useActivateSubscription()
  const suspendMutation = useSuspendSubscription()
  const resumeMutation = useResumeSubscription()
  const cancelMutation = useCancelSubscription()

  const [form, setForm] = useState<PlatformSubscriptionCreateRequest>({ organizationId: '', planId: '', durationMonths: 12 })
  const [formError, setFormError] = useState<string | null>(null)

  const detailQuery = useGetById(detailSubId ?? '', { query: { enabled: !!detailSubId } })
  const detail = detailQuery.data as AdminSubscription | undefined
  const detailOrgId = detail?.organizationId
  const detailPlanId = detail?.planId
  const detailInstalments = useInstalments({ subscriptionId: detailSubId ?? '' }, { enabled: !!detailSubId })
  const detailPayments = useGetByOrganizationId1(detailOrgId ?? '', { query: { enabled: !!detailOrgId } })
  const detailOverrides = useOverrides(detailOrgId, !!detailOrgId)
  const detailAudit = useGetPlatformLogs({ organizationId: detailOrgId }, { query: { enabled: !!detailOrgId } })
  const detailUsage = useGetUsageByOrganization(detailOrgId ?? '', { query: { enabled: !!detailOrgId } })
  const detailResources = useQuery({
    queryKey: ['admin', 'plan-resources', detailPlanId],
    queryFn: () => listPlanResources(detailPlanId),
    enabled: !!detailPlanId,
  })

  const refresh = async () => {
    await invalidateCommercial()
    await queryClient.invalidateQueries({ queryKey: commercialKeys.subscriptions(filters) })
  }

  const handleProvisionSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!form.organizationId || !form.planId) {
      setFormError('Please select both a school organization and a pricing plan.')
      return
    }
    try {
      await provisionMutation.mutateAsync({ data: form })
      toast('Subscription provisioned successfully.', 'ok')
      await refresh()
      setProvisionOpen(false)
      setForm({ organizationId: '', planId: '', durationMonths: 12 })
      setFormError(null)
    } catch (err) {
      setFormError((err as Error)?.message ?? 'Failed to provision subscription.')
    }
  }

  const handleExecuteAction = async () => {
    if (!actionTarget?.sub.id) return
    const id = actionTarget.sub.id
    try {
      switch (actionTarget.action) {
        case 'activate': await activateMutation.mutateAsync({ id }); toast('Subscription activated.', 'ok'); break
        case 'suspend': await suspendMutation.mutateAsync({ id }); toast('Subscription suspended.', 'neutral'); break
        case 'resume': await resumeMutation.mutateAsync({ id }); toast('Subscription resumed.', 'ok'); break
        case 'cancel': await cancelMutation.mutateAsync({ id }); toast('Subscription cancelled.', 'danger'); break
      }
      await refresh()
      setActionTarget(null)
    } catch (err) {
      toast((err as Error)?.message ?? `Failed to ${actionTarget.action} subscription.`, 'danger')
    }
  }

  const filteredSubs = (listQuery.data ?? []).filter((s) => {
    if (!search) return true
    const haystack = [orgMap.get(s.organizationId ?? '') ?? s.organizationId ?? '', s.planName ?? '', s.id ?? ''].join(' ').toLowerCase()
    return haystack.includes(search.toLowerCase())
  })
  const pagedSubs = filteredSubs.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE)

  const columns: Column<AdminSubscription>[] = [
    {
      header: 'School Organization',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">{row.organizationId ? orgMap.get(row.organizationId) ?? row.organizationId : 'Unknown Org'}</span>
          <p className="text-xs text-ink-3">subscription {row.id?.slice(0, 8)}</p>
        </div>
      ),
    },
    { header: 'Plan', cell: (row) => <Badge tone="brand">{row.planName ?? planMap.get(row.planId ?? '') ?? 'Standard'}</Badge> },
    { header: 'Status', cell: (row) => <Badge tone={statusTone(row.status)}>{row.status ?? 'ACTIVE'}</Badge> },
    {
      header: 'Start / End',
      cell: (row) => (
        <div className="text-xs text-ink-2">
          <span>{row.startDate ? new Date(row.startDate).toLocaleDateString() : '-'}</span>
          <span className="mx-1">→</span>
          <span>{row.endDate ? new Date(row.endDate).toLocaleDateString() : 'No end date'}</span>
        </div>
      ),
    },
    {
      header: 'Trial expiry',
      cell: (row) => (row.trialEndsAt ? new Date(row.trialEndsAt).toLocaleDateString() : <span className="text-ink-3">-</span>),
    },
    { header: 'Billing arrangement', cell: (row) => <span className="text-xs text-ink-2">{row.billingArrangement?.replaceAll('_', ' ') ?? '-'}</span> },
    {
      header: 'Instalments',
      cell: (row) => (row.instalmentCount ? <span className="text-xs text-ink-2">{row.instalmentCount}</span> : <span className="text-ink-3">-</span>),
    },
    {
      header: '',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          <Button variant="ghost" size="sm" onClick={() => setDetailSubId(row.id ?? null)} title="View details"><Eye className="h-4 w-4" /></Button>
          {canManage && (row.status === 'ACTIVE' || row.status === 'TRIAL' || row.status === 'PAST_DUE') && (
            <Button variant="ghost" size="sm" onClick={() => setActionTarget({ sub: row, action: 'suspend' })} title="Suspend" className="text-warn"><PauseCircle className="h-4 w-4" /></Button>
          )}
          {canManage && row.status === 'SUSPENDED' && (
            <Button variant="ghost" size="sm" onClick={() => setActionTarget({ sub: row, action: 'resume' })} title="Resume" className="text-ok"><PlayCircle className="h-4 w-4" /></Button>
          )}
          {canManage && row.status !== 'CANCELLED' && row.status !== 'EXPIRED' && (
            <Button variant="ghost" size="sm" onClick={() => setActionTarget({ sub: row, action: 'cancel' })} title="Cancel" className="text-danger"><XCircle className="h-4 w-4" /></Button>
          )}
        </div>
      ),
    },
  ]

  const paidCount = (detailInstalments.data ?? []).filter((i) => i.status === 'PAID').length
  const linkedPayments = (detailPayments.data ?? []).filter((p) => p.subscriptionId === detailSubId)
  const activeOverrides = (detailOverrides.data ?? []).filter((o) => o.active !== false && (!o.expiresAt || new Date(o.expiresAt).getTime() > Date.now()))
  const usage = Array.isArray(detailUsage.data) ? detailUsage.data[0] : detailUsage.data

  return (
    <div className="space-y-6">
      <PageHeader
        title="Tenant subscriptions"
        description="Lifecycle management of school subscriptions, trials, instalments and commercial entitlements."
        actions={canManage ? <Button onClick={() => setProvisionOpen(true)}><Plus className="h-4 w-4 mr-1.5" />Provision license</Button> : undefined}
      />

      {listQuery.isError && <ErrorState error={listQuery.error} onRetry={() => listQuery.refetch()} />}

      <Card className="p-4">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input value={search} onChange={(e) => { setSearch(e.target.value); setPage(0) }} placeholder="Search school, plan or subscription ID..." className="pl-9" />
          </div>
          <div className="flex flex-wrap gap-2">
            <Select value={selectedOrgId} onChange={(e) => { setSelectedOrgId(e.target.value); setPage(0) }} className="w-44">
              <option value="ALL">All organisations</option>
              {(orgs ?? []).map((o) => <option key={o.id} value={o.id}>{o.name}</option>)}
            </Select>
            <Select value={planFilter} onChange={(e) => { setPlanFilter(e.target.value); setPage(0) }} className="w-40">
              <option value="ALL">All plans</option>
              {(plans ?? []).map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
            </Select>
            <Select value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0) }} className="w-40">
              <option value="ALL">All statuses</option>
              {STATUSES.map((s) => <option key={s} value={s}>{s.replace('_', ' ')}</option>)}
            </Select>
          </div>
        </div>
      </Card>

      {filteredSubs.length === 0 && !listQuery.isLoading ? (
        <EmptyState
          title="No subscriptions found"
          description={search || statusFilter !== 'ALL' || selectedOrgId !== 'ALL' ? 'No subscriptions matched your filters.' : 'Provision a subscription for a school to get started.'}
          action={canManage ? <Button size="sm" onClick={() => setProvisionOpen(true)}><Plus className="h-4 w-4 mr-1.5" />Provision license</Button> : undefined}
        />
      ) : (
        <>
          <DataTable columns={columns} rows={pagedSubs} loading={listQuery.isLoading} rowKey={(r) => r.id ?? Math.random().toString()} />
          <Pagination page={page} size={PAGE_SIZE} onPage={setPage} meta={{ size: PAGE_SIZE, number: page, totalElements: filteredSubs.length, totalPages: Math.ceil(filteredSubs.length / PAGE_SIZE) }} />
        </>
      )}

      <Modal
        open={provisionOpen}
        onOpenChange={(open) => !open && setProvisionOpen(false)}
        title="Provision school subscription"
        description="Assign a commercial plan to a school organisation."
        footer={
          <>
            <Button variant="secondary" onClick={() => setProvisionOpen(false)} disabled={provisionMutation.isPending}>Cancel</Button>
            <Button onClick={handleProvisionSubmit} loading={provisionMutation.isPending}>Provision subscription</Button>
          </>
        }
      >
        <form onSubmit={handleProvisionSubmit} className="space-y-4">
          {formError && <div role="alert" className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger">{formError}</div>}
          <Field id="provOrg" label="School organisation" required>
            {(a) => (
              <Select {...a} value={form.organizationId} onChange={(e) => setForm((p) => ({ ...p, organizationId: e.target.value }))}>
                <option value="">Choose a school</option>
                {(orgs ?? []).map((o) => <option key={o.id} value={o.id}>{o.name} ({o.slug})</option>)}
              </Select>
            )}
          </Field>
          <Field id="provPlan" label="Plan" required>
            {(a) => (
              <Select {...a} value={form.planId} onChange={(e) => setForm((p) => ({ ...p, planId: e.target.value }))}>
                <option value="">Choose a plan</option>
                {(plans ?? []).map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
              </Select>
            )}
          </Field>
          <Field id="provDuration" label="Term duration (months)">
            {(a) => <Input {...a} type="number" min="1" max="60" value={form.durationMonths ?? 12} onChange={(e) => setForm((p) => ({ ...p, durationMonths: parseInt(e.target.value) || 12 }))} />}
          </Field>
        </form>
      </Modal>

      <Modal
        open={!!detailSubId}
        onOpenChange={(open) => !open && setDetailSubId(null)}
        title="Subscription details"
        description={`Subscription ID: ${detailSubId}`}
        size="lg"
        footer={<Button variant="secondary" onClick={() => setDetailSubId(null)}>Close</Button>}
      >
        {detailQuery.isError ? (
          <ErrorState error={detailQuery.error} onRetry={() => detailQuery.refetch()} />
        ) : (
          <div className="space-y-5">
            <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              <Fact label="Organisation" value={detailOrgId ? orgMap.get(detailOrgId) ?? detailOrgId : '-'} />
              <Fact label="Plan" value={detail?.planName ?? (detailPlanId ? planMap.get(detailPlanId) : '-')} />
              <Fact label="Status" value={<Badge tone={statusTone(detail?.status)}>{detail?.status ?? '-'}</Badge>} />
              <Fact label="Billing arrangement" value={detail?.billingArrangement?.replaceAll('_', ' ') ?? '-'} />
              <Fact label="Start" value={detail?.startDate ? new Date(detail.startDate).toLocaleString() : '-'} />
              <Fact label="End" value={detail?.endDate ? new Date(detail.endDate).toLocaleString() : '-'} />
              <Fact label="Trial start" value={detail?.trialStartedAt ? new Date(detail.trialStartedAt).toLocaleString() : '-'} />
              <Fact label="Trial end" value={detail?.trialEndsAt ? new Date(detail.trialEndsAt).toLocaleString() : '-'} />
            </div>

            <DetailSection title={`Instalments (${paidCount}/${detailInstalments.data?.length ?? 0} paid)`}>
              {(detailInstalments.data ?? []).length === 0 ? <p>No instalments recorded.</p> : (
                <ul className="divide-y divide-line">
                  {(detailInstalments.data ?? []).map((i) => (
                    <li key={i.id} className="flex flex-wrap justify-between gap-2 py-1.5">
                      <span>#{i.sequence} · {i.dueDate ? new Date(i.dueDate).toLocaleDateString() : '-'} · {i.currency} {i.amount}</span>
                      <span>{i.status}{i.overdue ? ' · overdue' : ''}</span>
                    </li>
                  ))}
                </ul>
              )}
            </DetailSection>

            <DetailSection title="Related payments">
              {linkedPayments.length === 0 ? <p>No payments linked to this subscription.</p> : (
                <ul className="divide-y divide-line">
                  {linkedPayments.map((p) => (
                    <li key={p.id} className="flex flex-wrap justify-between gap-2 py-1.5">
                      <span>{p.providerReference ?? p.id?.slice(0, 8)} · {formatCurrency(p.amount ?? 0, p.currency ?? 'NGN')}</span>
                      <Badge tone={p.status === 'SUCCESS' ? 'ok' : p.status === 'FAILED' ? 'danger' : 'warn'}>{p.status}</Badge>
                    </li>
                  ))}
                </ul>
              )}
            </DetailSection>

            <DetailSection title="Plan resource assignments">
              {(detailResources.data ?? []).length === 0 ? <p>No explicit assignments; catalogue defaults apply.</p> : (
                <ul className="divide-y divide-line">
                  {(detailResources.data ?? []).map((r) => (
                    <li key={r.code} className="flex justify-between py-1.5"><span>{r.name} ({r.code})</span><span>{r.assignedValue ?? r.defaultValue ?? '-'}</span></li>
                  ))}
                </ul>
              )}
            </DetailSection>

            <DetailSection title="Active overrides">
              {activeOverrides.length === 0 ? <p>No active overrides.</p> : (
                <ul className="divide-y divide-line">
                  {activeOverrides.map((o) => <li key={o.id} className="flex justify-between py-1.5"><span>{o.resourceCode} = {o.value}</span><span>{o.expiresAt ? `until ${new Date(o.expiresAt).toLocaleDateString()}` : 'no expiry'}</span></li>)}
                </ul>
              )}
            </DetailSection>

            <DetailSection title="Current usage">
              {usage == null ? <p>Usage data is unavailable for this organisation.</p> : (
                <pre className="max-h-40 overflow-auto whitespace-pre-wrap break-words text-xs">{JSON.stringify(usage, null, 2)}</pre>
              )}
            </DetailSection>

            <DetailSection title="Commercial audit history">
              {(detailAudit.data ?? []).length === 0 ? <p>No audit records for this organisation.</p> : (
                <ul className="divide-y divide-line">
                  {(detailAudit.data ?? []).slice(0, 20).map((log) => (
                    <li key={log.id} className="flex flex-wrap justify-between gap-2 py-1.5">
                      <span>{log.createdAt ? new Date(log.createdAt).toLocaleString() : '-'} · {log.action}</span>
                      <Badge tone={log.success ? 'ok' : 'danger'}>{log.success ? 'Success' : 'Failed'}</Badge>
                    </li>
                  ))}
                </ul>
              )}
            </DetailSection>
          </div>
        )}
      </Modal>

      <ConfirmDialog
        open={!!actionTarget}
        onOpenChange={(open) => !open && setActionTarget(null)}
        title={`${actionTarget?.action ?? ''} subscription`}
        description={
          <span>
            Confirm <strong>{actionTarget?.action}</strong> for{' '}
            <strong>{actionTarget?.sub.organizationId ? orgMap.get(actionTarget.sub.organizationId) ?? 'this school' : 'this school'}</strong>.
            {actionTarget?.action === 'cancel' ? ' This ends the subscription for the current term.' : ''}
          </span>
        }
        confirmLabel={actionTarget?.action ?? 'Confirm'}
        danger={actionTarget?.action === 'cancel' || actionTarget?.action === 'suspend'}
        onConfirm={handleExecuteAction}
      />
    </div>
  )
}
