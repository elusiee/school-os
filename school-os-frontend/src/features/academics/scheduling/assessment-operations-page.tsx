import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Download, Plus } from 'lucide-react'
import { useRun } from '@/features/shared/actions'
import {
  downloadAssessmentCsv, getAssessmentAttendance, getAssessmentAttemptEvents,
  getAssessmentAttemptOperations, getAssessmentIncidents, getAssessmentOperationsSummary,
  getAssessmentQuestionAnalytics, recordAssessmentAttendance, recordAssessmentIncident,
  resetAssessmentAttempt, resolveAssessmentIncident,
  getAssessmentMarkingWorkspace, markAssessmentAttemptQuestion,
  submitAssessmentMarkingForModeration, returnAssessmentMarking,
  approveAssessmentResult, publishAssessmentResult, correctAssessmentResult,
  type AssessmentMarkingWorkspace,
  getAssessmentCbtTransferStatus, transferAssessmentCbtResult, reconcileAssessmentCbtResult,
  type AssessmentCbtTransferStatus,
} from '@/lib/api/assessment-operations'
import type { AssessmentAttemptOperationsRow } from '@/lib/api/assessment-operations'
import { useSessionTerm } from '../options'
import { useListAssessments, listAssessmentSessions } from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { Modal } from '@/components/ui/dialog'

const incidentTypeOptions = [
  {
    value: 'SUSPECTED_CHEATING',
    label: 'Suspected cheating',
    guidance: 'Record the specific behaviour observed; do not state an unverified conclusion as fact.',
  },
  {
    value: 'IDENTITY_VERIFICATION',
    label: 'Identity verification concern',
    guidance: 'Record a mismatch, failed verification, or other concern about confirming the candidate identity.',
  },
  {
    value: 'TECHNICAL_COMPUTER',
    label: 'Computer or device problem',
    guidance: 'Record a device failure, kiosk issue, or other equipment problem affecting the sitting.',
  },
  {
    value: 'CONNECTIVITY',
    label: 'Network or connectivity problem',
    guidance: 'Record an internet or server connection interruption and its effect on the sitting.',
  },
  {
    value: 'DISRUPTIVE_BEHAVIOUR',
    label: 'Disruptive behaviour',
    guidance: 'Record the behaviour and its effect on other candidates or the sitting.',
  },
  {
    value: 'MEDICAL_EMERGENCY',
    label: 'Medical emergency',
    guidance: 'Record the incident and immediate response; include only necessary medical details.',
  },
]

function incidentTypeLabel(value: string) {
  return incidentTypeOptions.find((type) => type.value === value)?.label
    ?? value.replaceAll('_', ' ').toLowerCase().replace(/^\w/, (char) => char.toUpperCase())
}

export function AssessmentOperationsPage() {
  const run = useRun()
  const currentPeriod = useSessionTerm()
  const { has } = usePermissions()
  const canManageInvigilators = has('ASSESSMENT_MANAGE_INVIGILATORS')
  const canResolveIncidents = has('ASSESSMENT_CONFIG_MANAGE')
  const canResetAttempts = has('ASSESSMENT_ATTEMPT_RESET')
  const canViewAttemptEvents = has('ASSESSMENT_VIEW')
  const canMark = has('ASSESSMENT_MARK_SUBMIT')
  const canModerate = has('ASSESSMENT_MODERATE_RESULTS')
  const canApprove = has('ASSESSMENT_APPROVE_RESULTS')
  const canPublish = has('ASSESSMENT_PUBLISH_RESULTS')
  const canCorrect = has('ASSESSMENT_CORRECT_RESULTS')
  const canCbtReconcile = has('ASSESSMENT_CBT_RECONCILE')
  const canTransferCbt = has('SCORE_CREATE')
  const canViewAttemptOperations = canResetAttempts || canViewAttemptEvents || canManageInvigilators
    || canMark || canModerate || canApprove || canPublish || canCorrect
  const [assessmentId, setAssessmentId] = useState('')
  const [sessionId, setSessionId] = useState('')
  const [incidentType, setIncidentType] = useState('')
  const [incidentCandidateId, setIncidentCandidateId] = useState('')
  const [incidentAttemptId, setIncidentAttemptId] = useState('')
  const [observedFacts, setObservedFacts] = useState('')
  const [allegation, setAllegation] = useState('')
  const [attendanceCandidateId, setAttendanceCandidateId] = useState('')
  const [attendanceStatus, setAttendanceStatus] = useState('PRESENT_VERIFIED')
  const [attendanceExplanation, setAttendanceExplanation] = useState('')
  const [resolvingIncidentId, setResolvingIncidentId] = useState('')
  const [resolutionStatus, setResolutionStatus] = useState<'RESOLVED' | 'DISMISSED'>('RESOLVED')
  const [resolutionOutcome, setResolutionOutcome] = useState('')
  const [resetTarget, setResetTarget] = useState<AssessmentAttemptOperationsRow | null>(null)
  const [resetReason, setResetReason] = useState('')
  const [resetting, setResetting] = useState(false)
  const [eventsAttemptId, setEventsAttemptId] = useState('')
  const [markingAttemptId, setMarkingAttemptId] = useState('')
  const [markingWorkspace, setMarkingWorkspace] = useState<AssessmentMarkingWorkspace | null>(null)
  const [markValues, setMarkValues] = useState<Record<number, string>>({})
  const [markReasons, setMarkReasons] = useState<Record<number, string>>({})
  const [moderationReason, setModerationReason] = useState('')
  const [correctionReason, setCorrectionReason] = useState('')
  const [correctionTotal, setCorrectionTotal] = useState('')
  const [transferStatus, setTransferStatus] = useState<AssessmentCbtTransferStatus | null>(null)
  const [reconcileReason, setReconcileReason] = useState('')

  const hasCurrentPeriod = !!currentPeriod.sessionId && !!currentPeriod.termId
  const assessments = useListAssessments({
    academicSessionId: currentPeriod.sessionId || undefined,
    termId: currentPeriod.termId || undefined,
  }, { query: { enabled: !currentPeriod.loading && hasCurrentPeriod } })
  const sessions = useQuery({
    queryKey: ['assessment-operations-sessions', assessmentId],
    queryFn: () => listAssessmentSessions(assessmentId),
    enabled: !!assessmentId,
  })
  const summary = useQuery({
    queryKey: ['assessment-operations-summary', assessmentId, sessionId],
    queryFn: () => getAssessmentOperationsSummary(assessmentId, sessionId),
    enabled: !!assessmentId && !!sessionId,
    refetchInterval: 15_000,
  })
  const analytics = useQuery({
    queryKey: ['assessment-operations-question-analytics', assessmentId, sessionId],
    queryFn: () => getAssessmentQuestionAnalytics(assessmentId, sessionId),
    enabled: !!assessmentId && !!sessionId,
  })
  const attendance = useQuery({
    queryKey: ['assessment-operations-attendance', assessmentId, sessionId],
    queryFn: () => getAssessmentAttendance(assessmentId, sessionId),
    enabled: canManageInvigilators && !!assessmentId && !!sessionId,
    refetchInterval: 15_000,
  })
  const incidents = useQuery({
    queryKey: ['assessment-operations-incidents', assessmentId, sessionId],
    queryFn: () => getAssessmentIncidents(assessmentId, sessionId),
    enabled: canManageInvigilators && !!assessmentId && !!sessionId,
  })
  const attempts = useQuery({
    queryKey: ['assessment-operations-attempts', assessmentId, sessionId],
    queryFn: () => getAssessmentAttemptOperations(assessmentId, sessionId),
    enabled: canViewAttemptOperations && !!assessmentId && !!sessionId,
  })
  const incidentAttemptOptions = (attempts.data ?? []).filter((attempt) =>
    !incidentCandidateId || attempt.candidateId === incidentCandidateId)
  const selectedIncidentType = incidentTypeOptions.find((type) => type.value === incidentType)
  const attemptEvents = useQuery({
    queryKey: ['assessment-attempt-events', assessmentId, sessionId, eventsAttemptId],
    queryFn: () => getAssessmentAttemptEvents(assessmentId, sessionId, eventsAttemptId),
    enabled: !!assessmentId && !!sessionId && !!eventsAttemptId,
  })

  const reportIncident = async () => {
    if (!canManageInvigilators || !incidentType || !observedFacts.trim()) return
    await run(async () => {
      await recordAssessmentIncident(assessmentId, sessionId, {
        candidateId: incidentCandidateId || undefined,
        attemptId: incidentAttemptId || undefined,
        incidentType,
        observedFacts: observedFacts.trim(),
        allegation: allegation.trim() || undefined,
      })
      setIncidentType('')
      setIncidentCandidateId('')
      setIncidentAttemptId('')
      setObservedFacts('')
      setAllegation('')
      await incidents.refetch()
    }, 'Assessment incident recorded.')
  }

  const saveAttendance = async () => {
    if (!canManageInvigilators || !attendanceCandidateId) return
    await run(async () => {
      await recordAssessmentAttendance(assessmentId, sessionId, {
        candidateId: attendanceCandidateId,
        status: attendanceStatus,
        explanation: attendanceExplanation.trim() || undefined,
      })
      setAttendanceExplanation('')
      await attendance.refetch()
    }, 'Candidate attendance recorded.')
  }

  const resolveIncident = async () => {
    if (!resolvingIncidentId || !resolutionOutcome.trim()) return
    await run(async () => {
      await resolveAssessmentIncident(assessmentId, sessionId, resolvingIncidentId, {
        status: resolutionStatus,
        outcome: resolutionOutcome.trim(),
      })
      setResolvingIncidentId('')
      setResolutionOutcome('')
      await incidents.refetch()
    }, 'Assessment incident updated.')
  }

  const openMarking = async (attemptId: string) => {
    if (markingAttemptId === attemptId) {
      setMarkingAttemptId('')
      setMarkingWorkspace(null)
      return
    }
    await run(async () => {
      const workspace = await getAssessmentMarkingWorkspace(attemptId)
      setMarkingAttemptId(attemptId)
      setMarkingWorkspace(workspace)
      if (canTransferCbt || canCbtReconcile) {
        setTransferStatus(await getAssessmentCbtTransferStatus(attemptId))
      }
      setMarkValues(Object.fromEntries(workspace.marks
        .filter((mark) => mark.awardedMarks != null)
        .map((mark) => [mark.questionNumber, String(mark.awardedMarks)])))
      setMarkReasons(Object.fromEntries(workspace.marks
        .filter((mark) => mark.reviewReason)
        .map((mark) => [mark.questionNumber, mark.reviewReason ?? ''])))
    }, 'Marking workspace opened.')
  }

  const saveMark = async (questionNumber: number, maximumMarks: number) => {
    if (!markingAttemptId) return
    const value = Number(markValues[questionNumber])
    const reason = markReasons[questionNumber]?.trim() ?? ''
    if (!Number.isFinite(value) || value < 0 || value > maximumMarks || reason.length < 1) return
    await run(async () => {
      await markAssessmentAttemptQuestion(markingAttemptId, {
        questionNumber,
        awardedMarks: value,
        reason,
      })
      setMarkingWorkspace(await getAssessmentMarkingWorkspace(markingAttemptId))
    }, 'Subjective mark saved.')
  }

  const submitModeration = async () => {
    if (!markingAttemptId) return
    await run(async () => {
      await submitAssessmentMarkingForModeration(markingAttemptId)
      setMarkingWorkspace(await getAssessmentMarkingWorkspace(markingAttemptId))
    }, 'Marking submitted for moderation.')
  }

  const returnModeration = async () => {
    if (!markingAttemptId || moderationReason.trim().length < 1) return
    await run(async () => {
      await returnAssessmentMarking(markingAttemptId, moderationReason.trim())
      setModerationReason('')
      setMarkingWorkspace(await getAssessmentMarkingWorkspace(markingAttemptId))
    }, 'Marking returned for correction.')
  }

  const approveResult = async () => {
    if (!markingAttemptId) return
    await run(async () => {
      await approveAssessmentResult(markingAttemptId)
      setMarkingWorkspace(await getAssessmentMarkingWorkspace(markingAttemptId))
    }, 'Assessment result approved.')
  }

  const publishResult = async () => {
    if (!markingAttemptId) return
    await run(async () => {
      await publishAssessmentResult(markingAttemptId)
      setMarkingWorkspace(await getAssessmentMarkingWorkspace(markingAttemptId))
    }, 'Assessment result published.')
  }

  const correctResult = async () => {
    if (!markingAttemptId || correctionReason.trim().length < 1) return
    const corrected = correctionTotal.trim() === '' ? undefined : Number(correctionTotal)
    if (corrected !== undefined && (!Number.isFinite(corrected) || corrected < 0)) return
    await run(async () => {
      await correctAssessmentResult(markingAttemptId, {
        reason: correctionReason.trim(),
        correctedTotalAwarded: corrected,
      })
      setCorrectionReason('')
      setCorrectionTotal('')
      setMarkingWorkspace(await getAssessmentMarkingWorkspace(markingAttemptId))
    }, 'Assessment result corrected.')
  }

  const transferCbt = async () => {
    if (!markingAttemptId) return
    await run(async () => {
      await transferAssessmentCbtResult(markingAttemptId)
      setTransferStatus(await getAssessmentCbtTransferStatus(markingAttemptId))
    }, 'CBT result transferred to the subject score register.')
  }

  const reconcileCbt = async () => {
    if (!markingAttemptId || reconcileReason.trim().length < 1) return
    await run(async () => {
      await reconcileAssessmentCbtResult(markingAttemptId, reconcileReason.trim())
      setReconcileReason('')
      setTransferStatus(await getAssessmentCbtTransferStatus(markingAttemptId))
    }, 'CBT result reconciled with the existing draft score.')
  }

  const resetAttempt = async () => {
    if (!canResetAttempts || !resetTarget || resetReason.trim().length < 10) return
    setResetting(true)
    try {
      await run(async () => {
        await resetAssessmentAttempt(resetTarget.attemptId, resetReason.trim())
        setResetTarget(null)
        setResetReason('')
        await attempts.refetch()
        await summary.refetch()
      }, 'Attempt reset recorded. Historical answers, events and results remain preserved.')
    } finally {
      setResetting(false)
    }
  }

  return (
    <>
      <PageHeader
        title="Assessment operations"
        description="Live completion, question analytics, attendance exceptions and incident records for assigned sittings."
        actions={assessmentId && sessionId
          ? <Button variant="secondary" onClick={() => void downloadAssessmentCsv(assessmentId, sessionId)}>
              <Download className="h-4 w-4" aria-hidden />Export CSV
            </Button>
          : undefined}
      />
      <Card className="mb-5 p-4">
        <h2 className="mb-3 font-semibold text-ink">Candidate attendance</h2>
        {!canManageInvigilators ? <p className="text-sm text-ink-2">Invigilator permission is required to view or record attendance.</p>
          : attendance.isError ? <ErrorState error={attendance.error} onRetry={() => attendance.refetch()} />
            : (
              <>
                <div className="mb-4 grid gap-3 sm:grid-cols-[1fr_1fr_2fr_auto]">
                  <Field id="attendance-candidate" label="Candidate">
                    {(a) => <Select {...a} value={attendanceCandidateId} onChange={(event) => setAttendanceCandidateId(event.target.value)}>
                      <option value="">Choose a candidate</option>
                      {(attendance.data ?? []).map((candidate) => (
                        <option key={candidate.candidateId} value={candidate.candidateId}>
                          {candidate.admissionNumber} · {candidate.candidateName}
                        </option>
                      ))}
                    </Select>}
                  </Field>
                  <Field id="attendance-status" label="Attendance status">
                    {(a) => <Select {...a} value={attendanceStatus} onChange={(event) => setAttendanceStatus(event.target.value)}>
                      {['PRESENT_VERIFIED', 'ABSENT', 'LATE', 'EXCUSED', 'DENIED_ENTRY',
                        'CHECKED_IN_NOT_STARTED', 'LEFT_EARLY', 'OTHER_AUTHORISED'].map((status) => (
                        <option key={status} value={status}>{status.replaceAll('_', ' ').toLowerCase()}</option>
                      ))}
                    </Select>}
                  </Field>
                  <Field id="attendance-explanation" label="Explanation">
                    {(a) => <Input {...a} value={attendanceExplanation} onChange={(event) => setAttendanceExplanation(event.target.value)} maxLength={500} />}
                  </Field>
                  <div className="flex items-end">
                    <Button disabled={!attendanceCandidateId} onClick={() => void saveAttendance()}>Save attendance</Button>
                  </div>
                </div>
                {(attendance.data ?? []).length === 0 ? <EmptyState title="No candidates" description="No included candidates are allocated to this sitting." />
                  : <div className="divide-y divide-line">
                    {(attendance.data ?? []).map((candidate) => (
                      <div key={candidate.candidateId} className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm">
                        <span className="text-ink">{candidate.admissionNumber} · {candidate.candidateName}</span>
                        <span className="text-ink-3">{candidate.checkedIn ? 'ID verified' : 'Not checked in'} · {candidate.attendanceStatus?.replaceAll('_', ' ') ?? 'Not recorded'}</span>
                      </div>
                    ))}
                  </div>}
              </>
            )}
      </Card>

      <Card className="mb-5 p-4">
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id="operations-assessment" label="Assessment">
            {(a) => <Select {...a} value={assessmentId} disabled={currentPeriod.loading || !hasCurrentPeriod || assessments.isPending} onChange={(event) => {
              setAssessmentId(event.target.value)
              setSessionId('')
              setIncidentCandidateId('')
              setIncidentAttemptId('')
            }}>
              <option value="">Choose an assessment</option>
              {(assessments.data ?? []).map((assessment) => <option key={assessment.id} value={assessment.id}>{assessment.name}</option>)}
            </Select>}
          </Field>
          <Field id="operations-session" label="Sitting">
            {(a) => <Select {...a} value={sessionId} onChange={(event) => {
              setSessionId(event.target.value)
              setIncidentCandidateId('')
              setIncidentAttemptId('')
            }} disabled={!assessmentId}>
              <option value="">Choose a sitting</option>
              {(sessions.data ?? []).map((session) => <option key={session.id} value={session.id}>
                {session.assessmentDate} · {session.startTime?.slice(0, 5)} · {session.subjectName ?? 'Session'}
              </option>)}
            </Select>}
          </Field>
        </div>
        {currentPeriod.error && <p role="alert" className="mt-3 text-sm text-danger">The active academic session and term could not be loaded, so assessment choices are unavailable.</p>}
        {assessments.isError && <ErrorState error={assessments.error} onRetry={() => void assessments.refetch()} />}
      </Card>

      {!sessionId
        ? <EmptyState title="Choose a sitting" description="Select an assessment and sitting to view live operations." />
        : (
          <>
            <Card className="mb-5 p-4">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <h2 className="font-semibold text-ink">Official attempts and result review</h2>
                  <p className="mt-1 text-sm text-ink-2">
                    Practice attempts are excluded. Reset remains a separate, restricted action; every prior official attempt stays in the audit history.
                  </p>
                </div>
                {canViewAttemptOperations && <Button variant="secondary" onClick={() => void attempts.refetch()}>Refresh attempts</Button>}
              </div>
              {!canViewAttemptOperations ? <p className="mt-3 text-sm text-ink-2">
                Assessment view, invigilation, or result-review permission is required to view official attempts.
              </p>
                : attempts.isError ? <div className="mt-3"><ErrorState error={attempts.error} onRetry={() => attempts.refetch()} /></div>
                  : attempts.isPending ? <div className="mt-3"><Skeleton className="h-24 w-full" /></div>
                    : (attempts.data ?? []).length === 0 ? <div className="mt-3"><EmptyState title="No official attempts"
                      description="No official candidate attempts have been recorded for this sitting. Practice-mode attempts are intentionally excluded here." /></div>
                    : <div className="mt-3 divide-y divide-line">
                      {(attempts.data ?? []).map((row) => (
                        <div key={row.attemptId} className="space-y-2 py-3">
                          <div className="flex flex-wrap items-start justify-between gap-3">
                            <div>
                              <p className="font-medium text-ink">{row.admissionNumber} · {row.candidateName}</p>
                              <p className="text-sm text-ink-2">{row.assessmentName} · {row.sittingLabel} · {row.paperName}</p>
                              <p className="text-xs text-ink-3">Attempt {row.attemptNumber} · {row.attemptStatus.replaceAll('_', ' ')} · result {row.resultStatus ?? 'not available'} · device {row.deviceLeaseStatus ?? 'not available'}</p>
                              <p className="text-xs text-ink-3">Policy: {row.attemptsUsed}/{row.attemptLimit} attempts used; {row.nextAttemptNumber ? `next permitted number ${row.nextAttemptNumber}` : 'no further attempt is permitted'}. Secure release {row.secureReleaseConfirmed ? 'confirmed' : 'not confirmed'}.</p>
                            </div>
                            <div className="flex flex-wrap gap-2">
                              {canViewAttemptEvents && <Button size="sm" variant="secondary"
                                onClick={() => setEventsAttemptId(eventsAttemptId === row.attemptId ? '' : row.attemptId)}>
                                {eventsAttemptId === row.attemptId ? 'Hide event history' : 'View event history'}
                              </Button>}
                              {(canMark || canModerate || canApprove || canPublish || canCorrect)
                                && ['SUBMITTED', 'AUTO_SUBMITTED'].includes(row.attemptStatus)
                                && <Button size="sm" variant="secondary"
                                  onClick={() => void openMarking(row.attemptId)}>
                                  {markingAttemptId === row.attemptId ? 'Close marking workspace' : 'Open marking workspace'}
                                </Button>}
                              {row.canReset && <Button size="sm" variant="danger"
                                onClick={() => { setResetTarget(row); setResetReason('') }}>
                                Reset for next attempt
                              </Button>}
                            </div>
                          </div>
                          {!row.canReset && row.resetBlockedReason && <p className="text-sm text-ink-3">Reset unavailable: {row.resetBlockedReason}</p>}
                          {eventsAttemptId === row.attemptId && (
                            <div className="rounded-lg border border-line bg-surface-2 p-3">
                              {attemptEvents.isError ? <ErrorState error={attemptEvents.error} onRetry={() => attemptEvents.refetch()} />
                                : (attemptEvents.data ?? []).length === 0 ? <p className="text-sm text-ink-3">No technical or attempt events recorded.</p>
                                  : <ul className="space-y-2">
                                    {(attemptEvents.data ?? []).map((event) => (
                                      <li key={event.id} className="text-sm">
                                        <span className="font-medium text-ink">{event.eventType.replaceAll('_', ' ')}</span>
                                        <span className="ml-2 text-ink-3">{new Date(event.occurredAt).toLocaleString()}</span>
                                      </li>
                                    ))}
                                  </ul>}
                            </div>
                          )}
                          {markingAttemptId === row.attemptId && markingWorkspace && (
                            <div className="rounded-lg border border-line bg-surface-2 p-4">
                              <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
                                <div>
                                  <p className="font-semibold text-ink">{markingWorkspace.candidateName} · {markingWorkspace.admissionNumber}</p>
                                  <p className="text-sm text-ink-2">Result: {markingWorkspace.resultStatus} · {markingWorkspace.totalAwarded}/{markingWorkspace.totalMaximum} marks</p>
                                </div>
                                {canMark && markingWorkspace.resultStatus !== 'APPROVED'
                                  && markingWorkspace.resultStatus !== 'PUBLISHED'
                                  && markingWorkspace.resultStatus !== 'CORRECTED'
                                  && <Button size="sm" onClick={() => void submitModeration()}>Submit for moderation</Button>}
                              </div>
                              {transferStatus && (
                                <div className="mb-3 rounded-lg border border-line bg-surface p-3">
                                  <p className="font-medium text-ink">Gradebook transfer: {transferStatus.status.replaceAll('_', ' ').toLowerCase()}</p>
                                  {transferStatus.status === 'ELIGIBLE' && canTransferCbt
                                    && <Button size="sm" className="mt-2" onClick={() => void transferCbt()}>Transfer draft score</Button>}
                                  {transferStatus.status === 'RECONCILIATION_REQUIRED' && canCbtReconcile && (
                                    <div className="mt-3 grid gap-3 sm:grid-cols-[1fr_auto]">
                                      <Field id="cbt-reconcile-reason" label="Reconciliation reason" required>
                                        {(a) => <Textarea {...a} rows={2} maxLength={2000} value={reconcileReason}
                                          onChange={(event) => setReconcileReason(event.target.value)} />}
                                      </Field>
                                      <div className="flex items-end">
                                        <Button size="sm" variant="danger" disabled={reconcileReason.trim().length < 1}
                                          onClick={() => void reconcileCbt()}>Reconcile draft score</Button>
                                      </div>
                                    </div>
                                  )}
                                </div>
                              )}
                              <div className="space-y-3">
                                {markingWorkspace.marks.map((mark) => (
                                  <div key={mark.markId} className="grid gap-3 rounded-lg border border-line bg-surface p-3 sm:grid-cols-[1fr_8rem_2fr_auto]">
                                    <div>
                                      <p className="text-xs font-medium uppercase tracking-wide text-ink-3">Question {mark.questionNumber}</p>
                                      <p className="mt-1 whitespace-pre-wrap text-sm text-ink">
                                        {typeof mark.prompt === 'object' && mark.prompt && 'blocks' in mark.prompt
                                          ? ((mark.prompt as { blocks?: Array<{ text?: string }> }).blocks ?? [])
                                              .map((block) => block.text ?? '').join(' ')
                                          : 'Candidate response'}
                                      </p>
                                      <p className="mt-1 text-xs text-ink-3">Submitted: {typeof mark.answer === 'string'
                                        ? mark.answer
                                        : JSON.stringify(mark.answer)}</p>
                                      {mark.markingRules != null && <p className="mt-1 text-xs text-ink-3">Marking guide: {JSON.stringify(mark.markingRules)}</p>}
                                    </div>
                                    <Field id={`mark-awarded-${mark.markId}`} label="Awarded" hint={`Maximum ${mark.maximumMarks}`}>
                                      {(a) => <Input {...a} type="number" min={0} max={mark.maximumMarks} step="0.01"
                                        disabled={!canMark}
                                        value={markValues[mark.questionNumber] ?? (mark.awardedMarks == null ? '' : String(mark.awardedMarks))}
                                        onChange={(event) => setMarkValues((current) => ({
                                          ...current, [mark.questionNumber]: event.target.value,
                                        }))} />}
                                    </Field>
                                    <Field id={`mark-reason-${mark.markId}`} label="Reason / feedback" required>
                                      {(a) => <Textarea {...a} rows={2} maxLength={500} disabled={!canMark}
                                        value={markReasons[mark.questionNumber] ?? ''}
                                        onChange={(event) => setMarkReasons((current) => ({
                                          ...current, [mark.questionNumber]: event.target.value,
                                        }))} />}
                                    </Field>
                                    <div className="flex items-end">
                                      {canMark && <Button size="sm" disabled={
                                        !markReasons[mark.questionNumber]?.trim()
                                        || markValues[mark.questionNumber] === undefined
                                        || markValues[mark.questionNumber] === ''
                                      } onClick={() => void saveMark(mark.questionNumber, mark.maximumMarks)}>Save mark</Button>}
                                    </div>
                                  </div>
                                ))}
                              </div>
                              {canModerate && markingWorkspace.resultStatus === 'PENDING_MODERATION' && (
                                <div className="mt-4 grid gap-3 sm:grid-cols-[1fr_auto]">
                                  <Field id="moderation-return-reason" label="Moderation return reason" required>
                                    {(a) => <Textarea {...a} rows={2} maxLength={2000} value={moderationReason}
                                      onChange={(event) => setModerationReason(event.target.value)} />}
                                  </Field>
                                  <div className="flex items-end">
                                    <Button size="sm" variant="danger" disabled={moderationReason.trim().length < 1}
                                      onClick={() => void returnModeration()}>Return for correction</Button>
                                  </div>
                                </div>
                              )}
                              <div className="mt-4 flex flex-wrap gap-2">
                                {canApprove && markingWorkspace.resultStatus !== 'APPROVED'
                                  && markingWorkspace.resultStatus !== 'PUBLISHED'
                                  && markingWorkspace.resultStatus !== 'CORRECTED'
                                  && <Button size="sm" onClick={() => void approveResult()}>Approve result</Button>}
                                {canPublish && markingWorkspace.resultStatus === 'APPROVED'
                                  && <Button size="sm" onClick={() => void publishResult()}>Publish result</Button>}
                                {canCorrect && ['APPROVED', 'PUBLISHED', 'CORRECTED'].includes(markingWorkspace.resultStatus) && (
                                  <div className="grid w-full gap-3 sm:grid-cols-[1fr_12rem_auto]">
                                    <Field id="result-correction-reason" label="Correction reason" required>
                                      {(a) => <Textarea {...a} rows={2} maxLength={2000} value={correctionReason}
                                        onChange={(event) => setCorrectionReason(event.target.value)} />}
                                    </Field>
                                    <Field id="result-correction-total" label="Corrected total" hint="Optional; keeps the existing total if blank.">
                                      {(a) => <Input {...a} type="number" min={0} step="0.01" value={correctionTotal}
                                        onChange={(event) => setCorrectionTotal(event.target.value)} />}
                                    </Field>
                                    <div className="flex items-end">
                                      <Button size="sm" variant="danger" disabled={correctionReason.trim().length < 1}
                                        onClick={() => void correctResult()}>Correct result</Button>
                                    </div>
                                  </div>
                                )}
                              </div>
                            </div>
                          )}
                        </div>
                      ))}
                    </div>}
            </Card>

            {summary.isError ? <ErrorState error={summary.error} onRetry={() => summary.refetch()} /> : null}
            {summary.data && (
              <div className="mb-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                {[
                  ['Candidates', summary.data.candidateCount],
                  ['Checked in', summary.data.checkedInCount],
                  ['In progress', summary.data.inProgressCount],
                  ['Submitted', summary.data.submittedCount],
                  ['Absent', summary.data.absentCount],
                  ['Incidents', summary.data.incidentCount],
                  ['Open incidents', summary.data.openIncidentCount],
                ].map(([label, value]) => (
                  <Card key={String(label)} className="p-4">
                    <p className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</p>
                    <p className="mt-1 text-2xl font-semibold tabular-nums text-ink">{value}</p>
                  </Card>
                ))}
              </div>
            )}

            <Card className="mb-5 p-4">
              <h2 className="mb-3 font-semibold text-ink">Question performance</h2>
              {analytics.isError ? <ErrorState error={analytics.error} onRetry={() => analytics.refetch()} />
                : analytics.isPending ? <Skeleton className="h-24 w-full" />
                  : (analytics.data ?? []).length === 0 ? <EmptyState title="No official question marks"
                    description="No official attempt marks are available for this sitting yet. Practice-mode attempts are excluded from these statistics." />
                  : <div className="divide-y divide-line">
                    {(analytics.data ?? []).map((row) => (
                      <div key={row.questionNumber} className="grid gap-2 py-3 sm:grid-cols-[5rem_1fr_8rem_8rem]">
                        <p className="font-medium text-ink">Q{row.questionNumber}</p>
                        <p className="text-sm text-ink-2">{row.percentageCorrect}% average score</p>
                        <Badge tone="neutral">{row.autoMarkedCount} auto</Badge>
                        <Badge tone={row.manualReviewCount > 0 ? 'warn' : 'ok'}>{row.manualReviewCount} manual review</Badge>
                      </div>
                    ))}
                  </div>}
            </Card>

            <Card className="mb-5 p-4">
              <h2 className="mb-3 font-semibold text-ink">Record incident</h2>
              <p className="mb-3 text-sm text-ink-2">
                Record a sitting irregularity for review. Saving opens an auditable incident and notifies CBT operations; it does not decide misconduct or change marks.
                Describe what was directly observed in the facts field. Keep any allegation separate and optional. An incident is later resolved or dismissed with a recorded outcome.
              </p>
              <div className="grid gap-3 sm:grid-cols-2">
                <Field id="incident-type" label="Incident type" required>
                  {(a) => <Select {...a} value={incidentType} onChange={(event) => setIncidentType(event.target.value)}>
                    <option value="">Choose a type</option>
                    {incidentTypeOptions.map((type) => <option key={type.value} value={type.value}>{type.label}</option>)}
                  </Select>}
                </Field>
                <Field id="incident-allegation" label="Allegation" hint="Optional. Keep allegations separate from facts.">
                  {(a) => <Input {...a} value={allegation} onChange={(event) => setAllegation(event.target.value)} maxLength={2000} />}
                </Field>
              </div>
              {selectedIncidentType && <p className="mt-2 text-sm text-ink-3">{selectedIncidentType.guidance}</p>}
              <div className="mt-3 grid gap-3 sm:grid-cols-2">
                <Field id="incident-candidate" label="Candidate (optional)">
                  {(a) => <Select {...a} value={incidentCandidateId} onChange={(event) => {
                    const nextCandidateId = event.target.value
                    setIncidentCandidateId(nextCandidateId)
                    setIncidentAttemptId((current) => current && !(attempts.data ?? []).some((attempt) =>
                      attempt.attemptId === current
                      && (!nextCandidateId || attempt.candidateId === nextCandidateId))
                      ? '' : current)
                  }}>
                    <option value="">Session-level incident</option>
                    {(attendance.data ?? []).map((candidate) => (
                      <option key={candidate.candidateId} value={candidate.candidateId}>
                        {candidate.admissionNumber} · {candidate.candidateName}
                      </option>
                    ))}
                  </Select>}
                </Field>
                <Field id="incident-attempt" label="Official attempt (optional)"
                  hint="Practice attempts are excluded from the official incident selector.">
                  {(a) => <Select {...a} value={incidentAttemptId}
                    disabled={attempts.isPending || !canViewAttemptOperations || incidentAttemptOptions.length === 0}
                    onChange={(event) => {
                      const attemptId = event.target.value
                      setIncidentAttemptId(attemptId)
                      if (attemptId && !incidentCandidateId) {
                        const attempt = incidentAttemptOptions.find((item) => item.attemptId === attemptId)
                        if (attempt) setIncidentCandidateId(attempt.candidateId)
                      }
                    }}>
                    <option value="">No attempt linked</option>
                    {incidentAttemptOptions.map((attempt) => (
                      <option key={attempt.attemptId} value={attempt.attemptId}>
                        Attempt {attempt.attemptNumber} · {attempt.admissionNumber} · {attempt.attemptStatus.replaceAll('_', ' ')}
                      </option>
                    ))}
                  </Select>}
                </Field>
              </div>
              <div className="mt-3">
                <Field id="incident-facts" label="Observed facts" required>
                  {(a) => <Textarea {...a} rows={4} value={observedFacts} onChange={(event) => setObservedFacts(event.target.value)} maxLength={5000} />}
                </Field>
              </div>
              {attempts.isError && <div className="mt-3"><ErrorState error={attempts.error} onRetry={() => void attempts.refetch()} /></div>}
              <Button className="mt-3" disabled={!canManageInvigilators || !incidentType || !observedFacts.trim()} onClick={() => void reportIncident()}>
                <Plus className="h-4 w-4" aria-hidden />Record incident
              </Button>
            </Card>

            <Card className="p-4">
              <h2 className="mb-3 font-semibold text-ink">Incident register</h2>
              {incidents.isError ? <ErrorState error={incidents.error} onRetry={() => incidents.refetch()} />
                : (incidents.data ?? []).length === 0 ? <EmptyState title="No incidents" description="No incidents have been recorded for this sitting." />
                  : <div className="divide-y divide-line">
                    {(incidents.data ?? []).map((incident) => (
                      <div key={incident.id} className="py-3">
                        <div className="flex items-center justify-between gap-3">
                          <p className="font-medium text-ink">{incidentTypeLabel(incident.incidentType)}</p>
                          <Badge tone={incident.status === 'OPEN' ? 'danger' : incident.status === 'RESOLVED' ? 'ok' : 'warn'}>{incident.status}</Badge>
                        </div>
                        {incident.candidateId && (
                          <p className="mt-1 text-xs text-ink-3">
                            Candidate: {(attendance.data ?? []).find((candidate) => candidate.candidateId === incident.candidateId)?.candidateName
                              ?? 'Linked candidate'}
                          </p>
                        )}
                        {incident.attemptId && (
                          <p className="mt-1 text-xs text-ink-3">
                            {(attempts.data ?? []).find((attempt) => attempt.attemptId === incident.attemptId)
                              ? `Attempt ${(attempts.data ?? []).find((attempt) => attempt.attemptId === incident.attemptId)?.attemptNumber}`
                              : 'Linked attempt'}
                          </p>
                        )}
                        <p className="mt-1 text-sm text-ink-2"><strong>Observed facts:</strong> {incident.observedFacts}</p>
                        {incident.allegation && (
                          <p className="mt-1 text-sm text-ink-3"><strong>Allegation:</strong> {incident.allegation}</p>
                        )}
                        {incident.outcome && <p className="mt-1 text-sm text-ink-3">Outcome: {incident.outcome}</p>}
                        {canResolveIncidents && ['OPEN', 'INVESTIGATING'].includes(incident.status) && (
                          <div className="mt-3 grid gap-2 sm:grid-cols-[12rem_1fr_auto]">
                            <Field id={`incident-resolution-status-${incident.id}`} label="Resolution">
                              {(a) => <Select {...a} value={resolvingIncidentId === incident.id ? resolutionStatus : 'RESOLVED'}
                                onChange={(event) => {
                                  setResolvingIncidentId(incident.id)
                                  setResolutionStatus(event.target.value as 'RESOLVED' | 'DISMISSED')
                                }}>
                                <option value="RESOLVED">Resolved</option>
                                <option value="DISMISSED">Dismissed</option>
                              </Select>}
                            </Field>
                            <Field id={`incident-resolution-outcome-${incident.id}`} label="Outcome">
                              {(a) => <Input {...a} value={resolvingIncidentId === incident.id ? resolutionOutcome : ''}
                                onFocus={() => setResolvingIncidentId(incident.id)}
                                onChange={(event) => {
                                  setResolvingIncidentId(incident.id)
                                  setResolutionOutcome(event.target.value)
                                }} maxLength={5000} />}
                            </Field>
                            <div className="flex items-end">
                              <Button size="sm" disabled={resolvingIncidentId !== incident.id || !resolutionOutcome.trim()}
                                onClick={() => void resolveIncident()}>Save outcome</Button>
                            </div>
                          </div>
                        )}
                      </div>
                    ))}
                  </div>}
            </Card>
          </>
        )}
      <Modal
        open={!!resetTarget}
        onOpenChange={(open) => {
          if (!open && !resetting) {
            setResetTarget(null)
            setResetReason('')
          }
        }}
        title="Reset submitted attempt"
        description="This operation preserves the previous attempt, answers, events, result and audit history. It does not make the computer available or start the next attempt; the candidate must start again under the published attempt limit."
        footer={<>
          <Button variant="secondary" disabled={resetting} onClick={() => {
            setResetTarget(null)
            setResetReason('')
          }}>Cancel</Button>
          <Button variant="danger" loading={resetting}
            disabled={!canResetAttempts || resetReason.trim().length < 10 || resetReason.trim().length > 500}
            onClick={() => void resetAttempt()}>Confirm reset</Button>
        </>}
      >
        {resetTarget && (
          <div className="space-y-3">
            <div className="rounded-lg border border-line bg-surface-2 p-3 text-sm text-ink-2">
              <p><strong className="text-ink">Candidate:</strong> {resetTarget.admissionNumber} · {resetTarget.candidateName}</p>
              <p><strong className="text-ink">Sitting:</strong> {resetTarget.sittingLabel}</p>
              <p><strong className="text-ink">Paper:</strong> {resetTarget.paperName}</p>
              <p><strong className="text-ink">Attempt:</strong> {resetTarget.attemptNumber} · next attempt {resetTarget.nextAttemptNumber} of {resetTarget.attemptLimit}</p>
              <p><strong className="text-ink">Secure device release:</strong> confirmed</p>
            </div>
            <Field id="attempt-reset-reason" label="Reason for reset" required
              hint="Enter at least 10 characters. This reason is recorded with your staff identity in the audit history.">
              {(a) => <Textarea {...a} rows={4} maxLength={500} value={resetReason}
                onChange={(event) => setResetReason(event.target.value)} />}
            </Field>
          </div>
        )}
      </Modal>
    </>
  )
}
