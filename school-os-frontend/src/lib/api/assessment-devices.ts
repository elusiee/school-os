import { apiRequest } from './mutator'
import { useQuery } from '@tanstack/react-query'
import type {
  AssessmentCandidateCodeFormat, AssessmentComputerOperationalStatus, AssessmentDeviceLeaseStatus,
} from './assessment-device-types'
import type { AssessmentCandidateResponse } from './generated/model'

export interface AssignedAssessmentSession {
  assessmentId: string
  assessmentName: string
  sessionId: string
  subjectName?: string | null
  assessmentDate: string
  startTime: string
  endTime: string
  venueName?: string | null
  classSectionNames: string[]
}

export const myAssessmentInvigilationSessionsKey = ['assessment-invigilations', 'my-sessions'] as const

export function listMyAssessmentInvigilationSessions(): Promise<AssignedAssessmentSession[]> {
  return apiRequest<AssignedAssessmentSession[]>({
    url: '/assessment-invigilations/my-sessions',
    method: 'GET',
  })
}

export function useMyAssessmentInvigilationSessions(enabled = true) {
  return useQuery({
    queryKey: myAssessmentInvigilationSessionsKey,
    queryFn: listMyAssessmentInvigilationSessions,
    enabled,
    staleTime: 30_000,
  })
}

export function listAssignedInvigilatorCandidates(
  assessmentId: string,
  sessionId: string,
): Promise<AssessmentCandidateResponse[]> {
  return apiRequest<AssessmentCandidateResponse[]>({
    url: `/assessment-invigilations/assessments/${assessmentId}/sessions/${sessionId}/candidates`,
    method: 'GET',
  })
}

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
  codeFormat: AssessmentCandidateCodeFormat
  expiresAt: string
}

export interface AssessmentCandidateCodePolicy {
  format: AssessmentCandidateCodeFormat
  length: number
}

export function getAssessmentCandidateCodePolicy(): Promise<AssessmentCandidateCodePolicy> {
  return apiRequest<AssessmentCandidateCodePolicy>({
    url: '/assessment-computers/candidate-code-policy',
    method: 'GET',
  })
}

export function updateAssessmentCandidateCodePolicy(
  policy: AssessmentCandidateCodePolicy,
): Promise<AssessmentCandidateCodePolicy> {
  return apiRequest<AssessmentCandidateCodePolicy>({
    url: '/assessment-computers/candidate-code-policy',
    method: 'PUT',
    data: policy,
  })
}

export interface AssessmentCandidateAccess {
  sessionId: string
  candidateId: string
  expiresAt: string
  practiceMode: boolean
}

export interface AssessmentCheckInStatus {
  candidateId: string
  studentProfileId: string
  admissionNumber: string
  candidateName: string
  verificationStatus: 'CHECKED_IN' | 'NOT_CHECKED_IN'
  verificationMethod?: string | null
  checkedInAt?: string | null
  checkedInBy?: string | null
  manualReason?: string | null
  assessmentTaken: boolean
}

export interface AssessmentCandidateIdentityPreview {
  candidateId: string
  studentProfileId: string
  studentName: string
  admissionNumber: string
  className?: string | null
  armName?: string | null
  branchName?: string | null
  studentStatus: string
  profilePhotoAvailable: boolean
  assessmentName: string
  examinationType: string
  academicSessionName: string
  termName: string
  sittingDate: string
  startTime: string
  endTime: string
  venueName?: string | null
  deviceName?: string | null
  deviceCode?: string | null
  seatLabel?: string | null
  idCard: {
    cardVersion: number
    studentName: string
    admissionNumber: string
    branchName?: string | null
    classSectionName?: string | null
    schoolName: string
    schoolLogoAssetId?: string | null
    config: {
      layout: 'CLASSIC' | 'COMPACT'
      primaryColor: string
      accentColor: string
      showBranch: boolean
      showClass: boolean
      returnInstructions: string
    }
  }
}

export interface AssessmentDeviceHeartbeat {
  computerId: string
  computerCode: string
  displayName: string
  status: string
  leaseId?: string | null
  serverTime: string
  leaseStatus?: string | null
  sessionId?: string | null
  candidateId?: string | null
  practiceMode?: boolean | null
  attemptId?: string | null
  attemptStatus?: string | null
  recoveryRequired?: boolean
  recoveryMessage?: string | null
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

export function releaseAssessmentDeviceAssignment(
  assessmentId: string,
  sessionId: string,
  leaseId: string,
  reason: string,
): Promise<AssessmentDeviceLease> {
  return apiRequest<AssessmentDeviceLease>({
    url: `/assessment-computers/assessments/${assessmentId}/sessions/${sessionId}/leases/${leaseId}/release`,
    method: 'POST',
    data: { reason },
  })
}

export function listAssessmentCheckIns(assessmentId: string, sessionId: string): Promise<AssessmentCheckInStatus[]> {
  return apiRequest<AssessmentCheckInStatus[]>({
    url: `/assessments/${assessmentId}/sessions/${sessionId}/check-ins`,
    method: 'GET',
  })
}

export function previewAssessmentCandidateIdentity(
  assessmentId: string,
  sessionId: string,
  studentCardToken: string,
): Promise<AssessmentCandidateIdentityPreview> {
  return apiRequest<AssessmentCandidateIdentityPreview>({
    url: `/assessments/${assessmentId}/sessions/${sessionId}/check-ins/identity-preview`,
    method: 'POST',
    data: { studentCardToken },
  })
}

export function getAssessmentCandidateIdentityPhoto(
  assessmentId: string,
  sessionId: string,
  candidateId: string,
): Promise<Blob> {
  return apiRequest<Blob>({
    url: `/assessments/${assessmentId}/sessions/${sessionId}/check-ins/identity-preview/${candidateId}/photo`,
    method: 'GET',
    responseType: 'blob',
  })
}

export function rejectAssessmentCandidateIdentity(
  assessmentId: string,
  sessionId: string,
  candidateId: string,
): Promise<void> {
  return apiRequest<void>({
    url: `/assessments/${assessmentId}/sessions/${sessionId}/check-ins/identity-preview/rejections`,
    method: 'POST',
    data: { candidateId },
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

export function redeemKioskCandidateCredential(
  code: string,
  practiceMode: boolean,
): Promise<AssessmentCandidateAccess> {
  return apiRequest<AssessmentCandidateAccess>(
    {
      url: '/public/assessment-device-client/redeem',
      method: 'POST',
      data: { code, practiceMode },
      withCredentials: true,
    },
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

export function rescopeAssessmentKioskCredentials(): Promise<void> {
  return apiRequest<void>(
    { url: '/public/assessment-device-client/rescope', method: 'POST', withCredentials: true },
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
