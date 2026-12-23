import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Copy, Plus, RefreshCw, ShieldCheck } from 'lucide-react'
import { useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import {
  assignAssessmentCandidate, createAssessmentComputer, getAssessmentComputerStatus,
  issueAssessmentCandidateCredential, listAssessmentCheckIns, listAssessmentComputers,
  recoverAssessmentAssignment, updateAssessmentComputerStatus,
  rotateAssessmentDeviceEnrollmentCode,
  checkInAssessmentCandidate, manualCheckInAssessmentCandidate,
  type AssessmentCandidateCredential, type AssessmentComputer, type AssessmentComputerCreated,
  type AssessmentComputerStatus, type AssessmentDeviceEnrollmentCode,
} from '@/lib/api/assessment-devices'
import {
  useListAssessmentCandidates, useListAssessments,
} from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { listAssessmentSessions } from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { useListVenues } from '@/lib/api/generated/endpoints/venue-controller/venue-controller'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const label = (value?: string | null) => (value ?? '').replaceAll('_', ' ').toLowerCase()

export function AssessmentDevicesPage() {
  const { has } = usePermissions()
  const run = useRun()
  const queryClient = useQueryClient()
  const canManageDevices = has('ASSESSMENT_MANAGE_VENUES')
  const canManageInvigilators = has('ASSESSMENT_MANAGE_INVIGILATORS')
  const [venueId, setVenueId] = useState('')
  const [assessmentId, setAssessmentId] = useState('')
  const [sessionId, setSessionId] = useState('')
  const [computerCode, setComputerCode] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [seatLabel, setSeatLabel] = useState('')
  const [statusEditor, setStatusEditor] = useState<{ computerId: string; status: 'ACTIVE' | 'MAINTENANCE' | 'RETIRED'; reason: string } | null>(null)
  const [candidateId, setCandidateId] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [deviceSearch, setDeviceSearch] = useState('')
  const [studentCardToken, setStudentCardToken] = useState('')
  const [recoveryReason, setRecoveryReason] = useState('')
  const [replacementComputerId, setReplacementComputerId] = useState('')
  const [cardCheckInToken, setCardCheckInToken] = useState('')
  const [visualConfirmed, setVisualConfirmed] = useState(false)
  const [manualCandidateId, setManualCandidateId] = useState('')
  const [manualReason, setManualReason] = useState('')
  const [issuedCredential, setIssuedCredential] = useState<AssessmentCandidateCredential | null>(null)
  const [enrollmentCredential, setEnrollmentCredential] = useState<AssessmentComputerCreated | AssessmentDeviceEnrollmentCode | null>(null)

  const venues = useListVenues({ includeInactive: false }, { query: { enabled: canManageDevices } })
  const assessments = useListAssessments({}, { query: { enabled: canManageInvigilators } })
  const sessions = useQuery({
    queryKey: ['assessment-device-sessions', assessmentId],
    queryFn: () => listAssessmentSessions(assessmentId),
    enabled: canManageInvigilators && !!assessmentId,
  })
  const candidates = useListAssessmentCandidates(assessmentId, sessionId, {
    query: { enabled: canManageInvigilators && !!assessmentId && !!sessionId },
  })
  const checkIns = useQuery({
    queryKey: ['assessment-device-checkins', assessmentId, sessionId],
    queryFn: () => listAssessmentCheckIns(assessmentId, sessionId),
    enabled: canManageInvigilators && !!assessmentId && !!sessionId,
    refetchInterval: 15_000,
  })
  const deviceStatus = useQuery({
    queryKey: ['assessment-device-session-status', assessmentId, sessionId],
    queryFn: () => getAssessmentComputerStatus(assessmentId, sessionId),
    enabled: canManageInvigilators && !!assessmentId && !!sessionId,
    refetchInterval: 15_000,
  })
  const computers = useQuery({
    queryKey: ['assessment-computers', venueId],
    queryFn: () => listAssessmentComputers(venueId),
    enabled: canManageDevices && !!venueId,
  })
  const examVenues = (venues.data ?? []).filter((venue) => venue.id && venue.isExamVenue && venue.isActive !== false)
  const activeAssessments = (assessments.data ?? []).filter((assessment) => assessment.id)
  const checkedInCandidateIds = new Set((checkIns.data ?? []).map((checkIn) => checkIn.candidateId))
  const checkedInCandidates = (candidates.data ?? []).filter(
    (candidate) => candidate.included !== false && candidate.id && checkedInCandidateIds.has(candidate.id),
  )

  const refresh = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['assessment-device-session-status'] }),
      queryClient.invalidateQueries({ queryKey: ['assessment-computers'] }),
    ])
  }

  const registerComputer = async () => {
    if (!venueId || !computerCode.trim() || !displayName.trim()) return
    const success = await run(async () => {
      const created = await createAssessmentComputer({
        venueId,
        code: computerCode.trim(),
        displayName: displayName.trim(),
        seatLabel: seatLabel.trim() || undefined,
      })
      setEnrollmentCredential(created)
      setComputerCode('')
      setDisplayName('')
      setSeatLabel('')
      await refresh()
    }, 'Examination computer registered.')
    if (success) await queryClient.invalidateQueries({ queryKey: ['assessment-computers', venueId] })
  }

  const issueEnrollmentCode = async (computerId: string) => {
    const success = await run(async () => {
      setEnrollmentCredential(await rotateAssessmentDeviceEnrollmentCode(computerId))
      await refresh()
    }, 'New one-time enrollment code created.')
    if (success && venueId) await queryClient.invalidateQueries({ queryKey: ['assessment-computers', venueId] })
  }

  const saveComputerStatus = async () => {
    if (!statusEditor) return
    const success = await run(async () => {
      await updateAssessmentComputerStatus(statusEditor.computerId, {
        status: statusEditor.status,
        reason: statusEditor.reason.trim() || undefined,
      })
      setStatusEditor(null)
      await refresh()
    }, 'Computer status updated.')
    if (success && venueId) await queryClient.invalidateQueries({ queryKey: ['assessment-computers', venueId] })
  }

  const assign = async (computer: AssessmentComputerStatus) => {
    if (!assessmentId || !sessionId || !candidateId) return
    const success = await run(async () => {
      await assignAssessmentCandidate(assessmentId, sessionId, computer.computerId, { candidateId })
      setCandidateId('')
      await refresh()
    }, `Candidate assigned to ${computer.code}.`)
    if (success) await queryClient.invalidateQueries({ queryKey: ['assessment-device-session-status', assessmentId, sessionId] })
  }

  const cardCheckIn = async () => {
    if (!assessmentId || !sessionId || !cardCheckInToken.trim() || !visualConfirmed) return
    const success = await run(async () => {
      await checkInAssessmentCandidate(
        assessmentId, sessionId, cardCheckInToken.trim(), visualConfirmed,
      )
      setCardCheckInToken('')
      setVisualConfirmed(false)
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['assessment-device-checkins', assessmentId, sessionId] }),
        queryClient.invalidateQueries({ queryKey: ['assessment-device-session-status', assessmentId, sessionId] }),
      ])
    }, 'Candidate identity verified and checked in.')
  }

  const manualCheckIn = async () => {
    if (!assessmentId || !sessionId || !manualCandidateId || !manualReason.trim()) return
    const success = await run(async () => {
      await manualCheckInAssessmentCandidate(
        assessmentId, sessionId, manualCandidateId, manualReason.trim(),
      )
      setManualCandidateId('')
      setManualReason('')
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['assessment-device-checkins', assessmentId, sessionId] }),
        queryClient.invalidateQueries({ queryKey: ['assessment-device-session-status', assessmentId, sessionId] }),
      ])
    }, 'Manual identity exception recorded and candidate checked in.')
  }

  const issueCandidateCode = async (leaseId: string) => {
    const success = await run(async () => {
      setIssuedCredential(await issueAssessmentCandidateCredential(assessmentId, sessionId, leaseId))
      await refresh()
    }, 'Candidate access code issued.')
    if (success) await queryClient.invalidateQueries({ queryKey: ['assessment-device-session-status', assessmentId, sessionId] })
  }

  const recover = async (computer: AssessmentComputerStatus) => {
    if (!computer.leaseId || !replacementComputerId || !studentCardToken.trim() || !recoveryReason.trim()) return
    const success = await run(async () => {
      await recoverAssessmentAssignment(assessmentId, sessionId, computer.leaseId!, {
        replacementComputerId,
        studentCardToken: studentCardToken.trim(),
        reason: recoveryReason.trim(),
      })
      await refresh()
    }, computer.leaseStatus === 'RECOVERY_REQUIRED'
      ? 'Candidate assignment recovered to the replacement computer.'
      : 'Kiosk locked; verify the candidate and repeat the recovery to finish.')
    if (success) await queryClient.invalidateQueries({ queryKey: ['assessment-device-session-status', assessmentId, sessionId] })
  }

  const copyCode = (code: string) => {
    void navigator.clipboard.writeText(code).then(
      () => undefined,
      () => run(async () => { throw new Error('Clipboard access is unavailable; copy the code manually.') }),
    )
  }

  const statusRows = deviceStatus.data ?? []
  const visibleStatusRows = statusRows.filter((computer) => {
    const matchesStatus = !statusFilter || computer.liveStatus === statusFilter
    const query = deviceSearch.trim().toLowerCase()
    const matchesSearch = !query || [
      computer.code, computer.displayName, computer.seatLabel, computer.candidateName, computer.admissionNumber,
    ].some((value) => (value ?? '').toLowerCase().includes(query))
    return matchesStatus && matchesSearch
  })

  return (
    <>
      <PageHeader
        title="Examination devices"
        description="Register kiosk computers, assign checked-in candidates, issue one-time access codes and monitor each sitting."
        actions={<Button variant="secondary" onClick={() => void refresh()}><RefreshCw className="h-4 w-4" aria-hidden />Refresh status</Button>}
      />

      {canManageDevices && (
        <Card className="mb-5 p-4">
          <div className="mb-4 flex items-start gap-3">
            <ShieldCheck className="mt-0.5 h-5 w-5 text-brand" aria-hidden />
            <div>
              <h2 className="font-semibold text-ink">Register a kiosk computer</h2>
              <p className="text-sm text-ink-2">The enrollment code is shown once and expires after ten minutes.</p>
            </div>
          </div>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
            <Field id="device-venue" label="Examination venue" required>
              {(a) => <Select {...a} value={venueId} onChange={(event) => setVenueId(event.target.value)}>
                <option value="">Choose a venue</option>
                {examVenues.map((venue) => <option key={venue.id} value={venue.id}>{venue.name}</option>)}
              </Select>}
            </Field>
            <Field id="device-code" label="Computer code" required>
              {(a) => <Input {...a} value={computerCode} onChange={(event) => setComputerCode(event.target.value)} maxLength={32} placeholder="LAB-01" />}
            </Field>
            <Field id="device-name" label="Display name" required>
              {(a) => <Input {...a} value={displayName} onChange={(event) => setDisplayName(event.target.value)} maxLength={100} placeholder="Computer 1" />}
            </Field>
            <Field id="device-seat" label="Seat label">
              {(a) => <Input {...a} value={seatLabel} onChange={(event) => setSeatLabel(event.target.value)} maxLength={50} placeholder="A-01" />}
            </Field>
            <div className="flex items-end"><Button onClick={() => void registerComputer()} disabled={!venueId || !computerCode.trim() || !displayName.trim()}><Plus className="h-4 w-4" aria-hidden />Register computer</Button></div>
          </div>
          {venues.isError && <ErrorState error={venues.error} onRetry={() => venues.refetch()} />}
          {examVenues.length === 0 && !venues.isPending && <p className="mt-3 text-sm text-ink-3">Mark a branch room as an active examination venue before registering a computer.</p>}
        </Card>
      )}

      {enrollmentCredential && (
        <Card className="mb-5 border-brand/40 p-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="font-semibold text-ink">One-time kiosk enrollment code</h2>
              <p className="text-sm text-ink-2">Enter this on the kiosk page before it expires.</p>
              <p className="mt-2 font-mono text-lg font-semibold tracking-wider text-ink">
                {enrollmentCredential.oneTimeEnrollmentCode}
              </p>
              <p className="text-xs text-ink-3">Expires {'enrollmentExpiresAt' in enrollmentCredential ? enrollmentCredential.enrollmentExpiresAt : enrollmentCredential.expiresAt}.</p>
            </div>
            <Button variant="secondary" onClick={() => copyCode(enrollmentCredential.oneTimeEnrollmentCode)}>
              <Copy className="h-4 w-4" aria-hidden />Copy code
            </Button>
          </div>
        </Card>
      )}

      {canManageInvigilators && (
        <Card className="mb-5 p-4">
          <h2 className="mb-3 font-semibold text-ink">Sitting status</h2>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="device-assessment" label="Assessment">
              {(a) => <Select {...a} value={assessmentId} onChange={(event) => { setAssessmentId(event.target.value); setSessionId('') }}>
                <option value="">Choose an assessment</option>
                {activeAssessments.map((assessment) => <option key={assessment.id} value={assessment.id}>{assessment.name}</option>)}
              </Select>}
            </Field>
            <Field id="device-session" label="Sitting">
              {(a) => <Select {...a} value={sessionId} onChange={(event) => setSessionId(event.target.value)} disabled={!assessmentId || sessions.isPending}>
                <option value="">Choose a sitting</option>
                {(sessions.data ?? []).map((session) => <option key={session.id} value={session.id}>
                  {session.assessmentDate} · {session.startTime?.slice(0, 5)} · {session.subjectName ?? 'Session'} · {session.venueName ?? 'No venue'}
                </option>)}
              </Select>}
            </Field>
          </div>
          {sessions.isError && <ErrorState error={sessions.error} onRetry={() => sessions.refetch()} />}
          {deviceStatus.isError && <ErrorState error={deviceStatus.error} onRetry={() => deviceStatus.refetch()} />}
        </Card>
      )}

      {canManageInvigilators && sessionId && (
        <Card className="mb-5 p-4">
          <h2 className="mb-3 font-semibold text-ink">Candidate identity check-in</h2>
          <p className="mb-4 text-sm text-ink-2">
            Card check-in is separate from Gate attendance. The invigilator must visually confirm the person matches the card before confirming check-in.
          </p>
          <div className="grid gap-4 lg:grid-cols-2">
            <div className="space-y-3 rounded-lg border border-line p-3">
              <h3 className="font-medium text-ink">Active student ID card</h3>
              <Field id="candidate-card-checkin-token" label="Student card QR token" required>
                {(a) => <Input {...a} value={cardCheckInToken} onChange={(event) => setCardCheckInToken(event.target.value)} autoComplete="off" />}
              </Field>
              <label className="flex items-center gap-2 text-sm text-ink">
                <input type="checkbox" checked={visualConfirmed} onChange={(event) => setVisualConfirmed(event.target.checked)} />
                I visually confirmed this person matches the student card
              </label>
              <Button disabled={!cardCheckInToken.trim() || !visualConfirmed}
                onClick={() => void cardCheckIn()}>
                Confirm card check-in
              </Button>
            </div>
            <div className="space-y-3 rounded-lg border border-line p-3">
              <h3 className="font-medium text-ink">Manual exception</h3>
              <Field id="manual-checkin-candidate" label="Allocated candidate" required>
                {(a) => <Select {...a} value={manualCandidateId} onChange={(event) => setManualCandidateId(event.target.value)}>
                  <option value="">Choose a candidate</option>
                  {(candidates.data ?? []).filter((candidate) => candidate.included !== false).map((candidate) => (
                    <option key={candidate.id} value={candidate.id}>
                      {candidate.admissionNumber} · {[candidate.firstName, candidate.lastName].filter(Boolean).join(' ')}
                    </option>
                  ))}
                </Select>}
              </Field>
              <Field id="manual-checkin-reason" label="Reason" required>
                {(a) => <Input {...a} value={manualReason} onChange={(event) => setManualReason(event.target.value)} maxLength={500} />}
              </Field>
              <Button variant="secondary" disabled={!manualCandidateId || !manualReason.trim()}
                onClick={() => void manualCheckIn()}>
                Record manual check-in
              </Button>
            </div>
          </div>
        </Card>
      )}

      {canManageDevices && (
        <Card className="mb-5 p-4">
          <h2 className="mb-3 font-semibold text-ink">Registered computers</h2>
          <div className="mb-3 max-w-sm">
            <Field id="registered-device-venue" label="Venue">
              {(a) => <Select {...a} value={venueId} onChange={(event) => setVenueId(event.target.value)}>
                <option value="">Choose a venue</option>
                {examVenues.map((venue) => <option key={venue.id} value={venue.id}>{venue.name}</option>)}
              </Select>}
            </Field>
          </div>
          {computers.isError ? <ErrorState error={computers.error} onRetry={() => computers.refetch()} />
            : computers.isPending && venueId ? <Skeleton className="h-24 w-full" />
              : !venueId ? <EmptyState title="Choose a venue" description="Registered kiosk computers are listed by examination venue." />
                : (computers.data ?? []).length === 0 ? <EmptyState title="No computers registered" description="Register a kiosk computer for this venue." />
                  : <div className="divide-y divide-line">
                    {(computers.data ?? []).map((computer) => (
                      <div key={computer.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                        <div>
                          <p className="font-medium text-ink">{computer.displayName} <span className="text-ink-3">· {computer.code}</span></p>
                          <p className="text-xs text-ink-3">{computer.seatLabel ?? 'No seat label'} · {computer.enrolled ? `Heartbeat ${computer.lastHeartbeatAt ?? 'unknown'}` : 'Not enrolled'}</p>
                        </div>
                        <div className="flex items-center gap-2">
                          <Badge tone={computer.liveStatus === 'AVAILABLE' ? 'ok' : computer.liveStatus === 'DISCONNECTED' ? 'warn' : 'neutral'}>{label(computer.liveStatus)}</Badge>
                          <Button variant="secondary" size="sm" onClick={() => setStatusEditor({
                            computerId: computer.id,
                            status: computer.operationalStatus,
                            reason: '',
                          })}>Change status</Button>
                          <Button variant="secondary" size="sm" disabled={['RESERVED', 'IN_USE', 'SUBMITTED_PENDING_RELEASE', 'RECOVERY_REQUIRED', 'UNAVAILABLE_MAINTENANCE', 'UNAVAILABLE_RETIRED'].includes(computer.liveStatus)} onClick={() => void issueEnrollmentCode(computer.id)}>Re-enroll</Button>
                        </div>
                        {statusEditor?.computerId === computer.id && (
                          <div className="grid w-full gap-3 border-t border-line pt-3 sm:grid-cols-[1fr_2fr_auto]">
                            <Field id={`computer-status-${computer.id}`} label="Operational status">
                              {(a) => <Select {...a} value={statusEditor.status} onChange={(event) => setStatusEditor({ ...statusEditor, status: event.target.value as 'ACTIVE' | 'MAINTENANCE' | 'RETIRED' })}>
                                <option value="ACTIVE">Active</option>
                                <option value="MAINTENANCE">Maintenance</option>
                                <option value="RETIRED">Retired</option>
                              </Select>}
                            </Field>
                            <Field id={`computer-status-reason-${computer.id}`} label="Reason" hint={statusEditor.status === 'ACTIVE' ? 'Optional when restoring an available computer.' : 'Required to take a computer out of service.'}>
                              {(a) => <Input {...a} value={statusEditor.reason} onChange={(event) => setStatusEditor({ ...statusEditor, reason: event.target.value })} maxLength={500} />}
                            </Field>
                            <div className="flex items-end gap-2">
                              <Button size="sm" onClick={() => void saveComputerStatus()} disabled={statusEditor.status !== 'ACTIVE' && !statusEditor.reason.trim()}>Save</Button>
                              <Button size="sm" variant="ghost" onClick={() => setStatusEditor(null)}>Cancel</Button>
                            </div>
                          </div>
                        )}
                      </div>
                    ))}
                  </div>}
        </Card>
      )}

      {canManageInvigilators && sessionId && (
        <Card className="p-4">
          <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
            <div>
              <h2 className="font-semibold text-ink">Kiosk assignments</h2>
              <p className="text-sm text-ink-2">Only checked-in candidates can redeem their one-time access code.</p>
            </div>
            <div className="w-full sm:w-80">
              <Field id="device-candidate" label="Checked-in candidate">
                {(a) => <Select {...a} value={candidateId} onChange={(event) => setCandidateId(event.target.value)}>
                  <option value="">Choose a candidate</option>
                  {checkedInCandidates.map((candidate) => <option key={candidate.id} value={candidate.id}>
                    {candidate.admissionNumber} · {[candidate.firstName, candidate.lastName].filter(Boolean).join(' ')}
                  </option>)}
                </Select>}
              </Field>
            </div>
          </div>
          <div className="mb-4 grid gap-3 sm:grid-cols-[1fr_16rem]">
            <Field id="device-search" label="Find a computer or candidate">
              {(a) => <Input {...a} value={deviceSearch} onChange={(event) => setDeviceSearch(event.target.value)} placeholder="Code, seat, candidate or student ID" />}
            </Field>
            <Field id="device-status-filter" label="Filter by status">
              {(a) => <Select {...a} value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
                <option value="">All statuses ({statusRows.length})</option>
                {[...new Set(statusRows.map((computer) => computer.liveStatus))].sort().map((status) => (
                  <option key={status} value={status}>{label(status)}</option>
                ))}
              </Select>}
            </Field>
          </div>
          {deviceStatus.isPending ? <Skeleton className="h-36 w-full" />
            : statusRows.length === 0 ? <EmptyState title="No computers at this sitting's venue" description="Register examination computers at the venue assigned to this sitting." />
              : visibleStatusRows.length === 0 ? <EmptyState title="No matching computers" description="Try a different status or search term." />
                : <div className="grid gap-3 lg:grid-cols-2">
                {visibleStatusRows.map((computer) => (
                  <Card key={computer.computerId} className="p-4">
                    <div className="flex items-start justify-between gap-3">
                      <div>
                        <h3 className="font-semibold text-ink">{computer.displayName} <span className="font-normal text-ink-3">· {computer.code}</span></h3>
                        <p className="text-sm text-ink-2">{computer.venueName} · {computer.seatLabel ?? 'Seat unlabelled'}</p>
                      </div>
                      <Badge tone={computer.liveStatus === 'AVAILABLE' ? 'ok' : computer.liveStatus === 'DISCONNECTED' ? 'warn' : 'neutral'}>{label(computer.liveStatus)}</Badge>
                    </div>
                    {computer.candidateName && <p className="mt-3 text-sm text-ink">{computer.candidateName} · {computer.admissionNumber}</p>}
                    {computer.attemptStatus && <p className="mt-1 text-sm text-ink-2">Attempt: {label(computer.attemptStatus)}</p>}
                    <p className="mt-1 text-xs text-ink-3">Device status: {label(computer.operationalStatus)}{computer.lastHeartbeatAt ? ` · Last heartbeat ${computer.lastHeartbeatAt}` : ''}</p>
                    <div className="mt-3 flex flex-wrap gap-2">
                      {computer.available && <Button size="sm" disabled={!candidateId} onClick={() => void assign(computer)}>Assign candidate</Button>}
                      {computer.leaseId && computer.sessionId === sessionId
                        && (computer.leaseStatus === 'RESERVED' || computer.leaseStatus === 'CREDENTIAL_ISSUED')
                        && <Button size="sm" variant="secondary" onClick={() => void issueCandidateCode(computer.leaseId!)}>Issue candidate code</Button>}
                      {computer.leaseStatus === 'RECOVERY_REQUIRED'
                        && <Badge tone="danger">In-person recovery required before reassignment</Badge>}
                    </div>
                    {computer.leaseId && ['IN_USE', 'SUBMITTED_PENDING_RELEASE', 'RECOVERY_REQUIRED'].includes(computer.leaseStatus ?? '') && (
                      <div className="mt-4 grid gap-3 border-t border-line pt-3 sm:grid-cols-2">
                        <Field id={`recovery-card-${computer.computerId}`} label="Verified student-card token" hint="Scan the assigned candidate's active card in person.">
                          {(a) => <Input {...a} value={studentCardToken} onChange={(event) => setStudentCardToken(event.target.value)} autoComplete="off" maxLength={43} />}
                        </Field>
                        <Field id={`recovery-replacement-${computer.computerId}`} label="Replacement computer">
                          {(a) => <Select {...a} value={replacementComputerId} onChange={(event) => setReplacementComputerId(event.target.value)}>
                            <option value="">Choose a computer</option>
                            {statusRows.filter((item) => item.available).map((item) => <option key={item.computerId} value={item.computerId}>{item.code} · {item.displayName}</option>)}
                          </Select>}
                        </Field>
                        <div className="sm:col-span-2">
                          <Field id={`recovery-reason-${computer.computerId}`} label="Recovery reason" required>
                            {(a) => <Input {...a} value={recoveryReason} onChange={(event) => setRecoveryReason(event.target.value)} maxLength={500} />}
                          </Field>
                        </div>
                        <div className="sm:col-span-2">
                          <Button size="sm" variant="danger" disabled={!studentCardToken.trim() || !replacementComputerId || !recoveryReason.trim()} onClick={() => void recover(computer)}>
                            {computer.leaseStatus === 'RECOVERY_REQUIRED' ? 'Confirm recovery and reassign' : 'Lock kiosk for recovery'}
                          </Button>
                        </div>
                      </div>
                    )}
                  </Card>
                ))}
              </div>}
          {candidates.isError && <ErrorState error={candidates.error} onRetry={() => candidates.refetch()} />}
          {checkIns.isError && <ErrorState error={checkIns.error} onRetry={() => checkIns.refetch()} />}
        </Card>
      )}

      {issuedCredential && (
        <Card className="mt-5 border-brand/40 p-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="font-semibold text-ink">Candidate access code</h2>
              <p className="text-sm text-ink-2">{issuedCredential.candidateName} · {issuedCredential.admissionNumber}</p>
              <p className="mt-2 font-mono text-xl font-bold tracking-widest text-ink">{issuedCredential.oneTimeCode}</p>
              <p className="mt-1 text-xs text-ink-3">Expires {issuedCredential.expiresAt}. Share only with the checked-in candidate.</p>
            </div>
            <div className="flex gap-2">
              <Button variant="secondary" onClick={() => copyCode(issuedCredential.oneTimeCode)}><Copy className="h-4 w-4" aria-hidden />Copy code</Button>
              <Button variant="ghost" onClick={() => setIssuedCredential(null)}>Dismiss</Button>
            </div>
          </div>
        </Card>
      )}

      {!canManageDevices && !canManageInvigilators && (
        <EmptyState title="Device management access required" description="Ask a school administrator to grant assessment venue or invigilator management access." />
      )}
    </>
  )
}
