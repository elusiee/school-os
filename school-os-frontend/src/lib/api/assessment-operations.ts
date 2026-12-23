import { apiRequest } from './mutator'
import { api } from './client'

export interface AssessmentOperationsSummary {
  sessionId: string
  candidateCount: number
  checkedInCount: number
  inProgressCount: number
  submittedCount: number
  absentCount: number
  incidentCount: number
  openIncidentCount: number
  serverTime: string
}

export interface AssessmentQuestionAnalytics {
  questionNumber: number
  candidateCount: number
  autoMarkedCount: number
  manualReviewCount: number
  averageAwarded: number
  averageMaximum: number
  percentageCorrect: number
}

export interface AssessmentIncident {
  id: string
  candidateId?: string | null
  attemptId?: string | null
  incidentType: string
  status: string
  observedFacts: string
  allegation?: string | null
  outcome?: string | null
  reportedBy?: string | null
  reportedByDeviceId?: string | null
  computerId?: string | null
  sourceAttemptEventId?: string | null
  occurredAt: string
  resolvedAt?: string | null
}

export interface AssessmentAttemptOperationsRow {
  attemptId: string
  candidateId: string
  candidateName: string
  admissionNumber: string
  assessmentName: string
  sittingLabel: string
  paperName: string
  attemptNumber: number
  attemptsUsed: number
  attemptLimit: number
  nextAttemptNumber: number
  attemptStatus: string
  resultStatus?: string | null
  deviceLeaseStatus?: string | null
  secureReleaseConfirmed: boolean
  canReset: boolean
  resetBlockedReason?: string | null
  deadlineAt: string
}

export interface AssessmentAttemptEventRow {
  id: string
  attemptId: string
  eventType: string
  details: Record<string, unknown>
  occurredAt: string
}

export interface AssessmentMarkingQuestion {
  markId: string
  questionNumber: number
  questionVersionId: string
  prompt: unknown
  options: unknown
  answer: unknown
  markingRules: unknown
  markingStatus: 'AUTO_MARKED' | 'MANUAL_REVIEW_REQUIRED' | 'MANUAL_MARKED'
  awardedMarks?: number | null
  maximumMarks: number
  reviewerId?: string | null
  reviewedAt?: string | null
  reviewReason?: string | null
}

export interface AssessmentMarkingWorkspace {
  attemptId: string
  candidateId: string
  candidateName: string
  admissionNumber: string
  resultStatus: 'DRAFT' | 'PENDING_MODERATION' | 'APPROVED' | 'PUBLISHED' | 'CORRECTED'
  submittedAt: string
  totalAwarded: number
  totalMaximum: number
  marks: AssessmentMarkingQuestion[]
}

export interface AssessmentCbtTransferStatus {
  attemptId: string
  resultId: string
  status: 'ELIGIBLE' | 'TRANSFERRED' | 'RECONCILIATION_REQUIRED' | 'NOT_ELIGIBLE'
  studentScoreId?: string | null
  assessmentConfigId?: string | null
  assessmentConfigName?: string | null
  transferredScore?: number | null
  configMaximum?: number | null
  submitted?: boolean | null
  transferredAt?: string | null
}

export interface AssessmentAttendanceRow {
  candidateId: string
  studentProfileId: string
  admissionNumber: string
  candidateName: string
  checkedIn: boolean
  attendanceStatus?: string | null
  occurredAt?: string | null
  explanation?: string | null
}

export function getAssessmentAttendance(
  assessmentId: string, sessionId: string,
): Promise<AssessmentAttendanceRow[]> {
  return apiRequest({
    url: `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/attendance`,
    method: 'GET',
  })
}

export function recordAssessmentAttendance(
  assessmentId: string,
  sessionId: string,
  data: { candidateId: string; status: string; explanation?: string },
): Promise<void> {
  return apiRequest({
    url: `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/attendance`,
    method: 'POST',
    data,
  })
}

export function resolveAssessmentIncident(
  assessmentId: string,
  sessionId: string,
  incidentId: string,
  data: { status: 'RESOLVED' | 'DISMISSED'; outcome: string },
): Promise<AssessmentIncident> {
  return apiRequest({
    url: `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/incidents/${incidentId}/resolve`,
    method: 'POST',
    data,
  })
}

export function getAssessmentOperationsSummary(
  assessmentId: string, sessionId: string,
): Promise<AssessmentOperationsSummary> {
  return apiRequest({
    url: `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/summary`,
    method: 'GET',
  })
}

export function getAssessmentQuestionAnalytics(
  assessmentId: string, sessionId: string,
): Promise<AssessmentQuestionAnalytics[]> {
  return apiRequest({
    url: `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/question-analytics`,
    method: 'GET',
  })
}

export function getAssessmentIncidents(
  assessmentId: string, sessionId: string,
): Promise<AssessmentIncident[]> {
  return apiRequest({
    url: `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/incidents`,
    method: 'GET',
  })
}

export function getAssessmentAttemptOperations(
  assessmentId: string, sessionId: string,
): Promise<AssessmentAttemptOperationsRow[]> {
  return apiRequest({
    url: `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/attempts`,
    method: 'GET',
  })
}

export function getAssessmentAttemptEvents(
  assessmentId: string, sessionId: string, attemptId: string,
): Promise<AssessmentAttemptEventRow[]> {
  return apiRequest({
    url: `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/attempts/${attemptId}/events`,
    method: 'GET',
  })
}

export function getAssessmentMarkingWorkspace(attemptId: string): Promise<AssessmentMarkingWorkspace> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/marking`,
    method: 'GET',
  })
}

export function markAssessmentAttemptQuestion(
  attemptId: string,
  data: { questionNumber: number; awardedMarks: number; reason: string },
): Promise<void> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/marks`,
    method: 'POST',
    data,
  })
}

export function submitAssessmentMarkingForModeration(attemptId: string): Promise<unknown> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/submit-moderation`,
    method: 'POST',
  })
}

export function returnAssessmentMarking(attemptId: string, reason: string): Promise<unknown> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/return-moderation`,
    method: 'POST',
    data: { reason },
  })
}

export function approveAssessmentResult(attemptId: string): Promise<unknown> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/approve`,
    method: 'POST',
  })
}

export function publishAssessmentResult(attemptId: string): Promise<unknown> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/publish`,
    method: 'POST',
  })
}

export function correctAssessmentResult(
  attemptId: string,
  data: { reason: string; correctedTotalAwarded?: number },
): Promise<unknown> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/correct`,
    method: 'POST',
    data,
  })
}

export function getAssessmentCbtTransferStatus(attemptId: string): Promise<AssessmentCbtTransferStatus> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/transfer-status`,
    method: 'GET',
  })
}

export function transferAssessmentCbtResult(attemptId: string): Promise<unknown> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/transfer`,
    method: 'POST',
  })
}

export function reconcileAssessmentCbtResult(
  attemptId: string, reason: string,
): Promise<unknown> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/reconcile-transfer`,
    method: 'POST',
    data: { reason },
  })
}

export function resetAssessmentAttempt(attemptId: string, reason: string): Promise<void> {
  return apiRequest({
    url: `/assessment-results/${attemptId}/reset`,
    method: 'POST',
    data: { reason },
  })
}

export function recordAssessmentIncident(
  assessmentId: string,
  sessionId: string,
  data: { candidateId?: string; attemptId?: string; incidentType: string; observedFacts: string; allegation?: string },
): Promise<AssessmentIncident> {
  return apiRequest({
    url: `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/incidents`,
    method: 'POST',
    data,
  })
}

export async function downloadAssessmentCsv(
  assessmentId: string, sessionId: string,
): Promise<void> {
  const response = await api.get<Blob>(
    `/assessment-operations/assessments/${assessmentId}/sessions/${sessionId}/exports/csv`,
    { responseType: 'blob' },
  )
  const url = URL.createObjectURL(response.data)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = `assessment-${assessmentId}-session-${sessionId}-analytics.csv`
  anchor.click()
  URL.revokeObjectURL(url)
}
