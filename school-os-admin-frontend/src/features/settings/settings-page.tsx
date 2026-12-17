import { useState, useEffect } from 'react'
import { useSearch } from '@tanstack/react-router'
import {
  Settings,
  Shield,
  Server,
  Plus,
  Search,
  CheckCircle2,
  Lock,
  Cpu,
  Database,
  HardDrive,
  Activity,
  Edit2,
  Check,
  X,
  Save,
  Key,
  Coins,
  Palette,
  Sparkles,
} from 'lucide-react'
import { TwoFactorSection } from './two-factor-section'
import { PlatformThemeSection } from './platform-theme-section'
import { PreloaderSection } from './preloader-section'
import { SubscriptionGatewaySection } from './subscription-gateway-section'
import { useCurrency, SUPPORTED_CURRENCIES } from '@/stores/currency'
import {
  useGetAllSettings,
  useSaveOrUpdateSetting,
  useRead,
  useUpdate7,
  useGetSettingByKey,
  getGetAllSettingsQueryKey,
} from '@/lib/api/generated/endpoints/platform-setting-controller/platform-setting-controller'
import {
  useGetPlatformHealthDiagnostics,
  useGetPlatformInfoDiagnostics,
} from '@/lib/api/generated/endpoints/platform-system-health-controller/platform-system-health-controller'
import type {
  PlatformSettingResponse,
  PlatformSettingUpsertRequest,
  RecaptchaUpdateRequest,
} from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field, Textarea } from '@/components/ui/primitives'
import { Switch } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'

export function SettingsPage() {
  const { has } = useAdminPermissions()
  const canViewSystem = has('SYSTEM_VIEW')
  const canManageSystem = has('SYSTEM_MANAGE')
  const searchParams = useSearch({ strict: false }) as { tab?: string }
  const requestedTab =
    searchParams.tab === 'security' ||
    searchParams.tab === 'preferences' ||
    searchParams.tab === 'recaptcha' ||
    searchParams.tab === 'diagnostics' ||
    searchParams.tab === 'theme' ||
    searchParams.tab === 'preloader'
      ? searchParams.tab
      : 'settings'
  const globalTabs = ['settings', 'recaptcha', 'diagnostics', 'theme', 'preloader']
  const initialTab = canViewSystem || !globalTabs.includes(requestedTab)
    ? requestedTab
    : 'security'

  const [activeTab, setActiveTab] = useState<'settings' | 'security' | 'preferences' | 'recaptcha' | 'diagnostics' | 'theme' | 'preloader'>(initialTab)
  const [search, setSearch] = useState('')
  const [settingModalOpen, setSettingModalOpen] = useState(false)
  const [selectedKey, setSelectedKey] = useState<string | null>(null)
  const [editingKey, setEditingKey] = useState<string | null>(null)
  const [editingValue, setEditingValue] = useState('')

  const { currency, setCurrency, format: formatCurrency } = useCurrency()

  const { push: toast } = useToasts()

  // Queries
  const settingsQuery = useGetAllSettings({
    query: { enabled: activeTab === 'settings' && canViewSystem },
  })
  const singleSettingQuery = useGetSettingByKey(selectedKey ?? '', {
    query: { enabled: !!selectedKey && canViewSystem },
  })
  const recaptchaQuery = useRead({
    query: { enabled: activeTab === 'recaptcha' && canViewSystem },
  })
  const healthQuery = useGetPlatformHealthDiagnostics({
    query: { enabled: activeTab === 'diagnostics' && canViewSystem },
  })
  const infoQuery = useGetPlatformInfoDiagnostics({
    query: { enabled: activeTab === 'diagnostics' && canViewSystem },
  })

  // Mutations
  const saveSettingMutation = useSaveOrUpdateSetting()
  const updateRecaptchaMutation = useUpdate7()

  // Setting form
  const initialSettingForm: PlatformSettingUpsertRequest = {
    settingKey: '',
    settingValue: '',
    description: '',
    isSensitive: false,
  }
  const [settingForm, setSettingForm] = useState<PlatformSettingUpsertRequest>(initialSettingForm)
  const [settingError, setSettingError] = useState<string | null>(null)

  // Recaptcha form
  const [recaptchaForm, setRecaptchaForm] = useState<RecaptchaUpdateRequest>({
    siteKey: '',
    secretKey: '',
    minScore: 0.5,
  })

  useEffect(() => {
    if (recaptchaQuery.data) {
      const data = recaptchaQuery.data as any
      setRecaptchaForm({
        siteKey: data.siteKey ?? '',
        secretKey: data.secretKey ?? '',
        minScore: data.minScore ?? 0.5,
      })
    }
  }, [recaptchaQuery.data])

  const handleSettingSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!settingForm.settingKey) {
      setSettingError('Setting key is required.')
      return
    }

    try {
      await saveSettingMutation.mutateAsync({ data: settingForm })
      toast(`Setting "${settingForm.settingKey}" stored successfully.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllSettingsQueryKey() })
      setSettingModalOpen(false)
      setSettingForm(initialSettingForm)
      setSettingError(null)
    } catch (err: any) {
      setSettingError(err?.message ?? 'Failed to save configuration setting.')
    }
  }

  const handleRecaptchaSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!canManageSystem) return
    try {
      await updateRecaptchaMutation.mutateAsync({ data: recaptchaForm })
      toast('reCAPTCHA security settings updated successfully.', 'ok')
    } catch (err: any) {
      toast(err?.message ?? 'Failed to update reCAPTCHA configuration.', 'danger')
    }
  }

  const handleEditSetting = (row: PlatformSettingResponse) => {
    if (!canManageSystem) return
    setSelectedKey(row.settingKey ?? null)
    setSettingForm({
      settingKey: row.settingKey ?? '',
      // Sensitive values are masked by the API; never load the mask into the form.
      settingValue: row.isSensitive ? '' : (row.settingValue ?? ''),
      description: row.description ?? '',
      isSensitive: row.isSensitive ?? false,
    })
    setSettingError(null)
    setSettingModalOpen(true)
  }

  const startInlineEdit = (row: PlatformSettingResponse) => {
    if (!canManageSystem) return
    setEditingKey(row.settingKey ?? null)
    setEditingValue(row.isSensitive ? '' : (row.settingValue ?? ''))
  }

  const commitInlineEdit = async (row: PlatformSettingResponse) => {
    if (!canManageSystem || !row.settingKey) return
    try {
      await saveSettingMutation.mutateAsync({
        data: {
          settingKey: row.settingKey,
          settingValue: editingValue,
          description: row.description ?? '',
          isSensitive: row.isSensitive ?? false,
        },
      })
      await queryClient.invalidateQueries({ queryKey: getGetAllSettingsQueryKey() })
      setEditingKey(null)
      toast(`Setting "${row.settingKey}" updated.`, 'ok')
    } catch (err: any) {
      toast(err?.message ?? 'Failed to update setting.', 'danger')
    }
  }

  const filteredSettings = (settingsQuery.data ?? []).filter((s) => {
    return (
      !search ||
      s.settingKey?.toLowerCase().includes(search.toLowerCase()) ||
      s.description?.toLowerCase().includes(search.toLowerCase())
    )
  })

  const columns: Column<PlatformSettingResponse>[] = [
    {
      header: 'Configuration Key',
      primary: true,
      className: 'w-[27%]',
      cell: (row) => (
        <div>
          <span className="font-mono font-semibold text-ink">{row.settingKey}</span>
          <p className="text-xs text-ink-3 line-clamp-1">{row.description || 'No description'}</p>
        </div>
      ),
    },
    {
      header: 'Value',
      className: 'w-[30%]',
      cell: (row) => editingKey === row.settingKey ? (
        <div className="flex items-center gap-1">
          <Input
            autoFocus
            type={row.isSensitive ? 'password' : 'text'}
            value={editingValue}
            onChange={(e) => setEditingValue(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') void commitInlineEdit(row)
              if (e.key === 'Escape') setEditingKey(null)
            }}
            placeholder={row.isSensitive ? 'Keep current' : 'Value'}
            className="h-8 min-w-0 flex-1"
          />
          <Button
            size="sm"
            className="px-2"
            aria-label="Save value"
            title="Save value"
            loading={saveSettingMutation.isPending}
            onClick={() => void commitInlineEdit(row)}
          >
            <Check className="h-4 w-4" />
          </Button>
          <Button
            size="sm"
            variant="ghost"
            className="px-2"
            aria-label="Cancel edit"
            title="Cancel edit"
            onClick={() => setEditingKey(null)}
          >
            <X className="h-4 w-4" />
          </Button>
        </div>
      ) : canManageSystem ? (
        <button
          type="button"
          onClick={() => startInlineEdit(row)}
          title="Click to edit this value"
          className="group flex w-full min-w-0 items-center gap-2 text-left font-mono text-xs text-ink-2 hover:text-brand"
        >
          <span className="truncate">{row.isSensitive ? '••••••••••••••••' : (row.settingValue || '(empty)')}</span>
          <Edit2 className="h-3.5 w-3.5 shrink-0 opacity-0 group-hover:opacity-100" aria-hidden />
        </button>
      ) : (
        <span className="block truncate font-mono text-xs text-ink-2">
          {row.isSensitive ? '••••••••••••••••' : (row.settingValue || '(empty)')}
        </span>
      ),
    },
    {
      header: 'Security Classification',
      className: 'w-[17%]',
      cell: (row) => (
        <Badge tone={row.isSensitive ? 'warn' : 'neutral'}>
          {row.isSensitive ? 'Encrypted / Secret' : 'Standard Config'}
        </Badge>
      ),
    },
    {
      header: 'Last Modifier',
      className: 'w-[17%]',
      cell: (row) => (
        <span className="block truncate text-xs text-ink-3" title={row.updatedByAdminEmail || 'System'}>
          {row.updatedByAdminEmail || 'System'}
        </span>
      ),
    },
    {
      header: 'Actions',
      className: 'w-[9%] whitespace-nowrap text-right',
      cell: (row) => canManageSystem ? (
        <Button
          variant="ghost"
          size="sm"
          onClick={() => handleEditSetting(row)}
          title="Edit Configuration"
        >
          <Edit2 className="h-4 w-4" />
        </Button>
      ) : null,
    },
  ]

  const health = healthQuery.data
  const info = infoQuery.data as any

  return (
    <div className="space-y-6">
      <PageHeader
        title="System Settings & Diagnostics"
        description="Global platform parameters, Google reCAPTCHA bot mitigation, and live JVM / infrastructure telemetry."
      />

      {/* Tabs */}
      <div className="flex border-b border-line">
        {[
          { id: 'settings', label: 'Platform Properties', icon: Settings, requiresSystemView: true },
          { id: 'security', label: 'Security & 2FA', icon: Lock },
          { id: 'preferences', label: 'Currency & Display', icon: Coins },
          { id: 'theme', label: 'Platform Theme', icon: Palette, requiresSystemView: true },
          { id: 'preloader', label: 'Pre-loader', icon: Sparkles, requiresSystemView: true },
          { id: 'recaptcha', label: 'Bot & reCAPTCHA v3', icon: Shield, requiresSystemView: true },
          { id: 'diagnostics', label: 'System Diagnostics & Telemetry', icon: Server, requiresSystemView: true },
        ].filter((tab) => !tab.requiresSystemView || canViewSystem).map((tab) => {
          const Icon = tab.icon
          const active = activeTab === tab.id
          return (
            <button
              key={tab.id}
              type="button"
              onClick={() => setActiveTab(tab.id as any)}
              className={`flex items-center gap-2 border-b-2 px-5 py-3 text-sm font-medium transition-colors ${
                active
                  ? 'border-brand text-brand font-semibold'
                  : 'border-transparent text-ink-3 hover:text-ink'
              }`}
            >
              <Icon className="h-4 w-4" />
              {tab.label}
            </button>
          )
        })}
      </div>

      {/* Tab 1: Platform Properties */}
      {activeTab === 'settings' && (
        <div className="space-y-4">
          <SubscriptionGatewaySection settings={settingsQuery.data ?? []} />
          <p className="text-xs text-ink-3">
            Click any value in the table to edit it inline. Secrets are hidden and can be replaced by typing a new value.
          </p>
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="relative flex-1 max-w-md">
              <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
              <Input
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search settings by key or description..."
                className="pl-9"
              />
            </div>
            {canManageSystem && <Button onClick={() => { setSettingForm(initialSettingForm); setSettingModalOpen(true); }}>
              <Plus className="h-4 w-4 mr-1.5" />
              Add Setting
            </Button>}
          </div>

          {filteredSettings.length === 0 && !settingsQuery.isLoading ? (
            <EmptyState
              title="No platform properties found"
              description="Platform properties configure global URLs, thresholds, and SaaS integrations."
            />
          ) : (
            <DataTable
              columns={columns}
              rows={filteredSettings}
              loading={settingsQuery.isLoading}
              rowKey={(r) => r.settingKey ?? Math.random().toString()}
              fixed
              compact
            />
          )}
        </div>
      )}

      {/* Tab 2: Security & 2FA */}
      {activeTab === 'security' && <TwoFactorSection />}

      {/* Tab 3: Currency & Display Preferences */}
      {activeTab === 'preferences' && (
        <Card className="max-w-2xl p-6 space-y-6">
          <div>
            <div className="flex items-center gap-2">
              <Coins className="h-5 w-5 text-brand" />
              <h3 className="text-base font-semibold text-ink">Platform Currency & Localization</h3>
            </div>
            <p className="mt-1 text-xs text-ink-2">
              Select the primary currency symbol and format applied across all platform admin financial metrics, payment ledgers, subscription tiers, and plan pricing.
            </p>
          </div>

          <div className="space-y-4 pt-2 border-t border-line">
            <Field
              id="pref-currency"
              label="Default Platform Currency"
              hint="Changes take effect immediately across all dashboard statistics and modules."
            >
              {(a) => (
                <select
                  {...a}
                  value={currency}
                  onChange={(e) => {
                    setCurrency(e.target.value)
                    toast(`Platform display currency switched to ${e.target.value}.`, 'ok')
                  }}
                  className="w-full rounded-lg border border-line bg-surface px-3 py-2 text-sm text-ink focus:border-brand focus:outline-none"
                >
                  {SUPPORTED_CURRENCIES.map((c) => (
                    <option key={c.code} value={c.code}>
                      {c.code} ({c.symbol}) - {c.label}
                    </option>
                  ))}
                </select>
              )}
            </Field>

            <div className="rounded-xl border border-line bg-surface-2 p-4 text-xs space-y-3">
              <span className="font-semibold text-ink uppercase tracking-wider text-[11px]">Live Currency Preview:</span>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-1 text-sm">
                <div className="rounded-lg bg-surface p-3 border border-line">
                  <span className="text-[11px] text-ink-3 block font-medium">Month-to-Date Revenue</span>
                  <span className="font-semibold text-ink text-base">{formatCurrency(2450000)}</span>
                </div>
                <div className="rounded-lg bg-surface p-3 border border-line">
                  <span className="text-[11px] text-ink-3 block font-medium">Standard License Plan</span>
                  <span className="font-semibold text-ink text-base">{formatCurrency(75000)} / mo</span>
                </div>
              </div>
            </div>
          </div>
        </Card>
      )}

      {/* Tab: Platform Theme */}
      {activeTab === 'theme' && <PlatformThemeSection />}

      {/* Tab: Pre-loader */}
      {activeTab === 'preloader' && <PreloaderSection />}

      {/* Tab 4: reCAPTCHA */}
      {activeTab === 'recaptcha' && (
        <Card className="max-w-2xl p-6">
          <form onSubmit={handleRecaptchaSubmit} className="space-y-5">
            <div className="flex items-center gap-2.5 border-b border-line pb-3">
              <Shield className="h-5 w-5 text-brand" />
              <div>
                <h3 className="text-sm font-semibold text-ink">Google reCAPTCHA v3 Defense</h3>
                <p className="text-xs text-ink-3">Defend tenant portals and authentication endpoints against automated abuse.</p>
              </div>
            </div>

            <Field id="rcSite" label="Site Key (Public)">
              {(a) => (
                <Input
                  {...a}
                  value={recaptchaForm.siteKey ?? ''}
                  onChange={(e) => setRecaptchaForm((p) => ({ ...p, siteKey: e.target.value }))}
                  disabled={!canManageSystem}
                  placeholder="6Ld..."
                />
              )}
            </Field>

            <Field id="rcSecret" label="Secret Key (Private)">
              {(a) => (
                <Input
                  {...a}
                  type="password"
                  value={recaptchaForm.secretKey ?? ''}
                  onChange={(e) => setRecaptchaForm((p) => ({ ...p, secretKey: e.target.value }))}
                  disabled={!canManageSystem}
                  placeholder="6Ld..."
                />
              )}
            </Field>

            <Field id="rcScore" label="Minimum Confidence Score (0.0 - 1.0)" hint="Requests scoring lower than this threshold will challenge or block the visitor.">
              {(a) => (
                <Input
                  {...a}
                  type="number"
                  min="0.1"
                  max="1.0"
                  step="0.05"
                  value={recaptchaForm.minScore ?? 0.5}
                  onChange={(e) => setRecaptchaForm((p) => ({ ...p, minScore: parseFloat(e.target.value) || 0.5 }))}
                  disabled={!canManageSystem}
                />
              )}
            </Field>

            <div className="border-t border-line pt-4 flex justify-end">
              {canManageSystem && <Button type="submit" loading={updateRecaptchaMutation.isPending}>
                <Save className="h-4 w-4 mr-1.5" />
                Save reCAPTCHA Policy
              </Button>}
            </div>
          </form>
        </Card>
      )}

      {/* Tab 3: System Diagnostics */}
      {activeTab === 'diagnostics' && (
        <div className="space-y-6">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <Card className="p-4">
              <div className="flex items-center gap-3">
                <Database className="h-5 w-5 text-brand" />
                <div>
                  <p className="text-xs text-ink-3">Platform DB Cluster</p>
                  <p className="text-sm font-semibold text-ink">
                    {health?.platformDatabase?.status ?? 'ONLINE'}
                  </p>
                </div>
              </div>
            </Card>

            <Card className="p-4">
              <div className="flex items-center gap-3">
                <Database className="h-5 w-5 text-ok" />
                <div>
                  <p className="text-xs text-ink-3">School Tenant DB</p>
                  <p className="text-sm font-semibold text-ink">
                    {health?.schoolDatabase?.status ?? 'ONLINE'}
                  </p>
                </div>
              </div>
            </Card>

            <Card className="p-4">
              <div className="flex items-center gap-3">
                <HardDrive className="h-5 w-5 text-warn" />
                <div>
                  <p className="text-xs text-ink-3">Disk File Storage</p>
                  <p className="text-sm font-semibold text-ink">
                    {health?.diskStorage?.status ?? 'HEALTHY'}
                  </p>
                </div>
              </div>
            </Card>

            <Card className="p-4">
              <div className="flex items-center gap-3">
                <Cpu className="h-5 w-5 text-brand" />
                <div>
                  <p className="text-xs text-ink-3">Memory & GC</p>
                  <p className="text-sm font-semibold text-ink">
                    {health?.memoryUsage?.status ?? 'OPTIMAL'}
                  </p>
                </div>
              </div>
            </Card>
          </div>

          {info && (
            <Card className="p-5 space-y-3">
              <h3 className="text-sm font-semibold text-ink">Application Build & Environment Info</h3>
              <pre className="max-h-64 overflow-auto rounded-lg border border-line bg-surface-2 p-3 text-xs font-mono text-ink">
                {JSON.stringify(info, null, 2)}
              </pre>
            </Card>
          )}
        </div>
      )}

      {/* Setting Upsert Modal */}
      <Modal
        open={settingModalOpen && canManageSystem}
        onOpenChange={(open) => {
          setSettingModalOpen(open)
          if (!open) setSelectedKey(null)
        }}
        title={settingForm.settingKey ? 'Edit Configuration' : 'Add Platform Setting'}
        description="Configure runtime platform properties and integration parameters."
        footer={
          <>
            <Button variant="secondary" onClick={() => setSettingModalOpen(false)} disabled={saveSettingMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleSettingSubmit} loading={saveSettingMutation.isPending}>
              Save Property
            </Button>
          </>
        }
      >
        <form onSubmit={handleSettingSubmit} className="space-y-4">
          {settingError && (
            <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
              {settingError}
            </div>
          )}

          <Field id="setKey" label="Setting Key" required hint="e.g. platform.billing.stripe.webhook_secret">
            {(a) => (
              <Input
                {...a}
                value={settingForm.settingKey}
                onChange={(e) => setSettingForm((p) => ({ ...p, settingKey: e.target.value }))}
                placeholder="platform.core.setting"
              />
            )}
          </Field>

          <Field
            id="setValue"
            label="Value"
            hint={settingForm.isSensitive ? 'Leave blank to keep the current secret.' : undefined}
          >
            {(a) => (
              <Input
                {...a}
                value={settingForm.settingValue ?? ''}
                onChange={(e) => setSettingForm((p) => ({ ...p, settingValue: e.target.value }))}
                placeholder={settingForm.isSensitive ? 'Leave blank to keep current value' : 'Configuration value string'}
              />
            )}
          </Field>

          <Field id="setDesc" label="Description">
            {(a) => (
              <Input
                {...a}
                value={settingForm.description ?? ''}
                onChange={(e) => setSettingForm((p) => ({ ...p, description: e.target.value }))}
                placeholder="Purpose of this setting"
              />
            )}
          </Field>

          <div className="flex items-center gap-3 pt-2">
            <Switch
              label="Encrypted / Secret Property"
              checked={settingForm.isSensitive}
              onCheckedChange={(v) => setSettingForm((p) => ({ ...p, isSensitive: v }))}
            />
            <span className="text-xs text-ink-2">
              Hide value on UI and encrypt at rest
            </span>
          </div>
        </form>
      </Modal>
    </div>
  )
}

