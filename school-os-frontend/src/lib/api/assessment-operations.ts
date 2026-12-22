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
  reportedBy: string
  occurredAt: string
  resolvedAt?: string | null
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
