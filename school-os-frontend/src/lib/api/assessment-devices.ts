import { apiRequest } from './mutator'
import type { AssessmentComputerOperationalStatus, AssessmentDeviceLeaseStatus } from './assessment-device-types'

export interface AssessmentComputer {
  id: string
  venueId: string
  venueName: string
  code: string
  displayName: string
  seatLabel?: string | null
  operationalStatus: AssessmentComputerOperationalStatus
  liveStatus: string
  enrolled: boolean
  lastHeartbeatAt?: string | null
}

export interface AssessmentComputerStatus {
  computerId: string
  code: string
  displayName: string
  seatLabel?: string | null
  venueId: string
  venueName: string
  operationalStatus: AssessmentComputerOperationalStatus
  liveStatus: string
  leaseId?: string | null
  sessionId?: string | null
  assessmentName?: string | null
  candidateId?: string | null
  candidateName?: string | null
  admissionNumber?: string | null
  leaseStatus?: AssessmentDeviceLeaseStatus | null
  attemptStatus?: 'IN_PROGRESS' | 'SUBMITTED' | 'AUTO_SUBMITTED' | 'ABANDONED' | 'RESET' | null
  lastHeartbeatAt?: string | null
  available: boolean
}

export interface AssessmentDeviceLease {
  id: string
  computerId: string
  computerCode: string
  sessionId: string
  candidateId: string
  candidateName: string
  admissionNumber: string
  status: AssessmentDeviceLeaseStatus
  assignedAt: string
}

export interface AssessmentDeviceEnrollmentCode {
  computerId: string
  oneTimeEnrollmentCode: string
  expiresAt: string
}

export interface AssessmentDeviceRecovery {
  replacementComputerId: string
  studentCardToken: string
  reason: string
}

export interface AssessmentComputerStatusUpdate {
  status: AssessmentComputerOperationalStatus
  reason?: string
}

export interface AssessmentCandidateCredential {
  leaseId: string
  candidateId: string
  candidateName: string
  admissionNumber: string
  oneTimeCode: string
  expiresAt: string
}

export interface AssessmentCandidateAccess {
  sessionId: string
  candidateId: string
  expiresAt: string
}

export interface AssessmentCheckInStatus {
  candidateId: string
  studentProfileId: string
  admissionNumber: string
  candidateName: string
  verificationStatus: string
  verificationMethod: string
  checkedInAt: string
  checkedInBy: string
  manualReason?: string | null
}

export interface AssessmentDeviceHeartbeat {
  computerId: string
  computerCode: string
  displayName: string
  status: string
  leaseId?: string | null
  serverTime: string
}

export interface AssessmentDeviceCleanupPrepare {
  attemptId: string
  leaseId: string
  cleanupNonce: string
  expiresAt: string
}

export interface AssessmentComputerCreated {
  computer: AssessmentComputer
  oneTimeEnrollmentCode: string
  enrollmentExpiresAt: string
}

export function listAssessmentComputers(venueId: string): Promise<AssessmentComputer[]> {
  return apiRequest<AssessmentComputer[]>({ url: '/assessment-computers', method: 'GET', params: { venueId } })
}

export function createAssessmentComputer(data: {
  venueId: string
  code: string
  displayName: string
  seatLabel?: string
}): Promise<AssessmentComputerCreated> {
  return apiRequest<AssessmentComputerCreated>({ url: '/assessment-computers', method: 'POST', data })
}

export function rotateAssessmentDeviceEnrollmentCode(computerId: string): Promise<AssessmentDeviceEnrollmentCode> {
  return apiRequest<AssessmentDeviceEnrollmentCode>({ url: `/assessment-computers/${computerId}/enrollment-code`, method: 'POST' })
}

export function updateAssessmentComputerStatus(
  computerId: string,
  data: AssessmentComputerStatusUpdate,
): Promise<AssessmentComputer> {
  return apiRequest<AssessmentComputer>({
    url: `/assessment-computers/${computerId}/status`,
    method: 'PATCH',
    data,
  })
}

export function getAssessmentComputerStatus(assessmentId: string, sessionId: string): Promise<AssessmentComputerStatus[]> {
  return apiRequest<AssessmentComputerStatus[]>({
    url: `/assessment-computers/assessments/${assessmentId}/sessions/${sessionId}/status`,
    method: 'GET',
  })
}

export function assignAssessmentCandidate(
  assessmentId: string,
  sessionId: string,
  computerId: string,
  data: { candidateId: string; reason?: string },
): Promise<AssessmentDeviceLease> {
  return apiRequest<AssessmentDeviceLease>({
    url: `/assessment-computers/assessments/${assessmentId}/sessions/${sessionId}/computers/${computerId}/assignments`,
    method: 'POST',
    data,
  })
}

export function issueAssessmentCandidateCredential(
  assessmentId: string,
  sessionId: string,
  leaseId: string,
): Promise<AssessmentCandidateCredential> {
  return apiRequest<AssessmentCandidateCredential>({
    url: `/assessment-computers/assessments/${assessmentId}/sessions/${sessionId}/leases/${leaseId}/credential`,
    method: 'POST',
  })
}

export function recoverAssessmentAssignment(
  assessmentId: string,
  sessionId: string,
  leaseId: string,
  data: AssessmentDeviceRecovery,
): Promise<AssessmentDeviceLease> {
  return apiRequest<AssessmentDeviceLease>({
    url: `/assessment-computers/assessments/${assessmentId}/sessions/${sessionId}/leases/${leaseId}/recover`,
    method: 'POST',
    data,
  })
}

export function listAssessmentCheckIns(assessmentId: string, sessionId: string): Promise<AssessmentCheckInStatus[]> {
  return apiRequest<AssessmentCheckInStatus[]>({
    url: `/assessments/${assessmentId}/sessions/${sessionId}/check-ins`,
    method: 'GET',
  })
}

export function checkInAssessmentCandidate(
  assessmentId: string,
  sessionId: string,
  studentCardToken: string,
  visualConfirmed: boolean,
): Promise<unknown> {
  return apiRequest({
    url: `/assessments/${assessmentId}/sessions/${sessionId}/check-ins`,
    method: 'POST',
    data: { studentCardToken, visualConfirmed },
  })
}

export function manualCheckInAssessmentCandidate(
  assessmentId: string,
  sessionId: string,
  candidateId: string,
  reason: string,
): Promise<unknown> {
  return apiRequest({
    url: `/assessments/${assessmentId}/sessions/${sessionId}/check-ins/manual`,
    method: 'POST',
    data: { candidateId, reason },
  })
}

export function redeemKioskCandidateCredential(code: string): Promise<AssessmentCandidateAccess> {
  return apiRequest<AssessmentCandidateAccess>(
    { url: '/public/assessment-device-client/redeem', method: 'POST', data: { code }, withCredentials: true },
  )
}

export function enrollAssessmentKiosk(oneTimeCode: string): Promise<AssessmentComputer> {
  return apiRequest<AssessmentComputer>(
    { url: '/public/assessment-device-client/enroll', method: 'POST', data: { oneTimeCode }, withCredentials: true },
  )
}

export function assessmentKioskHeartbeat(): Promise<AssessmentDeviceHeartbeat> {
  return apiRequest<AssessmentDeviceHeartbeat>(
    { url: '/public/assessment-device-client/heartbeat', method: 'POST', withCredentials: true },
  )
}

export function prepareAssessmentKioskRelease(): Promise<AssessmentDeviceCleanupPrepare> {
  return apiRequest<AssessmentDeviceCleanupPrepare>(
    { url: '/public/assessment-device-client/release-preparation', method: 'POST', withCredentials: true },
  )
}

export function confirmAssessmentKioskCleanup(
  cleanupNonce: string, attemptId: string,
): Promise<AssessmentDeviceHeartbeat> {
  return apiRequest<AssessmentDeviceHeartbeat>(
    {
      url: '/public/assessment-device-client/release-confirmation',
      method: 'POST',
      data: { cleanupNonce, attemptId },
      withCredentials: true,
    },
  )
}
