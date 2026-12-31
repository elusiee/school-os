import { useMemo, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, Download, FileText, History, Lock, Plus, Upload } from 'lucide-react'
import { useBranches } from '@/app/workspace'
import { api } from '@/lib/api/client'
import { normalizeError } from '@/lib/api/errors'
import { isModuleEffective, useBranchModuleSettings } from '@/lib/api/module-settings'
import {
  useTransportContracts,
  useTransportGpsBindings,
  useTransportGpsDevices,
  useTransportInspections,
  useTransportMaintenance,
  useTransportMutation,
  useTransportProviders,
  useTransportStaff,
  useTransportStaffAssignments,
  useTransportSummary,
  useTransportVehicles,
  type EmploymentType,
  type GpsDeviceType,
  type OwnershipMode,
  type StaffAssignmentRole,
  type StaffRoleType,
  type VehicleOwnershipType,
  type VehicleStatus,
  type VehicleType,
} from '@/lib/api/transport'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useToasts } from '@/stores/toast'
import { Button } from '@/components/ui/button'
import { Select, Tabs } from '@/components/ui/controls'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { EmptyState, PageHeader } from '@/components/ui/states'
import { AllocationsTab, CalendarsTab, RoutesTab } from './transport-routes-tabs'
import { TransportReportsPanel } from './operational-reports-panels'

type Tab = 'overview' | 'providers' | 'fleet' | 'staff' | 'gps' | 'calendars' | 'routes' | 'allocations' | 'reports'

function statusTone(s: string): 'ok' | 'warn' | 'danger' | 'neutral' | 'brand' {
  if (s === 'ACTIVE' || s === 'PASS' || s === 'COMPLETED' || s === 'VERIFIED') return 'ok'
  if (s === 'DRAFT' || s === 'REGISTERED' || s === 'SCHEDULED' || s === 'PASS_WITH_ADVISORY') return 'brand'
  if (s === 'MAINTENANCE' || s === 'SUSPENDED' || s === 'IN_PROGRESS' || s === 'PENDING') return 'warn'
  if (s === 'OUT_OF_SERVICE' || s === 'FAIL' || s === 'REVOKED' || s === 'TERMINATED') return 'danger'
  return 'neutral'
}

function StatCard({ label, value, hint }: { label: string; value: number | string; hint?: string }) {
  return (
    <Card className="p-4">
      <p className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</p>
      <p className="mt-1 text-2xl font-semibold text-ink">{value}</p>
      {hint && <p className="mt-0.5 text-xs text-ink-3">{hint}</p>}
    </Card>
  )
}

export function TransportPage() {
  const { active } = useBranches()
  const branchId = active?.id ?? null
  const { has } = usePermissions()
  const toast = useToasts((s) => s.push)

  const canViewProviders = has('TRANSPORT_PROVIDER_VIEW')
  const canManageProviders = has('TRANSPORT_PROVIDER_MANAGE')
  const canViewVehicles = has('TRANSPORT_VEHICLE_VIEW')
  const canManageVehicles = has('TRANSPORT_VEHICLE_MANAGE')
  const canInspectVehicles = has('TRANSPORT_VEHICLE_INSPECT')
  const canManageMaintenance = has('TRANSPORT_MAINTENANCE_MANAGE')
  const canViewStaff = has('TRANSPORT_STAFF_VIEW')
  const canManageStaff = has('TRANSPORT_STAFF_MANAGE')
  const canManageAssignments = has('TRANSPORT_ASSIGNMENT_MANAGE')
  const canViewStaffDocs = has('TRANSPORT_STAFF_DOC_VIEW')
  const canManageGps = has('TRANSPORT_GPS_CONFIG_MANAGE')
  const canViewRoutes = has('TRANSPORT_ROUTE_VIEW')
  const canManageRoutes = has('TRANSPORT_ROUTE_MANAGE')
  const canViewAllocations = has('TRANSPORT_ALLOCATION_VIEW')
  const canCreateAllocations = has('TRANSPORT_ALLOCATION_CREATE')
  const canApproveAllocations = has('TRANSPORT_ALLOCATION_APPROVE')
  const canOverrideAllocations = has('TRANSPORT_ALLOCATION_OVERRIDE')
  const canViewReports = has('TRANSPORT_REPORT_VIEW')

  const moduleQuery = useBranchModuleSettings(branchId, !!branchId)
  const moduleEnabled = moduleQuery.isLoading ? true : isModuleEffective(moduleQuery.data, 'TRANSPORTATION')
  const writesAllowed = moduleEnabled

  const tabs = useMemo(() => [
    ...(canViewVehicles ? [{ value: 'overview' as Tab, label: 'Overview' }] : []),
    ...(canViewProviders ? [{ value: 'providers' as Tab, label: 'Providers & contracts' }] : []),
    ...(canViewVehicles ? [{ value: 'fleet' as Tab, label: 'Fleet & safety' }] : []),
    ...(canViewStaff ? [{ value: 'staff' as Tab, label: 'Drivers & attendants' }] : []),
    ...(canViewVehicles ? [{ value: 'gps' as Tab, label: 'GPS devices' }] : []),
    ...(canViewRoutes ? [{ value: 'calendars' as Tab, label: 'Calendars' }, { value: 'routes' as Tab, label: 'Routes & stops' }] : []),
    ...(canViewAllocations ? [{ value: 'allocations' as Tab, label: 'Allocations' }] : []),
    ...(canViewReports ? [{ value: 'reports' as Tab, label: 'Reports' }] : []),
  ], [canViewProviders, canViewVehicles, canViewStaff, canViewRoutes, canViewAllocations, canViewReports])

  const [tab, setTab] = useState<Tab>((tabs[0]?.value ?? 'overview') as Tab)
  const activeTab = tabs.some((t) => t.value === tab) ? tab : tabs[0]?.value

  const notifyErr = (err: unknown) => toast(normalizeError(err).message, 'danger')

  if (!branchId) {
    return (
      <div className="space-y-4">
        <PageHeader title="Transportation" description="Manage providers, fleet, drivers, attendants, and GPS device metadata." />
        <EmptyState title="Select a branch" description="Choose an active branch to view transportation records." />
      </div>
    )
  }

  return (
    <div className="space-y-5">
      <PageHeader
        title="Transportation"
        description="School-owned and contracted fleet, individual driver and attendant accounts, scoped assignments, and provider-independent GPS device metadata."
        actions={!moduleEnabled ? <Badge tone="warn">Disabled · Read-only history</Badge> : undefined}
      />

      {!moduleEnabled && (
        <Card className="flex items-start gap-3 border-warn/40 bg-surface-2 p-4">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-warn" aria-hidden />
          <div className="text-sm text-ink-2">
            <p className="font-medium text-ink">Transportation module is disabled for this branch</p>
            <p className="mt-0.5 text-ink-3">Historical records remain readable where permitted, but all changes are blocked.</p>
          </div>
        </Card>
      )}

      {tabs.length > 0 && (
        <Tabs
          label="Transportation sections"
          value={activeTab ?? 'overview'}
          onChange={(v) => setTab(v as Tab)}
          tabs={tabs}
        />
      )}

      {activeTab === 'overview' && <OverviewTab branchId={branchId} canView={canViewVehicles} />}
      {activeTab === 'providers' && (
        <ProvidersTab branchId={branchId} canManage={canManageProviders && writesAllowed} onError={notifyErr} />
      )}
      {activeTab === 'fleet' && (
        <FleetTab
          branchId={branchId}
          canManageVehicles={canManageVehicles && writesAllowed}
          canInspect={canInspectVehicles && writesAllowed}
          canManageMaintenance={canManageMaintenance && writesAllowed}
          onError={notifyErr}
        />
      )}
      {activeTab === 'staff' && (
        <StaffTab
          branchId={branchId}
          canManageStaff={canManageStaff && writesAllowed}
          canManageAssignments={canManageAssignments && writesAllowed}
          canViewDocs={canViewStaffDocs}
          onError={notifyErr}
        />
      )}
      {activeTab === 'gps' && (
        <GpsTab branchId={branchId} canManage={canManageGps && writesAllowed} onError={notifyErr} />
      )}
      {activeTab === 'calendars' && (
        <CalendarsTab branchId={branchId} canManage={canManageRoutes && writesAllowed} onError={notifyErr} />
      )}
      {activeTab === 'routes' && (
        <RoutesTab branchId={branchId} canManage={canManageRoutes && writesAllowed} onError={notifyErr} />
      )}
      {activeTab === 'allocations' && (
        <AllocationsTab
          branchId={branchId}
          canCreate={canCreateAllocations && writesAllowed}
          canApprove={canApproveAllocations && writesAllowed}
          canOverride={canOverrideAllocations && writesAllowed}
          onError={notifyErr}
        />
      )}
      {activeTab === 'reports' && <TransportReportsPanel branchId={branchId} />}
    </div>
  )
}

function OverviewTab({ branchId, canView }: { branchId: string; canView: boolean }) {
  const q = useTransportSummary(branchId, canView)
  if (q.isLoading) return <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">{Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-24" />)}</div>
  const s = q.data
  return (
    <div className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Providers" value={s?.providers ?? 0} hint={`${s?.activeContracts ?? 0} active contracts`} />
        <StatCard label="Fleet vehicles" value={s?.vehicles ?? 0} hint={`${s?.activeVehicles ?? 0} active · ${s?.unavailableVehicles ?? 0} unavailable`} />
        <StatCard label="Drivers & attendants" value={s?.activeStaffProfiles ?? 0} hint={`${s?.activeStaffAssignments ?? 0} active assignments`} />
        <StatCard label="GPS devices" value={s?.registeredGpsDevices ?? 0} hint="Metadata only (telemetry deferred)" />
      </div>
      <Card className="p-4 text-sm text-ink-2">
        <p className="font-medium text-ink">Foundation boundaries (Phase E)</p>
        <p className="mt-1 text-ink-3">
          Routes, stops, student allocations, trips, QR boarding scans, live GPS telemetry ingestion, parent tracking, and Finance pricing/billing are intentionally excluded pending later phases and decisions D9, D10, D11, and D12.
        </p>
      </Card>
    </div>
  )
}

function ProvidersTab({ branchId, canManage, onError }: { branchId: string; canManage: boolean; onError: (e: unknown) => void }) {
  const toast = useToasts((s) => s.push)
  const providersQ = useTransportProviders(branchId, true)
  const [selectedProviderId, setSelectedProviderId] = useState<string | null>(null)
  const [historyProviderId, setHistoryProviderId] = useState<string | null>(null)
  const contractsQ = useTransportContracts(selectedProviderId, !!selectedProviderId)
  const providerHistoryQ = useQuery({
    queryKey: ['transport', 'provider-history', historyProviderId],
    queryFn: async () => (await api.get<Array<{ id: string; eventType: string; fromStatus: string | null; toStatus: string | null; summary: string; recordedAt: string }>>(`/transport/providers/${historyProviderId}/history`)).data,
    enabled: !!historyProviderId,
  })
  const [code, setCode] = useState('')
  const [name, setName] = useState('')
  const [mode, setMode] = useState<OwnershipMode>('CONTRACTED')
  const [contactEmail, setContactEmail] = useState('')
  const [contractRef, setContractRef] = useState('')
  const [contractTitle, setContractTitle] = useState('')
  const [contractFrom, setContractFrom] = useState(new Date().toISOString().slice(0, 10))
  const [scopeNotes, setScopeNotes] = useState('')

  const createProvider = useTransportMutation((body: unknown) => api.post('/transport/providers', body))
  const updateProviderStatus = useTransportMutation(({ id, status }: { id: string; status: string }) =>
    api.patch(`/transport/providers/${id}/status`, { status }))
  const linkBranch = useTransportMutation((providerId: string) =>
    api.post('/transport/provider-branches', { providerId, effectiveFrom: new Date().toISOString().slice(0, 10) }))
  const createContract = useTransportMutation((body: unknown) => api.post('/transport/contracts', body))
  const updateContractStatus = useTransportMutation(({ id, status }: { id: string; status: string }) =>
    api.patch(`/transport/contracts/${id}/status`, { status }))

  return (
    <div className="space-y-4">
      {canManage && (
        <Card className="space-y-3 p-4">
          <h3 className="text-sm font-semibold text-ink">Register provider</h3>
          <div className="grid gap-3 md:grid-cols-4">
            <Field id="prov-code" label="Code">{(aria) => <Input {...aria} value={code} onChange={(e) => setCode(e.target.value)} placeholder="PROV-01" />}</Field>
            <Field id="prov-name" label="Name">{(aria) => <Input {...aria} value={name} onChange={(e) => setName(e.target.value)} placeholder="SafeRide Fleet Ltd" />}</Field>
            <Field id="prov-mode" label="Ownership mode">
              {(aria) => (
                <Select {...aria} value={mode} onChange={(e) => setMode(e.target.value as OwnershipMode)}>
                  <option value="CONTRACTED">Contracted provider</option>
                  <option value="SCHOOL_OWNED">School-owned</option>
                </Select>
              )}
            </Field>
            <Field id="prov-email" label="Contact email">{(aria) => <Input {...aria} value={contactEmail} onChange={(e) => setContactEmail(e.target.value)} placeholder="ops@provider.test" />}</Field>
          </div>
          <Button
            size="sm"
            disabled={!code.trim() || !name.trim() || createProvider.isPending}
            onClick={() => createProvider.mutate({ code, name, ownershipMode: mode, contactEmail: contactEmail || null }, {
              onSuccess: () => { setCode(''); setName(''); setContactEmail(''); toast('Provider registered', 'ok') },
              onError,
            })}
          >
            <Plus className="mr-1.5 h-3.5 w-3.5" aria-hidden /> Add provider
          </Button>
        </Card>
      )}

      <Card className="space-y-3 p-4">
        <h3 className="text-sm font-semibold text-ink">Providers</h3>
        {providersQ.isLoading ? <Skeleton className="h-24" /> : !providersQ.data?.length ? (
          <EmptyState title="No providers registered" description="Register school-owned or contracted transport providers to begin." />
        ) : (
          <div className="divide-y divide-line">
            {providersQ.data.map((p) => (
              <div key={p.id} className="flex flex-wrap items-center justify-between gap-2 py-2.5">
                <div>
                  <p className="text-sm font-medium text-ink">{p.name} <span className="text-xs text-ink-3">({p.code})</span></p>
                  <p className="text-xs text-ink-3">{p.ownershipMode.replace('_', ' ')} {p.contactEmail ? `· ${p.contactEmail}` : ''}</p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <Badge tone={statusTone(p.status)}>{p.status}</Badge>
                  <Button variant="secondary" size="sm" onClick={() => setSelectedProviderId(p.id)}>Contracts</Button>
                  <Button variant="secondary" size="sm" onClick={() => setHistoryProviderId(p.id)}><History className="mr-1 h-3.5 w-3.5" aria-hidden />History</Button>
                  {canManage && (
                    <>
                      <Button variant="secondary" size="sm" onClick={() => linkBranch.mutate(p.id, { onSuccess: () => toast('Linked to branch', 'ok'), onError })}>Link branch</Button>
                      <Button variant="secondary" size="sm" onClick={() => updateProviderStatus.mutate({ id: p.id, status: p.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE' }, { onError })}>
                        {p.status === 'ACTIVE' ? 'Suspend' : 'Activate'}
                      </Button>
                    </>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </Card>

      {selectedProviderId && (
        <Card className="space-y-3 p-4">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-ink">Provider contracts</h3>
            <span className="text-xs text-ink-3">Pricing & billing deferred pending D9</span>
          </div>
          {canManage && (
            <div className="grid gap-3 md:grid-cols-4">
              <Field id="ctr-ref" label="Reference">{(aria) => <Input {...aria} value={contractRef} onChange={(e) => setContractRef(e.target.value)} placeholder="CTR-2026-01" />}</Field>
              <Field id="ctr-title" label="Title">{(aria) => <Input {...aria} value={contractTitle} onChange={(e) => setContractTitle(e.target.value)} placeholder="Annual bus service" />}</Field>
              <Field id="ctr-from" label="Effective from">{(aria) => <Input {...aria} type="date" value={contractFrom} onChange={(e) => setContractFrom(e.target.value)} />}</Field>
              <Field id="ctr-notes" label="Scope notes">{(aria) => <Textarea {...aria} rows={1} value={scopeNotes} onChange={(e) => setScopeNotes(e.target.value)} />}</Field>
              <div>
                <Button
                  size="sm"
                  disabled={!contractRef.trim() || !contractTitle.trim() || createContract.isPending}
                  onClick={() => createContract.mutate({
                    providerId: selectedProviderId, contractReference: contractRef, title: contractTitle,
                    effectiveFrom: contractFrom, serviceScopeNotes: scopeNotes || null,
                  }, {
                    onSuccess: () => { setContractRef(''); setContractTitle(''); setScopeNotes(''); toast('Contract created', 'ok') },
                    onError,
                  })}
                >Create contract</Button>
              </div>
            </div>
          )}
          {contractsQ.isLoading ? <Skeleton className="h-16" /> : !contractsQ.data?.length ? (
            <p className="text-xs text-ink-3">No contracts recorded for this provider.</p>
          ) : (
            <div className="divide-y divide-line">
              {contractsQ.data.map((c) => (
                <div key={c.id} className="flex items-center justify-between py-2 text-sm">
                  <div>
                    <p className="font-medium text-ink">{c.title} <span className="text-xs text-ink-3">({c.contractReference})</span></p>
                    <p className="text-xs text-ink-3">From {c.effectiveFrom}{c.effectiveTo ? ` to ${c.effectiveTo}` : ''}</p>
                  </div>
                  <div className="flex items-center gap-2">
                    <Badge tone={statusTone(c.status)}>{c.status}</Badge>
                    {canManage && c.status === 'DRAFT' && (
                      <Button size="sm" variant="secondary" onClick={() => updateContractStatus.mutate({ id: c.id, status: 'ACTIVE' }, { onSuccess: () => toast('Contract activated', 'ok'), onError })}>Activate</Button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>
      )}

      {historyProviderId && (
        <Card className="space-y-2 p-4">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-ink">Provider audit history</h3>
            <Button size="sm" variant="secondary" onClick={() => setHistoryProviderId(null)}>Close</Button>
          </div>
          {providerHistoryQ.isLoading ? <Skeleton className="h-16" /> : !providerHistoryQ.data?.length ? (
            <p className="text-xs text-ink-3">No history events recorded.</p>
          ) : (
            <div className="divide-y divide-line text-xs">
              {providerHistoryQ.data.map((h) => (
                <div key={h.id} className="py-1.5">
                  <p className="font-medium text-ink">{h.eventType} {h.toStatus ? `(${h.fromStatus ?? '—'} → ${h.toStatus})` : ''}</p>
                  <p className="text-ink-3">{h.summary} · {new Date(h.recordedAt).toLocaleString()}</p>
                </div>
              ))}
            </div>
          )}
        </Card>
      )}
    </div>
  )
}

function FleetTab({
  branchId, canManageVehicles, canInspect, canManageMaintenance, onError,
}: {
  branchId: string; canManageVehicles: boolean; canInspect: boolean; canManageMaintenance: boolean; onError: (e: unknown) => void
}) {
  const toast = useToasts((s) => s.push)
  const qc = useQueryClient()
  const vehiclesQ = useTransportVehicles(branchId, true)
  const providersQ = useTransportProviders(branchId, true)
  const inspectionsQ = useTransportInspections(branchId, true)
  const maintenanceQ = useTransportMaintenance(branchId, true)
  const [selectedVehicleId, setSelectedVehicleId] = useState<string | null>(null)
  const [docType, setDocType] = useState('INSURANCE')
  const [docNumber, setDocNumber] = useState('')
  const [docExpiry, setDocExpiry] = useState('')
  const vehicleDocsQ = useQuery({
    queryKey: ['transport', 'vehicle-docs', selectedVehicleId],
    queryFn: async () => (await api.get<Array<{ id: string; docType: string; documentNumber: string | null; expiryDate: string | null; verificationStatus: string; attachmentId: string | null }>>(`/transport/vehicles/${selectedVehicleId}/documents`)).data,
    enabled: !!selectedVehicleId,
  })
  const vehicleHistoryQ = useQuery({
    queryKey: ['transport', 'vehicle-history', selectedVehicleId],
    queryFn: async () => (await api.get<Array<{ id: string; eventType: string; fromStatus: string | null; toStatus: string | null; summary: string; recordedAt: string }>>(`/transport/vehicles/${selectedVehicleId}/history`)).data,
    enabled: !!selectedVehicleId,
  })
  const createVehicleDoc = useTransportMutation((body: unknown) => api.post('/transport/vehicle-documents', body))

  const [reg, setReg] = useState('')
  const [ownership, setOwnership] = useState<VehicleOwnershipType>('SCHOOL_OWNED')
  const [providerId, setProviderId] = useState('')
  const [vType, setVType] = useState<VehicleType>('BUS')
  const [capacity, setCapacity] = useState('30')

  const createVehicle = useTransportMutation((body: unknown) => api.post('/transport/vehicles', body))
  const updateStatus = useTransportMutation(({ id, status }: { id: string; status: VehicleStatus }) =>
    api.patch(`/transport/vehicles/${id}/status`, { status }))
  const recordInspection = useTransportMutation((body: unknown) => api.post('/transport/inspections', body))
  const createMaintenance = useTransportMutation((body: unknown) => api.post('/transport/maintenance', body))
  const updateMaintenance = useTransportMutation(({ id, status, clearForUse }: { id: string; status: string; clearForUse?: boolean }) =>
    api.patch(`/transport/maintenance/${id}`, { status, clearForUse }))

  return (
    <div className="space-y-4">
      {canManageVehicles && (
        <Card className="space-y-3 p-4">
          <h3 className="text-sm font-semibold text-ink">Register vehicle</h3>
          <div className="grid gap-3 md:grid-cols-5">
            <Field id="veh-reg" label="Registration">{(aria) => <Input {...aria} value={reg} onChange={(e) => setReg(e.target.value)} placeholder="KJA-123-AA" />}</Field>
            <Field id="veh-ownership" label="Ownership">
              {(aria) => (
                <Select {...aria} value={ownership} onChange={(e) => setOwnership(e.target.value as VehicleOwnershipType)}>
                  <option value="SCHOOL_OWNED">School-owned</option>
                  <option value="PROVIDER_OWNED">Provider-owned</option>
                </Select>
              )}
            </Field>
            <Field id="veh-provider" label="Provider">
              {(aria) => (
                <Select {...aria} value={providerId} onChange={(e) => setProviderId(e.target.value)}>
                  <option value="">None / direct</option>
                  {providersQ.data?.map((p) => <option key={p.id} value={p.id}>{p.name} ({p.ownershipMode})</option>)}
                </Select>
              )}
            </Field>
            <Field id="veh-type" label="Type">
              {(aria) => (
                <Select {...aria} value={vType} onChange={(e) => setVType(e.target.value as VehicleType)}>
                  <option value="BUS">Bus</option>
                  <option value="MINIBUS">Minibus</option>
                  <option value="COASTER">Coaster</option>
                  <option value="VAN">Van</option>
                  <option value="ACCESSIBLE_VAN">Accessible van</option>
                </Select>
              )}
            </Field>
            <Field id="veh-seats" label="Seats">{(aria) => <Input {...aria} type="number" min={1} value={capacity} onChange={(e) => setCapacity(e.target.value)} />}</Field>
          </div>
          <Button
            size="sm"
            disabled={!reg.trim() || createVehicle.isPending}
            onClick={() => createVehicle.mutate({
              ownershipType: ownership,
              providerId: providerId || null,
              registrationNumber: reg,
              vehicleType: vType,
              seatingCapacity: Math.max(1, Number(capacity) || 1),
            }, {
              onSuccess: () => { setReg(''); toast('Vehicle registered', 'ok') },
              onError,
            })}
          ><Plus className="mr-1.5 h-3.5 w-3.5" aria-hidden /> Add vehicle</Button>
        </Card>
      )}

      <Card className="space-y-3 p-4">
        <h3 className="text-sm font-semibold text-ink">Vehicles</h3>
        {vehiclesQ.isLoading ? <Skeleton className="h-24" /> : !vehiclesQ.data?.length ? (
          <EmptyState title="No vehicles yet" description="Register school-owned or contracted vehicles for this branch." />
        ) : (
          <div className="divide-y divide-line">
            {vehiclesQ.data.map((v) => (
              <div key={v.id} className="flex flex-wrap items-center justify-between gap-2 py-2.5 text-sm">
                <div>
                  <p className="font-medium text-ink">{v.registrationNumber} <span className="text-xs text-ink-3">· {v.vehicleType} · {v.seatingCapacity} seats</span></p>
                  <p className="text-xs text-ink-3">{v.ownershipType.replace('_', ' ')}</p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <Badge tone={statusTone(v.status)}>{v.status}</Badge>
                  {canInspect && (
                    <>
                      <Button variant="secondary" size="sm" onClick={() => recordInspection.mutate({
                        vehicleId: v.id, inspectionType: 'PRE_TRIP', result: 'PASS',
                      }, { onSuccess: () => toast('Inspection recorded', 'ok'), onError })}>Log pass</Button>
                      <Button variant="secondary" size="sm" onClick={() => recordInspection.mutate({
                        vehicleId: v.id, inspectionType: 'PRE_TRIP', result: 'FAIL', blocksOperation: true, findings: 'Failed safety check',
                      }, { onSuccess: () => toast('Failure recorded — vehicle marked out of service', 'ok'), onError })}>Log fail</Button>
                    </>
                  )}
                  {canManageMaintenance && (
                    <Button variant="secondary" size="sm" onClick={() => createMaintenance.mutate({
                      vehicleId: v.id, maintenanceType: 'PREVENTIVE', blocksOperation: true, summary: 'Scheduled safety check',
                    }, { onSuccess: () => toast('Maintenance opened', 'ok'), onError })}>Open maintenance</Button>
                  )}
                  {canManageVehicles && v.status !== 'OUT_OF_SERVICE' && (
                    <Button variant="secondary" size="sm" onClick={() => updateStatus.mutate({ id: v.id, status: 'OUT_OF_SERVICE' }, { onError })}>Mark OOS</Button>
                  )}
                  <Button variant="secondary" size="sm" onClick={() => setSelectedVehicleId(v.id)}><FileText className="mr-1 h-3.5 w-3.5" aria-hidden />Docs &amp; history</Button>
                </div>
              </div>
            ))}
          </div>
        )}
      </Card>

      {selectedVehicleId && (
        <div className="grid gap-4 md:grid-cols-2">
          <Card className="space-y-3 p-4">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-semibold text-ink">Vehicle compliance documents</h3>
              <Button size="sm" variant="secondary" onClick={() => setSelectedVehicleId(null)}>Close</Button>
            </div>
            {canManageVehicles && (
              <div className="grid gap-2 sm:grid-cols-3">
                <Select value={docType} onChange={(e) => setDocType(e.target.value)}>
                  {['INSURANCE', 'ROADWORTHINESS', 'PERMIT', 'REGISTRATION', 'EMISSIONS', 'OTHER'].map((t) => (
                    <option key={t} value={t}>{t}</option>
                  ))}
                </Select>
                <Input value={docNumber} onChange={(e) => setDocNumber(e.target.value)} placeholder="Doc number" />
                <Input type="date" value={docExpiry} onChange={(e) => setDocExpiry(e.target.value)} />
                <Button size="sm" onClick={() => createVehicleDoc.mutate({
                  vehicleId: selectedVehicleId, docType, documentNumber: docNumber || null, expiryDate: docExpiry || null,
                }, {
                  onSuccess: () => { setDocNumber(''); setDocExpiry(''); qc.invalidateQueries({ queryKey: ['transport', 'vehicle-docs', selectedVehicleId] }); toast('Vehicle document added', 'ok') },
                  onError,
                })}>Add document</Button>
              </div>
            )}
            <div className="divide-y divide-line text-xs">
              {(vehicleDocsQ.data ?? []).map((d) => (
                <div key={d.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
                  <div>
                    <p className="font-medium text-ink">{d.docType} {d.documentNumber ? `· ${d.documentNumber}` : ''}</p>
                    <p className="text-ink-3">{d.expiryDate ? `Expires ${d.expiryDate}` : 'No expiry'} · {d.verificationStatus}</p>
                  </div>
                  <div className="flex items-center gap-1.5">
                    {canManageVehicles && (
                      <label className="inline-flex cursor-pointer items-center gap-1 rounded border border-line px-2 py-1 text-xs text-ink-2 hover:bg-surface-2">
                        <Upload className="h-3 w-3" aria-hidden /> Upload
                        <input type="file" className="hidden" onChange={async (e) => {
                          const f = e.target.files?.[0]; if (!f) return
                          try {
                            const fd = new FormData(); fd.append('file', f)
                            await api.post(`/transport/vehicle-documents/${d.id}/attachment`, fd)
                            qc.invalidateQueries({ queryKey: ['transport', 'vehicle-docs', selectedVehicleId] })
                            toast('Document attached', 'ok')
                          } catch (err) { onError(err) }
                        }} />
                      </label>
                    )}
                    {d.attachmentId && (
                      <a
                        className="inline-flex items-center gap-1 rounded border border-line px-2 py-1 text-xs text-ink-2 hover:bg-surface-2"
                        href={`/transport/vehicle-documents/${d.id}/attachment`}
                        onClick={async (e) => {
                          e.preventDefault()
                          try {
                            const res = await api.get<Blob>(`/transport/vehicle-documents/${d.id}/attachment`, { responseType: 'blob' })
                            const url = URL.createObjectURL(res.data)
                            window.open(url, '_blank', 'noopener,noreferrer')
                          } catch (err) { onError(err) }
                        }}
                      ><Download className="h-3 w-3" aria-hidden /> File</a>
                    )}
                  </div>
                </div>
              ))}
              {!vehicleDocsQ.data?.length && <p className="py-2 text-ink-3">No compliance documents recorded.</p>}
            </div>
          </Card>
          <Card className="space-y-2 p-4">
            <h3 className="text-sm font-semibold text-ink">Vehicle audit history</h3>
            <div className="divide-y divide-line text-xs">
              {(vehicleHistoryQ.data ?? []).map((h) => (
                <div key={h.id} className="py-1.5">
                  <p className="font-medium text-ink">{h.eventType} {h.toStatus ? `(${h.fromStatus ?? '—'} → ${h.toStatus})` : ''}</p>
                  <p className="text-ink-3">{h.summary} · {new Date(h.recordedAt).toLocaleString()}</p>
                </div>
              ))}
              {!vehicleHistoryQ.data?.length && <p className="py-2 text-ink-3">No history events recorded.</p>}
            </div>
          </Card>
        </div>
      )}

      <div className="grid gap-4 md:grid-cols-2">
        <Card className="p-4">
          <h3 className="mb-2 text-sm font-semibold text-ink">Recent inspections</h3>
          <p className="text-xs text-ink-3">{inspectionsQ.data?.length ?? 0} inspection records in this branch.</p>
        </Card>
        <Card className="space-y-2 p-4">
          <h3 className="text-sm font-semibold text-ink">Maintenance records ({maintenanceQ.data?.length ?? 0})</h3>
          <div className="divide-y divide-line text-xs">
            {(maintenanceQ.data ?? []).slice(0, 6).map((m) => (
              <div key={m.id} className="flex items-center justify-between gap-2 py-1.5">
                <span className="text-ink">{m.summary}</span>
                <div className="flex items-center gap-1.5">
                  <Badge tone={statusTone(m.status)}>{m.status}</Badge>
                  {canManageMaintenance && m.status !== 'COMPLETED' && (
                    <Button size="sm" variant="secondary" onClick={() => updateMaintenance.mutate({ id: m.id, status: 'COMPLETED', clearForUse: true }, { onSuccess: () => toast('Maintenance cleared', 'ok'), onError })}>Clear</Button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </Card>
      </div>
    </div>
  )
}

function StaffTab({
  branchId, canManageStaff, canManageAssignments, canViewDocs, onError,
}: {
  branchId: string; canManageStaff: boolean; canManageAssignments: boolean; canViewDocs: boolean; onError: (e: unknown) => void
}) {
  const toast = useToasts((s) => s.push)
  const qc = useQueryClient()
  const { has } = usePermissions()
  const canSearchUsers = has('USER_VIEW')
  const canManageDocs = has('TRANSPORT_STAFF_DOC_MANAGE')
  const staffQ = useTransportStaff(branchId, true)
  const assignmentsQ = useTransportStaffAssignments(branchId, true)
  const vehiclesQ = useTransportVehicles(branchId, true)
  const providersQ = useTransportProviders(branchId, true)

  const [userSearch, setUserSearch] = useState('')
  const branchUsersQ = useQuery({
    queryKey: ['transport', 'branch-users', branchId, userSearch],
    queryFn: async () => {
      const res = await api.get<{ content: Array<{ id: string; firstName: string; lastName: string; email?: string | null }> }>(
        '/users/branch', { params: { search: userSearch.trim() || undefined, page: 0, size: 20 } },
      )
      return res.data.content ?? []
    },
    enabled: canManageStaff && canSearchUsers,
  })

  const [selectedStaffId, setSelectedStaffId] = useState<string | null>(null)
  const [credType, setCredType] = useState('DRIVERS_LICENCE')
  const [credNumber, setCredNumber] = useState('')
  const [credExpiry, setCredExpiry] = useState('')
  const credsQ = useQuery({
    queryKey: ['transport', 'staff-creds', selectedStaffId],
    queryFn: async () => (await api.get<Array<{ id: string; credentialType: string; credentialNumberMasked: string | null; expiryDate: string | null; verificationStatus: string; attachmentId: string | null }>>(`/transport/staff/${selectedStaffId}/credentials`)).data,
    enabled: !!selectedStaffId && canViewDocs,
  })
  const staffLogsQ = useQuery({
    queryKey: ['transport', 'staff-logs', selectedStaffId],
    queryFn: async () => (await api.get<Array<{ id: string; action: string; outcome: string; recordedAt: string }>>(`/transport/staff/${selectedStaffId}/access-logs`)).data,
    enabled: !!selectedStaffId && canViewDocs,
  })
  const createCred = useTransportMutation(({ staffId, body }: { staffId: string; body: unknown }) =>
    api.post(`/transport/staff/${staffId}/credentials`, body))
  const verifyCred = useTransportMutation(({ staffId, credId, status }: { staffId: string; credId: string; status: string }) =>
    api.patch(`/transport/staff/${staffId}/credentials/${credId}/status`, { verificationStatus: status }))

  const [userId, setUserId] = useState('')
  const [roleType, setRoleType] = useState<StaffRoleType>('DRIVER')
  const [empType, setEmpType] = useState<EmploymentType>('SCHOOL_EMPLOYED')
  const [providerId, setProviderId] = useState('')

  const [assignStaffId, setAssignStaffId] = useState('')
  const [assignVehicleId, setAssignVehicleId] = useState('')
  const [assignRole, setAssignRole] = useState<StaffAssignmentRole>('PRIMARY_DRIVER')
  const [assignFrom, setAssignFrom] = useState(new Date().toISOString().slice(0, 10))

  const createStaff = useTransportMutation((body: unknown) => api.post('/transport/staff', body))
  const createAssignment = useTransportMutation((body: unknown) => api.post('/transport/staff-assignments', body))
  const endAssignment = useTransportMutation((id: string) =>
    api.patch(`/transport/staff-assignments/${id}/end`, { reason: 'Ended from web workspace' }))
  const [assignTemp, setAssignTemp] = useState(false)
  const [assignTo, setAssignTo] = useState('')

  return (
    <div className="space-y-4">
      <Card className="flex items-start gap-2.5 bg-surface-2 p-3 text-xs text-ink-2">
        <Lock className="mt-0.5 h-3.5 w-3.5 shrink-0 text-ink-3" aria-hidden />
        <p>
          Every driver and attendant must be linked to an individual School OS user account (no shared logins).
          {canViewDocs ? ' Restricted credential documents are audited on every access.' : ' Restricted credential documents require explicit TRANSPORT_STAFF_DOC_VIEW permission.'}
        </p>
      </Card>

      {canManageStaff && (
        <Card className="space-y-3 p-4">
          <h3 className="text-sm font-semibold text-ink">Link individual transport staff profile</h3>
          <div className="grid gap-3 md:grid-cols-4">
            {canSearchUsers ? (
              <>
                <Field id="staff-user-search" label="Search user">
                  {(aria) => <Input {...aria} value={userSearch} onChange={(e) => setUserSearch(e.target.value)} placeholder="Name or email" />}
                </Field>
                <Field id="staff-user-id" label="School OS account">
                  {(aria) => (
                    <Select {...aria} value={userId} onChange={(e) => setUserId(e.target.value)}>
                      <option value="">{branchUsersQ.isLoading ? 'Loading users…' : 'Select user'}</option>
                      {(branchUsersQ.data ?? []).map((u) => (
                        <option key={u.id} value={u.id}>{u.firstName} {u.lastName}{u.email ? ` (${u.email})` : ''}</option>
                      ))}
                    </Select>
                  )}
                </Field>
              </>
            ) : (
              <Field id="staff-user-id" label="School OS User ID" hint="USER_VIEW permission enables search">
                {(aria) => <Input {...aria} value={userId} onChange={(e) => setUserId(e.target.value)} placeholder="UUID" />}
              </Field>
            )}
            <Field id="staff-role-type" label="Role type">
              {(aria) => (
                <Select {...aria} value={roleType} onChange={(e) => setRoleType(e.target.value as StaffRoleType)}>
                  <option value="DRIVER">Driver</option>
                  <option value="ATTENDANT">Attendant</option>
                  <option value="DUAL_DRIVER_ATTENDANT">Dual driver/attendant</option>
                </Select>
              )}
            </Field>
            <Field id="staff-employment" label="Employment">
              {(aria) => (
                <Select {...aria} value={empType} onChange={(e) => setEmpType(e.target.value as EmploymentType)}>
                  <option value="SCHOOL_EMPLOYED">School-employed</option>
                  <option value="CONTRACTED">Contracted</option>
                </Select>
              )}
            </Field>
            <Field id="staff-provider" label="Provider (if contracted)">
              {(aria) => (
                <Select {...aria} value={providerId} onChange={(e) => setProviderId(e.target.value)}>
                  <option value="">None</option>
                  {providersQ.data?.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
                </Select>
              )}
            </Field>
          </div>
          <Button
            size="sm"
            disabled={!userId.trim() || createStaff.isPending}
            onClick={() => createStaff.mutate({
              userId: userId.trim(), staffRoleType: roleType, employmentType: empType, providerId: providerId || null,
            }, { onSuccess: () => { setUserId(''); toast('Staff profile linked', 'ok') }, onError })}
          >Link staff profile</Button>
        </Card>
      )}

      <Card className="space-y-3 p-4">
        <h3 className="text-sm font-semibold text-ink">Transport staff profiles</h3>
        {staffQ.isLoading ? <Skeleton className="h-20" /> : !staffQ.data?.length ? (
          <EmptyState title="No transport staff profiles" description="Link individual School OS accounts for drivers and attendants." />
        ) : (
          <div className="divide-y divide-line">
            {staffQ.data.map((s) => (
              <div key={s.id} className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm">
                <div>
                  <p className="font-medium text-ink">{s.userDisplayName}</p>
                  <p className="text-xs text-ink-3">{s.staffRoleType} · {s.employmentType.replace('_', ' ')} {!s.userActive ? '· User account inactive' : ''}</p>
                </div>
                <div className="flex items-center gap-2">
                  <Badge tone={statusTone(s.userActive ? s.status : 'TERMINATED')}>{s.userActive ? s.status : 'ACCOUNT INACTIVE'}</Badge>
                  {canViewDocs && (
                    <Button size="sm" variant="secondary" onClick={() => setSelectedStaffId(s.id)}>Credentials &amp; logs</Button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </Card>

      {selectedStaffId && canViewDocs && (
        <div className="grid gap-4 md:grid-cols-2">
          <Card className="space-y-3 p-4">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-semibold text-ink">Restricted credentials &amp; documents</h3>
              <Button size="sm" variant="secondary" onClick={() => setSelectedStaffId(null)}>Close</Button>
            </div>
            {canManageDocs && (
              <div className="grid gap-2 sm:grid-cols-3">
                <Select value={credType} onChange={(e) => setCredType(e.target.value)}>
                  {['DRIVERS_LICENCE', 'PSV_PERMIT', 'MEDICAL_CLEARANCE', 'BACKGROUND_CHECK', 'FIRST_AID', 'DEFENSIVE_DRIVING', 'OTHER'].map((t) => (
                    <option key={t} value={t}>{t}</option>
                  ))}
                </Select>
                <Input value={credNumber} onChange={(e) => setCredNumber(e.target.value)} placeholder="Credential no. (masked)" />
                <Input type="date" value={credExpiry} onChange={(e) => setCredExpiry(e.target.value)} />
                <Button size="sm" onClick={() => createCred.mutate({
                  staffId: selectedStaffId,
                  body: { credentialType: credType, credentialNumberMasked: credNumber || null, expiryDate: credExpiry || null, isMandatory: true },
                }, {
                  onSuccess: () => { setCredNumber(''); setCredExpiry(''); qc.invalidateQueries({ queryKey: ['transport', 'staff-creds', selectedStaffId] }); toast('Credential saved', 'ok') },
                  onError,
                })}>Add credential</Button>
              </div>
            )}
            <div className="divide-y divide-line text-xs">
              {(credsQ.data ?? []).map((c) => (
                <div key={c.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
                  <div>
                    <p className="font-medium text-ink">{c.credentialType} {c.credentialNumberMasked ? `· ${c.credentialNumberMasked}` : ''}</p>
                    <p className="text-ink-3">{c.expiryDate ? `Expires ${c.expiryDate}` : 'No expiry'} · {c.verificationStatus}</p>
                  </div>
                  <div className="flex flex-wrap items-center gap-1.5">
                    {canManageDocs && c.verificationStatus !== 'VERIFIED' && (
                      <Button size="sm" variant="secondary" onClick={() => verifyCred.mutate({ staffId: selectedStaffId, credId: c.id, status: 'VERIFIED' }, {
                        onSuccess: () => { qc.invalidateQueries({ queryKey: ['transport', 'staff-creds', selectedStaffId] }); toast('Verified', 'ok') },
                        onError,
                      })}>Verify</Button>
                    )}
                    {canManageDocs && (
                      <label className="inline-flex cursor-pointer items-center gap-1 rounded border border-line px-2 py-1 text-xs text-ink-2 hover:bg-surface-2">
                        <Upload className="h-3 w-3" aria-hidden /> Upload
                        <input type="file" className="hidden" onChange={async (e) => {
                          const f = e.target.files?.[0]; if (!f) return
                          try {
                            const fd = new FormData(); fd.append('file', f)
                            await api.post(`/transport/staff/${selectedStaffId}/credentials/${c.id}/document`, fd)
                            qc.invalidateQueries({ queryKey: ['transport', 'staff-creds', selectedStaffId] })
                            toast('Credential document attached', 'ok')
                          } catch (err) { onError(err) }
                        }} />
                      </label>
                    )}
                    {c.attachmentId && (
                      <Button size="sm" variant="secondary" onClick={async () => {
                        try {
                          const res = await api.get<Blob>(`/transport/staff/${selectedStaffId}/credentials/${c.id}/document`, { responseType: 'blob' })
                          window.open(URL.createObjectURL(res.data), '_blank', 'noopener,noreferrer')
                        } catch (err) { onError(err) }
                      }}><Download className="mr-1 h-3 w-3" aria-hidden />File</Button>
                    )}
                  </div>
                </div>
              ))}
              {!credsQ.data?.length && <p className="py-2 text-ink-3">No credentials recorded.</p>}
            </div>
          </Card>
          <Card className="space-y-2 p-4">
            <h3 className="text-sm font-semibold text-ink">Credential access audit log</h3>
            <div className="divide-y divide-line text-xs">
              {(staffLogsQ.data ?? []).map((l) => (
                <div key={l.id} className="flex items-center justify-between py-1.5">
                  <span className="text-ink-2">{l.action} · {new Date(l.recordedAt).toLocaleString()}</span>
                  <Badge tone={l.outcome === 'ALLOWED' ? 'ok' : 'danger'}>{l.outcome}</Badge>
                </div>
              ))}
              {!staffLogsQ.data?.length && <p className="py-2 text-ink-3">No access events logged yet.</p>}
            </div>
          </Card>
        </div>
      )}

      {canManageAssignments && (
        <Card className="space-y-3 p-4">
          <h3 className="text-sm font-semibold text-ink">Assign staff to vehicle / branch</h3>
          <div className="grid gap-3 md:grid-cols-4">
            <Field id="assign-staff" label="Staff profile">
              {(aria) => (
                <Select {...aria} value={assignStaffId} onChange={(e) => setAssignStaffId(e.target.value)}>
                  <option value="">Select staff</option>
                  {staffQ.data?.map((s) => <option key={s.id} value={s.id}>{s.userDisplayName}</option>)}
                </Select>
              )}
            </Field>
            <Field id="assign-vehicle" label="Vehicle">
              {(aria) => (
                <Select {...aria} value={assignVehicleId} onChange={(e) => setAssignVehicleId(e.target.value)}>
                  <option value="">Branch scope only</option>
                  {vehiclesQ.data?.map((v) => <option key={v.id} value={v.id}>{v.registrationNumber}</option>)}
                </Select>
              )}
            </Field>
            <Field id="assign-role" label="Assignment role">
              {(aria) => (
                <Select {...aria} value={assignRole} onChange={(e) => setAssignRole(e.target.value as StaffAssignmentRole)}>
                  <option value="PRIMARY_DRIVER">Primary driver</option>
                  <option value="RELIEF_DRIVER">Relief driver</option>
                  <option value="ATTENDANT">Attendant</option>
                  <option value="RELIEF_ATTENDANT">Relief attendant</option>
                </Select>
              )}
            </Field>
            <Field id="assign-from" label="Effective from">{(aria) => <Input {...aria} type="date" value={assignFrom} onChange={(e) => setAssignFrom(e.target.value)} />}</Field>
          </div>
          <div className="flex flex-wrap items-center gap-3 text-xs text-ink-2">
            <label className="flex items-center gap-1.5"><input type="checkbox" checked={assignTemp} onChange={(e) => setAssignTemp(e.target.checked)} /> Temporary replacement</label>
            {assignTemp && <Input type="date" value={assignTo} onChange={(e) => setAssignTo(e.target.value)} className="max-w-[170px]" />}
          </div>
          <Button
            size="sm"
            disabled={!assignStaffId || (assignTemp && !assignTo) || createAssignment.isPending}
            onClick={() => createAssignment.mutate({
              staffProfileId: assignStaffId, vehicleId: assignVehicleId || null,
              assignmentRole: assignRole, isTemporary: assignTemp,
              effectiveFrom: assignFrom, effectiveTo: assignTemp ? assignTo : null,
            }, { onSuccess: () => toast('Staff assigned', 'ok'), onError })}
          >Create assignment</Button>
          <div className="divide-y divide-line pt-2 text-xs">
            {(assignmentsQ.data ?? []).map((a) => (
              <div key={a.id} className="flex flex-wrap items-center justify-between gap-2 py-1.5">
                <span className="text-ink-2">{a.assignmentRole} · {a.effectiveFrom}{a.effectiveTo ? ` to ${a.effectiveTo}` : ''} {a.temporary ? '· TEMP' : ''}</span>
                <div className="flex items-center gap-1.5">
                  <Badge tone={statusTone(a.status)}>{a.status}</Badge>
                  {a.status === 'ACTIVE' && (
                    <Button size="sm" variant="secondary" onClick={() => endAssignment.mutate(a.id, { onSuccess: () => toast('Assignment ended', 'ok'), onError })}>End</Button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </Card>
      )}
    </div>
  )
}

function GpsTab({ branchId, canManage, onError }: { branchId: string; canManage: boolean; onError: (e: unknown) => void }) {
  const toast = useToasts((s) => s.push)
  const devicesQ = useTransportGpsDevices(branchId, true)
  const bindingsQ = useTransportGpsBindings(branchId, true)
  const vehiclesQ = useTransportVehicles(branchId, true)
  const [deviceType, setDeviceType] = useState<GpsDeviceType>('DEDICATED_TRACKER')
  const [vendorCode, setVendorCode] = useState('')
  const [identifier, setIdentifier] = useState('')
  const [label, setLabel] = useState('')
  const [bindVehicleId, setBindVehicleId] = useState('')
  const [bindDeviceId, setBindDeviceId] = useState('')
  const [bindFrom, setBindFrom] = useState(new Date().toISOString().slice(0, 10))

  const registerDevice = useTransportMutation((body: unknown) => api.post('/transport/gps-devices', body))
  const bindDevice = useTransportMutation((body: unknown) => api.post('/transport/gps-bindings', body))
  const unbindDevice = useTransportMutation((id: string) =>
    api.patch(`/transport/gps-bindings/${id}/end`, { reason: 'Unbound from web workspace' }))

  return (
    <div className="space-y-4">
      <Card className="bg-surface-2 p-3 text-xs text-ink-2">
        Provider-independent device metadata only. No GPS vendor is hardcoded, no secrets are stored in browser configuration, and GPS location never proves passenger boarding or drop-off. Telemetry ingestion, reporting intervals, source precedence, and retention are deferred to T4 / D10 / D11.
      </Card>

      {canManage && (
        <Card className="space-y-3 p-4">
          <h3 className="text-sm font-semibold text-ink">Register GPS tracking source</h3>
          <div className="grid gap-3 md:grid-cols-4">
            <Field id="gps-source-type" label="Source type">
              {(aria) => (
                <Select {...aria} value={deviceType} onChange={(e) => setDeviceType(e.target.value as GpsDeviceType)}>
                  <option value="DEDICATED_TRACKER">Dedicated bus tracker</option>
                  <option value="DRIVER_PHONE_APP">Driver phone app</option>
                </Select>
              )}
            </Field>
            <Field id="gps-vendor" label="Vendor code (optional)">{(aria) => <Input {...aria} value={vendorCode} onChange={(e) => setVendorCode(e.target.value)} placeholder="vendor-neutral" />}</Field>
            <Field id="gps-identifier" label="Device identifier">{(aria) => <Input {...aria} value={identifier} onChange={(e) => setIdentifier(e.target.value)} placeholder="DEV-001" />}</Field>
            <Field id="gps-label" label="Label">{(aria) => <Input {...aria} value={label} onChange={(e) => setLabel(e.target.value)} placeholder="Bus 1 Tracker" />}</Field>
          </div>
          <Button
            size="sm"
            disabled={!identifier.trim() || !label.trim() || registerDevice.isPending}
            onClick={() => registerDevice.mutate({
              deviceType, vendorCode: vendorCode || null, deviceIdentifier: identifier, label,
            }, {
              onSuccess: () => { setIdentifier(''); setLabel(''); setVendorCode(''); toast('GPS device registered', 'ok') },
              onError,
            })}
          >Register source</Button>
        </Card>
      )}

      <Card className="space-y-3 p-4">
        <h3 className="text-sm font-semibold text-ink">Registered GPS devices</h3>
        {devicesQ.isLoading ? <Skeleton className="h-20" /> : !devicesQ.data?.length ? (
          <EmptyState title="No GPS devices registered" description="Register dedicated trackers or driver-phone sources for future telemetry integration." />
        ) : (
          <div className="divide-y divide-line">
            {devicesQ.data.map((d) => (
              <div key={d.id} className="flex items-center justify-between py-2 text-sm">
                <div>
                  <p className="font-medium text-ink">{d.label} <span className="text-xs text-ink-3">({d.deviceIdentifier})</span></p>
                  <p className="text-xs text-ink-3">{d.deviceType.replace(/_/g, ' ')} {d.vendorCode ? `· vendor: ${d.vendorCode}` : '· vendor unspecified'}</p>
                </div>
                <Badge tone={statusTone(d.status)}>{d.status}</Badge>
              </div>
            ))}
          </div>
        )}
        {canManage && (
          <div className="space-y-2 border-t border-line pt-3">
            <p className="text-xs font-semibold text-ink">Bind GPS device to vehicle</p>
            <div className="grid gap-2 md:grid-cols-3">
              <Select value={bindVehicleId} onChange={(e) => setBindVehicleId(e.target.value)}>
                <option value="">Select vehicle</option>
                {vehiclesQ.data?.map((v) => <option key={v.id} value={v.id}>{v.registrationNumber}</option>)}
              </Select>
              <Select value={bindDeviceId} onChange={(e) => setBindDeviceId(e.target.value)}>
                <option value="">Select device</option>
                {devicesQ.data?.map((d) => <option key={d.id} value={d.id}>{d.label} ({d.deviceIdentifier})</option>)}
              </Select>
              <Input type="date" value={bindFrom} onChange={(e) => setBindFrom(e.target.value)} />
            </div>
            <Button size="sm" variant="secondary" disabled={!bindVehicleId || !bindDeviceId} onClick={() => bindDevice.mutate({
              vehicleId: bindVehicleId, gpsDeviceId: bindDeviceId, effectiveFrom: bindFrom,
            }, { onSuccess: () => toast('GPS device bound to vehicle', 'ok'), onError })}>Bind device</Button>
          </div>
        )}
        <div className="divide-y divide-line pt-2 text-xs">
          {(bindingsQ.data ?? []).map((b) => (
            <div key={b.id} className="flex items-center justify-between py-1.5">
              <span className="text-ink-2">Vehicle {b.vehicleId} ↔ Device {b.gpsDeviceId} · from {b.effectiveFrom}</span>
              <div className="flex items-center gap-1.5">
                <Badge tone={statusTone(b.status)}>{b.status}</Badge>
                {canManage && b.status === 'ACTIVE' && (
                  <Button size="sm" variant="secondary" onClick={() => unbindDevice.mutate(b.id, { onSuccess: () => toast('Unbound', 'ok'), onError })}>Unbind</Button>
                )}
              </div>
            </div>
          ))}
        </div>
      </Card>
    </div>
  )
}
