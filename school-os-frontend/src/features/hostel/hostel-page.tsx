import { useMemo, useState } from 'react'
import { AlertTriangle, BedDouble, Plus, Users } from 'lucide-react'
import { useBranches } from '@/app/workspace'
import { api } from '@/lib/api/client'
import { normalizeError } from '@/lib/api/errors'
import { isModuleEffective, useBranchModuleSettings } from '@/lib/api/module-settings'
import {
  useAllocationHistory,
  useBoardingAllocations,
  useBoardingCategories,
  useHostelBeds,
  useHostelBlocks,
  useHostelBuildings,
  useHostelFloors,
  useHostelMutation,
  useHostelRooms,
  useHostelSummary,
  useHostelSupervisors,
  type AllocationResponse,
  type BedStatus,
  type BoardingAllocationStatus,
  type BoardingCategoryType,
  type HostelGenderPolicy,
  type HostelStaffRoleLabel,
  type RoomOperationalStatus,
} from '@/lib/api/hostel'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useToasts } from '@/stores/toast'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Select, Tabs } from '@/components/ui/controls'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { LeaveTab, MaintenanceTab, MealsTab, RollCallTab, WelfareTab } from './hostel-operations-tabs'
import { HostelReportsPanel } from '@/features/transport/operational-reports-panels'

type Tab = 'overview' | 'facilities' | 'categories' | 'allocations' | 'supervisors' | 'roll-call' | 'leave' | 'meals' | 'welfare' | 'maintenance' | 'reports'

function allocTone(status: BoardingAllocationStatus): 'ok' | 'warn' | 'danger' | 'neutral' | 'brand' {
  if (status === 'ACTIVE') return 'ok'
  if (status === 'SCHEDULED' || status === 'APPROVED') return 'brand'
  if (status === 'PENDING_APPROVAL' || status === 'PENDING_GUARDIAN_AUTH') return 'warn'
  if (status === 'REJECTED' || status === 'CANCELLED') return 'danger'
  return 'neutral'
}

function bedTone(status: BedStatus): 'ok' | 'warn' | 'danger' | 'neutral' | 'brand' {
  if (status === 'AVAILABLE') return 'ok'
  if (status === 'OCCUPIED') return 'brand'
  if (status === 'RESERVED') return 'warn'
  if (status === 'MAINTENANCE' || status === 'OUT_OF_SERVICE') return 'danger'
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

export function HostelPage() {
  const { active } = useBranches()
  const branchId = active?.id ?? null
  const { has } = usePermissions()
  const toast = useToasts((s) => s.push)

  const canViewFacilities = has('HOSTEL_FACILITY_VIEW')
  const canManageFacilities = has('HOSTEL_FACILITY_MANAGE')
  const canViewAllocations = has('HOSTEL_ALLOCATION_VIEW')
  const canCreateAlloc = has('HOSTEL_ALLOCATION_CREATE')
  const canApproveAlloc = has('HOSTEL_ALLOCATION_APPROVE')
  const canTransferAlloc = has('HOSTEL_ALLOCATION_TRANSFER')
  const canEndAlloc = has('HOSTEL_ALLOCATION_END')
  const canViewRollCall = has('HOSTEL_ROLL_CALL_VIEW')
  const canRecordRollCall = has('HOSTEL_ROLL_CALL_RECORD')
  const canCloseRollCall = has('HOSTEL_ROLL_CALL_CLOSE')
  const canViewLeave = has('HOSTEL_LEAVE_VIEW')
  const canApproveLeave = has('HOSTEL_LEAVE_APPROVE')
  const canViewMeals = has('HOSTEL_MEAL_VIEW')
  const canConfigMeals = has('HOSTEL_MEAL_CONFIG_MANAGE')
  const canViewWelfare = has('HOSTEL_WELFARE_VIEW')
  const canCreateWelfare = has('HOSTEL_WELFARE_CREATE')
  const canViewMaintenance = has('HOSTEL_MAINTENANCE_VIEW')
  const canManageMaintenance = has('HOSTEL_MAINTENANCE_MANAGE')
  const canViewReports = has('HOSTEL_REPORT_VIEW')

  const moduleQuery = useBranchModuleSettings(branchId, !!branchId)
  const moduleEnabled = moduleQuery.isLoading ? true : isModuleEffective(moduleQuery.data, 'HOSTEL')
  const writesAllowed = moduleEnabled

  const tabs = useMemo(() => [
    ...(canViewFacilities ? [{ value: 'overview' as Tab, label: 'Overview' }, { value: 'facilities' as Tab, label: 'Facilities' }] : []),
    ...(canViewAllocations ? [{ value: 'categories' as Tab, label: 'Categories' }, { value: 'allocations' as Tab, label: 'Allocations' }] : []),
    ...(canViewFacilities ? [{ value: 'supervisors' as Tab, label: 'Supervisors' }] : []),
    ...(canViewRollCall ? [{ value: 'roll-call' as Tab, label: 'Roll call' }] : []),
    ...(canViewLeave ? [{ value: 'leave' as Tab, label: 'Leave / exeat' }] : []),
    ...(canViewMeals ? [{ value: 'meals' as Tab, label: 'Meals' }] : []),
    ...(canViewWelfare ? [{ value: 'welfare' as Tab, label: 'Welfare' }] : []),
    ...(canViewMaintenance ? [{ value: 'maintenance' as Tab, label: 'Maintenance' }] : []),
    ...(canViewReports ? [{ value: 'reports' as Tab, label: 'Reports' }] : []),
  ], [canViewFacilities, canViewAllocations, canViewRollCall, canViewLeave, canViewMeals, canViewWelfare, canViewMaintenance, canViewReports])

  const [tab, setTab] = useState<Tab>(() => tabs[0]?.value ?? 'overview')

  if (!branchId) {
    return (
      <>
        <PageHeader title="Hostel" description="Manage hostel facilities, capacity, supervisors and boarding allocations." />
        <EmptyState title="Select a branch" description="Choose a campus from the top bar to view or manage hostel accommodation." />
      </>
    )
  }

  return (
    <>
      <PageHeader
        title="Hostel"
        description="Buildings, rooms, beds, usable capacity, supervisors and effective-dated boarding allocations."
        actions={!moduleEnabled ? <Badge tone="warn">Disabled · Read-only history</Badge> : undefined}
      />
      {!moduleQuery.isLoading && !moduleEnabled && (
        <div className="mb-4 flex items-start gap-2 rounded-lg border border-warn bg-warn-soft p-3 text-sm text-warn">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden />
          <span>Hostel management is currently disabled for this branch. Historical records remain viewable, but creating or changing facilities and allocations is blocked.</span>
        </div>
      )}
      <Tabs label="Hostel sections" value={tab} onChange={setTab} tabs={tabs} />

      {tab === 'overview' && <OverviewTab branchId={branchId} />}
      {tab === 'facilities' && <FacilitiesTab branchId={branchId} canManage={canManageFacilities && writesAllowed} toast={toast} />}
      {tab === 'categories' && <CategoriesTab branchId={branchId} canManage={canManageFacilities && writesAllowed} toast={toast} />}
      {tab === 'allocations' && (
        <AllocationsTab
          branchId={branchId}
          canCreate={canCreateAlloc && writesAllowed}
          canApprove={canApproveAlloc && writesAllowed}
          canTransfer={canTransferAlloc && writesAllowed}
          canEnd={canEndAlloc && writesAllowed}
          toast={toast}
        />
      )}
      {tab === 'supervisors' && <SupervisorsTab branchId={branchId} canManage={canManageFacilities && writesAllowed} toast={toast} />}
      {tab === 'roll-call' && <RollCallTab branchId={branchId} canRecord={canRecordRollCall && writesAllowed} canClose={canCloseRollCall && writesAllowed} toast={toast} />}
      {tab === 'leave' && <LeaveTab branchId={branchId} canApprove={canApproveLeave && writesAllowed} toast={toast} />}
      {tab === 'meals' && <MealsTab branchId={branchId} canConfig={canConfigMeals && writesAllowed} toast={toast} />}
      {tab === 'welfare' && <WelfareTab branchId={branchId} canCreate={canCreateWelfare && writesAllowed} toast={toast} />}
      {tab === 'maintenance' && <MaintenanceTab branchId={branchId} canManage={canManageMaintenance && writesAllowed} toast={toast} />}
      {tab === 'reports' && <HostelReportsPanel branchId={branchId} />}
    </>
  )
}

function OverviewTab({ branchId }: { branchId: string }) {
  const summary = useHostelSummary(branchId)
  if (summary.isLoading) return <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">{Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-24 w-full" />)}</div>
  if (summary.isError) return <ErrorState error={summary.error} onRetry={() => summary.refetch()} />
  const s = summary.data!
  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <StatCard label="Buildings" value={s.buildings} hint={`${s.rooms} rooms configured`} />
      <StatCard label="Usable capacity" value={s.usableBeds} hint={`${s.totalBeds} total beds`} />
      <StatCard label="Occupied / Reserved" value={`${s.occupiedBeds} / ${s.reservedBeds}`} hint={`${s.activeAllocations} active or scheduled allocations`} />
      <StatCard label="Available beds" value={s.availableBeds} hint={`${s.maintenanceBeds} maintenance · ${s.outOfServiceBeds} out of service`} />
    </div>
  )
}

function FacilitiesTab({ branchId, canManage, toast }: { branchId: string; canManage: boolean; toast: (m: string, t?: 'ok' | 'danger') => void }) {
  const buildings = useHostelBuildings(branchId)
  const [selectedBuildingId, setSelectedBuildingId] = useState<string | null>(null)
  const [selectedBlockId, setSelectedBlockId] = useState<string | null>(null)
  const [selectedFloorId, setSelectedFloorId] = useState<string | null>(null)
  const [selectedRoomId, setSelectedRoomId] = useState<string | null>(null)

  const blocks = useHostelBlocks(selectedBuildingId)
  const floors = useHostelFloors(selectedBlockId)
  const rooms = useHostelRooms(branchId, selectedBuildingId)
  const beds = useHostelBeds(selectedRoomId)

  const [modal, setModal] = useState<null | 'building' | 'block' | 'floor' | 'room' | 'bed'>(null)
  const [name, setName] = useState('')
  const [code, setCode] = useState('')
  const [gender, setGender] = useState<HostelGenderPolicy>('MIXED')
  const [floorNumber, setFloorNumber] = useState('0')
  const [roomCapacity, setRoomCapacity] = useState('4')

  const createBuilding = useHostelMutation(() =>
    api.post('/hostel/buildings', { name, code, genderPolicy: gender }))
  const createBlock = useHostelMutation(() =>
    api.post('/hostel/blocks', { buildingId: selectedBuildingId, name, code }))
  const createFloor = useHostelMutation(() =>
    api.post('/hostel/floors', { blockId: selectedBlockId, name, floorNumber: Number(floorNumber) }))
  const createRoom = useHostelMutation(() =>
    api.post('/hostel/rooms', { floorId: selectedFloorId, roomNumber: code, declaredCapacity: Number(roomCapacity) }))
  const createBed = useHostelMutation(() =>
    api.post('/hostel/beds', { roomId: selectedRoomId, bedCode: code, bedLabel: name || undefined }))
  const updateRoomStatus = useHostelMutation(({ id, status }: { id: string; status: RoomOperationalStatus }) =>
    api.patch(`/hostel/rooms/${id}/status`, { operationalStatus: status }))
  const updateBedStatus = useHostelMutation(({ id, status }: { id: string; status: BedStatus }) =>
    api.patch(`/hostel/beds/${id}/status`, { status }))

  const resetForm = () => { setName(''); setCode(''); setFloorNumber('0'); setRoomCapacity('4') }
  const submit = async () => {
    try {
      if (modal === 'building') await createBuilding.mutateAsync(undefined)
      else if (modal === 'block') await createBlock.mutateAsync(undefined)
      else if (modal === 'floor') await createFloor.mutateAsync(undefined)
      else if (modal === 'room') await createRoom.mutateAsync(undefined)
      else if (modal === 'bed') await createBed.mutateAsync(undefined)
      toast('Saved successfully.', 'ok')
      setModal(null)
      resetForm()
    } catch (e) {
      toast(normalizeError(e).message, 'danger')
    }
  }

  if (buildings.isLoading) return <Skeleton className="h-48 w-full" />
  if (buildings.isError) return <ErrorState error={buildings.error} onRetry={() => buildings.refetch()} />

  const visibleRooms = (rooms.data ?? []).filter((r) => !selectedFloorId || r.floorId === selectedFloorId)

  return (
    <div className="space-y-4">
      <div className="grid gap-4 lg:grid-cols-3">
        <Card className="p-4">
          <div className="mb-3 flex items-center justify-between gap-2">
            <h2 className="text-sm font-semibold text-ink">Buildings</h2>
            {canManage && <Button size="sm" onClick={() => { resetForm(); setModal('building') }}><Plus className="h-4 w-4" aria-hidden />Add</Button>}
          </div>
          {(buildings.data ?? []).length === 0 ? (
            <p className="text-xs text-ink-3">No hostel buildings yet.</p>
          ) : (
            <div className="space-y-2">
              {buildings.data!.map((b) => (
                <button
                  key={b.id}
                  type="button"
                  onClick={() => { setSelectedBuildingId(b.id); setSelectedBlockId(null); setSelectedFloorId(null); setSelectedRoomId(null) }}
                  className={`w-full rounded-lg border p-3 text-left transition-colors ${selectedBuildingId === b.id ? 'border-brand bg-surface-2' : 'border-line bg-surface hover:bg-surface-2'}`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-medium text-ink">{b.name}</span>
                    <Badge tone="neutral">{b.genderPolicy}</Badge>
                  </div>
                  <p className="mt-1 text-xs text-ink-3">{b.code} · {b.occupiedBeds}/{b.usableBeds} usable beds occupied</p>
                </button>
              ))}
            </div>
          )}
        </Card>

        <Card className="p-4">
          <div className="mb-3 flex items-center justify-between gap-2">
            <h2 className="text-sm font-semibold text-ink">Blocks &amp; floors</h2>
            <div className="flex gap-1">
              {canManage && selectedBuildingId && <Button size="sm" variant="secondary" onClick={() => { resetForm(); setModal('block') }}>+ Block</Button>}
              {canManage && selectedBlockId && <Button size="sm" variant="secondary" onClick={() => { resetForm(); setModal('floor') }}>+ Floor</Button>}
            </div>
          </div>
          {!selectedBuildingId ? (
            <p className="text-xs text-ink-3">Select a building to inspect blocks and floors.</p>
          ) : (
            <div className="space-y-3">
              <div className="space-y-1.5">
                <p className="text-xs font-medium uppercase tracking-wide text-ink-3">Blocks</p>
                {(blocks.data ?? []).map((blk) => (
                  <button
                    key={blk.id}
                    type="button"
                    onClick={() => { setSelectedBlockId(blk.id); setSelectedFloorId(null); setSelectedRoomId(null) }}
                    className={`w-full rounded-lg border px-3 py-2 text-left text-sm ${selectedBlockId === blk.id ? 'border-brand bg-surface-2 font-medium text-ink' : 'border-line text-ink-2 hover:bg-surface-2'}`}
                  >
                    {blk.name} ({blk.code})
                  </button>
                ))}
              </div>
              {selectedBlockId && (
                <div className="space-y-1.5 border-t border-line pt-3">
                  <p className="text-xs font-medium uppercase tracking-wide text-ink-3">Floors</p>
                  {(floors.data ?? []).map((fl) => (
                    <button
                      key={fl.id}
                      type="button"
                      onClick={() => { setSelectedFloorId(fl.id); setSelectedRoomId(null) }}
                      className={`w-full rounded-lg border px-3 py-2 text-left text-sm ${selectedFloorId === fl.id ? 'border-brand bg-surface-2 font-medium text-ink' : 'border-line text-ink-2 hover:bg-surface-2'}`}
                    >
                      {fl.name} · Level {fl.floorNumber}
                    </button>
                  ))}
                </div>
              )}
            </div>
          )}
        </Card>

        <Card className="p-4">
          <div className="mb-3 flex items-center justify-between gap-2">
            <h2 className="text-sm font-semibold text-ink">Rooms &amp; beds</h2>
            <div className="flex gap-1">
              {canManage && selectedFloorId && <Button size="sm" variant="secondary" onClick={() => { resetForm(); setModal('room') }}>+ Room</Button>}
              {canManage && selectedRoomId && <Button size="sm" variant="secondary" onClick={() => { resetForm(); setModal('bed') }}>+ Bed</Button>}
            </div>
          </div>
          {!selectedBuildingId ? (
            <p className="text-xs text-ink-3">Select a building (and optionally a floor) to view rooms.</p>
          ) : (
            <div className="space-y-3">
              <div className="space-y-1.5">
                {visibleRooms.map((r) => (
                  <div key={r.id} className={`rounded-lg border p-2.5 ${selectedRoomId === r.id ? 'border-brand bg-surface-2' : 'border-line'}`}>
                    <div className="flex items-center justify-between gap-2">
                      <button type="button" onClick={() => setSelectedRoomId(r.id)} className="text-left text-sm font-medium text-ink">
                        Room {r.roomNumber}
                      </button>
                      <Badge tone={r.operationalStatus === 'ACTIVE' ? 'ok' : 'danger'}>{r.operationalStatus}</Badge>
                    </div>
                    <p className="mt-0.5 text-xs text-ink-3">{r.occupiedBeds}/{r.usableBeds} usable beds occupied</p>
                    {canManage && (
                      <div className="mt-2">
                        <Select
                          value={r.operationalStatus}
                          onChange={async (e) => {
                            try {
                              await updateRoomStatus.mutateAsync({ id: r.id, status: e.target.value as RoomOperationalStatus })
                              toast('Room status updated.', 'ok')
                            } catch (err) { toast(normalizeError(err).message, 'danger') }
                          }}
                        >
                          {['ACTIVE', 'MAINTENANCE', 'OUT_OF_SERVICE', 'INACTIVE'].map((s) => (
                            <option key={s} value={s}>{s}</option>
                          ))}
                        </Select>
                      </div>
                    )}
                  </div>
                ))}
              </div>
              {selectedRoomId && (
                <div className="space-y-2 border-t border-line pt-3">
                  <p className="text-xs font-medium uppercase tracking-wide text-ink-3">Beds</p>
                  {(beds.data ?? []).map((bed) => (
                    <div key={bed.id} className="flex items-center justify-between gap-2 rounded-lg border border-line bg-surface p-2">
                      <div className="flex items-center gap-2">
                        <BedDouble className="h-4 w-4 text-ink-3" aria-hidden />
                        <span className="text-sm text-ink">{bed.bedCode}</span>
                        <Badge tone={bedTone(bed.status)}>{bed.status}</Badge>
                      </div>
                      {canManage && bed.status !== 'OCCUPIED' && bed.status !== 'RESERVED' && (
                        <Select
                          value={bed.status}
                          onChange={async (e) => {
                            try {
                              await updateBedStatus.mutateAsync({ id: bed.id, status: e.target.value as BedStatus })
                              toast('Bed status updated.', 'ok')
                            } catch (err) { toast(normalizeError(err).message, 'danger') }
                          }}
                        >
                          {['AVAILABLE', 'MAINTENANCE', 'OUT_OF_SERVICE'].map((s) => (
                            <option key={s} value={s}>{s}</option>
                          ))}
                        </Select>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </Card>
      </div>

      <Modal
        open={modal !== null}
        onOpenChange={(o) => { if (!o) setModal(null) }}
        title={modal ? `Add ${modal}` : ''}
        size="sm"
        footer={<><Button variant="secondary" onClick={() => setModal(null)}>Cancel</Button><Button onClick={submit}>Save</Button></>}
      >
        <div className="space-y-3">
          {(modal === 'building' || modal === 'block' || modal === 'floor' || modal === 'bed') && (
            <Field id="h-name" label={modal === 'bed' ? 'Label (optional)' : 'Name'} required={modal !== 'bed'}>
              {(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} />}
            </Field>
          )}
          {(modal === 'building' || modal === 'block' || modal === 'room' || modal === 'bed') && (
            <Field id="h-code" label={modal === 'room' ? 'Room number' : 'Code'} required>
              {(a) => <Input {...a} value={code} onChange={(e) => setCode(e.target.value)} />}
            </Field>
          )}
          {modal === 'building' && (
            <Field id="h-gender" label="Gender policy">
              {(a) => (
                <Select id={a.id} value={gender} onChange={(e) => setGender(e.target.value as HostelGenderPolicy)}>
                  <option value="BOYS">Boys</option>
                  <option value="GIRLS">Girls</option>
                  <option value="MIXED">Mixed</option>
                </Select>
              )}
            </Field>
          )}
          {modal === 'floor' && (
            <Field id="h-fl-num" label="Floor number" required>
              {(a) => <Input {...a} type="number" value={floorNumber} onChange={(e) => setFloorNumber(e.target.value)} />}
            </Field>
          )}
          {modal === 'room' && (
            <Field id="h-cap" label="Declared capacity">
              {(a) => <Input {...a} type="number" min={0} value={roomCapacity} onChange={(e) => setRoomCapacity(e.target.value)} />}
            </Field>
          )}
        </div>
      </Modal>
    </div>
  )
}

function CategoriesTab({ branchId, canManage, toast }: { branchId: string; canManage: boolean; toast: (m: string, t?: 'ok' | 'danger') => void }) {
  const categories = useBoardingCategories(branchId)
  const [open, setOpen] = useState(false)
  const [code, setCode] = useState('')
  const [name, setName] = useState('')
  const [type, setType] = useState<BoardingCategoryType>('FULL_TIME')
  const [maxDays, setMaxDays] = useState('')

  const create = useHostelMutation(() =>
    api.post('/hostel/categories', {
      code,
      name,
      categoryType: type,
      maxDurationDays: maxDays ? Number(maxDays) : undefined,
      requiresPlannedEndDate: type !== 'FULL_TIME',
      requiresGuardianAuthorisation: true,
    }))

  if (categories.isLoading) return <Skeleton className="h-32 w-full" />
  if (categories.isError) return <ErrorState error={categories.error} onRetry={() => categories.refetch()} />

  return (
    <Card className="p-5">
      <div className="mb-4 flex items-center justify-between gap-2">
        <div>
          <h2 className="text-sm font-semibold text-ink">Boarding categories</h2>
          <p className="text-xs text-ink-3">Configure full-time, temporary, extended temporary and emergency boarding rules.</p>
        </div>
        {canManage && <Button size="sm" onClick={() => setOpen(true)}><Plus className="h-4 w-4" aria-hidden />Add category</Button>}
      </div>
      {(categories.data ?? []).length === 0 ? (
        <p className="text-sm text-ink-3">No boarding categories configured yet.</p>
      ) : (
        <div className="divide-y divide-line rounded-lg border border-line bg-surface">
          {categories.data!.map((c) => (
            <div key={c.id} className="flex flex-wrap items-center justify-between gap-3 p-3">
              <div>
                <p className="text-sm font-medium text-ink">{c.name} <span className="font-mono text-xs text-ink-3">({c.code})</span></p>
                <p className="text-xs text-ink-3">
                  {c.categoryType}
                  {c.maxDurationDays ? ` · Max ${c.maxDurationDays} days` : ''}
                  {c.requiresGuardianAuthorisation ? ' · Guardian auth required' : ''}
                </p>
              </div>
              <Badge tone={c.active ? 'ok' : 'neutral'}>{c.active ? 'Active' : 'Inactive'}</Badge>
            </div>
          ))}
        </div>
      )}
      <Modal
        open={open}
        onOpenChange={setOpen}
        title="Add boarding category"
        size="sm"
        footer={<><Button variant="secondary" onClick={() => setOpen(false)}>Cancel</Button><Button onClick={async () => {
          try { await create.mutateAsync(undefined); toast('Category created.', 'ok'); setOpen(false); setCode(''); setName(''); setMaxDays('') }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Save</Button></>}
      >
        <div className="space-y-3">
          <Field id="bc-code" label="Code" required>{(a) => <Input {...a} value={code} onChange={(e) => setCode(e.target.value)} placeholder="e.g. FULL_TIME" />}</Field>
          <Field id="bc-name" label="Name" required>{(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} />}</Field>
          <Field id="bc-type" label="Category type">
            {(a) => (
              <Select id={a.id} value={type} onChange={(e) => setType(e.target.value as BoardingCategoryType)}>
                <option value="FULL_TIME">Full-time</option>
                <option value="TEMPORARY">Temporary</option>
                <option value="EXTENDED_TEMPORARY">Extended temporary</option>
                <option value="EMERGENCY">Emergency</option>
              </Select>
            )}
          </Field>
          <Field id="bc-max" label="Max duration (days, optional)">{(a) => <Input {...a} type="number" min={1} value={maxDays} onChange={(e) => setMaxDays(e.target.value)} />}</Field>
        </div>
      </Modal>
    </Card>
  )
}

function AllocationsTab({
  branchId, canCreate, canApprove, canTransfer, canEnd, toast,
}: {
  branchId: string; canCreate: boolean; canApprove: boolean; canTransfer: boolean; canEnd: boolean; toast: (m: string, t?: 'ok' | 'danger') => void
}) {
  const [statusFilter, setStatusFilter] = useState('')
  const allocations = useBoardingAllocations(branchId, statusFilter || undefined)
  const [historyId, setHistoryId] = useState<string | null>(null)
  const history = useAllocationHistory(historyId)

  const [createOpen, setCreateOpen] = useState(false)
  const [studentId, setStudentId] = useState('')
  const [categoryId, setCategoryId] = useState('')
  const [bedId, setBedId] = useState('')
  const [startDate, setStartDate] = useState('')
  const [endDate, setEndDate] = useState('')
  const [reason, setReason] = useState('')

  const [transferTarget, setTransferTarget] = useState<AllocationResponse | null>(null)
  const [targetBedId, setTargetBedId] = useState('')
  const [actionDate, setActionDate] = useState('')
  const [actionReason, setActionReason] = useState('')

  const create = useHostelMutation(() =>
    api.post('/hostel/allocations', {
      studentProfileId: studentId.trim(),
      boardingCategoryId: categoryId.trim(),
      bedId: bedId.trim(),
      effectiveStartDate: startDate,
      plannedEndDate: endDate || undefined,
      submitImmediately: true,
      reason: reason || undefined,
    }))
  const runAction = useHostelMutation(({ url, body }: { url: string; body?: unknown }) => api.post(url, body))

  if (allocations.isLoading) return <Skeleton className="h-40 w-full" />
  if (allocations.isError) return <ErrorState error={allocations.error} onRetry={() => allocations.refetch()} />

  return (
    <Card className="p-5">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <Select
          value={statusFilter || 'ALL'}
          onChange={(e) => setStatusFilter(e.target.value === 'ALL' ? '' : e.target.value)}
        >
          {['ALL', 'DRAFT', 'PENDING_GUARDIAN_AUTH', 'PENDING_APPROVAL', 'SCHEDULED', 'ACTIVE', 'TRANSFERRED', 'ENDED', 'REJECTED', 'CANCELLED'].map((s) => (
            <option key={s} value={s}>{s === 'ALL' ? 'All statuses' : s}</option>
          ))}
        </Select>
        {canCreate && <Button size="sm" onClick={() => setCreateOpen(true)}><Plus className="h-4 w-4" aria-hidden />New allocation</Button>}
      </div>

      {(allocations.data ?? []).length === 0 ? (
        <p className="text-sm text-ink-3">No boarding allocations found.</p>
      ) : (
        <div className="divide-y divide-line rounded-lg border border-line bg-surface">
          {allocations.data!.map((a) => (
            <div key={a.id} className="flex flex-wrap items-center justify-between gap-3 p-3">
              <div>
                <div className="flex items-center gap-2">
                  <span className="text-sm font-medium text-ink">{a.studentName}</span>
                  <Badge tone={allocTone(a.status)}>{a.status}</Badge>
                </div>
                <p className="mt-0.5 text-xs text-ink-3">
                  {a.categoryName ?? 'Category'} · {a.buildingName ?? '-'} / Room {a.roomNumber ?? '-'} / Bed {a.bedCode ?? '-'} · {a.effectiveStartDate}
                  {a.plannedEndDate ? ` → ${a.plannedEndDate}` : ''}
                </p>
              </div>
              <div className="flex flex-wrap gap-1.5">
                <Button size="sm" variant="secondary" onClick={() => setHistoryId(a.id)}>History</Button>
                {canApprove && a.status === 'PENDING_APPROVAL' && (
                  <Button size="sm" onClick={async () => {
                    try { await runAction.mutateAsync({ url: `/hostel/allocations/${a.id}/approve` }); toast('Allocation approved.', 'ok') }
                    catch (e) { toast(normalizeError(e).message, 'danger') }
                  }}>Approve</Button>
                )}
                {canTransfer && (a.status === 'ACTIVE' || a.status === 'SCHEDULED' || a.status === 'APPROVED') && (
                  <Button size="sm" variant="secondary" onClick={() => { setTransferTarget(a); setTargetBedId(''); setActionDate(new Date().toISOString().slice(0, 10)); setActionReason('') }}>Transfer</Button>
                )}
                {canEnd && (a.status === 'ACTIVE' || a.status === 'SCHEDULED' || a.status === 'APPROVED') && (
                  <Button size="sm" variant="secondary" onClick={async () => {
                    try {
                      await runAction.mutateAsync({ url: `/hostel/allocations/${a.id}/end`, body: { actualEndDate: new Date().toISOString().slice(0, 10), reason: 'Ended from Hostel workspace' } })
                      toast('Allocation ended.', 'ok')
                    } catch (e) { toast(normalizeError(e).message, 'danger') }
                  }}>End</Button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      <Modal open={createOpen} onOpenChange={setCreateOpen} title="New boarding allocation" size="sm"
        footer={<><Button variant="secondary" onClick={() => setCreateOpen(false)}>Cancel</Button><Button onClick={async () => {
          try { await create.mutateAsync(undefined); toast('Allocation created.', 'ok'); setCreateOpen(false) }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Create</Button></>}>
        <div className="space-y-3">
          <Field id="al-student" label="Student ID" required>{(a) => <Input {...a} value={studentId} onChange={(e) => setStudentId(e.target.value)} />}</Field>
          <Field id="al-cat" label="Boarding category ID" required>{(a) => <Input {...a} value={categoryId} onChange={(e) => setCategoryId(e.target.value)} />}</Field>
          <Field id="al-bed" label="Bed ID" required>{(a) => <Input {...a} value={bedId} onChange={(e) => setBedId(e.target.value)} />}</Field>
          <Field id="al-start" label="Effective start date" required>{(a) => <Input {...a} type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} />}</Field>
          <Field id="al-end" label="Planned end date">{(a) => <Input {...a} type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} />}</Field>
          <Field id="al-reason" label="Reason">{(a) => <Textarea {...a} value={reason} onChange={(e) => setReason(e.target.value)} />}</Field>
        </div>
      </Modal>

      <Modal open={transferTarget !== null} onOpenChange={(o) => { if (!o) setTransferTarget(null) }} title="Transfer boarder" size="sm"
        footer={<><Button variant="secondary" onClick={() => setTransferTarget(null)}>Cancel</Button><Button onClick={async () => {
          if (!transferTarget) return
          try {
            await runAction.mutateAsync({ url: `/hostel/allocations/${transferTarget.id}/transfer`, body: { targetBedId: targetBedId.trim(), transferDate: actionDate, reason: actionReason } })
            toast('Boarder transferred atomically.', 'ok')
            setTransferTarget(null)
          } catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Transfer</Button></>}>
        <div className="space-y-3">
          <Field id="tr-bed" label="Target bed ID" required>{(a) => <Input {...a} value={targetBedId} onChange={(e) => setTargetBedId(e.target.value)} />}</Field>
          <Field id="tr-date" label="Transfer date" required>{(a) => <Input {...a} type="date" value={actionDate} onChange={(e) => setActionDate(e.target.value)} />}</Field>
          <Field id="tr-reason" label="Reason" required>{(a) => <Textarea {...a} value={actionReason} onChange={(e) => setActionReason(e.target.value)} />}</Field>
        </div>
      </Modal>

      <Modal open={historyId !== null} onOpenChange={(o) => { if (!o) setHistoryId(null) }} title="Allocation history" size="md">
        {history.isLoading ? <Skeleton className="h-24 w-full" /> : (
          <div className="divide-y divide-line">
            {(history.data ?? []).map((h) => (
              <div key={h.id} className="py-2.5 text-sm">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-medium text-ink">{h.action}</span>
                  <span className="text-xs text-ink-3">{h.effectiveDate ?? h.createdAt}</span>
                </div>
                <p className="text-xs text-ink-2">{h.fromStatus ?? '—'} → {h.toStatus}{h.reason ? ` · ${h.reason}` : ''}</p>
              </div>
            ))}
          </div>
        )}
      </Modal>
    </Card>
  )
}

function SupervisorsTab({ branchId, canManage, toast }: { branchId: string; canManage: boolean; toast: (m: string, t?: 'ok' | 'danger') => void }) {
  const supervisors = useHostelSupervisors(branchId)
  const [open, setOpen] = useState(false)
  const [userId, setUserId] = useState('')
  const [buildingId, setBuildingId] = useState('')
  const [roleLabel, setRoleLabel] = useState<HostelStaffRoleLabel>('WARDEN')
  const [effectiveFrom, setEffectiveFrom] = useState('')

  const assign = useHostelMutation(() =>
    api.post('/hostel/supervisors', { userId: userId.trim(), buildingId: buildingId.trim(), roleLabel, effectiveFrom }))
  const deactivate = useHostelMutation((id: string) => api.post(`/hostel/supervisors/${id}/deactivate`))

  if (supervisors.isLoading) return <Skeleton className="h-32 w-full" />
  if (supervisors.isError) return <ErrorState error={supervisors.error} onRetry={() => supervisors.refetch()} />

  return (
    <Card className="p-5">
      <div className="mb-4 flex items-center justify-between gap-2">
        <div>
          <h2 className="text-sm font-semibold text-ink">Supervisor assignments</h2>
          <p className="text-xs text-ink-3">Assign wardens, house parents and supervisors to buildings with effective dates.</p>
        </div>
        {canManage && <Button size="sm" onClick={() => setOpen(true)}><Users className="h-4 w-4" aria-hidden />Assign supervisor</Button>}
      </div>
      {(supervisors.data ?? []).length === 0 ? (
        <p className="text-sm text-ink-3">No supervisor assignments yet.</p>
      ) : (
        <div className="divide-y divide-line rounded-lg border border-line bg-surface">
          {supervisors.data!.map((s) => (
            <div key={s.id} className="flex flex-wrap items-center justify-between gap-3 p-3">
              <div>
                <p className="text-sm font-medium text-ink">{s.userName} <Badge tone="neutral">{s.roleLabel}</Badge></p>
                <p className="text-xs text-ink-3">{s.effectiveFrom}{s.effectiveTo ? ` → ${s.effectiveTo}` : ' · Ongoing'}</p>
              </div>
              {canManage && s.active && (
                <Button size="sm" variant="secondary" onClick={async () => {
                  try { await deactivate.mutateAsync(s.id); toast('Supervisor assignment ended.', 'ok') }
                  catch (e) { toast(normalizeError(e).message, 'danger') }
                }}>End</Button>
              )}
            </div>
          ))}
        </div>
      )}
      <Modal open={open} onOpenChange={setOpen} title="Assign hostel supervisor" size="sm"
        footer={<><Button variant="secondary" onClick={() => setOpen(false)}>Cancel</Button><Button onClick={async () => {
          try { await assign.mutateAsync(undefined); toast('Supervisor assigned.', 'ok'); setOpen(false) }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Save</Button></>}>
        <div className="space-y-3">
          <Field id="sup-user" label="Staff user ID" required>{(a) => <Input {...a} value={userId} onChange={(e) => setUserId(e.target.value)} />}</Field>
          <Field id="sup-bld" label="Building ID" required>{(a) => <Input {...a} value={buildingId} onChange={(e) => setBuildingId(e.target.value)} />}</Field>
          <Field id="sup-role" label="Role">
            {(a) => (
              <Select id={a.id} value={roleLabel} onChange={(e) => setRoleLabel(e.target.value as HostelStaffRoleLabel)}>
                <option value="WARDEN">Warden</option>
                <option value="HOUSE_PARENT">House parent</option>
                <option value="DEPUTY_WARDEN">Deputy warden</option>
                <option value="SUPERVISOR">Supervisor</option>
              </Select>
            )}
          </Field>
          <Field id="sup-from" label="Effective from" required>{(a) => <Input {...a} type="date" value={effectiveFrom} onChange={(e) => setEffectiveFrom(e.target.value)} />}</Field>
        </div>
      </Modal>
    </Card>
  )
}
