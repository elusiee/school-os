import { useState } from 'react'
import {
  CreditCard,
  Plus,
  Search,
  CheckCircle2,
  XCircle,
  Eye,
  Edit2,
  Trash2,
  Sparkles,
  Users,
  HardDrive,
  GitBranch,
} from 'lucide-react'
import {
  useGetAllPlans,
  useGetPlanById,
  useCreatePlan,
  useUpdatePlan,
  useActivatePlan,
  useDeactivatePlan,
  useDeletePlan,
  getGetAllPlansQueryKey,
} from '@/lib/api/generated/endpoints/platform-plan-manager-controller/platform-plan-manager-controller'
import type { PlatformPlanResponse, PlatformPlanRequest } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useCurrency, SUPPORTED_CURRENCIES } from '@/stores/currency'

export function PlansPage() {
  const currentCurrency = useCurrency((s) => s.currency)
  const formatCurrency = useCurrency((s) => s.format)
  const [search, setSearch] = useState('')
  const [modalMode, setModalMode] = useState<'create' | 'edit' | null>(null)
  const [activePlanId, setActivePlanId] = useState<string | null>(null)
  const [deleteTarget, setDeleteTarget] = useState<PlatformPlanResponse | null>(null)
  const [toggleTarget, setToggleTarget] = useState<PlatformPlanResponse | null>(null)

  const { push: toast } = useToasts()

  // Queries
  const { data: plans, isLoading, error, refetch } = useGetAllPlans()
  const detailQuery = useGetPlanById(activePlanId ?? '', {
    query: { enabled: !!activePlanId },
  })

  // Mutations
  const createMutation = useCreatePlan()
  const updateMutation = useUpdatePlan()
  const activateMutation = useActivatePlan()
  const deactivateMutation = useDeactivatePlan()
  const deleteMutation = useDeletePlan()

  // Form
  const initialForm: PlatformPlanRequest = {
    name: '',
    code: '',
    description: '',
    price: 0,
    currency: currentCurrency || 'NGN',
    billingInterval: 'MONTHLY',
    maxStudents: 500,
    maxUsers: 50,
    maxBranches: 2,
    storageLimitMb: 10240,
    aiCredits: 100,
  }
  const [formData, setFormData] = useState<PlatformPlanRequest>(initialForm)
  const [formError, setFormError] = useState<string | null>(null)

  const handleOpenCreate = () => {
    setFormData(initialForm)
    setFormError(null)
    setModalMode('create')
  }

  const handleOpenEdit = (plan: PlatformPlanResponse) => {
    setFormData({
      name: plan.name ?? '',
      code: plan.code ?? '',
      description: plan.description ?? '',
      price: plan.price ?? 0,
      currency: plan.currency ?? 'USD',
      billingInterval: plan.billingInterval ?? 'MONTHLY',
      maxStudents: plan.maxStudents ?? 500,
      maxUsers: plan.maxUsers ?? 50,
      maxBranches: plan.maxBranches ?? 2,
      storageLimitMb: plan.storageLimitMb ?? 10240,
      aiCredits: plan.aiCredits ?? 100,
    })
    setActivePlanId(plan.id ?? null)
    setFormError(null)
    setModalMode('edit')
  }

  const handleFormSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!formData.name || !formData.code || formData.price < 0) {
      setFormError('Please fill in valid name, code, and pricing.')
      return
    }

    try {
      if (modalMode === 'create') {
        await createMutation.mutateAsync({ data: formData })
        toast(`Plan "${formData.name}" created successfully.`, 'ok')
      } else if (modalMode === 'edit' && activePlanId) {
        await updateMutation.mutateAsync({ id: activePlanId, data: formData })
        toast(`Plan "${formData.name}" updated successfully.`, 'ok')
      }
      queryClient.invalidateQueries({ queryKey: getGetAllPlansQueryKey() })
      setModalMode(null)
    } catch (err: any) {
      setFormError(err?.message ?? 'Failed to save subscription plan.')
    }
  }

  const handleToggleStatus = async () => {
    if (!toggleTarget?.id) return
    try {
      if (toggleTarget.isActive) {
        await deactivateMutation.mutateAsync({ id: toggleTarget.id })
        toast(`Plan "${toggleTarget.name}" deactivated.`, 'neutral')
      } else {
        await activateMutation.mutateAsync({ id: toggleTarget.id })
        toast(`Plan "${toggleTarget.name}" activated.`, 'ok')
      }
      queryClient.invalidateQueries({ queryKey: getGetAllPlansQueryKey() })
      setToggleTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to update plan status.', 'danger')
    }
  }

  const handleDelete = async () => {
    if (!deleteTarget?.id) return
    try {
      await deleteMutation.mutateAsync({ id: deleteTarget.id })
      toast(`Plan "${deleteTarget.name}" deleted.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllPlansQueryKey() })
      setDeleteTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to delete plan.', 'danger')
    }
  }

  const filteredPlans = (plans ?? []).filter((p) => {
    return (
      !search ||
      p.name?.toLowerCase().includes(search.toLowerCase()) ||
      p.code?.toLowerCase().includes(search.toLowerCase()) ||
      p.description?.toLowerCase().includes(search.toLowerCase())
    )
  })

  const columns: Column<PlatformPlanResponse>[] = [
    {
      header: 'Plan Name & Code',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">{row.name}</span>
          <p className="text-xs text-ink-3">code: {row.code}</p>
        </div>
      ),
    },
    {
      header: 'Pricing & Interval',
      cell: (row) => (
        <span className="font-medium text-ink">
          {formatCurrency(row.price, row.currency)} / {row.billingInterval?.toLowerCase()}
        </span>
      ),
    },
    {
      header: 'Tier Capacity',
      cell: (row) => (
        <div className="flex flex-wrap gap-2 text-xs text-ink-2">
          <span>{row.maxStudents ?? '∞'} students</span>
          <span>•</span>
          <span>{row.maxBranches ?? '1'} branch</span>
          <span>•</span>
          <span>{row.storageLimitMb ? `${Math.round(row.storageLimitMb / 1024)}GB` : 'Standard'}</span>
        </div>
      ),
    },
    {
      header: 'Status',
      cell: (row) => (
        <Badge tone={row.isActive ? 'ok' : 'neutral'}>
          {row.isActive ? 'Active' : 'Archived'}
        </Badge>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          <Button
            variant="ghost"
            size="sm"
            onClick={() => handleOpenEdit(row)}
            title="Edit Plan"
          >
            <Edit2 className="h-4 w-4" />
          </Button>

          <Button
            variant="ghost"
            size="sm"
            onClick={() => setToggleTarget(row)}
            title={row.isActive ? 'Deactivate' : 'Activate'}
            className={row.isActive ? 'text-warn' : 'text-ok'}
          >
            {row.isActive ? <XCircle className="h-4 w-4" /> : <CheckCircle2 className="h-4 w-4" />}
          </Button>

          <Button
            variant="ghost"
            size="sm"
            onClick={() => setDeleteTarget(row)}
            title="Delete Plan"
            className="text-danger hover:text-danger"
          >
            <Trash2 className="h-4 w-4" />
          </Button>
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Subscription Plans & Pricing"
        description="Define commercial SaaS pricing tiers, student enrollment ceilings, storage quotas, and platform features."
        actions={
          <Button onClick={handleOpenCreate}>
            <Plus className="h-4 w-4 mr-1.5" />
            Create Plan
          </Button>
        }
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      <Card className="p-4">
        <div className="relative max-w-md">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
          <Input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search plans by name, code, or description..."
            className="pl-9"
          />
        </div>
      </Card>

      {filteredPlans.length === 0 && !isLoading ? (
        <EmptyState
          title="No subscription plans configured"
          description="Create your first billing plan to begin onboarding schools into commercial tiers."
          action={
            <Button onClick={handleOpenCreate} size="sm">
              <Plus className="h-4 w-4 mr-1.5" />
              Create Plan
            </Button>
          }
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredPlans}
          loading={isLoading}
          rowKey={(r) => r.id ?? r.code ?? Math.random().toString()}
        />
      )}

      {/* Plan Form Modal (Create / Edit) */}
      <Modal
        open={modalMode !== null}
        onOpenChange={(open) => !open && setModalMode(null)}
        title={modalMode === 'create' ? 'Create Subscription Plan' : 'Edit Plan Configuration'}
        description="Configure tier pricing, resource quotas, and billing cycle cadence."
        size="lg"
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalMode(null)} disabled={createMutation.isPending || updateMutation.isPending}>
              Cancel
            </Button>
            <Button
              onClick={handleFormSubmit}
              loading={createMutation.isPending || updateMutation.isPending}
            >
              {modalMode === 'create' ? 'Create Plan' : 'Save Changes'}
            </Button>
          </>
        }
      >
        <form onSubmit={handleFormSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
              {formError}
            </div>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="planName" label="Plan Name" required>
              {(a) => (
                <Input
                  {...a}
                  value={formData.name}
                  onChange={(e) => setFormData((p) => ({ ...p, name: e.target.value }))}
                  placeholder="e.g. Growth Academy"
                />
              )}
            </Field>

            <Field id="planCode" label="Unique Plan Code" required hint="e.g. GROWTH_ACADEMY">
              {(a) => (
                <Input
                  {...a}
                  value={formData.code}
                  onChange={(e) => setFormData((p) => ({ ...p, code: e.target.value.toUpperCase().replace(/[^A-Z0-9_]/g, '') }))}
                  placeholder="GROWTH_ACADEMY"
                />
              )}
            </Field>
          </div>

          <Field id="planDesc" label="Description">
            {(a) => (
              <Textarea
                {...a}
                value={formData.description ?? ''}
                onChange={(e) => setFormData((p) => ({ ...p, description: e.target.value }))}
                placeholder="Ideal for growing K-12 schools with multi-campus branches..."
                className="min-h-20"
              />
            )}
          </Field>

          <div className="grid gap-3 sm:grid-cols-3">
            <Field id="planPrice" label="Price" required>
              {(a) => (
                <Input
                  {...a}
                  type="number"
                  min="0"
                  step="0.01"
                  value={formData.price}
                  onChange={(e) => setFormData((p) => ({ ...p, price: parseFloat(e.target.value) || 0 }))}
                />
              )}
            </Field>

            <Field id="planCurrency" label="Currency" required>
              {(a) => (
                <Select
                  {...a}
                  value={formData.currency}
                  onChange={(e) => setFormData((p) => ({ ...p, currency: e.target.value }))}
                >
                  {SUPPORTED_CURRENCIES.map((c) => (
                    <option key={c.code} value={c.code}>
                      {c.code} ({c.symbol}) - {c.label}
                    </option>
                  ))}
                </Select>
              )}
            </Field>

            <Field id="planInterval" label="Billing Cadence" required>
              {(a) => (
                <Select
                  {...a}
                  value={formData.billingInterval}
                  onChange={(e) => setFormData((p) => ({ ...p, billingInterval: e.target.value }))}
                >
                  <option value="MONTHLY">Monthly</option>
                  <option value="ANNUALLY">Annually</option>
                  <option value="TERMLY">Termly (3x/yr)</option>
                  <option value="LIFETIME">One-time / Lifetime</option>
                </Select>
              )}
            </Field>
          </div>

          <div className="border-t border-line pt-3">
            <h4 className="text-xs font-semibold uppercase tracking-wider text-ink-3 mb-3">
              Quota Limits & Inclusions
            </h4>
            <div className="grid gap-3 sm:grid-cols-3">
              <Field id="maxStudents" label="Max Students">
                {(a) => (
                  <Input
                    {...a}
                    type="number"
                    min="1"
                    value={formData.maxStudents ?? ''}
                    onChange={(e) => setFormData((p) => ({ ...p, maxStudents: parseInt(e.target.value) || undefined }))}
                    placeholder="Unlimited (blank)"
                  />
                )}
              </Field>

              <Field id="maxBranches" label="Max Campuses">
                {(a) => (
                  <Input
                    {...a}
                    type="number"
                    min="1"
                    value={formData.maxBranches ?? ''}
                    onChange={(e) => setFormData((p) => ({ ...p, maxBranches: parseInt(e.target.value) || undefined }))}
                  />
                )}
              </Field>

              <Field id="storageQuota" label="Storage (MB)">
                {(a) => (
                  <Input
                    {...a}
                    type="number"
                    min="100"
                    value={formData.storageLimitMb ?? ''}
                    onChange={(e) => setFormData((p) => ({ ...p, storageLimitMb: parseInt(e.target.value) || undefined }))}
                    placeholder="10240 MB"
                  />
                )}
              </Field>
            </div>
          </div>
        </form>
      </Modal>

      {/* Delete Confirmation */}
      <ConfirmDialog
        open={!!deleteTarget}
        onOpenChange={(open) => !open && setDeleteTarget(null)}
        title="Delete Pricing Plan"
        description={
          <>
            Are you sure you want to permanently delete plan <strong>{deleteTarget?.name}</strong>?
            Schools already enrolled will remain active, but no new schools can be provisioned on this plan.
          </>
        }
        confirmLabel="Delete Plan"
        danger
        onConfirm={handleDelete}
      />

      {/* Status Toggle Confirmation */}
      <ConfirmDialog
        open={!!toggleTarget}
        onOpenChange={(open) => !open && setToggleTarget(null)}
        title={toggleTarget?.isActive ? 'Deactivate Plan' : 'Activate Plan'}
        description={
          <>
            {toggleTarget?.isActive ? 'Deactivating' : 'Activating'} <strong>{toggleTarget?.name}</strong>.
          </>
        }
        confirmLabel={toggleTarget?.isActive ? 'Deactivate' : 'Activate'}
        danger={toggleTarget?.isActive}
        onConfirm={handleToggleStatus}
      />
    </div>
  )
}

