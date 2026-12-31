import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, Plus } from 'lucide-react'
import { api } from '@/lib/api/client'
import { normalizeError } from '@/lib/api/errors'
import { useToasts } from '@/stores/toast'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, PageHeader } from '@/components/ui/states'

interface LinkedChild {
  id: string
  firstName: string
  lastName: string
  branchName?: string | null
}

interface ParentHostelSummary {
  studentProfileId: string
  allocations: Array<{
    id: string
    buildingName: string
    roomNumber: string
    bedLabel: string
    status: string
    effectiveStartDate: string
    plannedEndDate: string | null
  }>
  leaveRequests: Array<{
    id: string
    leaveType: string
    expectedDepartureAt: string
    expectedReturnAt: string
    status: string
    gateDepartureDeferredPendingD8: boolean
  }>
}

interface ParentTransportAllocation {
  id: string
  routeName: string
  direction: string
  servicePattern: string
  pickupStopName: string | null
  dropoffStopName: string | null
  effectiveFrom: string
  effectiveTo: string | null
  temporary: boolean
  status: string
  requestedBySource: string
}

const WEEKDAYS = [
  { day: 1, label: 'Mon' },
  { day: 2, label: 'Tue' },
  { day: 3, label: 'Wed' },
  { day: 4, label: 'Thu' },
  { day: 5, label: 'Fri' },
  { day: 6, label: 'Sat' },
  { day: 7, label: 'Sun' },
]

export function ChildBoardingTransportPage() {
  const qc = useQueryClient()
  const toast = useToasts((s) => s.push)

  const childrenQ = useQuery({
    queryKey: ['parent', 'me', 'children'],
    queryFn: async () => (await api.get<LinkedChild[]>('/parents/me/children')).data,
  })
  const [selectedChildId, setSelectedChildId] = useState<string>('')
  const activeChildId = selectedChildId || childrenQ.data?.[0]?.id || ''

  const hostelQ = useQuery({
    queryKey: ['parent', 'me', 'hostel', activeChildId],
    queryFn: async () => (await api.get<ParentHostelSummary>(`/parents/me/hostel/children/${activeChildId}/summary`)).data,
    enabled: !!activeChildId,
  })

  const transportQ = useQuery({
    queryKey: ['parent', 'me', 'transport', activeChildId],
    queryFn: async () => (await api.get<ParentTransportAllocation[]>(`/parents/me/transport/children/${activeChildId}/allocations`)).data,
    enabled: !!activeChildId,
  })

  // Parent Hostel leave request form state
  const [showLeaveForm, setShowLeaveForm] = useState(false)
  const [leaveAllocId, setLeaveAllocId] = useState('')
  const [leaveType, setLeaveType] = useState('WEEKEND')
  const [leaveReason, setLeaveReason] = useState('')
  const [leaveDest, setLeaveDest] = useState('')
  const [leavePhone, setLeavePhone] = useState('')
  const [leaveDep, setLeaveDep] = useState('')
  const [leaveRet, setLeaveRet] = useState('')
  const [leaveErr, setLeaveErr] = useState<string | null>(null)

  const submitLeave = useMutation({
    mutationFn: async () => {
      if (!activeChildId) throw new Error('Select a linked child')
      const depIso = new Date(leaveDep).toISOString()
      const retIso = new Date(leaveRet).toISOString()
      return api.post(`/parents/me/hostel/children/${activeChildId}/leave-requests`, {
        allocationId: leaveAllocId || hostelQ.data?.allocations.find((a) => a.status === 'ACTIVE' || a.status === 'SCHEDULED')?.id,
        leaveType,
        reason: leaveReason.trim(),
        destination: leaveDest.trim() || null,
        contactPhone: leavePhone.trim() || null,
        expectedDepartureAt: depIso,
        expectedReturnAt: retIso,
      })
    },
    onSuccess: () => {
      setLeaveErr(null)
      setShowLeaveForm(false)
      setLeaveReason('')
      setLeaveDest('')
      setLeavePhone('')
      toast('Leave request submitted for staff review.', 'ok')
      qc.invalidateQueries({ queryKey: ['parent', 'me', 'hostel', activeChildId] })
    },
    onError: (e) => setLeaveErr(normalizeError(e).message),
  })

  // Parent Transport allocation request form state
  const [showTransportForm, setShowTransportForm] = useState(false)
  const [trPattern, setTrPattern] = useState('AM_ONLY')
  const [trDir, setTrDir] = useState('AM')
  const [trRouteId, setTrRouteId] = useState('')
  const [trPickupStopId, setTrPickupStopId] = useState('')
  const [trDropoffStopId, setTrDropoffStopId] = useState('')
  const [trFrom, setTrFrom] = useState(new Date().toISOString().slice(0, 10))
  const [trTo, setTrTo] = useState('')
  const [trDays, setTrDays] = useState<number[]>([1, 2, 3, 4, 5])
  const [trErr, setTrErr] = useState<string | null>(null)

  const parentRoutesQ = useQuery({
    queryKey: ['parent', 'me', 'transport', 'routes', activeChildId],
    queryFn: async () =>
      (await api.get<Array<{ id: string; code: string; name: string; directionMode: string }>>(
        `/parents/me/transport/children/${activeChildId}/routes`,
      )).data,
    enabled: !!activeChildId && showTransportForm,
  })

  const parentStopsQ = useQuery({
    queryKey: ['parent', 'me', 'transport', 'stops', activeChildId, trRouteId],
    queryFn: async () =>
      (await api.get<Array<{ id: string; stopSequence: number; stopName: string; pickupEligible: boolean; dropoffEligible: boolean }>>(
        `/parents/me/transport/children/${activeChildId}/routes/${trRouteId}/stops`,
      )).data,
    enabled: !!activeChildId && !!trRouteId && showTransportForm,
  })

  const eligibleParentRoutes = (parentRoutesQ.data ?? []).filter((r) =>
    trDir === 'AM' ? r.directionMode !== 'PM_ONLY' : r.directionMode !== 'AM_ONLY',
  )

  const submitTransportReq = useMutation({
    mutationFn: async () => {
      if (!activeChildId) throw new Error('Select a linked child')
      return api.post(`/parents/me/transport/children/${activeChildId}/requests`, {
        studentProfileId: activeChildId,
        servicePattern: trPattern,
        effectiveFrom: trFrom,
        effectiveTo: trTo || null,
        isTemporary: false,
        legs: [{
          direction: trDir,
          routeId: trRouteId.trim(),
          pickupStopId: trPickupStopId.trim() || null,
          dropoffStopId: trDropoffStopId.trim() || null,
          serviceDays: trDays,
        }],
      })
    },
    onSuccess: () => {
      setTrErr(null)
      setShowTransportForm(false)
      setTrRouteId('')
      setTrPickupStopId('')
      setTrDropoffStopId('')
      toast('Transport request submitted for staff approval.', 'ok')
      qc.invalidateQueries({ queryKey: ['parent', 'me', 'transport', activeChildId] })
    },
    onError: (e) => setTrErr(normalizeError(e).message),
  })

  const eligibleHostelAllocs = (hostelQ.data?.allocations ?? []).filter(
    (a) => a.status === 'ACTIVE' || a.status === 'SCHEDULED',
  )
  const toggleDay = (d: number) =>
    setTrDays((prev) => (prev.includes(d) ? prev.filter((x) => x !== d) : [...prev, d].sort((a, b) => a - b)))

  return (
    <div className="space-y-5">
      <PageHeader
        title="Boarding & transport"
        description="View approved hostel boarding and school transportation arrangements for your linked children only, or submit requests for staff approval."
      />

      {childrenQ.isLoading ? (
        <Skeleton className="h-12" />
      ) : !childrenQ.data?.length ? (
        <EmptyState title="No linked children" description="Contact the school office if your child is not linked to your account." />
      ) : (
        <>
          <Card className="p-4">
            <Field id="parent-child-select" label="Select linked child">
              {(a) => (
                <Select {...a} value={activeChildId} onChange={(e) => setSelectedChildId(e.target.value)}>
                  {childrenQ.data!.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.firstName} {c.lastName}{c.branchName ? ` — ${c.branchName}` : ''}
                    </option>
                  ))}
                </Select>
              )}
            </Field>
          </Card>

          <div className="grid gap-4 lg:grid-cols-2">
            {/* Hostel Boarding Card */}
            <Card className="space-y-3 p-4">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-sm font-semibold text-ink">Hostel boarding summary</h2>
                {eligibleHostelAllocs.length > 0 && (
                  <Button size="sm" variant="secondary" onClick={() => { setShowLeaveForm((v) => !v); setLeaveErr(null) }}>
                    <Plus className="mr-1 h-3.5 w-3.5" aria-hidden /> Request leave
                  </Button>
                )}
              </div>

              {showLeaveForm && (
                <div className="space-y-3 rounded-lg border border-line bg-surface-2 p-3">
                  <p className="text-xs font-medium text-ink">Submit leave / exeat request (requires staff approval)</p>
                  <div className="grid gap-2 sm:grid-cols-2">
                    <Field id="p-lv-alloc" label="Boarding allocation" required>
                      {(a) => (
                        <Select {...a} value={leaveAllocId || eligibleHostelAllocs[0]?.id || ''} onChange={(e) => setLeaveAllocId(e.target.value)}>
                          {eligibleHostelAllocs.map((al) => (
                            <option key={al.id} value={al.id}>{al.buildingName} · {al.roomNumber} ({al.bedLabel})</option>
                          ))}
                        </Select>
                      )}
                    </Field>
                    <Field id="p-lv-type" label="Leave type">
                      {(a) => (
                        <Select {...a} value={leaveType} onChange={(e) => setLeaveType(e.target.value)}>
                          {['DAY_EXEAT', 'WEEKEND', 'MEDICAL', 'FAMILY', 'EMERGENCY', 'OTHER'].map((t) => (
                            <option key={t} value={t}>{t.replace('_', ' ')}</option>
                          ))}
                        </Select>
                      )}
                    </Field>
                    <Field id="p-lv-dep" label="Expected departure" required>
                      {(a) => <Input {...a} type="datetime-local" value={leaveDep} onChange={(e) => setLeaveDep(e.target.value)} />}
                    </Field>
                    <Field id="p-lv-ret" label="Expected return" required>
                      {(a) => <Input {...a} type="datetime-local" value={leaveRet} onChange={(e) => setLeaveRet(e.target.value)} />}
                    </Field>
                    <Field id="p-lv-dest" label="Destination">
                      {(a) => <Input {...a} value={leaveDest} onChange={(e) => setLeaveDest(e.target.value)} placeholder="Optional" />}
                    </Field>
                    <Field id="p-lv-phone" label="Contact phone">
                      {(a) => <Input {...a} value={leavePhone} onChange={(e) => setLeavePhone(e.target.value)} placeholder="Optional" />}
                    </Field>
                  </div>
                  <Field id="p-lv-reason" label="Reason" required>
                    {(a) => <Textarea {...a} rows={2} value={leaveReason} onChange={(e) => setLeaveReason(e.target.value)} />}
                  </Field>
                  {leaveErr && <p className="text-xs text-danger">{leaveErr}</p>}
                  <div className="flex gap-2">
                    <Button
                      size="sm"
                      disabled={!leaveReason.trim() || !leaveDep || !leaveRet || submitLeave.isPending}
                      onClick={() => submitLeave.mutate()}
                    >
                      Submit leave request
                    </Button>
                    <Button size="sm" variant="secondary" onClick={() => setShowLeaveForm(false)}>Cancel</Button>
                  </div>
                </div>
              )}

              {hostelQ.isLoading ? (
                <Skeleton className="h-24" />
              ) : hostelQ.isError ? (
                <p className="text-xs text-ink-3">Hostel information is unavailable or not enabled for this child&apos;s campus.</p>
              ) : !hostelQ.data?.allocations.length ? (
                <p className="text-xs text-ink-3">No hostel boarding allocations found for this child.</p>
              ) : (
                <div className="divide-y divide-line">
                  {hostelQ.data.allocations.map((a) => (
                    <div key={a.id} className="flex items-center justify-between py-2 text-sm">
                      <div>
                        <p className="font-medium text-ink">{a.buildingName} · Room {a.roomNumber} ({a.bedLabel})</p>
                        <p className="text-xs text-ink-3">From {a.effectiveStartDate}{a.plannedEndDate ? ` to ${a.plannedEndDate}` : ''}</p>
                      </div>
                      <Badge tone={a.status === 'ACTIVE' ? 'ok' : 'neutral'}>{a.status}</Badge>
                    </div>
                  ))}
                </div>
              )}
              {hostelQ.data && hostelQ.data.leaveRequests.length > 0 && (
                <div className="border-t border-line pt-3">
                  <p className="mb-1.5 text-xs font-medium text-ink-2">Leave / exeat requests</p>
                  <div className="space-y-1.5">
                    {hostelQ.data.leaveRequests.map((l) => (
                      <div key={l.id} className="flex items-center justify-between text-xs text-ink-2">
                        <span>{l.leaveType} · {new Date(l.expectedDepartureAt).toLocaleDateString()}</span>
                        <Badge tone={l.status === 'APPROVED' ? 'ok' : 'warn'}>{l.status}</Badge>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </Card>

            {/* Transportation Card */}
            <Card className="space-y-3 p-4">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-sm font-semibold text-ink">Transportation summary</h2>
                <Button size="sm" variant="secondary" onClick={() => { setShowTransportForm((v) => !v); setTrErr(null) }}>
                  <Plus className="mr-1 h-3.5 w-3.5" aria-hidden /> Request change
                </Button>
              </div>

              {showTransportForm && (
                <div className="space-y-3 rounded-lg border border-line bg-surface-2 p-3">
                  <p className="text-xs font-medium text-ink">Submit transport request (requires staff approval; never auto-approved)</p>
                  <div className="grid gap-2 sm:grid-cols-2">
                    <Field id="p-tr-pattern" label="Pattern">
                      {(a) => (
                        <Select {...a} value={trPattern} onChange={(e) => setTrPattern(e.target.value)}>
                          <option value="AM_ONLY">AM only</option>
                          <option value="PM_ONLY">PM only</option>
                          <option value="ONE_WAY">One way</option>
                        </Select>
                      )}
                    </Field>
                    <Field id="p-tr-dir" label="Direction">
                      {(a) => (
                        <Select {...a} value={trDir} onChange={(e) => {
                          setTrDir(e.target.value)
                          setTrRouteId(''); setTrPickupStopId(''); setTrDropoffStopId('')
                        }}>
                          <option value="AM">AM</option>
                          <option value="PM">PM</option>
                        </Select>
                      )}
                    </Field>
                    <Field id="p-tr-route" label="Route" required>
                      {(a) => (
                        <Select {...a} value={trRouteId} onChange={(e) => {
                          setTrRouteId(e.target.value); setTrPickupStopId(''); setTrDropoffStopId('')
                        }}>
                          <option value="">{parentRoutesQ.isLoading ? 'Loading routes…' : 'Select route'}</option>
                          {eligibleParentRoutes.map((r) => (
                            <option key={r.id} value={r.id}>{r.name} ({r.code})</option>
                          ))}
                        </Select>
                      )}
                    </Field>
                    <Field id="p-tr-pickup" label="Pickup stop">
                      {(a) => (
                        <Select {...a} value={trPickupStopId} onChange={(e) => setTrPickupStopId(e.target.value)} disabled={!trRouteId}>
                          <option value="">None</option>
                          {(parentStopsQ.data ?? []).filter((s) => s.pickupEligible).map((s) => (
                            <option key={s.id} value={s.id}>#{s.stopSequence} {s.stopName}</option>
                          ))}
                        </Select>
                      )}
                    </Field>
                    <Field id="p-tr-drop" label="Drop-off stop">
                      {(a) => (
                        <Select {...a} value={trDropoffStopId} onChange={(e) => setTrDropoffStopId(e.target.value)} disabled={!trRouteId}>
                          <option value="">None</option>
                          {(parentStopsQ.data ?? []).filter((s) => s.dropoffEligible).map((s) => (
                            <option key={s.id} value={s.id}>#{s.stopSequence} {s.stopName}</option>
                          ))}
                        </Select>
                      )}
                    </Field>
                    <Field id="p-tr-from" label="Effective from" required>
                      {(a) => <Input {...a} type="date" value={trFrom} onChange={(e) => setTrFrom(e.target.value)} />}
                    </Field>
                    <Field id="p-tr-to" label="Effective to">
                      {(a) => <Input {...a} type="date" value={trTo} onChange={(e) => setTrTo(e.target.value)} />}
                    </Field>
                  </div>
                  <div className="space-y-1">
                    <p className="text-xs font-medium text-ink-2">Service days</p>
                    <div className="flex flex-wrap gap-1.5">
                      {WEEKDAYS.map((w) => (
                        <button
                          key={w.day}
                          type="button"
                          onClick={() => toggleDay(w.day)}
                          className={`rounded-md border px-2 py-0.5 text-xs font-medium ${
                            trDays.includes(w.day) ? 'border-brand bg-brand text-white' : 'border-line bg-surface text-ink-2'
                          }`}
                        >
                          {w.label}
                        </button>
                      ))}
                    </div>
                  </div>
                  {trErr && (
                    <div className="flex items-start gap-1.5 text-xs text-danger">
                      <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden />
                      <span>{trErr}</span>
                    </div>
                  )}
                  <div className="flex gap-2">
                    <Button
                      size="sm"
                      disabled={!trRouteId.trim() || (!trPickupStopId.trim() && !trDropoffStopId.trim()) || trDays.length === 0 || submitTransportReq.isPending}
                      onClick={() => submitTransportReq.mutate()}
                    >
                      Submit transport request
                    </Button>
                    <Button size="sm" variant="secondary" onClick={() => setShowTransportForm(false)}>Cancel</Button>
                  </div>
                </div>
              )}

              {transportQ.isLoading ? (
                <Skeleton className="h-24" />
              ) : transportQ.isError ? (
                <p className="text-xs text-ink-3">Transportation information is unavailable or not enabled for this child&apos;s campus.</p>
              ) : !transportQ.data?.length ? (
                <p className="text-xs text-ink-3">No transportation allocations found for this child.</p>
              ) : (
                <div className="divide-y divide-line">
                  {transportQ.data.map((t) => (
                    <div key={t.id} className="flex items-center justify-between py-2 text-sm">
                      <div>
                        <p className="font-medium text-ink">{t.routeName} ({t.direction})</p>
                        <p className="text-xs text-ink-3">
                          {t.pickupStopName ? `Pickup: ${t.pickupStopName}` : ''}
                          {t.pickupStopName && t.dropoffStopName ? ' · ' : ''}
                          {t.dropoffStopName ? `Drop: ${t.dropoffStopName}` : ''}
                          {' · '}From {t.effectiveFrom}{t.temporary ? ' · Temporary' : ''}
                        </p>
                      </div>
                      <Badge tone={t.status === 'APPROVED' || t.status === 'ACTIVE' ? 'ok' : 'warn'}>{t.status}</Badge>
                    </div>
                  ))}
                </div>
              )}
            </Card>
          </div>
          <Card className="bg-surface-2 p-3 text-xs text-ink-3">
            Note: Welfare records, dietary notes, live GPS bus location (pending D10), and automated alerts (pending D12) are not displayed here. Leave approval does not record physical Gate departure (pending D8).
          </Card>
        </>
      )}
    </div>
  )
}
