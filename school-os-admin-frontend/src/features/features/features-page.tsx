import { useState } from 'react'
import {
  Flag,
  Plus,
  Search,
  CheckCircle2,
  XCircle,
  Trash2,
  Edit2,
  Sliders,
  Percent,
} from 'lucide-react'
import {
  useGetAllFeatures,
  useGetFeatureByKey,
  useCreateFeature,
  usePatchFeature,
  useDeleteFeature,
  getGetAllFeaturesQueryKey,
} from '@/lib/api/generated/endpoints/platform-feature-flag-controller/platform-feature-flag-controller'
import type { PlatformFeatureFlagResponse, PlatformFeatureFlagRequest } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field, Textarea } from '@/components/ui/primitives'
import { Switch } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'

export function FeaturesPage() {
  const canManage = useAdminPermissions().has('FEATURE_FLAG_MANAGE')
  const [search, setSearch] = useState('')
  const [modalMode, setModalMode] = useState<'create' | 'edit' | null>(null)
  const [selectedKey, setSelectedKey] = useState<string | null>(null)
  const [deleteTarget, setDeleteTarget] = useState<PlatformFeatureFlagResponse | null>(null)

  const { push: toast } = useToasts()

  // Queries
  const { data: features, isLoading, error, refetch } = useGetAllFeatures()
  const detailQuery = useGetFeatureByKey(selectedKey ?? '', {
    query: { enabled: !!selectedKey },
  })

  // Mutations
  const createMutation = useCreateFeature()
  const patchMutation = usePatchFeature()
  const deleteMutation = useDeleteFeature()

  // Form state
  const initialForm: PlatformFeatureFlagRequest = {
    featureKey: '',
    description: '',
    enabled: true,
    rolloutPercentage: 100,
  }
  const [form, setForm] = useState<PlatformFeatureFlagRequest>(initialForm)
  const [formError, setFormError] = useState<string | null>(null)

  const handleOpenCreate = () => {
    setForm(initialForm)
    setFormError(null)
    setModalMode('create')
  }

  const handleOpenEdit = (flag: PlatformFeatureFlagResponse) => {
    setSelectedKey(flag.featureKey ?? null)
    setForm({
      featureKey: flag.featureKey ?? '',
      description: flag.description ?? '',
      enabled: flag.enabled ?? false,
      rolloutPercentage: flag.rolloutPercentage ?? 100,
    })
    setFormError(null)
    setModalMode('edit')
  }

  const handleFormSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!form.featureKey) {
      setFormError('Please specify a unique feature flag key.')
      return
    }

    try {
      if (modalMode === 'create') {
        await createMutation.mutateAsync({ data: form })
        toast(`Feature flag "${form.featureKey}" created.`, 'ok')
      } else if (modalMode === 'edit' && selectedKey) {
        await patchMutation.mutateAsync({
          key: selectedKey,
          data: form,
        })
        toast(`Feature flag "${form.featureKey}" updated.`, 'ok')
      }
      queryClient.invalidateQueries({ queryKey: getGetAllFeaturesQueryKey() })
      setModalMode(null)
    } catch (err: any) {
      setFormError(err?.message ?? 'Failed to save feature flag.')
    }
  }

  const handleQuickToggle = async (flag: PlatformFeatureFlagResponse) => {
    if (!flag.featureKey) return
    const nextState = !flag.enabled
    try {
      await patchMutation.mutateAsync({
        key: flag.featureKey,
        data: {
          featureKey: flag.featureKey,
          description: flag.description,
          enabled: nextState,
          rolloutPercentage: flag.rolloutPercentage ?? 100,
        },
      })
      toast(`Flag "${flag.featureKey}" ${nextState ? 'enabled' : 'disabled'}.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllFeaturesQueryKey() })
    } catch (err: any) {
      toast(err?.message ?? 'Failed to toggle feature flag.', 'danger')
    }
  }

  const handleDelete = async () => {
    if (!deleteTarget?.featureKey) return
    try {
      await deleteMutation.mutateAsync({ key: deleteTarget.featureKey })
      toast(`Feature flag "${deleteTarget.featureKey}" deleted.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllFeaturesQueryKey() })
      setDeleteTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to delete feature flag.', 'danger')
    }
  }

  const filteredFeatures = (features ?? []).filter((f) => {
    return (
      !search ||
      f.featureKey?.toLowerCase().includes(search.toLowerCase()) ||
      f.description?.toLowerCase().includes(search.toLowerCase())
    )
  })

  const columns: Column<PlatformFeatureFlagResponse>[] = [
    {
      header: 'Feature Flag Key',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-mono font-semibold text-ink">{row.featureKey}</span>
          <p className="text-xs text-ink-3 line-clamp-1">{row.description || 'No description'}</p>
        </div>
      ),
    },
    {
      header: 'Rollout Reach',
      cell: (row) => (
        <div className="flex items-center gap-1.5 text-xs text-ink-2">
          <Percent className="h-3.5 w-3.5 text-brand" />
          <span className="font-semibold tabular-nums">{row.rolloutPercentage ?? 100}%</span>
          <span className="text-ink-3">of tenants</span>
        </div>
      ),
    },
    {
      header: 'State',
      cell: (row) => (
        <Badge tone={row.enabled ? 'ok' : 'neutral'}>
          {row.enabled ? 'Enabled' : 'Disabled'}
        </Badge>
      ),
    },
    {
      header: 'Quick Toggle',
      cell: (row) => (
        <div onClick={(e) => e.stopPropagation()}>
          {canManage && (
            <Switch
              label={`Toggle ${row.featureKey}`}
              checked={row.enabled ?? false}
              onCheckedChange={() => handleQuickToggle(row)}
            />
          )}
        </div>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          {canManage && (
            <>
              <Button
                variant="ghost"
                size="sm"
                onClick={() => handleOpenEdit(row)}
                title="Edit Flag"
              >
                <Edit2 className="h-4 w-4" />
              </Button>

              <Button
                variant="ghost"
                size="sm"
                onClick={() => setDeleteTarget(row)}
                title="Delete Flag"
                className="text-danger hover:text-danger"
              >
                <Trash2 className="h-4 w-4" />
              </Button>
            </>
          )}
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Feature Flags & Progressive Rollouts"
        description="Gate platform capabilities, control canary deployments, and toggle global feature rollouts across school tenants."
        actions={canManage ? (
          <Button onClick={handleOpenCreate}>
            <Plus className="h-4 w-4 mr-1.5" />
            New Feature Flag
          </Button>
        ) : undefined}
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      <Card className="p-4">
        <div className="relative max-w-md">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
          <Input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search feature flags by key or description..."
            className="pl-9"
          />
        </div>
      </Card>

      {filteredFeatures.length === 0 && !isLoading ? (
        <EmptyState
          title="No feature flags defined"
          description="Create your first feature flag to control system capabilities."
          action={canManage ? (
            <Button onClick={handleOpenCreate} size="sm">
              <Plus className="h-4 w-4 mr-1.5" />
              New Feature Flag
            </Button>
          ) : undefined}
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredFeatures}
          loading={isLoading}
          rowKey={(r) => r.id ?? r.featureKey ?? Math.random().toString()}
        />
      )}

      {/* Flag Create / Edit Modal */}
      <Modal
        open={modalMode !== null}
        onOpenChange={(open) => !open && setModalMode(null)}
        title={modalMode === 'create' ? 'Create Feature Flag' : 'Edit Feature Flag'}
        description="Configure target rollout percentage and initial activation state."
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalMode(null)} disabled={createMutation.isPending || patchMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleFormSubmit} loading={createMutation.isPending || patchMutation.isPending}>
              {modalMode === 'create' ? 'Create Flag' : 'Save Changes'}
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

          <Field id="flagKey" label="Feature Flag Key" required hint="Lowercase underscore format, e.g. ai_report_card_generator">
            {(a) => (
              <Input
                {...a}
                value={form.featureKey}
                disabled={modalMode === 'edit'}
                onChange={(e) => setForm((p) => ({ ...p, featureKey: e.target.value.toLowerCase().replace(/[^a-z0-9_]/g, '') }))}
                placeholder="ai_report_card_generator"
              />
            )}
          </Field>

          <Field id="flagDesc" label="Description & Release Notes">
            {(a) => (
              <Textarea
                {...a}
                value={form.description ?? ''}
                onChange={(e) => setForm((p) => ({ ...p, description: e.target.value }))}
                placeholder="Enables LLM-assisted report card remarks in teacher portal..."
                className="min-h-20"
              />
            )}
          </Field>

          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="flagRollout" label="Rollout Percentage (0 - 100%)">
              {(a) => (
                <Input
                  {...a}
                  type="number"
                  min="0"
                  max="100"
                  value={form.rolloutPercentage}
                  onChange={(e) => setForm((p) => ({ ...p, rolloutPercentage: parseInt(e.target.value) || 0 }))}
                />
              )}
            </Field>

            <div className="space-y-1.5 pt-1">
              <label className="text-sm font-medium text-ink">Activation State</label>
              <div className="flex items-center gap-3 h-10">
                <Switch
                  label="Enabled"
                  checked={form.enabled}
                  onCheckedChange={(checked) => setForm((p) => ({ ...p, enabled: checked }))}
                />
                <span className="text-xs text-ink-2">
                  {form.enabled ? 'Active for eligible tenants' : 'Disabled globally'}
                </span>
              </div>
            </div>
          </div>
        </form>
      </Modal>

      {/* Delete Confirmation */}
      <ConfirmDialog
        open={!!deleteTarget}
        onOpenChange={(open) => !open && setDeleteTarget(null)}
        title="Delete Feature Flag"
        description={
          <>
            Permanently delete feature flag <strong>{deleteTarget?.featureKey}</strong>?
            Any dependent features in the school client will fall back to default behavior.
          </>
        }
        confirmLabel="Delete Flag"
        danger
        onConfirm={handleDelete}
      />
    </div>
  )
}

