export type AssessmentComputerOperationalStatus = 'ACTIVE' | 'MAINTENANCE' | 'RETIRED'

export type AssessmentDeviceLeaseStatus =
  | 'RESERVED'
  | 'CREDENTIAL_ISSUED'
  | 'CREDENTIAL_REDEEMED'
  | 'IN_USE'
  | 'SUBMITTED_PENDING_RELEASE'
  | 'RECOVERY_REQUIRED'
  | 'RELEASED'

export type AssessmentCandidateCodeFormat = 'ALPHANUMERIC' | 'NUMERIC'
