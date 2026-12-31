import { useState } from 'react'
import { Check, Lock, Plus, X } from 'lucide-react'
import { api } from '@/lib/api/client'
import {
  useStudentSearch,
  useTransportAllocations,
  useTransportCalendars,
  useTransportMutation,
  useTransportProviders,
  useTransportRouteRevisions,
  useTransportRoutes,
  useTransportRouteStops,
  useTransportSchedules,
  type AllocationDirection,
  type AllocationServicePattern,
  type RouteDirectionMode,
} from '@/lib/api/transport'
import { useToasts } from '@/stores/toast'
import { Button } from '@/components/ui/button'
import { Select } from '@/components/ui/controls'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { EmptyState } from '@/components/ui/states'

const WEEKDAYS = [
  { day: 1, label: 'Mon' },
  { day: 2, label: 'Tue' },
  { day: 3, label: 'Wed' },
  { day: 4, label: 'Thu' },
  { day: 5, label: 'Fri' },
  { day: 6, label: 'Sat' },
  { day: 7, label: 'Sun' },
]

function tone(status: string): 'ok' | 'warn' | 'danger' | 'neutral' | 'brand' {
  if (status === 'ACTIVE' || status === 'APPROVED' || status === 'PUBLISHED') return 'ok'
  if (status === 'PENDING_APPROVAL' || status === 'DRAFT' || status === 'SUPERSEDED') return 'warn'
  if (status === 'REJECTED' || status === 'CANCELLED' || status === 'RETIRED') return 'danger'
  return 'neutral'
}

function DayPicker({ value, onChange }: { value: number[]; onChange: (next: number[]) => void }) {
  const toggle = (d: number) =>
    onChange(value.includes(d) ? value.filter((x) => x !== d) : [...value, d].sort((a, b) => a - b))
  return (
    <div className="flex flex-wrap gap-1.5">
      {WEEKDAYS.map((w) => {
        const active = value.includes(w.day)
        return (
          <button
            key={w.day}
            type="button"
            onClick={() => toggle(w.day)}
            className={`rounded-md border px-2.5 py-1 text-xs font-medium transition-colors ${
              active ? 'border-brand bg-brand text-white' : 'border-line bg-surface text-ink-2 hover:bg-surface-2'
            }`}
          >
            {w.label}
          </button>
        )
      })}
    </div>
  )
}

// ---------------- Service Calendars Tab ----------------

export function CalendarsTab({ branchId, canManage, onError }: { branchId: string; canManage: boolean; onError: (e: unknown) => void }) {
  const toast = useToasts((s) => s.push)
  const q = useTransportCalendars(branchId, true)
  const [code, setCode] = useState('')
  const [name, setName] = useState('')
  const [days, setDays] = useState<number[]>([])
  const [from, setFrom] = useState(new Date().toISOString().slice(0, 10))
  const createCal = useTransportMutation((body: unknown) => api.post('/transport/calendars', body))

  return (
    <div className="space-y-4">
      {canManage && (
        <Card className="space-y-3 p-4">
          <h3 className="text-sm font-semibold text-ink">Create service calendar</h3>
          <div className="grid gap-3 md:grid-cols-3">
            <Field id="cal-code" label="Code">{(a) => <Input {...a} value={code} onChange={(e) => setCode(e.target.value)} placeholder="CAL-2026" />}</Field>
            <Field id="cal-name" label="Name">{(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} placeholder="Regular Term Calendar" />}</Field>
            <Field id="cal-from" label="Effective from">{(a) => <Input {...a} type="date" value={from} onChange={(e) => setFrom(e.target.value)} />}</Field>
          </div>
          <div className="space-y-1">
            <p className="text-xs font-medium text-ink-2">Operating days (explicit selection required)</p>
            <DayPicker value={days} onChange={setDays} />
          </div>
          <Button
            size="sm"
            disabled={!code.trim() || !name.trim() || days.length === 0 || createCal.isPending}
            onClick={() => createCal.mutate({ code, name, operatingDays: days, effectiveFrom: from }, {
              onSuccess: () => { setCode(''); setName(''); setDays([]); toast('Service calendar created', 'ok') },
              onError,
            })}
          ><Plus className="mr-1.5 h-3.5 w-3.5" aria-hidden /> Add calendar</Button>
        </Card>
      )}
      <Card className="space-y-3 p-4">
        <h3 className="text-sm font-semibold text-ink">Service calendars</h3>
        {q.isLoading ? <Skeleton className="h-20" /> : !q.data?.length ? (
          <EmptyState title="No service calendars" description="Create a configurable service calendar specifying operating days." />
        ) : (
          <div className="divide-y divide-line">
            {q.data.map((c) => (
              <div key={c.id} className="flex flex-wrap items-center justify-between gap-2 py-2.5 text-sm">
                <div>
                  <p className="font-medium text-ink">{c.name} <span className="text-xs text-ink-3">({c.code})</span></p>
                  <p className="text-xs text-ink-3">
                    Days: {c.operatingDays.map((d) => WEEKDAYS.find((w) => w.day === d)?.label ?? d).join(', ')} · From {c.effectiveFrom}
                  </p>
                </div>
                <Badge tone={tone(c.status)}>{c.status}</Badge>
              </div>
            ))}
          </div>
        )}
      </Card>
    </div>
  )
}

// ---------------- Routes, Revisions, Stops & Schedules Tab ----------------

export function RoutesTab({ branchId, canManage, onError }: { branchId: string; canManage: boolean; onError: (e: unknown) => void }) {
  const toast = useToasts((s) => s.push)
  const routesQ = useTransportRoutes(branchId, true)
  const providersQ = useTransportProviders(branchId, true)
  const calendarsQ = useTransportCalendars(branchId, true)
  const schedulesQ = useTransportSchedules(branchId, true)

  const [selectedRouteId, setSelectedRouteId] = useState<string | null>(null)
  const revisionsQ = useTransportRouteRevisions(selectedRouteId, !!selectedRouteId)
  const [selectedRevisionId, setSelectedRevisionId] = useState<string | null>(null)
  const stopsQ = useTransportRouteStops(selectedRevisionId, !!selectedRevisionId)

  const [code, setCode] = useState('')
  const [name, setName] = useState('')
  const [providerId, setProviderId] = useState('')
  const [dirMode, setDirMode] = useState<RouteDirectionMode>('ROUND_TRIP')
  const [capacity, setCapacity] = useState('30')
  const [routeFrom, setRouteFrom] = useState(new Date().toISOString().slice(0, 10))

  const [stopSeq, setStopSeq] = useState('1')
  const [stopCode, setStopCode] = useState('')
  const [stopName, setStopName] = useState('')
  const [pickupElig, setPickupElig] = useState(true)
  const [dropoffElig, setDropoffElig] = useState(true)

  const [schedCalId, setSchedCalId] = useState('')
  const [schedDir, setSchedDir] = useState<AllocationDirection>('AM')
  const [schedStart, setSchedStart] = useState('06:30')
  const [schedEnd, setSchedEnd] = useState('07:45')

  const createRoute = useTransportMutation((body: unknown) => api.post('/transport/routes', body))
  const updateRouteStatus = useTransportMutation(({ id, status }: { id: string; status: string }) =>
    api.patch(`/transport/routes/${id}/status`, { status }))
  const createRevision = useTransportMutation(({ id, body }: { id: string; body: unknown }) =>
    api.post(`/transport/routes/${id}/revisions`, body))
  const publishRevision = useTransportMutation(({ routeId, revId }: { routeId: string; revId: string }) =>
    api.post(`/transport/routes/${routeId}/revisions/${revId}/publish`))
  const addStop = useTransportMutation(({ revId, body }: { revId: string; body: unknown }) =>
    api.post(`/transport/revisions/${revId}/stops`, body))
  const createSchedule = useTransportMutation((body: unknown) => api.post('/transport/schedules', body))

  const selectedRev = revisionsQ.data?.find((r) => r.id === selectedRevisionId)

  return (
    <div className="space-y-4">
      {canManage && (
        <Card className="space-y-3 p-4">
          <h3 className="text-sm font-semibold text-ink">Create route</h3>
          <div className="grid gap-3 md:grid-cols-6">
            <Field id="rt-code" label="Code">{(a) => <Input {...a} value={code} onChange={(e) => setCode(e.target.value)} placeholder="RT-N1" />}</Field>
            <Field id="rt-name" label="Name">{(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} placeholder="North Loop" />}</Field>
            <Field id="rt-prov" label="Provider">
              {(a) => (
                <Select {...a} value={providerId} onChange={(e) => setProviderId(e.target.value)}>
                  <option value="">School / unassigned</option>
                  {providersQ.data?.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
                </Select>
              )}
            </Field>
            <Field id="rt-dir" label="Direction mode">
              {(a) => (
                <Select {...a} value={dirMode} onChange={(e) => setDirMode(e.target.value as RouteDirectionMode)}>
                  <option value="ROUND_TRIP">Round trip</option>
                  <option value="AM_ONLY">AM only</option>
                  <option value="PM_ONLY">PM only</option>
                </Select>
              )}
            </Field>
            <Field id="rt-cap" label="Seat capacity">{(a) => <Input {...a} type="number" min={1} value={capacity} onChange={(e) => setCapacity(e.target.value)} />}</Field>
            <Field id="rt-from" label="Effective from">{(a) => <Input {...a} type="date" value={routeFrom} onChange={(e) => setRouteFrom(e.target.value)} />}</Field>
          </div>
          <Button
            size="sm"
            disabled={!code.trim() || !name.trim() || createRoute.isPending}
            onClick={() => createRoute.mutate({
              providerId: providerId || null, code, name, directionMode: dirMode,
              seatCapacity: Math.max(1, Number(capacity) || 1), effectiveFrom: routeFrom,
            }, { onSuccess: () => { setCode(''); setName(''); toast('Route created with revision 1', 'ok') }, onError })}
          ><Plus className="mr-1.5 h-3.5 w-3.5" aria-hidden /> Add route</Button>
        </Card>
      )}

      <Card className="space-y-3 p-4">
        <h3 className="text-sm font-semibold text-ink">Routes</h3>
        {routesQ.isLoading ? <Skeleton className="h-24" /> : !routesQ.data?.length ? (
          <EmptyState title="No routes defined" description="Create a reusable route to build revisions, stops, and schedules." />
        ) : (
          <div className="divide-y divide-line">
            {routesQ.data.map((r) => (
              <div key={r.id} className="flex flex-wrap items-center justify-between gap-2 py-2.5 text-sm">
                <div>
                  <p className="font-medium text-ink">{r.name} <span className="text-xs text-ink-3">({r.code}) · {r.directionMode} · {r.seatCapacity} seats</span></p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <Badge tone={tone(r.status)}>{r.status}</Badge>
                  <Button variant="secondary" size="sm" onClick={() => { setSelectedRouteId(r.id); setSelectedRevisionId(r.currentRevisionId) }}>Revisions & stops</Button>
                  {canManage && r.status === 'DRAFT' && (
                    <Button variant="secondary" size="sm" onClick={() => updateRouteStatus.mutate({ id: r.id, status: 'ACTIVE' }, { onError })}>Activate</Button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </Card>

      {selectedRouteId && (
        <div className="grid gap-4 lg:grid-cols-2">
          <Card className="space-y-3 p-4">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-semibold text-ink">Revisions</h3>
              {canManage && (
                <Button variant="secondary" size="sm" onClick={() => createRevision.mutate({
                  id: selectedRouteId,
                  body: { label: 'New revision', seatCapacity: Math.max(1, Number(capacity) || 30), effectiveFrom: routeFrom, copyStopsFromCurrent: true },
                }, { onSuccess: () => toast('Draft revision created', 'ok'), onError })}>New revision</Button>
              )}
            </div>
            {revisionsQ.isLoading ? <Skeleton className="h-20" /> : (
              <div className="divide-y divide-line">
                {revisionsQ.data?.map((rev) => (
                  <div key={rev.id} className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm">
                    <button type="button" onClick={() => setSelectedRevisionId(rev.id)} className="text-left">
                      <p className="font-medium text-ink">Rev {rev.revisionNumber} {rev.lockedByTrip && <Lock className="ml-1 inline h-3 w-3 text-ink-3" />}</p>
                      <p className="text-xs text-ink-3">{rev.seatCapacity} seats · from {rev.effectiveFrom}</p>
                    </button>
                    <div className="flex items-center gap-2">
                      <Badge tone={tone(rev.status)}>{rev.status}</Badge>
                      {canManage && rev.status === 'DRAFT' && (
                        <Button size="sm" variant="secondary" onClick={() => publishRevision.mutate({ routeId: selectedRouteId, revId: rev.id }, { onSuccess: () => toast('Revision published', 'ok'), onError })}>Publish</Button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Card>

          <Card className="space-y-3 p-4">
            <h3 className="text-sm font-semibold text-ink">Stops on selected revision</h3>
            {canManage && selectedRevisionId && !selectedRev?.lockedByTrip && (
              <div className="grid gap-2 sm:grid-cols-3">
                <Field id="st-seq" label="Seq">{(a) => <Input {...a} type="number" min={1} value={stopSeq} onChange={(e) => setStopSeq(e.target.value)} />}</Field>
                <Field id="st-code" label="Code">{(a) => <Input {...a} value={stopCode} onChange={(e) => setStopCode(e.target.value)} placeholder="STP-01" />}</Field>
                <Field id="st-name" label="Stop name">{(a) => <Input {...a} value={stopName} onChange={(e) => setStopName(e.target.value)} placeholder="Central Park" />}</Field>
                <div className="col-span-full flex flex-wrap items-center gap-3 text-xs text-ink-2">
                  <label className="flex items-center gap-1.5"><input type="checkbox" checked={pickupElig} onChange={(e) => setPickupElig(e.target.checked)} /> Pickup eligible</label>
                  <label className="flex items-center gap-1.5"><input type="checkbox" checked={dropoffElig} onChange={(e) => setDropoffElig(e.target.checked)} /> Drop-off eligible</label>
                  <Button size="sm" disabled={!stopCode.trim() || !stopName.trim() || addStop.isPending} onClick={() => addStop.mutate({
                    revId: selectedRevisionId,
                    body: { stopSequence: Number(stopSeq) || 1, stopCode, stopName, pickupEligible: pickupElig, dropoffEligible: dropoffElig },
                  }, { onSuccess: () => { setStopSeq(String((Number(stopSeq) || 1) + 1)); setStopCode(''); setStopName(''); toast('Stop added', 'ok') }, onError })}>Add stop</Button>
                </div>
              </div>
            )}
            {selectedRev?.lockedByTrip && <p className="text-xs text-warn">This revision is locked by trips; create a new revision to change stops.</p>}
            {stopsQ.isLoading ? <Skeleton className="h-16" /> : !stopsQ.data?.length ? (
              <p className="text-xs text-ink-3">No stops added yet.</p>
            ) : (
              <div className="divide-y divide-line">
                {stopsQ.data.map((s) => (
                  <div key={s.id} className="flex items-center justify-between py-2 text-sm">
                    <div>
                      <p className="font-medium text-ink">#{s.stopSequence} {s.stopName} <span className="text-xs text-ink-3">({s.stopCode})</span></p>
                      <p className="text-xs text-ink-3">{s.pickupEligible ? 'Pickup' : ''}{s.pickupEligible && s.dropoffEligible ? ' · ' : ''}{s.dropoffEligible ? 'Drop-off' : ''}</p>
                    </div>
                    <Badge tone={s.active ? 'ok' : 'neutral'}>{s.active ? 'ACTIVE' : 'INACTIVE'}</Badge>
                  </div>
                ))}
              </div>
            )}
          </Card>
        </div>
      )}

      {selectedRouteId && selectedRevisionId && canManage && (
        <Card className="space-y-3 p-4">
          <h3 className="text-sm font-semibold text-ink">Add route schedule</h3>
          <div className="grid gap-3 md:grid-cols-4">
            <Field id="sch-cal" label="Service calendar">
              {(a) => (
                <Select {...a} value={schedCalId} onChange={(e) => setSchedCalId(e.target.value)}>
                  <option value="">Select calendar</option>
                  {calendarsQ.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </Select>
              )}
            </Field>
            <Field id="sch-dir" label="Direction">
              {(a) => (
                <Select {...a} value={schedDir} onChange={(e) => setSchedDir(e.target.value as AllocationDirection)}>
                  <option value="AM">AM</option>
                  <option value="PM">PM</option>
                </Select>
              )}
            </Field>
            <Field id="sch-start" label="Start time">{(a) => <Input {...a} type="time" value={schedStart} onChange={(e) => setSchedStart(e.target.value)} />}</Field>
            <Field id="sch-end" label="End time">{(a) => <Input {...a} type="time" value={schedEnd} onChange={(e) => setSchedEnd(e.target.value)} />}</Field>
          </div>
          <Button size="sm" disabled={!schedCalId || createSchedule.isPending} onClick={() => createSchedule.mutate({
            routeId: selectedRouteId, routeRevisionId: selectedRevisionId, serviceCalendarId: schedCalId,
            direction: schedDir, plannedStartTime: schedStart, plannedEndTime: schedEnd, effectiveFrom: routeFrom,
          }, { onSuccess: () => toast('Schedule created', 'ok'), onError })}>Create schedule</Button>
          <p className="text-xs text-ink-3">{schedulesQ.data?.length ?? 0} total schedules in this branch.</p>
        </Card>
      )}
    </div>
  )
}

// ---------------- Student Allocations & Approval Queue ----------------

export function AllocationsTab({
  branchId, canCreate, canApprove, canOverride, onError,
}: {
  branchId: string; canCreate: boolean; canApprove: boolean; canOverride: boolean; onError: (e: unknown) => void
}) {
  const toast = useToasts((s) => s.push)
  const allocationsQ = useTransportAllocations(branchId, undefined, true)
  const routesQ = useTransportRoutes(branchId, true)

  const [studentSearch, setStudentSearch] = useState('')
  const studentsQ = useStudentSearch(studentSearch, canCreate || canOverride)
  const [studentId, setStudentId] = useState('')
  const [pattern, setPattern] = useState<AllocationServicePattern>('AM_ONLY')

  // Primary leg (AM for ROUND_TRIP, or chosen direction for single-leg patterns)
  const [direction, setDirection] = useState<AllocationDirection>('AM')
  const [routeId, setRouteId] = useState('')
  const selectedRoute = routesQ.data?.find((r) => r.id === routeId)
  const stopsQ = useTransportRouteStops(selectedRoute?.currentRevisionId ?? null, !!selectedRoute?.currentRevisionId)
  const [pickupStopId, setPickupStopId] = useState('')
  const [dropoffStopId, setDropoffStopId] = useState('')
  const [days, setDays] = useState<number[]>([])

  // Independent PM leg state (used only when pattern === 'ROUND_TRIP')
  const [pmRouteId, setPmRouteId] = useState('')
  const selectedPmRoute = routesQ.data?.find((r) => r.id === pmRouteId)
  const pmStopsQ = useTransportRouteStops(
    pattern === 'ROUND_TRIP' ? (selectedPmRoute?.currentRevisionId ?? null) : null,
    pattern === 'ROUND_TRIP' && !!selectedPmRoute?.currentRevisionId,
  )
  const [pmPickupStopId, setPmPickupStopId] = useState('')
  const [pmDropoffStopId, setPmDropoffStopId] = useState('')
  const [pmDays, setPmDays] = useState<number[]>([])

  const [from, setFrom] = useState(new Date().toISOString().slice(0, 10))
  const [to, setTo] = useState('')
  const [isTemp, setIsTemp] = useState(false)
  const [overrideReason, setOverrideReason] = useState('')

  const createAlloc = useTransportMutation((body: unknown) => api.post('/transport/allocations', body))
  const decide = useTransportMutation(({ id, action }: { id: string; action: 'approve' | 'reject' | 'cancel' }) =>
    api.post(`/transport/allocations/${id}/${action}`, {}))

  const isRoundTrip = pattern === 'ROUND_TRIP'
  const effectivePrimaryDir: AllocationDirection = isRoundTrip
    ? 'AM'
    : pattern === 'AM_ONLY'
      ? 'AM'
      : pattern === 'PM_ONLY'
        ? 'PM'
        : direction

  const amEligibleRoutes = (routesQ.data ?? []).filter((r) => r.directionMode !== 'PM_ONLY')
  const pmEligibleRoutes = (routesQ.data ?? []).filter((r) => r.directionMode !== 'AM_ONLY')
  const primaryEligibleRoutes = effectivePrimaryDir === 'AM' ? amEligibleRoutes : pmEligibleRoutes

  const primaryValid = !!routeId && (!!pickupStopId || !!dropoffStopId) && days.length > 0
  const pmValid = !isRoundTrip || (!!pmRouteId && (!!pmPickupStopId || !!pmDropoffStopId) && pmDays.length > 0)
  const tempValid = !isTemp || (!!to && overrideReason.trim().length > 0)
  const canSubmit = !!studentId && primaryValid && pmValid && tempValid && !createAlloc.isPending

  const handleSubmit = () => {
    const legs = [
      {
        direction: effectivePrimaryDir,
        routeId,
        routeRevisionId: selectedRoute?.currentRevisionId ?? null,
        pickupStopId: pickupStopId || null,
        dropoffStopId: dropoffStopId || null,
        serviceDays: days,
      },
      ...(isRoundTrip
        ? [{
            direction: 'PM' as AllocationDirection,
            routeId: pmRouteId,
            routeRevisionId: selectedPmRoute?.currentRevisionId ?? null,
            pickupStopId: pmPickupStopId || null,
            dropoffStopId: pmDropoffStopId || null,
            serviceDays: pmDays,
          }]
        : []),
    ]
    createAlloc.mutate(
      {
        studentProfileId: studentId,
        servicePattern: pattern,
        effectiveFrom: from,
        effectiveTo: to || null,
        isTemporary: isTemp,
        overrideReason: isTemp ? overrideReason.trim() : null,
        legs,
      },
      {
        onSuccess: () => {
          toast(isRoundTrip ? 'Round-trip allocation request submitted (2 legs)' : 'Allocation request submitted', 'ok')
          setDays([])
          setPmDays([])
          setOverrideReason('')
        },
        onError,
      },
    )
  }

  return (
    <div className="space-y-4">
      {(canCreate || canOverride) && (
        <Card className="space-y-4 p-4">
          <h3 className="text-sm font-semibold text-ink">Create student allocation request</h3>
          <div className="grid gap-3 md:grid-cols-4">
            <Field id="al-search" label="Search student">
              {(a) => <Input {...a} value={studentSearch} onChange={(e) => setStudentSearch(e.target.value)} placeholder="Type name or admission no." />}
            </Field>
            <Field id="al-student" label="Student">
              {(a) => (
                <Select {...a} value={studentId} onChange={(e) => setStudentId(e.target.value)}>
                  <option value="">Select student</option>
                  {studentsQ.data?.map((s) => (
                    <option key={s.id} value={s.id}>{s.firstName} {s.lastName}{s.admissionNumber ? ` (${s.admissionNumber})` : ''}</option>
                  ))}
                </Select>
              )}
            </Field>
            <Field id="al-pattern" label="Pattern">
              {(a) => (
                <Select {...a} value={pattern} onChange={(e) => {
                  const next = e.target.value as AllocationServicePattern
                  setPattern(next)
                  setRouteId(''); setPickupStopId(''); setDropoffStopId('')
                  setPmRouteId(''); setPmPickupStopId(''); setPmDropoffStopId('')
                  if (next === 'AM_ONLY') setDirection('AM')
                  if (next === 'PM_ONLY') setDirection('PM')
                }}>
                  <option value="ROUND_TRIP">Round trip (independent AM &amp; PM legs)</option>
                  <option value="AM_ONLY">AM only</option>
                  <option value="PM_ONLY">PM only</option>
                  <option value="ONE_WAY">One way</option>
                </Select>
              )}
            </Field>
            {pattern === 'ONE_WAY' ? (
              <Field id="al-dir" label="Direction">
                {(a) => (
                  <Select {...a} value={direction} onChange={(e) => {
                    setDirection(e.target.value as AllocationDirection)
                    setRouteId(''); setPickupStopId(''); setDropoffStopId('')
                  }}>
                    <option value="AM">AM</option>
                    <option value="PM">PM</option>
                  </Select>
                )}
              </Field>
            ) : (
              <div className="flex items-end pb-2 text-xs text-ink-3">
                {isRoundTrip ? 'Configure AM and PM routes, stops & days independently below.' : `Direction fixed to ${effectivePrimaryDir}.`}
              </div>
            )}
          </div>

          <div className="grid gap-3 md:grid-cols-2">
            <Field id="al-from" label="Effective from">{(a) => <Input {...a} type="date" value={from} onChange={(e) => setFrom(e.target.value)} />}</Field>
            <Field id="al-to" label={isTemp ? 'Effective to (required)' : 'Effective to'}>{(a) => <Input {...a} type="date" value={to} onChange={(e) => setTo(e.target.value)} />}</Field>
          </div>

          <div className="rounded-lg border border-line bg-surface-2 p-3 space-y-3">
            <p className="text-xs font-semibold uppercase tracking-wide text-ink-2">
              {isRoundTrip ? 'AM Leg (Morning)' : `${effectivePrimaryDir} Leg`}
            </p>
            <div className="grid gap-3 md:grid-cols-3">
              <Field id="al-route" label="Route">
                {(a) => (
                  <Select {...a} value={routeId} onChange={(e) => { setRouteId(e.target.value); setPickupStopId(''); setDropoffStopId('') }}>
                    <option value="">Select route</option>
                    {primaryEligibleRoutes.map((r) => <option key={r.id} value={r.id}>{r.name} ({r.code})</option>)}
                  </Select>
                )}
              </Field>
              <Field id="al-pickup" label="Pickup stop">
                {(a) => (
                  <Select {...a} value={pickupStopId} onChange={(e) => setPickupStopId(e.target.value)}>
                    <option value="">None</option>
                    {stopsQ.data?.filter((s) => s.pickupEligible && s.active).map((s) => <option key={s.id} value={s.id}>{s.stopName}</option>)}
                  </Select>
                )}
              </Field>
              <Field id="al-dropoff" label="Drop-off stop">
                {(a) => (
                  <Select {...a} value={dropoffStopId} onChange={(e) => setDropoffStopId(e.target.value)}>
                    <option value="">None</option>
                    {stopsQ.data?.filter((s) => s.dropoffEligible && s.active).map((s) => <option key={s.id} value={s.id}>{s.stopName}</option>)}
                  </Select>
                )}
              </Field>
            </div>
            <div className="space-y-1">
              <p className="text-xs font-medium text-ink-2">Service days ({effectivePrimaryDir})</p>
              <DayPicker value={days} onChange={setDays} />
            </div>
          </div>

          {isRoundTrip && (
            <div className="rounded-lg border border-line bg-surface-2 p-3 space-y-3">
              <p className="text-xs font-semibold uppercase tracking-wide text-ink-2">PM Leg (Afternoon)</p>
              <div className="grid gap-3 md:grid-cols-3">
                <Field id="al-pm-route" label="PM Route">
                  {(a) => (
                    <Select {...a} value={pmRouteId} onChange={(e) => { setPmRouteId(e.target.value); setPmPickupStopId(''); setPmDropoffStopId('') }}>
                      <option value="">Select PM route</option>
                      {pmEligibleRoutes.map((r) => <option key={r.id} value={r.id}>{r.name} ({r.code})</option>)}
                    </Select>
                  )}
                </Field>
                <Field id="al-pm-pickup" label="PM Pickup stop">
                  {(a) => (
                    <Select {...a} value={pmPickupStopId} onChange={(e) => setPmPickupStopId(e.target.value)}>
                      <option value="">None</option>
                      {pmStopsQ.data?.filter((s) => s.pickupEligible && s.active).map((s) => <option key={s.id} value={s.id}>{s.stopName}</option>)}
                    </Select>
                  )}
                </Field>
                <Field id="al-pm-dropoff" label="PM Drop-off stop">
                  {(a) => (
                    <Select {...a} value={pmDropoffStopId} onChange={(e) => setPmDropoffStopId(e.target.value)}>
                      <option value="">None</option>
                      {pmStopsQ.data?.filter((s) => s.dropoffEligible && s.active).map((s) => <option key={s.id} value={s.id}>{s.stopName}</option>)}
                    </Select>
                  )}
                </Field>
              </div>
              <div className="space-y-1">
                <p className="text-xs font-medium text-ink-2">Service days (PM)</p>
                <DayPicker value={pmDays} onChange={setPmDays} />
              </div>
            </div>
          )}

          {canOverride && (
            <div className="flex flex-wrap items-center gap-3 text-xs text-ink-2">
              <label className="flex items-center gap-1.5"><input type="checkbox" checked={isTemp} onChange={(e) => setIsTemp(e.target.checked)} /> Temporary override</label>
              {isTemp && <Input value={overrideReason} onChange={(e) => setOverrideReason(e.target.value)} placeholder="Override reason (required)" className="max-w-xs" />}
            </div>
          )}
          <Button size="sm" disabled={!canSubmit} onClick={handleSubmit}>
            {isRoundTrip ? 'Submit round-trip request' : 'Submit request'}
          </Button>
        </Card>
      )}

      <Card className="space-y-3 p-4">
        <h3 className="text-sm font-semibold text-ink">Allocations & approval queue</h3>
        {allocationsQ.isLoading ? <Skeleton className="h-24" /> : !allocationsQ.data?.length ? (
          <EmptyState title="No student allocations" description="Submitted allocation requests appear here for capacity-checked approval." />
        ) : (
          <div className="divide-y divide-line">
            {allocationsQ.data.map((al) => (
              <div key={al.id} className="flex flex-wrap items-center justify-between gap-2 py-2.5 text-sm">
                <div>
                  <p className="font-medium text-ink">
                    {al.studentName} <span className="text-xs text-ink-3">· {al.routeCode} ({al.direction}) · {al.servicePattern}</span>
                  </p>
                  <p className="text-xs text-ink-3">
                    {al.pickupStopName ? `Pickup: ${al.pickupStopName}` : ''}{al.pickupStopName && al.dropoffStopName ? ' → ' : ''}{al.dropoffStopName ? `Drop: ${al.dropoffStopName}` : ''} · {al.effectiveFrom}{al.effectiveTo ? ` to ${al.effectiveTo}` : ''} {al.temporary ? '· TEMP' : ''} · {al.requestedBySource}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <Badge tone={tone(al.status)}>{al.status}</Badge>
                  {canApprove && al.status === 'PENDING_APPROVAL' && (
                    <>
                      <Button size="sm" variant="secondary" onClick={() => decide.mutate({ id: al.id, action: 'approve' }, { onSuccess: () => toast('Approved', 'ok'), onError })}><Check className="h-3.5 w-3.5" /></Button>
                      <Button size="sm" variant="secondary" onClick={() => decide.mutate({ id: al.id, action: 'reject' }, { onSuccess: () => toast('Rejected', 'ok'), onError })}><X className="h-3.5 w-3.5" /></Button>
                    </>
                  )}
                  {canApprove && (al.status === 'APPROVED' || al.status === 'ACTIVE') && (
                    <Button size="sm" variant="secondary" onClick={() => decide.mutate({ id: al.id, action: 'cancel' }, { onSuccess: () => toast('Cancelled', 'ok'), onError })}>Cancel</Button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </Card>
    </div>
  )
}
