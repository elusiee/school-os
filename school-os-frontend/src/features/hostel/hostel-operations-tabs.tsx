import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, FileText, Lock, Plus, Upload } from 'lucide-react'
import { api } from '@/lib/api/client'
import { normalizeError } from '@/lib/api/errors'
import { useBoardingAllocations, useHostelBuildings, useHostelMutation, useHostelRooms } from '@/lib/api/hostel'
import { useStudentSearch } from '@/lib/api/transport'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { Select } from '@/components/ui/controls'
import { Modal } from '@/components/ui/dialog'
import { ErrorState } from '@/components/ui/states'

// ---------------- H3 Roll Call ----------------

export function RollCallTab({
  branchId, canRecord, canClose, toast,
}: { branchId: string; canRecord: boolean; canClose: boolean; toast: (m: string, t?: 'ok' | 'danger') => void }) {
  const { has } = usePermissions()
  const canCorrect = has('HOSTEL_ROLL_CALL_CORRECT')
  const buildingsQ = useHostelBuildings(branchId)
  const [open, setOpen] = useState(false)
  const [buildingId, setBuildingId] = useState('')
  const [sessionType, setSessionType] = useState('EVENING')
  const [sessionDate, setSessionDate] = useState(new Date().toISOString().slice(0, 10))
  const [selectedSessionId, setSelectedSessionId] = useState<string | null>(null)
  const [correctEntryId, setCorrectEntryId] = useState<string | null>(null)
  const [correctStatus, setCorrectStatus] = useState('PRESENT')
  const [correctReason, setCorrectReason] = useState('')
  const [historyEntryId, setHistoryEntryId] = useState<string | null>(null)

  const sessions = useQuery({
    queryKey: ['hostel', 'roll-calls', branchId],
    queryFn: async () => (await api.get<any[]>('/hostel/roll-calls')).data,
  })
  const entriesQ = useQuery({
    queryKey: ['hostel', 'roll-call-entries', selectedSessionId],
    queryFn: async () => (await api.get<any[]>(`/hostel/roll-calls/${selectedSessionId}/entries`)).data,
    enabled: !!selectedSessionId,
  })
  const historyQ = useQuery({
    queryKey: ['hostel', 'roll-call-history', historyEntryId],
    queryFn: async () => (await api.get<any[]>(`/hostel/roll-calls/entries/${historyEntryId}/history`)).data,
    enabled: !!historyEntryId,
  })

  const openMut = useHostelMutation(() =>
    api.post('/hostel/roll-calls', { buildingId, sessionType, sessionDate }))
  const closeMut = useHostelMutation((id: string) => api.post(`/hostel/roll-calls/${id}/close`))
  const markMut = useHostelMutation(({ sessionId, studentId, status }: { sessionId: string; studentId: string; status: string }) =>
    api.put(`/hostel/roll-calls/${sessionId}/entries/${studentId}`, { status }))
  const correctMut = useHostelMutation(() =>
    api.post(`/hostel/roll-calls/entries/${correctEntryId}/correct`, { status: correctStatus, reason: correctReason.trim() }))

  if (sessions.isLoading) return <Skeleton className="h-32 w-full" />
  if (sessions.isError) return <ErrorState error={sessions.error} onRetry={() => sessions.refetch()} />

  const selectedSession = sessions.data?.find((s) => s.id === selectedSessionId)
  const buildingName = (id: string) => buildingsQ.data?.find((b) => b.id === id)?.name ?? id

  return (
    <Card className="p-5 space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div>
          <h2 className="text-sm font-semibold text-ink">Residential roll call</h2>
          <p className="text-xs text-ink-3">Separate from academic class attendance. Entries preserve append-only correction history.</p>
        </div>
        {canRecord && <Button size="sm" onClick={() => setOpen(true)}><Plus className="mr-1 h-4 w-4" aria-hidden />Open session</Button>}
      </div>

      {(sessions.data ?? []).length === 0 ? (
        <p className="text-sm text-ink-3">No roll-call sessions yet.</p>
      ) : (
        <div className="divide-y divide-line rounded-lg border border-line bg-surface">
          {sessions.data!.map((s) => (
            <div key={s.id} className="flex flex-wrap items-center justify-between gap-3 p-3">
              <div>
                <p className="text-sm font-medium text-ink">{s.sessionType} · {s.sessionDate}</p>
                <p className="text-xs text-ink-3">{buildingName(s.buildingId)}</p>
              </div>
              <div className="flex items-center gap-2">
                <Badge tone={s.status === 'OPEN' ? 'ok' : 'neutral'}>{s.status}</Badge>
                <Button size="sm" variant="secondary" onClick={() => setSelectedSessionId(s.id)}>Entries</Button>
                {canClose && s.status === 'OPEN' && (
                  <Button size="sm" variant="secondary" onClick={async () => {
                    try { await closeMut.mutateAsync(s.id); await sessions.refetch(); toast('Session closed.', 'ok') }
                    catch (e) { toast(normalizeError(e).message, 'danger') }
                  }}>Close</Button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {selectedSessionId && (
        <div className="space-y-2 rounded-lg border border-line bg-surface-2 p-3">
          <div className="flex items-center justify-between">
            <h3 className="text-xs font-semibold uppercase tracking-wide text-ink-2">
              Entries — {selectedSession?.sessionType} ({selectedSession?.sessionDate})
            </h3>
            <Button size="sm" variant="secondary" onClick={() => setSelectedSessionId(null)}>Hide</Button>
          </div>
          {entriesQ.isLoading ? <Skeleton className="h-16" /> : !entriesQ.data?.length ? (
            <p className="text-xs text-ink-3">No expected residents recorded in this session.</p>
          ) : (
            <div className="divide-y divide-line rounded-md border border-line bg-surface">
              {entriesQ.data.map((entry) => (
                <div key={entry.id} className="flex flex-wrap items-center justify-between gap-2 p-2.5 text-sm">
                  <div>
                    <p className="font-mono text-xs text-ink">Student {entry.studentProfileId}</p>
                    <p className="text-xs text-ink-3">Status: {entry.status}{entry.notes ? ` · ${entry.notes}` : ''}</p>
                  </div>
                  <div className="flex flex-wrap items-center gap-1.5">
                    {canRecord && selectedSession?.status === 'OPEN' && ['PRESENT', 'ABSENT', 'EXCUSED', 'PENDING_VERIFICATION'].map((st) => (
                      <Button key={st} size="sm" variant={entry.status === st ? 'primary' : 'secondary'} onClick={async () => {
                        try {
                          await markMut.mutateAsync({ sessionId: selectedSessionId, studentId: entry.studentProfileId, status: st })
                          await entriesQ.refetch()
                        } catch (e) { toast(normalizeError(e).message, 'danger') }
                      }}>{st.replace('_', ' ')}</Button>
                    ))}
                    {canCorrect && (
                      <Button size="sm" variant="secondary" onClick={() => { setCorrectEntryId(entry.id); setCorrectStatus(entry.status); setCorrectReason('') }}>Correct</Button>
                    )}
                    <Button size="sm" variant="secondary" onClick={() => setHistoryEntryId(entry.id)}>History</Button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      <Modal open={open} onOpenChange={setOpen} title="Open roll-call session" size="sm"
        footer={<><Button variant="secondary" onClick={() => setOpen(false)}>Cancel</Button><Button disabled={!buildingId || openMut.isPending} onClick={async () => {
          try { await openMut.mutateAsync(undefined); await sessions.refetch(); setOpen(false); toast('Roll-call session opened.', 'ok') }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Open</Button></>}>
        <div className="space-y-3">
          <Field id="rc-bld" label="Building" required>
            {(a) => (
              <Select {...a} value={buildingId} onChange={(e) => setBuildingId(e.target.value)}>
                <option value="">Select building</option>
                {buildingsQ.data?.map((b) => <option key={b.id} value={b.id}>{b.name} ({b.code})</option>)}
              </Select>
            )}
          </Field>
          <Field id="rc-type" label="Session type">
            {(a) => <Select {...a} value={sessionType} onChange={(e) => setSessionType(e.target.value)}>
              {['MORNING', 'AFTERNOON', 'EVENING', 'NIGHT', 'WEEKEND', 'CUSTOM'].map((t) => <option key={t} value={t}>{t}</option>)}
            </Select>}
          </Field>
          <Field id="rc-date" label="Session date" required>{(a) => <Input {...a} type="date" value={sessionDate} onChange={(e) => setSessionDate(e.target.value)} />}</Field>
        </div>
      </Modal>

      <Modal open={!!correctEntryId} onOpenChange={(v) => { if (!v) setCorrectEntryId(null) }} title="Correct roll-call entry" size="sm"
        footer={<><Button variant="secondary" onClick={() => setCorrectEntryId(null)}>Cancel</Button><Button disabled={!correctReason.trim() || correctMut.isPending} onClick={async () => {
          try { await correctMut.mutateAsync(undefined); await entriesQ.refetch(); setCorrectEntryId(null); toast('Entry corrected and logged.', 'ok') }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Save correction</Button></>}>
        <div className="space-y-3">
          <Field id="rc-cor-st" label="Corrected status">
            {(a) => <Select {...a} value={correctStatus} onChange={(e) => setCorrectStatus(e.target.value)}>
              {['PRESENT', 'ABSENT', 'APPROVED_LEAVE', 'EXCUSED', 'PENDING_VERIFICATION'].map((s) => <option key={s} value={s}>{s}</option>)}
            </Select>}
          </Field>
          <Field id="rc-cor-rsn" label="Reason (required for audit)" required>
            {(a) => <Textarea {...a} value={correctReason} onChange={(e) => setCorrectReason(e.target.value)} />}
          </Field>
        </div>
      </Modal>

      <Modal open={!!historyEntryId} onOpenChange={(v) => { if (!v) setHistoryEntryId(null) }} title="Roll-call entry history" size="sm"
        footer={<Button variant="secondary" onClick={() => setHistoryEntryId(null)}>Close</Button>}>
        {historyQ.isLoading ? <Skeleton className="h-20" /> : !historyQ.data?.length ? (
          <p className="text-xs text-ink-3">No history events recorded.</p>
        ) : (
          <div className="divide-y divide-line text-xs">
            {historyQ.data.map((h) => (
              <div key={h.id} className="py-2">
                <p className="font-medium text-ink">{h.action}: {h.fromStatus ?? '—'} → {h.toStatus}</p>
                {h.reason && <p className="text-ink-3">{h.reason}</p>}
              </div>
            ))}
          </div>
        )}
      </Modal>
    </Card>
  )
}

// ---------------- H3 Leave / Exeat ----------------

export function LeaveTab({
  branchId, canApprove, toast,
}: { branchId: string; canApprove: boolean; toast: (m: string, t?: 'ok' | 'danger') => void }) {
  const { has } = usePermissions()
  const canCreate = has('HOSTEL_LEAVE_CREATE')
  const canReview = has('HOSTEL_LEAVE_REVIEW')
  const leaves = useQuery({
    queryKey: ['hostel', 'leaves', branchId],
    queryFn: async () => (await api.get<any[]>('/hostel/leave-requests')).data,
  })
  const allocsQ = useBoardingAllocations(branchId, undefined, canCreate)
  const [createOpen, setCreateOpen] = useState(false)
  const [allocId, setAllocId] = useState('')
  const [leaveType, setLeaveType] = useState('WEEKEND')
  const [reason, setReason] = useState('')
  const [dep, setDep] = useState('')
  const [ret, setRet] = useState('')
  const [guardianAuthId, setGuardianAuthId] = useState<string | null>(null)
  const [guardianName, setGuardianName] = useState('')

  const createLeave = useHostelMutation(() => {
    const alloc = allocsQ.data?.find((a) => a.id === allocId)
    return api.post('/hostel/leave-requests', {
      studentProfileId: alloc?.studentProfileId,
      allocationId: allocId,
      leaveType,
      reason: reason.trim(),
      expectedDepartureAt: new Date(dep).toISOString(),
      expectedReturnAt: new Date(ret).toISOString(),
      submitImmediately: true,
    })
  })
  const guardAuth = useHostelMutation(() =>
    api.post(`/hostel/leave-requests/${guardianAuthId}/guardian-authorisation`, { authorisedByName: guardianName.trim() }))
  const review = useHostelMutation((id: string) => api.post(`/hostel/leave-requests/${id}/review`, {}))
  const approve = useHostelMutation((id: string) => api.post(`/hostel/leave-requests/${id}/approve`, {}))
  const reject = useHostelMutation((id: string) => api.post(`/hostel/leave-requests/${id}/reject`, { note: 'Rejected by staff' }))

  if (leaves.isLoading) return <Skeleton className="h-32 w-full" />
  if (leaves.isError) return <ErrorState error={leaves.error} onRetry={() => leaves.refetch()} />

  const eligibleAllocs = (allocsQ.data ?? []).filter((a) => a.status === 'ACTIVE' || a.status === 'SCHEDULED')

  return (
    <Card className="p-5 space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-start gap-2 rounded-lg border border-warn bg-warn-soft p-2.5 text-xs text-warn flex-1">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden />
          <span>Leave approval never records physical departure. Gate departure/return linkage is deferred pending decision D8.</span>
        </div>
        {canCreate && <Button size="sm" onClick={() => setCreateOpen(true)}><Plus className="mr-1 h-4 w-4" aria-hidden />New leave</Button>}
      </div>

      {(leaves.data ?? []).length === 0 ? (
        <p className="text-sm text-ink-3">No leave or exeat requests yet.</p>
      ) : (
        <div className="divide-y divide-line rounded-lg border border-line bg-surface">
          {leaves.data!.map((l) => (
            <div key={l.id} className="flex flex-wrap items-center justify-between gap-3 p-3">
              <div>
                <p className="text-sm font-medium text-ink">{l.leaveType} <Badge tone="neutral">{l.status}</Badge></p>
                <p className="text-xs text-ink-3">{l.reason}</p>
              </div>
              <div className="flex flex-wrap gap-1.5">
                {canReview && (l.status === 'PENDING_GUARDIAN_AUTH' || l.status === 'DRAFT') && (
                  <Button size="sm" variant="secondary" onClick={() => { setGuardianAuthId(l.id); setGuardianName('') }}>Guardian auth</Button>
                )}
                {canReview && l.status === 'PENDING_REVIEW' && (
                  <Button size="sm" variant="secondary" onClick={async () => {
                    try { await review.mutateAsync(l.id); await leaves.refetch(); toast('Reviewed.', 'ok') }
                    catch (e) { toast(normalizeError(e).message, 'danger') }
                  }}>Send for approval</Button>
                )}
                {canApprove && l.status === 'PENDING_APPROVAL' && (
                  <Button size="sm" onClick={async () => {
                    try { await approve.mutateAsync(l.id); await leaves.refetch(); toast('Leave approved (departure not recorded).', 'ok') }
                    catch (e) { toast(normalizeError(e).message, 'danger') }
                  }}>Approve</Button>
                )}
                {canApprove && !['APPROVED', 'REJECTED', 'CANCELLED'].includes(l.status) && (
                  <Button size="sm" variant="secondary" onClick={async () => {
                    try { await reject.mutateAsync(l.id); await leaves.refetch(); toast('Leave rejected.', 'ok') }
                    catch (e) { toast(normalizeError(e).message, 'danger') }
                  }}>Reject</Button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      <Modal open={createOpen} onOpenChange={setCreateOpen} title="Create leave / exeat request" size="sm"
        footer={<><Button variant="secondary" onClick={() => setCreateOpen(false)}>Cancel</Button><Button disabled={!allocId || !reason.trim() || !dep || !ret} onClick={async () => {
          try { await createLeave.mutateAsync(undefined); await leaves.refetch(); setCreateOpen(false); setReason(''); toast('Leave request created.', 'ok') }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Create</Button></>}>
        <div className="space-y-3">
          <Field id="lv-alloc" label="Active boarding allocation" required>
            {(a) => <Select {...a} value={allocId} onChange={(e) => setAllocId(e.target.value)}>
              <option value="">Select allocation</option>
              {eligibleAllocs.map((al) => <option key={al.id} value={al.id}>{al.studentProfileId} ({al.status})</option>)}
            </Select>}
          </Field>
          <Field id="lv-type" label="Leave type">
            {(a) => <Select {...a} value={leaveType} onChange={(e) => setLeaveType(e.target.value)}>
              {['DAY_EXEAT', 'WEEKEND', 'MEDICAL', 'FAMILY', 'EMERGENCY', 'OTHER'].map((t) => <option key={t} value={t}>{t}</option>)}
            </Select>}
          </Field>
          <Field id="lv-dep" label="Expected departure" required>{(a) => <Input {...a} type="datetime-local" value={dep} onChange={(e) => setDep(e.target.value)} />}</Field>
          <Field id="lv-ret" label="Expected return" required>{(a) => <Input {...a} type="datetime-local" value={ret} onChange={(e) => setRet(e.target.value)} />}</Field>
          <Field id="lv-rsn" label="Reason" required>{(a) => <Textarea {...a} value={reason} onChange={(e) => setReason(e.target.value)} />}</Field>
        </div>
      </Modal>

      <Modal open={!!guardianAuthId} onOpenChange={(v) => { if (!v) setGuardianAuthId(null) }} title="Record guardian authorisation" size="sm"
        footer={<><Button variant="secondary" onClick={() => setGuardianAuthId(null)}>Cancel</Button><Button disabled={!guardianName.trim()} onClick={async () => {
          try { await guardAuth.mutateAsync(undefined); await leaves.refetch(); setGuardianAuthId(null); toast('Guardian authorisation recorded.', 'ok') }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Record</Button></>}>
        <Field id="ga-name" label="Authorised by (guardian name)" required>{(a) => <Input {...a} value={guardianName} onChange={(e) => setGuardianName(e.target.value)} />}</Field>
      </Modal>
    </Card>
  )
}

// ---------------- H4 Meals & Restricted Dietary ----------------

export function MealsTab({ branchId, canConfig, toast }: { branchId: string; canConfig: boolean; toast: (m: string, t?: 'ok' | 'danger') => void }) {
  const { has } = usePermissions()
  const canRecordAttendance = has('HOSTEL_MEAL_ATTENDANCE_RECORD')
  const canViewDietary = has('HOSTEL_DIETARY_VIEW')
  const canManageDietary = has('HOSTEL_DIETARY_MANAGE')

  const [section, setSection] = useState<'types' | 'schedules' | 'plans' | 'attendance' | 'dietary'>('types')
  const [open, setOpen] = useState(false)
  const [code, setCode] = useState('')
  const [name, setName] = useState('')
  const [mealTypeId, setMealTypeId] = useState('')
  const [startTime, setStartTime] = useState('07:00')
  const [endTime, setEndTime] = useState('08:30')
  const [planMealTypeIds, setPlanMealTypeIds] = useState<string[]>([])
  const [studentSearch, setStudentSearch] = useState('')
  const [selectedStudentId, setSelectedStudentId] = useState('')
  const [entPlanId, setEntPlanId] = useState('')
  const [attScheduleId, setAttScheduleId] = useState('')
  const [attDate, setAttDate] = useState(new Date().toISOString().slice(0, 10))
  const [dietSummary, setDietSummary] = useState('')
  const [dietType, setDietType] = useState('ALLERGY')

  const types = useQuery({ queryKey: ['hostel', 'meal-types', branchId], queryFn: async () => (await api.get<any[]>('/hostel/meals/types')).data })
  const schedules = useQuery({ queryKey: ['hostel', 'meal-schedules', branchId], queryFn: async () => (await api.get<any[]>('/hostel/meals/schedules')).data })
  const plans = useQuery({ queryKey: ['hostel', 'meal-plans', branchId], queryFn: async () => (await api.get<any[]>('/hostel/meals/plans')).data })
  const studentsQ = useStudentSearch(studentSearch, section === 'attendance' || section === 'dietary' || section === 'plans')
  const dietaryQ = useQuery({
    queryKey: ['hostel', 'dietary', selectedStudentId],
    queryFn: async () => (await api.get<any[]>(`/hostel/dietary/${selectedStudentId}`)).data,
    enabled: canViewDietary && section === 'dietary' && !!selectedStudentId,
  })
  const attendanceQ = useQuery({
    queryKey: ['hostel', 'meal-attendance', branchId, attDate],
    queryFn: async () => (await api.get<any[]>('/hostel/meal-attendance', { params: { serviceDate: attDate } })).data,
    enabled: section === 'attendance',
  })

  const createType = useHostelMutation(() => api.post('/hostel/meals/types', { code, name }))
  const createSched = useHostelMutation(() => api.post('/hostel/meals/schedules', { mealTypeId, name, startTime, endTime }))
  const createPlan = useHostelMutation(() => api.post('/hostel/meals/plans', { code, name, mealTypeIds: planMealTypeIds }))
  const grantEnt = useHostelMutation(() => api.post('/hostel/meals/entitlements', {
    studentProfileId: selectedStudentId, mealPlanId: entPlanId, effectiveFrom: attDate,
  }))
  const recordAtt = useHostelMutation(() => api.post('/hostel/meal-attendance', {
    studentProfileId: selectedStudentId, mealScheduleId: attScheduleId, serviceDate: attDate, status: 'CONSUMED',
  }, { headers: { 'X-Idempotency-Key': `meal-${selectedStudentId}-${attScheduleId}-${attDate}` } }))
  const addDiet = useHostelMutation(() => api.post('/hostel/dietary', {
    studentProfileId: selectedStudentId, requirementType: dietType, severity: 'HIGH', summary: dietSummary.trim(),
  }))

  return (
    <Card className="p-5 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap gap-1.5">
          {(['types', 'schedules', 'plans', 'attendance', ...(canViewDietary ? (['dietary'] as const) : [])] as const).map((s) => (
            <Button key={s} size="sm" variant={section === s ? 'primary' : 'secondary'} onClick={() => setSection(s)}>
              {s.charAt(0).toUpperCase() + s.slice(1)}
            </Button>
          ))}
        </div>
        {canConfig && section === 'types' && <Button size="sm" onClick={() => setOpen(true)}><Plus className="mr-1 h-4 w-4" aria-hidden />Add meal type</Button>}
      </div>

      {section === 'types' && (
        <div className="divide-y divide-line rounded-lg border border-line bg-surface">
          {(types.data ?? []).map((t) => (
            <div key={t.id} className="flex items-center justify-between p-3">
              <span className="text-sm font-medium text-ink">{t.name} <span className="font-mono text-xs text-ink-3">({t.code})</span></span>
              <Badge tone={t.active ? 'ok' : 'neutral'}>{t.active ? 'Active' : 'Inactive'}</Badge>
            </div>
          ))}
          {!types.data?.length && <p className="p-3 text-xs text-ink-3">No meal types configured yet.</p>}
        </div>
      )}

      {section === 'schedules' && (
        <div className="space-y-3">
          {canConfig && (
            <div className="grid gap-2 md:grid-cols-4 rounded-lg border border-line bg-surface-2 p-3">
              <Field id="ms-type" label="Meal type">{(a) => <Select {...a} value={mealTypeId} onChange={(e) => setMealTypeId(e.target.value)}><option value="">Select</option>{types.data?.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}</Select>}</Field>
              <Field id="ms-name" label="Name">{(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} placeholder="Weekday Breakfast" />}</Field>
              <Field id="ms-start" label="Start">{(a) => <Input {...a} type="time" value={startTime} onChange={(e) => setStartTime(e.target.value)} />}</Field>
              <Field id="ms-end" label="End">{(a) => <Input {...a} type="time" value={endTime} onChange={(e) => setEndTime(e.target.value)} />}</Field>
              <div><Button size="sm" disabled={!mealTypeId || !name.trim()} onClick={async () => {
                try { await createSched.mutateAsync(undefined); await schedules.refetch(); setName(''); toast('Schedule saved.', 'ok') }
                catch (e) { toast(normalizeError(e).message, 'danger') }
              }}>Add schedule</Button></div>
            </div>
          )}
          <div className="divide-y divide-line rounded-lg border border-line bg-surface">
            {(schedules.data ?? []).map((s) => (
              <div key={s.id} className="flex items-center justify-between p-3 text-sm">
                <span className="font-medium text-ink">{s.name}</span>
                <span className="text-xs text-ink-3">{s.startTime}–{s.endTime}</span>
              </div>
            ))}
          </div>
        </div>
      )}

      {section === 'plans' && (
        <div className="space-y-3">
          {canConfig && (
            <div className="space-y-2 rounded-lg border border-line bg-surface-2 p-3">
              <div className="grid gap-2 md:grid-cols-3">
                <Field id="mp-code" label="Code">{(a) => <Input {...a} value={code} onChange={(e) => setCode(e.target.value)} placeholder="FULL-BOARD" />}</Field>
                <Field id="mp-name" label="Name">{(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} />}</Field>
              </div>
              <div className="flex flex-wrap gap-2 text-xs">
                {types.data?.map((t) => (
                  <label key={t.id} className="flex items-center gap-1">
                    <input type="checkbox" checked={planMealTypeIds.includes(t.id)} onChange={(e) =>
                      setPlanMealTypeIds((p) => e.target.checked ? [...p, t.id] : p.filter((x) => x !== t.id))} /> {t.name}
                  </label>
                ))}
              </div>
              <Button size="sm" disabled={!code.trim() || !name.trim()} onClick={async () => {
                try { await createPlan.mutateAsync(undefined); await plans.refetch(); setCode(''); setName(''); toast('Meal plan created.', 'ok') }
                catch (e) { toast(normalizeError(e).message, 'danger') }
              }}>Create plan</Button>
            </div>
          )}
          <div className="divide-y divide-line rounded-lg border border-line bg-surface">
            {(plans.data ?? []).map((p) => (
              <div key={p.id} className="flex items-center justify-between p-3 text-sm">
                <span className="font-medium text-ink">{p.name} ({p.code})</span>
                <span className="text-xs text-ink-3">{p.mealTypeIds?.length ?? 0} meal types</span>
              </div>
            ))}
          </div>
          {canConfig && (
            <div className="grid gap-2 md:grid-cols-3 rounded-lg border border-line bg-surface-2 p-3">
              <Field id="ent-srch" label="Search student">{(a) => <Input {...a} value={studentSearch} onChange={(e) => setStudentSearch(e.target.value)} />}</Field>
              <Field id="ent-stu" label="Student">{(a) => <Select {...a} value={selectedStudentId} onChange={(e) => setSelectedStudentId(e.target.value)}><option value="">Select</option>{studentsQ.data?.map((s) => <option key={s.id} value={s.id}>{s.firstName} {s.lastName}</option>)}</Select>}</Field>
              <Field id="ent-plan" label="Meal plan">{(a) => <Select {...a} value={entPlanId} onChange={(e) => setEntPlanId(e.target.value)}><option value="">Select</option>{plans.data?.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</Select>}</Field>
              <div><Button size="sm" disabled={!selectedStudentId || !entPlanId} onClick={async () => {
                try { await grantEnt.mutateAsync(undefined); toast('Entitlement granted.', 'ok') }
                catch (e) { toast(normalizeError(e).message, 'danger') }
              }}>Grant entitlement</Button></div>
            </div>
          )}
        </div>
      )}

      {section === 'attendance' && (
        <div className="space-y-3">
          {canRecordAttendance && (
            <div className="grid gap-2 md:grid-cols-4 rounded-lg border border-line bg-surface-2 p-3">
              <Field id="ma-srch" label="Search student">{(a) => <Input {...a} value={studentSearch} onChange={(e) => setStudentSearch(e.target.value)} />}</Field>
              <Field id="ma-stu" label="Student">{(a) => <Select {...a} value={selectedStudentId} onChange={(e) => setSelectedStudentId(e.target.value)}><option value="">Select</option>{studentsQ.data?.map((s) => <option key={s.id} value={s.id}>{s.firstName} {s.lastName}</option>)}</Select>}</Field>
              <Field id="ma-sch" label="Schedule">{(a) => <Select {...a} value={attScheduleId} onChange={(e) => setAttScheduleId(e.target.value)}><option value="">Select</option>{schedules.data?.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}</Select>}</Field>
              <Field id="ma-date" label="Date">{(a) => <Input {...a} type="date" value={attDate} onChange={(e) => setAttDate(e.target.value)} />}</Field>
              <div><Button size="sm" disabled={!selectedStudentId || !attScheduleId} onClick={async () => {
                try { await recordAtt.mutateAsync(undefined); await attendanceQ.refetch(); toast('Consumption recorded.', 'ok') }
                catch (e) { toast(normalizeError(e).message, 'danger') }
              }}>Record consumed</Button></div>
            </div>
          )}
          <p className="text-xs text-ink-3">{attendanceQ.data?.length ?? 0} meal attendance events on {attDate}.</p>
        </div>
      )}

      {section === 'dietary' && canViewDietary && (
        <div className="space-y-3">
          <div className="flex items-start gap-2 rounded-md border border-line bg-surface-2 p-2.5 text-xs text-ink-2">
            <Lock className="mt-0.5 h-3.5 w-3.5 shrink-0 text-danger" aria-hidden />
            <span>Restricted dietary/allergy access is explicit-grant only and logged in an append-only audit log.</span>
          </div>
          <div className="grid gap-2 md:grid-cols-2">
            <Field id="dt-srch" label="Search student">{(a) => <Input {...a} value={studentSearch} onChange={(e) => setStudentSearch(e.target.value)} />}</Field>
            <Field id="dt-stu" label="Student">{(a) => <Select {...a} value={selectedStudentId} onChange={(e) => setSelectedStudentId(e.target.value)}><option value="">Select</option>{studentsQ.data?.map((s) => <option key={s.id} value={s.id}>{s.firstName} {s.lastName}</option>)}</Select>}</Field>
          </div>
          {canManageDietary && selectedStudentId && (
            <div className="grid gap-2 md:grid-cols-3 rounded-lg border border-line bg-surface-2 p-3">
              <Field id="dt-type" label="Type">{(a) => <Select {...a} value={dietType} onChange={(e) => setDietType(e.target.value)}><option value="ALLERGY">Allergy</option><option value="INTOLERANCE">Intolerance</option><option value="RELIGIOUS">Religious</option><option value="MEDICAL">Medical</option></Select>}</Field>
              <Field id="dt-sum" label="Summary">{(a) => <Input {...a} value={dietSummary} onChange={(e) => setDietSummary(e.target.value)} />}</Field>
              <div className="flex items-end"><Button size="sm" disabled={!dietSummary.trim()} onClick={async () => {
                try { await addDiet.mutateAsync(undefined); await dietaryQ.refetch(); setDietSummary(''); toast('Dietary note added.', 'ok') }
                catch (e) { toast(normalizeError(e).message, 'danger') }
              }}>Add</Button></div>
            </div>
          )}
          <div className="divide-y divide-line rounded-lg border border-line bg-surface">
            {(dietaryQ.data ?? []).map((d) => (
              <div key={d.id} className="p-2.5 text-sm"><span className="font-medium text-ink">{d.requirementType}</span> · {d.summary}</div>
            ))}
          </div>
        </div>
      )}

      <Modal open={open} onOpenChange={setOpen} title="Add meal type" size="sm"
        footer={<><Button variant="secondary" onClick={() => setOpen(false)}>Cancel</Button><Button onClick={async () => {
          try { await createType.mutateAsync(undefined); await types.refetch(); setOpen(false); setCode(''); setName(''); toast('Meal type created.', 'ok') }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Save</Button></>}>
        <div className="space-y-3">
          <Field id="mt-code" label="Code" required>{(a) => <Input {...a} value={code} onChange={(e) => setCode(e.target.value)} placeholder="BREAKFAST" />}</Field>
          <Field id="mt-name" label="Name" required>{(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} />}</Field>
        </div>
      </Modal>
    </Card>
  )
}

// ---------------- H5 Restricted Welfare ----------------

export function WelfareTab({ branchId, canCreate, toast }: { branchId: string; canCreate: boolean; toast: (m: string, t?: 'ok' | 'danger') => void }) {
  const { has } = usePermissions()
  const qc = useQueryClient()
  const canUpdate = has('HOSTEL_WELFARE_UPDATE')
  const canViewAtt = has('HOSTEL_WELFARE_ATTACHMENT_VIEW')
  const canManageAtt = has('HOSTEL_WELFARE_ATTACHMENT_MANAGE')

  const [open, setOpen] = useState(false)
  const [caseType, setCaseType] = useState('WELFARE_CONCERN')
  const [summary, setSummary] = useState('')
  const [narrative, setNarrative] = useState('')
  const [selectedCaseId, setSelectedCaseId] = useState<string | null>(null)
  const [statusEdit, setStatusEdit] = useState('IN_REVIEW')
  const [uploadFile, setUploadFile] = useState<File | null>(null)

  const cases = useQuery({
    queryKey: ['hostel', 'welfare', branchId],
    queryFn: async () => (await api.get<any[]>('/hostel/welfare')).data,
  })
  const detailQ = useQuery({
    queryKey: ['hostel', 'welfare-detail', selectedCaseId],
    queryFn: async () => (await api.get<any>(`/hostel/welfare/${selectedCaseId}`)).data,
    enabled: !!selectedCaseId,
  })
  const attachmentsQ = useQuery({
    queryKey: ['hostel', 'welfare-att', selectedCaseId],
    queryFn: async () => (await api.get<any[]>(`/hostel/welfare/${selectedCaseId}/attachments`)).data,
    enabled: !!selectedCaseId && canViewAtt,
  })
  const logsQ = useQuery({
    queryKey: ['hostel', 'welfare-logs', selectedCaseId],
    queryFn: async () => (await api.get<any[]>(`/hostel/welfare/${selectedCaseId}/access-logs`)).data,
    enabled: !!selectedCaseId,
  })

  const create = useHostelMutation(() => api.post('/hostel/welfare', { caseType, summary, narrative }))
  const update = useHostelMutation(() => api.patch(`/hostel/welfare/${selectedCaseId}`, { status: statusEdit }))

  if (cases.isLoading) return <Skeleton className="h-32 w-full" />
  if (cases.isError) return <ErrorState error={cases.error} onRetry={() => cases.refetch()} />

  return (
    <Card className="p-5 space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-start gap-2">
          <Lock className="mt-0.5 h-4 w-4 text-danger shrink-0" aria-hidden />
          <div>
            <h2 className="text-sm font-semibold text-ink">Restricted welfare &amp; safeguarding</h2>
            <p className="text-xs text-ink-3">Explicit-grant access only. Every view and attachment download is logged in an append-only audit trail.</p>
          </div>
        </div>
        {canCreate && <Button size="sm" onClick={() => setOpen(true)}><Plus className="mr-1 h-4 w-4" aria-hidden />New case</Button>}
      </div>

      {(cases.data ?? []).length === 0 ? (
        <p className="text-sm text-ink-3">No welfare cases recorded.</p>
      ) : (
        <div className="divide-y divide-line rounded-lg border border-line bg-surface">
          {cases.data!.map((c) => (
            <div key={c.id} className="flex items-center justify-between gap-3 p-3">
              <div>
                <p className="text-sm font-medium text-ink">{c.caseReference} · {c.summary}</p>
                <p className="text-xs text-ink-3">{c.caseType} · {c.severity}</p>
              </div>
              <div className="flex items-center gap-2">
                <Badge tone={c.status === 'CLOSED' ? 'neutral' : 'warn'}>{c.status}</Badge>
                <Button size="sm" variant="secondary" onClick={() => setSelectedCaseId(c.id)}>Details</Button>
              </div>
            </div>
          ))}
        </div>
      )}

      {selectedCaseId && (
        <div className="space-y-3 rounded-lg border border-line bg-surface-2 p-4">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-ink">{detailQ.data?.caseReference ?? 'Case detail'}</h3>
            <Button size="sm" variant="secondary" onClick={() => setSelectedCaseId(null)}>Close</Button>
          </div>
          {detailQ.data && (
            <>
              <p className="whitespace-pre-wrap text-sm text-ink-2">{detailQ.data.narrative}</p>
              {canUpdate && (
                <div className="flex flex-wrap items-center gap-2">
                  <Select value={statusEdit} onChange={(e) => setStatusEdit(e.target.value)} className="max-w-[180px]">
                    {['OPEN', 'IN_REVIEW', 'ESCALATED', 'RESOLVED', 'CLOSED'].map((s) => <option key={s} value={s}>{s}</option>)}
                  </Select>
                  <Button size="sm" variant="secondary" onClick={async () => {
                    try { await update.mutateAsync(undefined); await detailQ.refetch(); await cases.refetch(); toast('Case updated.', 'ok') }
                    catch (e) { toast(normalizeError(e).message, 'danger') }
                  }}>Update status</Button>
                </div>
              )}
            </>
          )}
          {canManageAtt && (
            <div className="flex flex-wrap items-center gap-2 pt-2 border-t border-line">
              <input type="file" onChange={(e) => setUploadFile(e.target.files?.[0] ?? null)} className="text-xs" />
              <Button size="sm" variant="secondary" disabled={!uploadFile} onClick={async () => {
                if (!uploadFile) return
                try {
                  const fd = new FormData(); fd.append('file', uploadFile)
                  await api.post(`/hostel/welfare/${selectedCaseId}/attachments`, fd)
                  setUploadFile(null)
                  qc.invalidateQueries({ queryKey: ['hostel', 'welfare-att', selectedCaseId] })
                  toast('Restricted attachment uploaded.', 'ok')
                } catch (e) { toast(normalizeError(e).message, 'danger') }
              }}><Upload className="mr-1 h-3.5 w-3.5" aria-hidden />Upload</Button>
            </div>
          )}
          {canViewAtt && (
            <div className="text-xs text-ink-2">
              <p className="font-medium mb-1">Restricted attachments ({attachmentsQ.data?.length ?? 0})</p>
              {attachmentsQ.data?.map((att) => (
                <div key={att.id} className="flex items-center gap-2 py-0.5"><FileText className="h-3.5 w-3.5" />{att.originalFilename}</div>
              ))}
            </div>
          )}
          <div className="border-t border-line pt-2 text-xs text-ink-3">
            Access log entries: {logsQ.data?.length ?? 0}
          </div>
        </div>
      )}

      <Modal open={open} onOpenChange={setOpen} title="New restricted welfare case" size="sm"
        footer={<><Button variant="secondary" onClick={() => setOpen(false)}>Cancel</Button><Button onClick={async () => {
          try { await create.mutateAsync(undefined); await cases.refetch(); setOpen(false); setSummary(''); setNarrative(''); toast('Case recorded.', 'ok') }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Save</Button></>}>
        <div className="space-y-3">
          <Field id="wf-type" label="Case type" required>{(a) => <Input {...a} value={caseType} onChange={(e) => setCaseType(e.target.value)} />}</Field>
          <Field id="wf-sum" label="Summary" required>{(a) => <Input {...a} value={summary} onChange={(e) => setSummary(e.target.value)} />}</Field>
          <Field id="wf-nar" label="Restricted narrative" required>{(a) => <Textarea {...a} value={narrative} onChange={(e) => setNarrative(e.target.value)} />}</Field>
        </div>
      </Modal>
    </Card>
  )
}

// ---------------- H5 Inspections & Maintenance ----------------

export function MaintenanceTab({ branchId, canManage, toast }: { branchId: string; canManage: boolean; toast: (m: string, t?: 'ok' | 'danger') => void }) {
  const { has } = usePermissions()
  const canInspect = has('HOSTEL_INSPECTION_MANAGE')
  const buildingsQ = useHostelBuildings(branchId)
  const [open, setOpen] = useState(false)
  const [buildingId, setBuildingId] = useState('')
  const [roomId, setRoomId] = useState('')
  const [blocksCapacity, setBlocksCapacity] = useState(false)
  const [title, setTitle] = useState('')
  const [description, setDescription] = useState('')
  const roomsQ = useHostelRooms(branchId, buildingId || null)

  const requests = useQuery({
    queryKey: ['hostel', 'maintenance', branchId],
    queryFn: async () => (await api.get<any[]>('/hostel/maintenance')).data,
  })
  const inspections = useQuery({
    queryKey: ['hostel', 'inspections', branchId],
    queryFn: async () => (await api.get<any[]>('/hostel/inspections')).data,
  })

  const create = useHostelMutation(() =>
    api.post('/hostel/maintenance', { buildingId, roomId: roomId || null, title, description, blocksCapacity }))
  const updateMaint = useHostelMutation(({ id, status, clearForUse }: { id: string; status: string; clearForUse?: boolean }) =>
    api.patch(`/hostel/maintenance/${id}`, { status, clearForUse }))
  const recordInsp = useHostelMutation((bldId: string) =>
    api.post('/hostel/inspections', { buildingId: bldId, inspectionType: 'ROUTINE', outcome: 'PASS' }))

  if (requests.isLoading) return <Skeleton className="h-32 w-full" />
  if (requests.isError) return <ErrorState error={requests.error} onRetry={() => requests.refetch()} />

  return (
    <Card className="p-5 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="text-sm font-semibold text-ink">Inspections &amp; maintenance</h2>
          <p className="text-xs text-ink-3">Track work orders and hold unsafe beds/rooms out of capacity until cleared.</p>
        </div>
        <div className="flex gap-2">
          {canInspect && buildingsQ.data?.[0] && (
            <Button size="sm" variant="secondary" onClick={async () => {
              try { await recordInsp.mutateAsync(buildingsQ.data![0].id); await inspections.refetch(); toast('Inspection recorded.', 'ok') }
              catch (e) { toast(normalizeError(e).message, 'danger') }
            }}>Quick pass inspection</Button>
          )}
          {canManage && <Button size="sm" onClick={() => setOpen(true)}><Plus className="mr-1 h-4 w-4" aria-hidden />New request</Button>}
        </div>
      </div>

      {(requests.data ?? []).length === 0 ? (
        <p className="text-sm text-ink-3">No maintenance requests yet.</p>
      ) : (
        <div className="divide-y divide-line rounded-lg border border-line bg-surface">
          {requests.data!.map((m) => (
            <div key={m.id} className="flex flex-wrap items-center justify-between gap-3 p-3 text-sm">
              <div>
                <p className="font-medium text-ink">{m.title} {m.blocksCapacity && !m.clearedForUse && <Badge tone="danger">Capacity blocked</Badge>}</p>
                <p className="text-xs text-ink-3">{m.description}</p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <Badge tone={m.status === 'COMPLETED' ? 'ok' : 'warn'}>{m.status}</Badge>
                {canManage && m.status !== 'COMPLETED' && (
                  <Button size="sm" variant="secondary" onClick={async () => {
                    try { await updateMaint.mutateAsync({ id: m.id, status: 'COMPLETED', clearForUse: m.blocksCapacity }); await requests.refetch(); toast('Completed & cleared.', 'ok') }
                    catch (e) { toast(normalizeError(e).message, 'danger') }
                  }}>Complete{m.blocksCapacity ? ' & clear' : ''}</Button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      <p className="text-xs text-ink-3">{inspections.data?.length ?? 0} facility inspections recorded in this branch.</p>

      <Modal open={open} onOpenChange={setOpen} title="New maintenance request" size="sm"
        footer={<><Button variant="secondary" onClick={() => setOpen(false)}>Cancel</Button><Button disabled={!buildingId || !title.trim() || !description.trim()} onClick={async () => {
          try { await create.mutateAsync(undefined); await requests.refetch(); setOpen(false); setTitle(''); setDescription(''); setBlocksCapacity(false); toast('Request submitted.', 'ok') }
          catch (e) { toast(normalizeError(e).message, 'danger') }
        }}>Submit</Button></>}>
        <div className="space-y-3">
          <Field id="mn-bld" label="Building" required>
            {(a) => <Select {...a} value={buildingId} onChange={(e) => { setBuildingId(e.target.value); setRoomId('') }}>
              <option value="">Select building</option>
              {buildingsQ.data?.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
            </Select>}
          </Field>
          <Field id="mn-room" label="Room (optional)">
            {(a) => <Select {...a} value={roomId} onChange={(e) => setRoomId(e.target.value)}>
              <option value="">Whole building</option>
              {roomsQ.data?.map((r) => <option key={r.id} value={r.id}>Room {r.roomNumber}</option>)}
            </Select>}
          </Field>
          <Field id="mn-ttl" label="Title" required>{(a) => <Input {...a} value={title} onChange={(e) => setTitle(e.target.value)} />}</Field>
          <Field id="mn-desc" label="Description" required>{(a) => <Textarea {...a} value={description} onChange={(e) => setDescription(e.target.value)} />}</Field>
          <label className="flex items-center gap-2 text-xs text-ink-2">
            <input type="checkbox" checked={blocksCapacity} onChange={(e) => setBlocksCapacity(e.target.checked)} /> Hold room/bed out of usable capacity until cleared
          </label>
        </div>
      </Modal>
    </Card>
  )
}
