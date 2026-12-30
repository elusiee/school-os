import { useEffect, useMemo, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Copy, Plus, RefreshCw, ShieldCheck } from 'lucide-react'
import { useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useToasts } from '@/stores/toast'
import {
  assignAssessmentCandidate, createAssessmentComputer, getAssessmentComputerStatus,
  getAssessmentCandidateIdentityPhoto, previewAssessmentCandidateIdentity, rejectAssessmentCandidateIdentity,
  getAssessmentCandidateCodePolicy, updateAssessmentCandidateCodePolicy,
  issueAssessmentCandidateCredential, listAssessmentCheckIns, listAssessmentComputers,
  listAssignedInvigilatorCandidates, useMyAssessmentInvigilationSessions,
  recoverAssessmentAssignment, releaseAssessmentDeviceAssignment, updateAssessmentComputerStatus,
  rotateAssessmentDeviceEnrollmentCode,
  checkInAssessmentCandidate, manualCheckInAssessmentCandidate,
  type AssessmentCandidateCredential, type AssessmentComputer, type AssessmentComputerCreated,
  type AssessmentComputerStatus, type AssessmentDeviceEnrollmentCode,
  type AssessmentCandidateIdentityPreview,
} from '@/lib/api/assessment-devices'
import type { AssessmentCandidateCodeFormat } from '@/lib/api/assessment-device-types'
import {
  useListAssessmentCandidates, useListAssessments,
} from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { listAssessmentSessions } from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { useListVenues } from '@/lib/api/generated/endpoints/venue-controller/venue-controller'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Modal } from '@/components/ui/dialog'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { normalizeError } from '@/lib/api/errors'
import { HidScanInput } from '@/lib/scanning/hid-scan-input'
import { StudentIdCardFace } from '@/features/students/student-id-card-face'
import { useSessionTerm } from '../options'

const label = (value?: string | null) => (value ?? '').replaceAll('_', ' ').toLowerCase()

export function AssessmentDevicesPage() {
  const { has, hasSchoolWide } = usePermissions()
  const run = useRun()
  const toast = useToasts((state) => state.push)
  const queryClient = useQueryClient()
  const canManageDevices = has('ASSESSMENT_MANAGE_VENUES')
  const canManageInvigilators = has('ASSESSMENT_MANAGE_INVIGILATORS')
  const currentPeriod = useSessionTerm(canManageInvigilators)
  const canManageCandidateCodePolicy = hasSchoolWide('ASSESSMENT_MANAGE_VENUES')
    && hasSchoolWide('ASSESSMENT_MANAGE_INVIGILATORS')
  const canManageCandidates = has('ASSESSMENT_MANAGE_CANDIDATES')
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
  const [identityPreview, setIdentityPreview] = useState<AssessmentCandidateIdentityPreview | null>(null)
  const [identityCardToken, setIdentityCardToken] = useState('')
  const [identityPreviewLoading, setIdentityPreviewLoading] = useState(false)
  const [identityActionPending, setIdentityActionPending] = useState(false)
  const [identityPhotoUrl, setIdentityPhotoUrl] = useState('')
  const [identityPhotoError, setIdentityPhotoError] = useState('')
  const [releaseDialogComputer, setReleaseDialogComputer] = useState<AssessmentComputerStatus | null>(null)
  const [releaseReason, setReleaseReason] = useState('')
  const [releaseError, setReleaseError] = useState('')
  const [releasePending, setReleasePending] = useState(false)
  const previewLock = useRef(false)
  const identityActionLock = useRef(false)
  const releaseLock = useRef(false)
  const [manualCandidateId, setManualCandidateId] = useState('')
  const [manualReason, setManualReason] = useState('')
  const [issuedCredential, setIssuedCredential] = useState<AssessmentCandidateCredential | null>(null)
  const [enrollmentCredential, setEnrollmentCredential] = useState<AssessmentComputerCreated | AssessmentDeviceEnrollmentCode | null>(null)
  const [candidateCodeFormatDraft, setCandidateCodeFormatDraft] =
    useState<AssessmentCandidateCodeFormat>('ALPHANUMERIC')
  const [candidateCodeLengthDraft, setCandidateCodeLengthDraft] = useState(6)

  const candidateCodePolicy = useQuery({
    queryKey: ['assessment-candidate-code-policy'],
    queryFn: getAssessmentCandidateCodePolicy,
    enabled: canManageCandidateCodePolicy,
  })
  const saveCandidateCodePolicy = useMutation({
    mutationFn: updateAssessmentCandidateCodePolicy,
    onSuccess: async (policy) => {
      setCandidateCodeFormatDraft(policy.format)
      setCandidateCodeLengthDraft(policy.length)
      await queryClient.invalidateQueries({ queryKey: ['assessment-candidate-code-policy'] })
      toast('Candidate access code policy saved.', 'ok')
    },
    onError: (error) => {
      toast(error instanceof Error ? error.message : 'Candidate code policy could not be saved.', 'danger')
    },
  })
  useEffect(() => {
    if (candidateCodePolicy.data) {
      setCandidateCodeFormatDraft(candidateCodePolicy.data.format)
      setCandidateCodeLengthDraft(candidateCodePolicy.data.length)
    }
  }, [candidateCodePolicy.data?.format, candidateCodePolicy.data?.length])

  const assignedSessions = useMyAssessmentInvigilationSessions(!canManageInvigilators)
  const venues = useListVenues({ includeInactive: false }, { query: { enabled: canManageDevices } })
  const hasCurrentPeriod = !!currentPeriod.sessionId && !!currentPeriod.termId
  const assessments = useListAssessments({
    academicSessionId: currentPeriod.sessionId || undefined,
    termId: currentPeriod.termId || undefined,
  }, { query: { enabled: canManageInvigilators && !currentPeriod.loading && hasCurrentPeriod } })
  const sessions = useQuery({
    queryKey: ['assessment-device-sessions', assessmentId],
    queryFn: () => listAssessmentSessions(assessmentId),
    enabled: canManageInvigilators && !!assessmentId,
  })
  const managedCandidates = useListAssessmentCandidates(assessmentId, sessionId, {
    query: { enabled: canManageCandidates && !!assessmentId && !!sessionId },
  })
  const assignedCandidates = useQuery({
    queryKey: ['assessment-device-assigned-candidates', assessmentId, sessionId],
    queryFn: () => listAssignedInvigilatorCandidates(assessmentId, sessionId),
    enabled: !canManageCandidates && !!assessmentId && !!sessionId,
  })
  const candidates = canManageCandidates ? managedCandidates : assignedCandidates
  const canOperateSessions = canManageInvigilators || (assignedSessions.data?.length ?? 0) > 0
  const checkIns = useQuery({
    queryKey: ['assessment-device-checkins', assessmentId, sessionId],
    queryFn: () => listAssessmentCheckIns(assessmentId, sessionId),
    enabled: canOperateSessions && !!assessmentId && !!sessionId,
    refetchInterval: 5_000,
  })
  const deviceStatus = useQuery({
    queryKey: ['assessment-device-session-status', assessmentId, sessionId],
    queryFn: () => getAssessmentComputerStatus(assessmentId, sessionId),
    enabled: canOperateSessions && !!assessmentId && !!sessionId,
    refetchInterval: 15_000,
  })
  const computers = useQuery({
    queryKey: ['assessment-computers', venueId],
    queryFn: () => listAssessmentComputers(venueId),
    enabled: canManageDevices && !!venueId,
  })
  const examVenues = (venues.data ?? []).filter((venue) => venue.id && venue.isExamVenue && venue.isActive !== false)
  const assignedAssessmentOptions = [...new Map(
    (assignedSessions.data ?? []).map((session) => [
      session.assessmentId,
      { id: session.assessmentId, name: session.assessmentName },
    ]),
  ).values()]
  const activeAssessments = canManageInvigilators
    ? (assessments.data ?? []).filter((assessment) => assessment.id)
    : assignedAssessmentOptions
  const assignedSessionOptions = (assignedSessions.data ?? [])
    .filter((session) => session.assessmentId === assessmentId)
  const sessionOptions = canManageInvigilators
    ? (sessions.data ?? []).map((session) => ({
        id: session.id,
        assessmentDate: session.assessmentDate,
        startTime: session.startTime,
        subjectName: session.subjectName,
        venueName: session.venueName,
      }))
    : assignedSessionOptions.map((session) => ({
        id: session.sessionId,
        assessmentDate: session.assessmentDate,
        startTime: session.startTime,
        subjectName: session.subjectName,
        venueName: session.venueName,
      }))
  const candidateStatuses = checkIns.data ?? []
  const availableCandidates = useMemo(
    () => candidateStatuses.filter((candidate) =>
      candidate.verificationStatus === 'NOT_CHECKED_IN' && !candidate.assessmentTaken),
    [candidateStatuses],
  )
  const checkedInCandidates = useMemo(
    () => candidateStatuses.filter((candidate) =>
      candidate.verificationStatus === 'CHECKED_IN' && !candidate.assessmentTaken),
    [candidateStatuses],
  )
  const assessmentTakenCandidates = useMemo(
    () => candidateStatuses.filter((candidate) => candidate.assessmentTaken),
    [candidateStatuses],
  )
  const candidateProgressSections = [
    {
      title: 'Available candidates',
      description: 'Scheduled for this sitting and waiting to check in.',
      empty: 'No candidates are waiting to check in.',
      candidates: availableCandidates,
    },
    {
      title: 'Checked in candidates',
      description: 'Identity verified; awaiting assessment submission.',
      empty: 'No candidates are currently checked in and awaiting submission.',
      candidates: checkedInCandidates,
    },
    {
      title: 'Assessment Taken By',
      description: 'Submitted or automatically submitted attempts.',
      empty: 'No candidates have submitted an attempt yet.',
      candidates: assessmentTakenCandidates,
    },
  ]

  useEffect(() => {
    if (candidateId && !checkedInCandidates.some((candidate) => candidate.candidateId === candidateId)) {
      setCandidateId('')
    }
  }, [candidateId, checkedInCandidates])

  useEffect(() => {
    let cancelled = false
    let objectUrl = ''
    setIdentityPhotoUrl('')
    setIdentityPhotoError('')
    if (!identityPreview?.profilePhotoAvailable) return
    void getAssessmentCandidateIdentityPhoto(
      assessmentId, sessionId, identityPreview.candidateId,
    ).then((photo) => {
      objectUrl = URL.createObjectURL(photo)
      if (cancelled) {
        URL.revokeObjectURL(objectUrl)
        return
      }
      setIdentityPhotoUrl(objectUrl)
    }).catch((error: unknown) => {
      if (!cancelled) setIdentityPhotoError(normalizeError(error).message)
    })
    return () => {
      cancelled = true
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [assessmentId, identityPreview, sessionId])

  useEffect(() => {
    if (canManageInvigilators || !assignedSessions.data?.length) return
    const currentSelectionIsAssigned = assignedSessions.data.some(
      (session) => session.sessionId === sessionId && session.assessmentId === assessmentId,
    )
    if (currentSelectionIsAssigned) return
    const first = assignedSessions.data[0]
    setAssessmentId(first.assessmentId)
    setSessionId(first.sessionId)
  }, [assessmentId, assignedSessions.data, canManageInvigilators, sessionId])

  const refresh = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['assessment-device-checkins'] }),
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

  const identifyCardCandidate = async (rawToken = cardCheckInToken) => {
    const token = rawToken.trim().replace(/^SCHOOL-OS-ID:/, '')
    if (!assessmentId || !sessionId || !/^[A-Za-z0-9_-]{40,64}$/.test(token) || previewLock.current) return false
    previewLock.current = true
    setIdentityPreviewLoading(true)
    try {
      const preview = await previewAssessmentCandidateIdentity(assessmentId, sessionId, token)
      setIdentityCardToken(token)
      setIdentityPreview(preview)
      return true
    } catch {
      toast('Student card could not be verified for this sitting.', 'danger')
      return false
    } finally {
      previewLock.current = false
      setIdentityPreviewLoading(false)
    }
  }

  const closeIdentityPreview = () => {
    setIdentityPreview(null)
    setIdentityCardToken('')
    setCardCheckInToken('')
    setIdentityPhotoUrl('')
    setIdentityPhotoError('')
  }

  const rejectIdentity = async () => {
    if (!identityPreview || identityActionLock.current) return
    identityActionLock.current = true
    setIdentityActionPending(true)
    try {
      await rejectAssessmentCandidateIdentity(assessmentId, sessionId, identityPreview.candidateId)
      toast('Identity check rejected. No check-in or access code was issued.', 'ok')
    } catch (error) {
      toast(`Identity rejection could not be recorded: ${normalizeError(error).message}`, 'danger')
    } finally {
      identityActionLock.current = false
      setIdentityActionPending(false)
      closeIdentityPreview()
    }
  }

  const confirmIdentityCheckIn = async () => {
    if (!identityPreview || !identityCardToken || identityActionLock.current) return
    identityActionLock.current = true
    setIdentityActionPending(true)
    try {
      await checkInAssessmentCandidate(assessmentId, sessionId, identityCardToken, true)
      toast('Candidate identity verified and checked in.', 'ok')
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['assessment-device-checkins', assessmentId, sessionId] }),
        queryClient.invalidateQueries({ queryKey: ['assessment-device-session-status', assessmentId, sessionId] }),
      ])
      closeIdentityPreview()
    } catch (error) {
      toast(`Candidate check-in failed: ${normalizeError(error).message}`, 'danger')
    } finally {
      identityActionLock.current = false
      setIdentityActionPending(false)
    }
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

  const releaseAssignment = async () => {
    if (!releaseDialogComputer?.leaseId || !releaseReason.trim() || releaseLock.current) return
    releaseLock.current = true
    setReleasePending(true)
    setReleaseError('')
    try {
      await releaseAssessmentDeviceAssignment(
        assessmentId, sessionId, releaseDialogComputer.leaseId, releaseReason.trim(),
      )
      toast('Examination device assignment released.', 'ok')
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['assessment-device-session-status', assessmentId, sessionId] }),
        queryClient.invalidateQueries({ queryKey: ['assessment-computers'] }),
      ])
      setReleaseDialogComputer(null)
      setReleaseReason('')
    } catch (error) {
      setReleaseError(normalizeError(error).message)
    } finally {
      releaseLock.current = false
      setReleasePending(false)
    }
  }

  const copyCode = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code)
      toast('One-time code copied to clipboard.', 'ok')
    } catch {
      await run(async () => { throw new Error('Clipboard access is unavailable; copy the code manually.') })
    }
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
        title="Assessment devices"
        description="Register kiosk computers, assign checked-in candidates, issue one-time access codes and monitor each sitting."
        actions={<Button variant="secondary" onClick={() => void refresh()}><RefreshCw className="h-4 w-4" aria-hidden />Refresh status</Button>}
      />

      {canManageCandidateCodePolicy && (
        <Card className="mb-5 p-4">
          <h2 className="font-semibold text-ink">Examination settings</h2>
          <h3 className="mt-1 font-medium text-ink">Candidate access code policy</h3>
          <p className="mt-1 text-sm text-ink-2">
            New candidate sign-in codes are single-use and expire after five minutes. Existing issued codes keep their original format and length.
          </p>
          <div className="mt-3 flex flex-wrap items-end gap-3">
            <Field id="candidate-code-format" label="Code format">
              {(a) => <Select {...a}
                value={candidateCodeFormatDraft}
                onChange={(event) => setCandidateCodeFormatDraft(event.target.value as AssessmentCandidateCodeFormat)}
                disabled={candidateCodePolicy.isPending || candidateCodePolicy.isError || saveCandidateCodePolicy.isPending}
              >
                <option value="ALPHANUMERIC">Uppercase letters and digits (recommended)</option>
                <option value="NUMERIC">Digits only</option>
              </Select>}
            </Field>
            <Field id="candidate-code-length" label="Candidate sign-in code length">
              {(a) => <Select {...a}
                value={candidateCodeLengthDraft}
                onChange={(event) => setCandidateCodeLengthDraft(Number(event.target.value))}
                disabled={candidateCodePolicy.isPending || candidateCodePolicy.isError || saveCandidateCodePolicy.isPending}
              >
                {Array.from({ length: 7 }, (_, index) => index + 6).map((length) => (
                  <option key={length} value={length}>{length} characters</option>
                ))}
              </Select>}
            </Field>
            <Button
              variant="secondary"
              loading={saveCandidateCodePolicy.isPending}
              disabled={!candidateCodePolicy.data
                || (candidateCodeFormatDraft === candidateCodePolicy.data.format
                  && candidateCodeLengthDraft === candidateCodePolicy.data.length)
                || saveCandidateCodePolicy.isPending}
              onClick={() => saveCandidateCodePolicy.mutate({
                format: candidateCodeFormatDraft,
                length: candidateCodeLengthDraft,
              })}
            >
              Save code policy
            </Button>
          </div>
          {candidateCodePolicy.isError && (
            <ErrorState error={candidateCodePolicy.error} onRetry={() => candidateCodePolicy.refetch()} />
          )}
        </Card>
      )}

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

      {canOperateSessions && (
        <Card className="mb-5 p-4">
          <h2 className="mb-3 font-semibold text-ink">Sitting status</h2>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="device-assessment" label="Assessment">
              {(a) => <Select {...a} value={assessmentId}
                disabled={canManageInvigilators
                  ? currentPeriod.loading || !hasCurrentPeriod || assessments.isPending
                  : assignedSessions.isPending}
                onChange={(event) => {
                const nextAssessmentId = event.target.value
                setAssessmentId(nextAssessmentId)
                if (canManageInvigilators) {
                  setSessionId('')
                } else {
                  setSessionId(assignedSessions.data?.find((session) => session.assessmentId === nextAssessmentId)?.sessionId ?? '')
                }
              }}>
                <option value="">Choose an assessment</option>
                {activeAssessments.map((assessment) => <option key={assessment.id} value={assessment.id}>{assessment.name}</option>)}
              </Select>}
            </Field>
            <Field id="device-session" label="Sitting">
              {(a) => <Select {...a} value={sessionId} onChange={(event) => setSessionId(event.target.value)} disabled={!assessmentId || (canManageInvigilators ? sessions.isPending : assignedSessions.isPending)}>
                <option value="">Choose a sitting</option>
                {sessionOptions.map((session) => <option key={session.id} value={session.id ?? ''}>
                  {session.assessmentDate} · {session.startTime?.slice(0, 5)} · {session.subjectName ?? 'Session'} · {session.venueName ?? 'No venue'}
                </option>)}
              </Select>}
            </Field>
          </div>
          {canManageInvigilators && currentPeriod.error && <p role="alert" className="mt-3 text-sm text-danger">The active academic session and term could not be loaded, so assessment choices are unavailable.</p>}
          {canManageInvigilators && assessments.isError && <ErrorState error={assessments.error} onRetry={() => void assessments.refetch()} />}
          {sessions.isError && <ErrorState error={sessions.error} onRetry={() => sessions.refetch()} />}
          {assignedSessions.isError && <ErrorState error={assignedSessions.error} onRetry={() => void assignedSessions.refetch()} />}
          {deviceStatus.isError && <ErrorState error={deviceStatus.error} onRetry={() => deviceStatus.refetch()} />}
        </Card>
      )}

      {canOperateSessions && sessionId && (
        <Card className="mb-5 p-4">
          <h2 className="mb-3 font-semibold text-ink">Candidate identity check-in</h2>
          <p className="mb-4 text-sm text-ink-2">
            Card check-in is separate from Gate attendance. The invigilator must visually confirm the person matches the card before confirming check-in.
          </p>
          <div className="grid gap-4 lg:grid-cols-2">
            <div className="space-y-3 rounded-lg border border-line p-3">
              <h3 className="font-medium text-ink">Active student ID card</h3>
              <Field id="candidate-card-checkin-token" label="Student card QR token" required>
                {(a) => <Input {...a} value={cardCheckInToken} onChange={(event) => setCardCheckInToken(event.target.value)} autoComplete="off" maxLength={64} />}
              </Field>
              <p className="text-xs text-ink-3">
                Use the ID-card QR scanner where available, or enter its token here. This is not the six-character candidate access code.
              </p>
              <HidScanInput
                key={`${assessmentId}|${sessionId}`}
                id="candidate-card-hid-scan"
                label="USB/Bluetooth HID scanner"
                enabled={!identityPreview && !identityPreviewLoading}
                onScan={async (result) => {
                  if (!await identifyCardCandidate(result.payload)) throw new Error('Student card was not verified')
                }}
                onError={() => toast('Student card could not be verified for this sitting.', 'danger')}
              />
              <Button disabled={!cardCheckInToken.trim() || identityPreviewLoading || !!identityPreview}
                loading={identityPreviewLoading} onClick={() => void identifyCardCandidate()}>
                Identify student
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

      {canOperateSessions && sessionId && (
        <section aria-label="Candidate progress" className="mb-5">
          {checkIns.isError ? <ErrorState error={checkIns.error} onRetry={() => void checkIns.refetch()} />
            : checkIns.isPending ? <Skeleton className="h-36 w-full" />
              : <div className="grid gap-3 lg:grid-cols-3">
                {candidateProgressSections.map((section) => (
                  <Card key={section.title} className="p-4">
                    <div className="flex items-start justify-between gap-3">
                      <div>
                        <h2 className="font-semibold text-ink">{section.title}</h2>
                        <p className="mt-1 text-sm text-ink-2">{section.description}</p>
                      </div>
                      <Badge tone="neutral">{section.candidates.length}</Badge>
                    </div>
                    {section.candidates.length === 0
                      ? <p className="mt-4 text-sm text-ink-3">{section.empty}</p>
                      : <ul aria-label={`${section.title} list`} className="mt-3 divide-y divide-line">
                        {section.candidates.map((candidate) => (
                          <li key={candidate.candidateId} className="py-2">
                            <p className="font-medium text-ink">{candidate.candidateName || 'Candidate'}</p>
                            <p className="text-xs text-ink-3">{candidate.admissionNumber}</p>
                          </li>
                        ))}
                      </ul>}
                  </Card>
                ))}
              </div>}
        </section>
      )}

      {canOperateSessions && sessionId && (
        <Card className="p-4">
          <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
            <div>
              <h2 className="font-semibold text-ink">Kiosk assignments</h2>
              <p className="text-sm text-ink-2">Only checked-in candidates can redeem their one-time access code.</p>
            </div>
            <div className="w-full sm:w-80">
              <Field id="device-candidate" label="Checked-in candidate">
                {(a) => <Select {...a} value={candidateId}
                  disabled={checkIns.isPending || checkIns.isError || checkedInCandidates.length === 0}
                  onChange={(event) => setCandidateId(event.target.value)}>
                  <option value="">Choose a candidate</option>
                  {checkedInCandidates.map((candidate) => <option key={candidate.candidateId} value={candidate.candidateId}>
                    {candidate.admissionNumber} · {candidate.candidateName}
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
                      {canManageDevices && canManageInvigilators && computer.leaseId && (
                        ['RESERVED', 'CREDENTIAL_ISSUED', 'CREDENTIAL_REDEEMED'].includes(computer.leaseStatus ?? '')
                          && !computer.attemptStatus
                          ? <Button size="sm" variant="danger" onClick={() => {
                            setReleaseDialogComputer(computer)
                            setReleaseReason('')
                            setReleaseError('')
                          }}>Release assignment</Button>
                          : <p className="text-xs text-ink-3">
                            {computer.attemptStatus
                              ? `Attempt ${label(computer.attemptStatus)} exists; standard release is blocked.`
                              : 'This lease state requires secure examination recovery, not standard release.'}
                          </p>
                      )}
                      {computer.leaseStatus === 'RECOVERY_REQUIRED' && !(canManageDevices && canManageInvigilators)
                        && <Badge tone="danger">In-person recovery required before reassignment</Badge>}
                    </div>
                    {canManageDevices && canManageInvigilators
                      && computer.leaseId
                      && ['IN_USE', 'SUBMITTED_PENDING_RELEASE', 'RECOVERY_REQUIRED'].includes(computer.leaseStatus ?? '') && (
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
              <p className="text-xs text-ink-3">
                {issuedCredential.codeFormat === 'NUMERIC' ? 'Six-digit numeric code' : 'Six-character uppercase code'}
              </p>
              <p className="mt-1 text-xs text-ink-3">Expires {issuedCredential.expiresAt}. Share only with the checked-in candidate.</p>
            </div>
            <div className="flex gap-2">
              <Button variant="secondary" onClick={() => copyCode(issuedCredential.oneTimeCode)}><Copy className="h-4 w-4" aria-hidden />Copy code</Button>
              <Button variant="ghost" onClick={() => setIssuedCredential(null)}>Dismiss</Button>
            </div>
          </div>
        </Card>
      )}

      <Modal
        open={identityPreview !== null}
        onOpenChange={(open) => {
          if (!open && identityPreview && !identityActionPending) closeIdentityPreview()
        }}
        title="Student Identity Verification"
        description="The student ID-card token is valid. Compare the student in front of you with this identity and sitting before authorising check-in."
        size="lg"
        dismissible={false}
        footer={(
          <>
            <Button variant="secondary" disabled={identityActionPending} onClick={() => void rejectIdentity()}>
              Reject
            </Button>
            <Button disabled={identityActionPending || !identityPreview}
              loading={identityActionPending} onClick={() => void confirmIdentityCheckIn()}>
              Confirm check-in
            </Button>
          </>
        )}
      >
        {identityPreview && (
          <div className="space-y-5">
            <div className="rounded-lg border border-ok/30 bg-ok/5 p-3 text-sm text-ink">
              Student identified from an active school ID card. Physical identity comparison is still required.
            </div>
            <section aria-labelledby="candidate-identity-profile" className="grid gap-5 md:grid-cols-[minmax(12rem,16rem)_1fr]">
              <div className="flex min-h-56 items-center justify-center overflow-hidden rounded-xl border border-line bg-surface-2 p-2">
                {identityPreview.profilePhotoAvailable && identityPhotoUrl
                  ? <img src={identityPhotoUrl} alt={`Photo of ${identityPreview.studentName}`} className="max-h-72 max-w-full object-contain" />
                  : identityPreview.profilePhotoAvailable && !identityPhotoError
                    ? <Skeleton className="h-56 w-full" />
                    : <div className="flex h-56 w-full items-center justify-center text-4xl font-semibold text-ink-3">
                    {[identityPreview.studentName.split(/\s+/).slice(0, 2).map((part) => part[0]).join('') || '?']}
                  </div>}
              </div>
              <div>
                <h2 id="candidate-identity-profile" className="text-xl font-semibold text-ink">{identityPreview.studentName}</h2>
                <dl className="mt-3 grid gap-x-4 gap-y-2 sm:grid-cols-2">
                  <div><dt className="text-xs text-ink-3">Student / admission ID</dt><dd className="font-medium text-ink">{identityPreview.admissionNumber}</dd></div>
                  <div><dt className="text-xs text-ink-3">Student status</dt><dd className="font-medium text-ink">{label(identityPreview.studentStatus)}</dd></div>
                  <div><dt className="text-xs text-ink-3">Class</dt><dd className="font-medium text-ink">{identityPreview.className ?? 'Not recorded'}</dd></div>
                  <div><dt className="text-xs text-ink-3">Arm</dt><dd className="font-medium text-ink">{identityPreview.armName ?? 'Not recorded'}</dd></div>
                  <div className="sm:col-span-2"><dt className="text-xs text-ink-3">School / branch</dt><dd className="font-medium text-ink">{identityPreview.idCard.schoolName} · {identityPreview.branchName ?? 'Branch not recorded'}</dd></div>
                </dl>
                {identityPhotoError && (
                  <p role="alert" className="mt-3 text-sm text-danger">
                    Student photograph could not be loaded: {identityPhotoError}
                  </p>
                )}
                {!identityPreview.profilePhotoAvailable && (
                  <p className="mt-3 text-sm text-ink-3">No profile photograph is recorded for this student.</p>
                )}
              </div>
            </section>

            <section aria-labelledby="candidate-id-card" className="rounded-xl border border-line bg-surface-2 p-4">
              <div className="mb-3">
                <h3 id="candidate-id-card" className="font-semibold text-ink">Student ID card</h3>
                <p className="text-sm text-ink-2">School OS card layout and school/student identity fields. QR credentials are not displayed.</p>
              </div>
              <StudentIdCardFace card={identityPreview.idCard} photoUrl={identityPhotoUrl || undefined} />
            </section>

            <section aria-labelledby="candidate-exam-context" className="rounded-xl border border-brand/30 bg-brand-soft/30 p-4">
              <h3 id="candidate-exam-context" className="font-semibold text-ink">Examination assignment</h3>
              <dl className="mt-3 grid gap-x-4 gap-y-2 sm:grid-cols-2">
                <div><dt className="text-xs text-ink-3">Assessment</dt><dd className="font-medium text-ink">{identityPreview.assessmentName}</dd></div>
                <div><dt className="text-xs text-ink-3">Examination type</dt><dd className="font-medium text-ink">{label(identityPreview.examinationType)}</dd></div>
                <div><dt className="text-xs text-ink-3">Academic session</dt><dd className="font-medium text-ink">{identityPreview.academicSessionName}</dd></div>
                <div><dt className="text-xs text-ink-3">Term</dt><dd className="font-medium text-ink">{identityPreview.termName}</dd></div>
                <div><dt className="text-xs text-ink-3">Sitting</dt><dd className="font-medium text-ink">{identityPreview.sittingDate} · {identityPreview.startTime.slice(0, 5)}–{identityPreview.endTime.slice(0, 5)}</dd></div>
                <div><dt className="text-xs text-ink-3">Venue</dt><dd className="font-medium text-ink">{identityPreview.venueName ?? 'Not assigned'}</dd></div>
                <div><dt className="text-xs text-ink-3">Assigned device</dt><dd className="font-medium text-ink">{identityPreview.deviceName ? `${identityPreview.deviceName} · ${identityPreview.deviceCode}` : 'Not assigned'}</dd></div>
                <div><dt className="text-xs text-ink-3">Seat</dt><dd className="font-medium text-ink">{identityPreview.seatLabel ?? 'Not assigned'}</dd></div>
              </dl>
            </section>
          </div>
        )}
      </Modal>

      <Modal
        open={releaseDialogComputer !== null}
        onOpenChange={(open) => {
          if (!open && !releasePending) setReleaseDialogComputer(null)
        }}
        title="Release examination device assignment"
        description="This releases only an eligible assignment with no examination attempt. The backend rechecks lease and attempt state before acting."
        size="md"
        dismissible={false}
        footer={(
          <>
            <Button variant="secondary" disabled={releasePending} onClick={() => setReleaseDialogComputer(null)}>
              Cancel
            </Button>
            <Button variant="danger" loading={releasePending}
              disabled={!releaseReason.trim() || releasePending || !releaseDialogComputer?.leaseId}
              onClick={() => void releaseAssignment()}>
              Confirm release
            </Button>
          </>
        )}
      >
        {releaseDialogComputer && (
          <div className="space-y-4">
            <div className="rounded-lg border border-line bg-surface-2 p-4">
              <dl className="grid gap-x-4 gap-y-3 sm:grid-cols-2">
                <div><dt className="text-xs text-ink-3">Candidate</dt><dd className="font-medium text-ink">{releaseDialogComputer.candidateName} · {releaseDialogComputer.admissionNumber}</dd></div>
                <div><dt className="text-xs text-ink-3">Assessment</dt><dd className="font-medium text-ink">{releaseDialogComputer.assessmentName}</dd></div>
                <div><dt className="text-xs text-ink-3">Sitting</dt><dd className="font-medium text-ink">
                  {sessionOptions.find((session) => session.id === sessionId)?.assessmentDate ?? 'Selected sitting'}
                  {' · '}{sessionOptions.find((session) => session.id === sessionId)?.startTime?.slice(0, 5) ?? ''}
                </dd></div>
                <div><dt className="text-xs text-ink-3">Device</dt><dd className="font-medium text-ink">{releaseDialogComputer.displayName} · {releaseDialogComputer.code}</dd></div>
                <div><dt className="text-xs text-ink-3">Venue and seat</dt><dd className="font-medium text-ink">{releaseDialogComputer.venueName} · {releaseDialogComputer.seatLabel ?? 'Unlabelled seat'}</dd></div>
                <div><dt className="text-xs text-ink-3">Lease status</dt><dd className="font-medium text-ink">{label(releaseDialogComputer.leaseStatus)}</dd></div>
                <div><dt className="text-xs text-ink-3">Connectivity</dt><dd className="font-medium text-ink">{label(releaseDialogComputer.liveStatus)} · Last heartbeat {releaseDialogComputer.lastHeartbeatAt ?? 'not recorded'}</dd></div>
                <div><dt className="text-xs text-ink-3">Attempt</dt><dd className="font-medium text-ink">{releaseDialogComputer.attemptStatus ? label(releaseDialogComputer.attemptStatus) : 'No attempt exists'}</dd></div>
              </dl>
            </div>
            <p className="text-sm text-ink-2">
              Releasing invalidates the assignment credentials. Attempts, saved answers and examination results are never deleted.
            </p>
            <Field id="assessment-device-release-reason" label="Reason for release" required>
              {(a) => <Input {...a} value={releaseReason} onChange={(event) => {
                setReleaseReason(event.target.value)
                setReleaseError('')
              }} maxLength={500} />}
            </Field>
            {releaseError && <p role="alert" className="text-sm text-danger">{releaseError}</p>}
          </div>
        )}
      </Modal>

      {!canManageDevices && !canManageInvigilators && !canOperateSessions && (
        <EmptyState title="Device management access required" description="Ask a school administrator to grant assessment venue or invigilator management access." />
      )}
    </>
  )
}
