import { useMemo, useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Plus, Search, RotateCcw, ShieldAlert } from 'lucide-react'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import {
  createOverride,
  invalidateCommercial,
  listOverrides,
  revokeOverride,
  useOverrides,
  commercialKeys,
  type EntitlementOverrideRequest,
  type EntitlementOverrideResponse,
} from '@/lib/api/commercial'
import { listPlanResources, type PlanResource } from '@/lib/api/subscription-billing'
import { useQuery } from '@tanstack/react-query'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { ForbiddenPage } from '@/components/layout/forbidden'
import { useToasts } from '@/stores/toast'

type Status = 'ALL' | 'ACTIVE' | 'EXPIRED' | 'REVOKED'

function overrideStatus(o: EntitlementOverrideResponse): Exclude<Status, 'ALL'> {
  if (o.active === false) return 'REVOKED'
  if (o.expiresAt && new Date(o.expiresAt).getTime() <= Date.now()) return 'EXPIRED'
  return 'ACTIVE'
}

export function OverridesPage() {
  const queryClient = useQueryClient()
  const { has } = useAdminPermissions()
  const { push: toast } = useToasts()
  const canView = has('SUBSCRIPTION_VIEW')
  const canManage = has('SUBSCRIPTION_MANAGE')

  const [search, setSearch] = useState('')
  const [orgFilter, setOrgFilter] = useState('ALL')
  const [resourceFilter, setResourceFilter] = useState('ALL')
  const [statusFilter, setStatusFilter] = useState<Status>('ALL')
  const [expiryFilter, setExpiryFilter] = useState('ALL')
  const [formOpen, setFormOpen] = useState(false)
  const [revokeTarget, setRevokeTarget] = useState<EntitlementOverrideResponse | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const [form, setForm] = useState<EntitlementOverrideRequest>({
    organizationId: '',
    resourceCode: '',
    value: '',
    reason: '',
    expiresAt: '',
  })

  const orgsQuery = useGetAll({ query: { enabled: canView } })
  const catalogQuery = useQuery({ queryKey: ['admin', 'plan-resources', 'catalog'], queryFn: () => listPlanResources(), enabled: canView })
  const orgId = orgFilter === 'ALL' ? undefined : orgFilter
  const overridesQuery = useOverrides(orgId, canView)

  const orgMap = useMemo(() => new Map((orgsQuery.data ?? []).map((o) => [o.id, o.name])), [orgsQuery.data])
  const catalog: PlanResource[] = catalogQuery.data ?? []
  const resourceMap = useMemo(() => new Map(catalog.map((r) => [r.code, r])), [catalog])

  const createMutation = useMutation({
    mutationFn: () => createOverride(form),
    onSuccess: async () => {
      toast('Entitlement override created.', 'ok')
      setFormOpen(false)
      setForm({ organizationId: '', resourceCode: '', value: '', reason: '', expiresAt: '' })
      setFormError(null)
      await queryClient.invalidateQueries({ queryKey: commercialKeys.overrides(orgId) })
      await invalidateCommercial()
    },
    onError: (error: Error) => setFormError(error.message || 'Could not create the override.'),
  })

  const revokeMutation = useMutation({
    mutationFn: (id: string) => revokeOverride(id),
    onSuccess: async () => {
      toast('Entitlement override revoked.', 'ok')
      setRevokeTarget(null)
      await queryClient.invalidateQueries({ queryKey: commercialKeys.overrides(orgId) })
      await invalidateCommercial()
    },
    onError: (error: Error) => toast(error.message || 'Could not revoke the override.', 'danger'),
  })

  const selectedResource = resourceMap.get(form.resourceCode)
  const validate = () => {
    if (!form.organizationId) return 'Select the school organisation.'
    if (!form.resourceCode) return 'Select an entitlement from the catalogue.'
    if (!form.reason.trim()) return 'A reason is required for every override.'
    if (!form.expiresAt || new Date(form.expiresAt).getTime() <= Date.now()) return 'Choose an expiry date in the future.'
    if (selectedResource?.type === 'FLAG' && !['true', 'false'].includes(form.value.trim().toLowerCase())) {
      return 'Flag overrides must be true or false.'
    }
    if (selectedResource?.type === 'LIMIT' && !/^\d+$/.test(form.value.trim())) {
      return 'Limit overrides must be a whole number.'
    }
    return null
  }

  const submit = (e: React.FormEvent) => {
    e.preventDefault()
    const error = validate()
    if (error) {
      setFormError(error)
      return
    }
    setFormError(null)
    createMutation.mutate()
  }

  const rows = (overridesQuery.data ?? []).filter((o) => {
    const orgName = o.organizationId ? orgMap.get(o.organizationId) ?? '' : ''
    const matchesSearch =
      !search ||
      orgName.toLowerCase().includes(search.toLowerCase()) ||
      (o.resourceCode ?? '').toLowerCase().includes(search.toLowerCase()) ||
      (resourceMap.get(o.resourceCode ?? '')?.name ?? '').toLowerCase().includes(search.toLowerCase())
    if (!matchesSearch) return false
    if (orgFilter !== 'ALL' && o.organizationId !== orgFilter) return false
    if (resourceFilter !== 'ALL' && o.resourceCode !== resourceFilter) return false
    const status = overrideStatus(o)
    if (statusFilter !== 'ALL' && status !== statusFilter) return false
    if (expiryFilter === 'EXPIRED' && status !== 'EXPIRED') return false
    if (expiryFilter === 'NEXT_7_DAYS') {
      if (!o.expiresAt) return false
      const diff = new Date(o.expiresAt).getTime() - Date.now()
      if (diff < 0 || diff > 7 * 86_400_000) return false
    }
    return true
  })

  const columns: Column<EntitlementOverrideResponse>[] = [
    {
      header: 'Organisation',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">{row.organizationId ? orgMap.get(row.organizationId) ?? row.organizationId : '-'}</span>
          <p className="text-xs text-ink-3">{row.resourceCode} · {resourceMap.get(row.resourceCode ?? '')?.name ?? 'Catalogue resource'}</p>
        </div>
      ),
    },
    { header: 'Value', cell: (row) => <Badge tone="brand">{row.value ?? '-'}</Badge> },
    { header: 'Reason', cell: (row) => <span className="text-sm text-ink-2">{row.reason ?? '-'}</span> },
    {
      header: 'Actor',
      cell: (row) => <span className="text-xs text-ink-2">{row.actorAdminId ? row.actorAdminId.slice(0, 8) : 'System'}</span>,
    },
    {
      header: 'Created',
      cell: (row) => <span className="text-xs text-ink-2">{row.createdAt ? new Date(row.createdAt).toLocaleString() : '-'}</span>,
    },
    {
      header: 'Expires',
      cell: (row) => <span className="text-xs text-ink-2">{row.expiresAt ? new Date(row.expiresAt).toLocaleString() : 'No expiry'}</span>,
    },
    {
      header: 'Status',
      cell: (row) => {
        const status = overrideStatus(row)
        return <Badge tone={status === 'ACTIVE' ? 'ok' : status === 'EXPIRED' ? 'neutral' : 'danger'}>{status}</Badge>
      },
    },
    {
      header: '',
      className: 'text-right',
      cell: (row) =>
        canManage && row.active !== false ? (
          <Button variant="ghost" size="sm" onClick={() => setRevokeTarget(row)} title="Revoke override">
            <RotateCcw className="h-4 w-4" />
          </Button>
        ) : null,
    },
  ]

  if (!canView) return <ForbiddenPage />

  return (
    <div className="space-y-6">
      <PageHeader
        title="Entitlement overrides"
        description="Temporary, auditable exceptions to a school's plan entitlements. Every override expires."
        actions={canManage ? <Button onClick={() => setFormOpen(true)}><Plus className="h-4 w-4 mr-1.5" />New override</Button> : undefined}
      />

      {overridesQuery.isError && <ErrorState error={overridesQuery.error} onRetry={() => overridesQuery.refetch()} />}

      <Card className="p-4">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search organisation or entitlement..." className="pl-9" />
          </div>
          <div className="flex flex-wrap gap-2">
            <Select value={orgFilter} onChange={(e) => setOrgFilter(e.target.value)} className="w-44">
              <option value="ALL">All organisations</option>
              {(orgsQuery.data ?? []).map((o) => <option key={o.id} value={o.id}>{o.name}</option>)}
            </Select>
            <Select value={resourceFilter} onChange={(e) => setResourceFilter(e.target.value)} className="w-44">
              <option value="ALL">All entitlements</option>
              {catalog.map((r) => <option key={r.code} value={r.code}>{r.name}</option>)}
            </Select>
            <Select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value as Status)} className="w-36">
              <option value="ALL">All statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="EXPIRED">Expired</option>
              <option value="REVOKED">Revoked</option>
            </Select>
            <Select value={expiryFilter} onChange={(e) => setExpiryFilter(e.target.value)} className="w-40">
              <option value="ALL">Any expiry</option>
              <option value="NEXT_7_DAYS">Expiring in 7 days</option>
              <option value="EXPIRED">Already expired</option>
            </Select>
          </div>
        </div>
      </Card>

      {rows.length === 0 && !overridesQuery.isLoading ? (
        <EmptyState title="No overrides found" description="Temporary entitlement exceptions created by platform administrators will appear here." />
      ) : (
        <DataTable columns={columns} rows={rows} loading={overridesQuery.isLoading} rowKey={(r) => r.id ?? Math.random().toString()} />
      )}

      <Modal
        open={formOpen}
        onOpenChange={(open) => !open && setFormOpen(false)}
        title="Create entitlement override"
        description="Overrides are scoped to one school, require a reason, and expire automatically."
        footer={
          <>
            <Button variant="secondary" onClick={() => setFormOpen(false)} disabled={createMutation.isPending}>Cancel</Button>
            <Button onClick={submit} loading={createMutation.isPending}>Create override</Button>
          </>
        }
      >
        <form onSubmit={submit} className="space-y-4">
          {formError && <div role="alert" className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger">{formError}</div>}
          <Field id="ovOrg" label="Organisation" required>
            {(a) => (
              <Select {...a} value={form.organizationId} onChange={(e) => setForm((p) => ({ ...p, organizationId: e.target.value }))}>
                <option value="">Choose a school</option>
                {(orgsQuery.data ?? []).map((o) => <option key={o.id} value={o.id}>{o.name} ({o.slug})</option>)}
              </Select>
            )}
          </Field>
          <Field id="ovResource" label="Entitlement" required hint="Values come from the existing entitlement catalogue.">
            {(a) => (
              <Select {...a} value={form.resourceCode} onChange={(e) => setForm((p) => ({ ...p, resourceCode: e.target.value, value: '' }))}>
                <option value="">Choose an entitlement</option>
                {catalog.map((r) => <option key={r.code} value={r.code}>{r.name} ({r.type})</option>)}
              </Select>
            )}
          </Field>
          <Field id="ovValue" label="Override value" required hint={selectedResource ? `${selectedResource.type} · default ${selectedResource.defaultValue ?? 'none'}` : undefined}>
            {(a) => (
              <Input
                {...a}
                value={form.value}
                onChange={(e) => setForm((p) => ({ ...p, value: e.target.value }))}
                placeholder={selectedResource?.type === 'FLAG' ? 'true or false' : selectedResource?.type === 'LIMIT' ? 'Whole number' : 'Value'}
              />
            )}
          </Field>
          <Field id="ovReason" label="Reason" required hint="Recorded in the commercial audit history.">
            {(a) => <Input {...a} value={form.reason} onChange={(e) => setForm((p) => ({ ...p, reason: e.target.value }))} placeholder="Why is this exception needed?" />}
          </Field>
          <Field id="ovExpiry" label="Expires at" required>
            {(a) => (
              <Input {...a} type="datetime-local" value={form.expiresAt} onChange={(e) => setForm((p) => ({ ...p, expiresAt: e.target.value }))} />
            )}
          </Field>
        </form>
      </Modal>

      <ConfirmDialog
        open={!!revokeTarget}
        onOpenChange={(open) => !open && setRevokeTarget(null)}
        title="Revoke entitlement override?"
        description={
          <span>
            Revoking removes the override for{' '}
            <strong>{revokeTarget?.organizationId ? orgMap.get(revokeTarget.organizationId) ?? revokeTarget.organizationId : 'this school'}</strong>{' '}
            on <strong>{revokeTarget?.resourceCode}</strong>. Reason: {revokeTarget?.reason ?? 'none recorded'}.
          </span>
        }
        confirmLabel="Revoke override"
        danger
        onConfirm={() => revokeTarget?.id && revokeMutation.mutate(revokeTarget.id)}
      />
    </div>
  )
}
