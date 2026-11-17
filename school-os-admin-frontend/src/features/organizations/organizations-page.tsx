import { useState } from 'react'
import {
  Building2,
  Plus,
  Search,
  ExternalLink,
  ShieldAlert,
  CheckCircle2,
  XCircle,
  Eye,
  LogIn,
  MoreVertical,
  Layers,
  MapPin,
  Mail,
  Phone,
} from 'lucide-react'
import {
  useGetAll,
  useCreate13,
  useSuspend,
  useActivate,
  useGetById2,
  useGetMetadataSegment,
} from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import { useGetAllPlans } from '@/lib/api/generated/endpoints/platform-plan-manager-controller/platform-plan-manager-controller'
import { useImpersonateTenantSuperAdmin } from '@/lib/api/generated/endpoints/platform-impersonation-controller/platform-impersonation-controller'
import { useGetUsageByOrganization } from '@/lib/api/generated/endpoints/platform-usage-analytics-controller/platform-usage-analytics-controller'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { config } from '@/lib/config'
import type {
  PlatformOrganizationDetailResponse,
  PlatformOrganizationCreateRequest,
} from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { Menu, MenuTrigger, MenuContent, MenuItem } from '@/components/ui/dropdown'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { getGetAllQueryKey } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'

export function OrganizationsPage() {
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'ACTIVE' | 'SUSPENDED'>('ALL')
  const [createOpen, setCreateOpen] = useState(false)
  const [detailOrgId, setDetailOrgId] = useState<string | null>(null)
  const [activeSegment, setActiveSegment] = useState<'general' | 'billing' | 'limits' | 'usage'>('general')

  // Action states
  const [suspendTarget, setSuspendTarget] = useState<PlatformOrganizationDetailResponse | null>(null)
  const [activateTarget, setActivateTarget] = useState<PlatformOrganizationDetailResponse | null>(null)
  const [impersonateTarget, setImpersonateTarget] = useState<PlatformOrganizationDetailResponse | null>(null)

  const { push: toast } = useToasts()
  const { allows } = useAdminPermissions()
  const canImpersonate = allows({ permission: 'IMPERSONATION_USE' })

  // Queries
  const { data: orgs, isLoading, error, refetch } = useGetAll()
  const { data: plans } = useGetAllPlans()

  // Mutations
  const createMutation = useCreate13()
  const suspendMutation = useSuspend()
  const activateMutation = useActivate()
  const impersonateMutation = useImpersonateTenantSuperAdmin()

  // Detail query
  const detailQuery = useGetById2(detailOrgId ?? '', {
    query: { enabled: !!detailOrgId },
  })

  // Segment query
  const segmentQuery = useGetMetadataSegment(detailOrgId ?? '', activeSegment, {
    query: { enabled: !!detailOrgId && activeSegment !== 'usage' },
  })

  // Organization usage telemetry
  const usageQuery = useGetUsageByOrganization(detailOrgId ?? '', {
    query: { enabled: !!detailOrgId && activeSegment === 'usage' },
  })
  const usageData = usageQuery.data

  // Form state
  const [formData, setFormData] = useState<PlatformOrganizationCreateRequest>({
    name: '',
    slug: '',
    email: '',
    phone: '',
    address: '',
    planId: '',
  })
  const [formError, setFormError] = useState<string | null>(null)

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!formData.name || !formData.slug || !formData.email || !formData.planId) {
      setFormError('Please fill in all required fields.')
      return
    }

    try {
      await createMutation.mutateAsync({ data: formData })
      toast(`School tenant "${formData.name}" created successfully.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllQueryKey() })
      setCreateOpen(false)
      setFormData({ name: '', slug: '', email: '', phone: '', address: '', planId: '' })
      setFormError(null)
    } catch (err: any) {
      setFormError(err?.message ?? 'Failed to create school organization.')
    }
  }

  const handleNameChange = (name: string) => {
    const slug = name
      .toLowerCase()
      .trim()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-+|-+$/g, '')
    setFormData((prev) => ({
      ...prev,
      name,
      slug: prev.slug === '' || prev.slug === prev.name.toLowerCase().trim().replace(/[^a-z0-9]+/g, '-') ? slug : prev.slug,
    }))
  }

  const handleSuspend = async () => {
    if (!suspendTarget?.id) return
    try {
      await suspendMutation.mutateAsync({ id: suspendTarget.id })
      toast(`Organization "${suspendTarget.name}" suspended.`, 'neutral')
      queryClient.invalidateQueries({ queryKey: getGetAllQueryKey() })
      setSuspendTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to suspend organization.', 'danger')
    }
  }

  const handleActivate = async () => {
    if (!activateTarget?.id) return
    try {
      await activateMutation.mutateAsync({ id: activateTarget.id })
      toast(`Organization "${activateTarget.name}" activated.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllQueryKey() })
      setActivateTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to activate organization.', 'danger')
    }
  }

  const handleImpersonate = async () => {
    if (!impersonateTarget?.id) return

    // Popup blocker mitigation: open target tab synchronously on user click
    const newTab = window.open('about:blank', '_blank')
    if (newTab) {
      newTab.opener = null
    }

    try {
      const res = await impersonateMutation.mutateAsync({ id: impersonateTarget.id })
      const token = res?.impersonationToken || (res as any)?.token
      const targetEmail = res?.targetUserEmail
      const slug = impersonateTarget.slug || (res as any)?.slug

      if (!token || !slug) {
        if (newTab) newTab.close()
        toast('Incomplete impersonation session payload returned by platform backend.', 'danger')
        return
      }

      // Pass token and slug in URL fragment so token is never sent in HTTP headers or access logs
      const targetUrl = `${config.schoolAppUrl}/impersonate#token=${encodeURIComponent(token)}&slug=${encodeURIComponent(slug)}`

      if (newTab) {
        newTab.location.href = targetUrl
      } else {
        window.open(targetUrl, '_blank', 'noopener')
      }

      toast(
        targetEmail
          ? `Delegated session started for ${targetEmail} at "${impersonateTarget.name}". Opening school workspace...`
          : `Impersonation session established for "${impersonateTarget.name}". Opening school workspace...`,
        'ok'
      )
      setImpersonateTarget(null)
    } catch (err: any) {
      if (newTab) newTab.close()
      toast(err?.message ?? 'Failed to impersonate tenant admin.', 'danger')
    }
  }

  const filteredOrgs = (orgs ?? []).filter((org) => {
    const matchesSearch =
      !search ||
      (org.name?.toLowerCase().includes(search.toLowerCase()) ?? false) ||
      (org.slug?.toLowerCase().includes(search.toLowerCase()) ?? false) ||
      (org.email?.toLowerCase().includes(search.toLowerCase()) ?? false)

    const matchesStatus =
      statusFilter === 'ALL' ||
      (statusFilter === 'ACTIVE' && org.subscriptionStatus === 'ACTIVE') ||
      (statusFilter === 'SUSPENDED' && org.subscriptionStatus === 'SUSPENDED')

    return matchesSearch && matchesStatus
  })

  const columns: Column<PlatformOrganizationDetailResponse>[] = [
    {
      header: 'School Organization',
      primary: true,
      cell: (row) => (
        <div>
          <button
            type="button"
            onClick={() => setDetailOrgId(row.id ?? null)}
            className="text-left font-medium text-ink hover:text-brand hover:underline"
          >
            {row.name ?? 'Untitled Organization'}
          </button>
          <p className="text-xs text-ink-3">slug: {row.slug ?? '-'}</p>
        </div>
      ),
    },
    {
      header: 'Contact Email',
      cell: (row) => <span className="text-sm text-ink-2">{row.email ?? '-'}</span>,
    },
    {
      header: 'Active Plan',
      cell: (row) => (
        <Badge tone="brand">
          {row.activePlanName ?? 'Standard Tier'}
        </Badge>
      ),
    },
    {
      header: 'Subscription Status',
      cell: (row) => {
        const isSuspended = row.subscriptionStatus === 'SUSPENDED'
        const isActive = row.subscriptionStatus === 'ACTIVE'
        return (
          <Badge tone={isActive ? 'ok' : isSuspended ? 'danger' : 'warn'}>
            {row.subscriptionStatus ?? 'PENDING'}
          </Badge>
        )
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
            onClick={() => setDetailOrgId(row.id ?? null)}
            title="View Details"
          >
            <Eye className="h-4 w-4" />
          </Button>

          <Menu>
            <MenuTrigger asChild>
              <Button variant="ghost" size="sm" aria-label="More actions">
                <MoreVertical className="h-4 w-4" />
              </Button>
            </MenuTrigger>
            <MenuContent>
              {canImpersonate && (
                <MenuItem onClick={() => setImpersonateTarget(row)}>
                  <LogIn className="h-4 w-4 mr-2 text-brand" />
                  Impersonate Admin
                </MenuItem>
              )}
              {row.subscriptionStatus === 'ACTIVE' ? (
                <MenuItem onClick={() => setSuspendTarget(row)}>
                  <XCircle className="h-4 w-4 mr-2 text-danger" />
                  Suspend School
                </MenuItem>
              ) : (
                <MenuItem onClick={() => setActivateTarget(row)}>
                  <CheckCircle2 className="h-4 w-4 mr-2 text-ok" />
                  Activate School
                </MenuItem>
              )}
            </MenuContent>
          </Menu>
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="School Organizations"
        description="Directory of provisioned school tenants, multi-branch structures, subscription tiers, and administrative impersonation."
        actions={
          <Button onClick={() => setCreateOpen(true)}>
            <Plus className="h-4 w-4 mr-1.5" />
            Provision School
          </Button>
        }
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      {/* Filter and Search Bar */}
      <Card className="p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search by school name, slug, or contact email..."
              className="pl-9"
            />
          </div>

          <div className="flex items-center gap-2">
            <span className="text-xs font-medium text-ink-3">Status:</span>
            <Select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as any)}
              className="w-36"
            >
              <option value="ALL">All Statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="SUSPENDED">Suspended</option>
            </Select>
          </div>
        </div>
      </Card>

      {/* Table */}
      {filteredOrgs.length === 0 && !isLoading ? (
        <EmptyState
          title="No school organizations found"
          description={search ? 'Try adjusting your search criteria.' : 'Create your first school tenant to get started.'}
          action={
            <Button onClick={() => setCreateOpen(true)} size="sm">
              <Plus className="h-4 w-4 mr-1.5" />
              Provision School
            </Button>
          }
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredOrgs}
          loading={isLoading}
          rowKey={(r) => r.id ?? r.slug ?? Math.random().toString()}
        />
      )}

      {/* Create School Tenant Modal */}
      <Modal
        open={createOpen}
        onOpenChange={setCreateOpen}
        title="Provision School Organization"
        description="Setup a new multi-tenant school environment with a unique slug and primary subscription plan."
        footer={
          <>
            <Button variant="secondary" onClick={() => setCreateOpen(false)} disabled={createMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleCreateSubmit} loading={createMutation.isPending}>
              Create School Tenant
            </Button>
          </>
        }
      >
        <form onSubmit={handleCreateSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
              {formError}
            </div>
          )}

          <Field id="schoolName" label="School Name" required>
            {(a) => (
              <Input
                {...a}
                value={formData.name}
                onChange={(e) => handleNameChange(e.target.value)}
                placeholder="e.g. Oakridge International School"
              />
            )}
          </Field>

          <Field id="schoolSlug" label="URL Slug" required hint="Used in subdomain / path (e.g. oakridge)">
            {(a) => (
              <Input
                {...a}
                value={formData.slug}
                onChange={(e) => setFormData((p) => ({ ...p, slug: e.target.value.toLowerCase().replace(/[^a-z0-9-]/g, '') }))}
                placeholder="oakridge"
              />
            )}
          </Field>

          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="schoolEmail" label="Official Contact Email" required>
              {(a) => (
                <Input
                  {...a}
                  type="email"
                  value={formData.email}
                  onChange={(e) => setFormData((p) => ({ ...p, email: e.target.value }))}
                  placeholder="admin@oakridge.edu"
                />
              )}
            </Field>

            <Field id="schoolPhone" label="Contact Phone">
              {(a) => (
                <Input
                  {...a}
                  value={formData.phone ?? ''}
                  onChange={(e) => setFormData((p) => ({ ...p, phone: e.target.value }))}
                  placeholder="+1 (555) 019-2834"
                />
              )}
            </Field>
          </div>

          <Field id="schoolPlan" label="Commercial Subscription Plan" required>
            {(a) => (
              <Select
                {...a}
                value={formData.planId}
                onChange={(e) => setFormData((p) => ({ ...p, planId: e.target.value }))}
                placeholder="Select initial subscription plan..."
              >
                {(plans ?? []).map((plan) => (
                  <option key={plan.id} value={plan.id}>
                    {plan.name} ({plan.code}) - {plan.price ? `$${plan.price}/mo` : 'Free'}
                  </option>
                ))}
              </Select>
            )}
          </Field>

          <Field id="schoolAddress" label="Campus Headquarter Address">
            {(a) => (
              <Input
                {...a}
                value={formData.address ?? ''}
                onChange={(e) => setFormData((p) => ({ ...p, address: e.target.value }))}
                placeholder="100 Education Way, City, State"
              />
            )}
          </Field>
        </form>
      </Modal>

      {/* Organization Details & Segment Modal */}
      <Modal
        open={!!detailOrgId}
        onOpenChange={(open) => !open && setDetailOrgId(null)}
        title={detailQuery.data?.name ?? 'Organization Details'}
        description={`Identifier: ${detailQuery.data?.id ?? detailOrgId}`}
        size="lg"
        footer={
          <div className="flex w-full items-center justify-between">
            {canImpersonate && detailQuery.data ? (
              <Button
                variant="primary"
                onClick={() => setImpersonateTarget(detailQuery.data as any)}
                disabled={impersonateMutation.isPending}
              >
                <LogIn className="h-4 w-4 mr-1.5" />
                Impersonate Workspace
              </Button>
            ) : <div />}
            <Button variant="secondary" onClick={() => setDetailOrgId(null)}>
              Close
            </Button>
          </div>
        }
      >
        <div className="space-y-5">
          {/* Segment Selector Tabs */}
          <div className="flex border-b border-line">
            {(['general', 'billing', 'limits', 'usage'] as const).map((seg) => (
              <button
                key={seg}
                type="button"
                onClick={() => setActiveSegment(seg)}
                className={`border-b-2 px-4 py-2 text-sm font-medium transition-colors capitalize ${
                  activeSegment === seg
                    ? 'border-brand text-brand'
                    : 'border-transparent text-ink-3 hover:text-ink'
                }`}
              >
                {seg === 'usage' ? 'Usage & Telemetry' : `${seg} Metadata`}
              </button>
            ))}
          </div>

          {activeSegment === 'general' ? (
            <div className="space-y-4">
              <div className="grid gap-3 sm:grid-cols-2">
                <div className="rounded-lg border border-line bg-surface-2 p-3">
                  <span className="text-xs text-ink-3">Tenant Slug</span>
                  <p className="font-semibold text-ink">{detailQuery.data?.slug ?? '-'}</p>
                </div>
                <div className="rounded-lg border border-line bg-surface-2 p-3">
                  <span className="text-xs text-ink-3">Status</span>
                  <div className="mt-1">
                    <Badge tone={detailQuery.data?.subscriptionStatus === 'ACTIVE' ? 'ok' : 'warn'}>
                      {detailQuery.data?.subscriptionStatus ?? 'ACTIVE'}
                    </Badge>
                  </div>
                </div>
                <div className="rounded-lg border border-line bg-surface-2 p-3">
                  <span className="text-xs text-ink-3">Contact Email</span>
                  <p className="font-medium text-ink">{detailQuery.data?.email ?? '-'}</p>
                </div>
                <div className="rounded-lg border border-line bg-surface-2 p-3">
                  <span className="text-xs text-ink-3">Phone</span>
                  <p className="font-medium text-ink">{detailQuery.data?.phone ?? '-'}</p>
                </div>
              </div>

              {detailQuery.data?.address && (
                <div className="rounded-lg border border-line bg-surface-2 p-3">
                  <span className="text-xs text-ink-3">Campus Address</span>
                  <p className="text-sm text-ink">{detailQuery.data.address}</p>
                </div>
              )}
            </div>
          ) : activeSegment === 'usage' ? (
            <div className="space-y-4">
              {usageQuery.isLoading ? (
                <p className="text-xs text-ink-3">Loading tenant telemetry…</p>
              ) : usageData ? (
                <div className="grid gap-3 sm:grid-cols-2">
                  <div className="rounded-lg border border-line bg-surface-2 p-3">
                    <span className="text-xs text-ink-3">Total Campuses / Branches</span>
                    <p className="text-lg font-semibold text-ink">{usageData.totalBranchesCount ?? 0}</p>
                  </div>
                  <div className="rounded-lg border border-line bg-surface-2 p-3">
                    <span className="text-xs text-ink-3">Active Users</span>
                    <p className="text-lg font-semibold text-ink">{usageData.activeUsersCount ?? 0}</p>
                  </div>
                  <div className="rounded-lg border border-line bg-surface-2 p-3">
                    <span className="text-xs text-ink-3">Audit Logs Recorded</span>
                    <p className="text-lg font-semibold text-ink">{usageData.auditLogsGeneratedCount ?? 0}</p>
                  </div>
                  <div className="rounded-lg border border-line bg-surface-2 p-3">
                    <span className="text-xs text-ink-3">Dispatched Messages</span>
                    <p className="text-lg font-semibold text-ink">{usageData.communicationMessagesSentCount ?? 0}</p>
                  </div>
                  <div className="rounded-lg border border-line bg-surface-2 p-3 sm:col-span-2">
                    <span className="text-xs text-ink-3">Background Queue Tasks</span>
                    <p className="text-lg font-semibold text-ink">{usageData.backgroundJobsProcessedCount ?? 0}</p>
                  </div>
                </div>
              ) : (
                <div className="rounded-lg border border-line bg-surface-2 p-4 text-center text-xs text-ink-3">
                  No telemetry metrics recorded yet for this organization.
                </div>
              )}
            </div>
          ) : (
            <div className="space-y-3">
              <p className="text-xs text-ink-3">
                Live segment payload fetched from platform backend:
              </p>
              <pre className="max-h-60 overflow-auto rounded-lg border border-line bg-surface-2 p-3 text-xs text-ink">
                {JSON.stringify(segmentQuery.data ?? { status: 'Segment data is empty or defaults applied.' }, null, 2)}
              </pre>
            </div>
          )}
        </div>
      </Modal>

      {/* Suspend Confirmation Dialog */}
      <ConfirmDialog
        open={!!suspendTarget}
        onOpenChange={(open) => !open && setSuspendTarget(null)}
        title="Suspend Organization"
        description={
          <>
            Are you sure you want to suspend <strong>{suspendTarget?.name}</strong>?
            Users belonging to this school will be temporarily prevented from accessing the tenant portal.
          </>
        }
        confirmLabel="Suspend School"
        danger
        onConfirm={handleSuspend}
      />

      {/* Activate Confirmation Dialog */}
      <ConfirmDialog
        open={!!activateTarget}
        onOpenChange={(open) => !open && setActivateTarget(null)}
        title="Activate Organization"
        description={
          <>
            Restore full platform access for <strong>{activateTarget?.name}</strong>?
          </>
        }
        confirmLabel="Activate School"
        onConfirm={handleActivate}
      />

      {/* Impersonation Confirmation Dialog */}
      <ConfirmDialog
        open={!!impersonateTarget}
        onOpenChange={(open) => !open && setImpersonateTarget(null)}
        title={`Impersonate ${impersonateTarget?.name ?? 'School Workspace'}`}
        description={
          <div className="space-y-2 text-sm">
            <p>
              You are about to launch a temporary delegated session for{' '}
              <strong>{impersonateTarget?.name}</strong> (<code>{impersonateTarget?.slug}</code>).
            </p>
            <div className="rounded-lg bg-surface-2 p-3 text-xs space-y-1.5 text-ink-2">
              <p className="font-medium text-ink">Important Security Notices:</p>
              <p>• An <code>IMPERSONATION_STARTED</code> record will be logged in the immutable audit trail.</p>
              <p>• The delegated school-tenant JWT is temporary and expires in ~10 minutes.</p>
              <p>• The tenant workspace will open in a new tab with the target school's administrative context.</p>
            </div>
          </div>
        }
        confirmLabel={impersonateMutation.isPending ? 'Delegating Session…' : 'Launch Delegated Session'}
        onConfirm={handleImpersonate}
      />
    </div>
  )
}

