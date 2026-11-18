import { useState } from 'react'
import {
  Repeat,
  Plus,
  Search,
  CheckCircle2,
  XCircle,
  PauseCircle,
  PlayCircle,
  Eye,
  Calendar,
  Building2,
} from 'lucide-react'
import {
  useGetAllSubscriptions,
  useProvisionSubscription,
  useActivateSubscription,
  useSuspendSubscription,
  useResumeSubscription,
  useCancelSubscription,
  useGetById,
  useGetByOrganizationId,
  getGetAllSubscriptionsQueryKey,
} from '@/lib/api/generated/endpoints/platform-subscription-manager-controller/platform-subscription-manager-controller'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import { useGetAllPlans } from '@/lib/api/generated/endpoints/platform-plan-manager-controller/platform-plan-manager-controller'
import type {
  PlatformSubscriptionResponse,
  PlatformSubscriptionCreateRequest,
} from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useCurrency } from '@/stores/currency'

export function SubscriptionsPage() {
  const formatCurrency = useCurrency((s) => s.format)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<string>('ALL')
  const [selectedOrgId, setSelectedOrgId] = useState<string>('ALL')

  const [provisionOpen, setProvisionOpen] = useState(false)
  const [detailSubId, setDetailSubId] = useState<string | null>(null)

  // Action targets
  const [actionTarget, setActionTarget] = useState<{
    sub: PlatformSubscriptionResponse
    action: 'activate' | 'suspend' | 'resume' | 'cancel'
  } | null>(null)

  const { push: toast } = useToasts()

  // Queries
  const allSubsQuery = useGetAllSubscriptions({
    query: { enabled: selectedOrgId === 'ALL' },
  })
  const orgSubsQuery = useGetByOrganizationId(selectedOrgId, {
    query: { enabled: selectedOrgId !== 'ALL' },
  })
  const detailQuery = useGetById(detailSubId ?? '', {
    query: { enabled: !!detailSubId },
  })

  const { data: orgs } = useGetAll()
  const { data: plans } = useGetAllPlans()

  const rawSubs = selectedOrgId === 'ALL' ? allSubsQuery.data : orgSubsQuery.data
  const subscriptions: PlatformSubscriptionResponse[] = Array.isArray(rawSubs) ? rawSubs : rawSubs ? [rawSubs] : []
  const isLoading = selectedOrgId === 'ALL' ? allSubsQuery.isLoading : orgSubsQuery.isLoading
  const error = selectedOrgId === 'ALL' ? allSubsQuery.error : orgSubsQuery.error
  const refetch = selectedOrgId === 'ALL' ? allSubsQuery.refetch : orgSubsQuery.refetch

  // Mutations
  const provisionMutation = useProvisionSubscription()
  const activateMutation = useActivateSubscription()
  const suspendMutation = useSuspendSubscription()
  const resumeMutation = useResumeSubscription()
  const cancelMutation = useCancelSubscription()

  const orgMap = new Map((orgs ?? []).map((o) => [o.id, o.name]))

  // Provision form
  const [form, setForm] = useState<PlatformSubscriptionCreateRequest>({
    organizationId: '',
    planId: '',
    durationMonths: 12,
  })
  const [formError, setFormError] = useState<string | null>(null)

  const handleProvisionSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!form.organizationId || !form.planId) {
      setFormError('Please select both a school organization and a pricing plan.')
      return
    }

    try {
      await provisionMutation.mutateAsync({ data: form })
      toast('Subscription provisioned successfully.', 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllSubscriptionsQueryKey() })
      setProvisionOpen(false)
      setForm({ organizationId: '', planId: '', durationMonths: 12 })
      setFormError(null)
    } catch (err: any) {
      setFormError(err?.message ?? 'Failed to provision subscription.')
    }
  }

  const handleExecuteAction = async () => {
    if (!actionTarget?.sub.id) return
    const id = actionTarget.sub.id
    try {
      switch (actionTarget.action) {
        case 'activate':
          await activateMutation.mutateAsync({ id })
          toast('Subscription activated.', 'ok')
          break
        case 'suspend':
          await suspendMutation.mutateAsync({ id })
          toast('Subscription suspended.', 'neutral')
          break
        case 'resume':
          await resumeMutation.mutateAsync({ id })
          toast('Subscription resumed.', 'ok')
          break
        case 'cancel':
          await cancelMutation.mutateAsync({ id })
          toast('Subscription canceled.', 'danger')
          break
      }
      queryClient.invalidateQueries({ queryKey: getGetAllSubscriptionsQueryKey() })
      setActionTarget(null)
    } catch (err: any) {
      toast(err?.message ?? `Failed to ${actionTarget.action} subscription.`, 'danger')
    }
  }

  const filteredSubs = (subscriptions ?? []).filter((s) => {
    const orgName = s.organizationId ? orgMap.get(s.organizationId) ?? '' : ''
    const matchesSearch =
      !search ||
      orgName.toLowerCase().includes(search.toLowerCase()) ||
      s.planName?.toLowerCase().includes(search.toLowerCase()) ||
      s.id?.toLowerCase().includes(search.toLowerCase())

    const matchesStatus = statusFilter === 'ALL' || s.status === statusFilter

    return matchesSearch && matchesStatus
  })

  const columns: Column<PlatformSubscriptionResponse>[] = [
    {
      header: 'School Organization',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">
            {row.organizationId ? orgMap.get(row.organizationId) ?? row.organizationId : 'Unknown Org'}
          </span>
          <p className="text-xs text-ink-3">sub: {row.id?.slice(0, 8)}...</p>
        </div>
      ),
    },
    {
      header: 'Subscribed Plan',
      cell: (row) => <Badge tone="brand">{row.planName ?? 'Standard'}</Badge>,
    },
    {
      header: 'Validity Period',
      cell: (row) => (
        <div className="text-xs text-ink-2">
          <span>{row.startDate ? new Date(row.startDate).toLocaleDateString() : '-'}</span>
          <span className="mx-1">→</span>
          <span>{row.endDate ? new Date(row.endDate).toLocaleDateString() : 'Auto-renewing'}</span>
        </div>
      ),
    },
    {
      header: 'Status',
      cell: (row) => {
        const tone =
          row.status === 'ACTIVE'
            ? 'ok'
            : row.status === 'SUSPENDED'
              ? 'warn'
              : row.status === 'CANCELED'
                ? 'danger'
                : 'neutral'
        return <Badge tone={tone}>{row.status ?? 'ACTIVE'}</Badge>
      },
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          <Button
            variant="ghost"
            size="sm"
            onClick={() => setDetailSubId(row.id ?? null)}
            title="View Details"
          >
            <Eye className="h-4 w-4" />
          </Button>

          {row.status === 'ACTIVE' && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setActionTarget({ sub: row, action: 'suspend' })}
              title="Suspend Subscription"
              className="text-warn hover:text-warn"
            >
              <PauseCircle className="h-4 w-4" />
            </Button>
          )}

          {row.status === 'SUSPENDED' && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setActionTarget({ sub: row, action: 'resume' })}
              title="Resume Subscription"
              className="text-ok hover:text-ok"
            >
              <PlayCircle className="h-4 w-4" />
            </Button>
          )}

          {row.status !== 'CANCELED' && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setActionTarget({ sub: row, action: 'cancel' })}
              title="Cancel Subscription"
              className="text-danger hover:text-danger"
            >
              <XCircle className="h-4 w-4" />
            </Button>
          )}
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Tenant Subscriptions"
        description="Lifecycle management of multi-tenant school software licenses, term provisions, renewals, and cancellations."
        actions={
          <Button onClick={() => setProvisionOpen(true)}>
            <Plus className="h-4 w-4 mr-1.5" />
            Provision License
          </Button>
        }
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      <Card className="p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search by school name, plan, or license ID..."
              className="pl-9"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Select
              value={selectedOrgId}
              onChange={(e) => setSelectedOrgId(e.target.value)}
              className="w-48"
            >
              <option value="ALL">All Organizations</option>
              {(orgs ?? []).map((org) => (
                <option key={org.id} value={org.id}>
                  {org.name}
                </option>
              ))}
            </Select>

            <Select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="w-36"
            >
              <option value="ALL">All Statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="SUSPENDED">Suspended</option>
              <option value="CANCELED">Canceled</option>
              <option value="PENDING">Pending</option>
            </Select>
          </div>
        </div>
      </Card>

      {filteredSubs.length === 0 && !isLoading ? (
        <EmptyState
          title="No subscriptions found"
          description={search ? 'No licenses matched your filters.' : 'Provision a subscription for a school organization to get started.'}
          action={
            <Button onClick={() => setProvisionOpen(true)} size="sm">
              <Plus className="h-4 w-4 mr-1.5" />
              Provision License
            </Button>
          }
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredSubs}
          loading={isLoading}
          rowKey={(r) => r.id ?? Math.random().toString()}
        />
      )}

      {/* Provision Subscription Modal */}
      <Modal
        open={provisionOpen}
        onOpenChange={setProvisionOpen}
        title="Provision School Subscription"
        description="Assign a commercial tier license to an educational institution."
        footer={
          <>
            <Button variant="secondary" onClick={() => setProvisionOpen(false)} disabled={provisionMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleProvisionSubmit} loading={provisionMutation.isPending}>
              Provision Subscription
            </Button>
          </>
        }
      >
        <form onSubmit={handleProvisionSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
              {formError}
            </div>
          )}

          <Field id="provOrg" label="School Organization" required>
            {(a) => (
              <Select
                {...a}
                value={form.organizationId}
                onChange={(e) => setForm((p) => ({ ...p, organizationId: e.target.value }))}
                placeholder="Choose target school tenant..."
              >
                {(orgs ?? []).map((o) => (
                  <option key={o.id} value={o.id}>
                    {o.name} ({o.slug})
                  </option>
                ))}
              </Select>
            )}
          </Field>

          <Field id="provPlan" label="Commercial Plan" required>
            {(a) => (
              <Select
                {...a}
                value={form.planId}
                onChange={(e) => setForm((p) => ({ ...p, planId: e.target.value }))}
                placeholder="Choose pricing tier..."
              >
                {(plans ?? []).map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name} - {p.price ? `${formatCurrency(p.price, p.currency)}/${p.billingInterval?.toLowerCase()}` : 'Free Tier'}
                  </option>
                ))}
              </Select>
            )}
          </Field>

          <Field id="provDuration" label="Term Duration (Months)">
            {(a) => (
              <Input
                {...a}
                type="number"
                min="1"
                max="60"
                value={form.durationMonths ?? 12}
                onChange={(e) => setForm((p) => ({ ...p, durationMonths: parseInt(e.target.value) || 12 }))}
              />
            )}
          </Field>
        </form>
      </Modal>

      {/* Subscription Detail Modal */}
      <Modal
        open={!!detailSubId}
        onOpenChange={(open) => !open && setDetailSubId(null)}
        title="Subscription License Details"
        description={`License ID: ${detailQuery.data?.id ?? detailSubId}`}
        footer={
          <Button variant="secondary" onClick={() => setDetailSubId(null)}>
            Close
          </Button>
        }
      >
        <div className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">School Tenant</span>
              <p className="font-semibold text-ink">
                {detailQuery.data?.organizationId
                  ? orgMap.get(detailQuery.data.organizationId) ?? detailQuery.data.organizationId
                  : '-'}
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Tier Package</span>
              <p className="font-semibold text-brand">
                {detailQuery.data?.planName ?? 'Standard'}
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Start Date</span>
              <p className="text-sm font-medium text-ink">
                {detailQuery.data?.startDate ? new Date(detailQuery.data.startDate).toLocaleString() : '-'}
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">End Date</span>
              <p className="text-sm font-medium text-ink">
                {detailQuery.data?.endDate ? new Date(detailQuery.data.endDate).toLocaleString() : 'Continuous'}
              </p>
            </div>
          </div>
        </div>
      </Modal>

      {/* Confirmation Dialog for Actions */}
      <ConfirmDialog
        open={!!actionTarget}
        onOpenChange={(open) => !open && setActionTarget(null)}
        title={`${actionTarget?.action ? actionTarget.action.charAt(0).toUpperCase() + actionTarget.action.slice(1) : ''} Subscription`}
        description={
          <>
            Are you sure you want to <strong>{actionTarget?.action}</strong> the subscription for{' '}
            <strong>
              {actionTarget?.sub.organizationId ? orgMap.get(actionTarget.sub.organizationId) ?? 'this school' : 'this school'}
            </strong>?
          </>
        }
        confirmLabel={actionTarget?.action ? actionTarget.action.charAt(0).toUpperCase() + actionTarget.action.slice(1) : 'Confirm'}
        danger={actionTarget?.action === 'cancel' || actionTarget?.action === 'suspend'}
        onConfirm={handleExecuteAction}
      />
    </div>
  )
}

