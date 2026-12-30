import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiRequest } from './mutator'

export type GateEventType = 'ARRIVAL' | 'DEPARTURE' | 'EXCEPTIONAL_RELEASE'
export type GateEventMethod = 'MANUAL' | 'QR' | 'CARD' | 'OTHER'
export type GateClassification = 'ON_TIME' | 'LATE' | 'EARLY_DEPARTURE'

export interface GateEventResponse {
  id?: string
  studentProfileId?: string
  firstName?: string | null
  lastName?: string | null
  admissionNumber?: string | null
  eventType?: string | null
  eventTime?: string | null
  recordedAt?: string | null
  gateLocationId?: string | null
  recordedByUserId?: string | null
  method?: string | null
  classification?: string | null
}

export interface GateCampusEntryResponse {
  studentProfileId?: string
  firstName?: string | null
  lastName?: string | null
  admissionNumber?: string | null
  eventType?: string | null
  eventTime?: string | null
  classification?: string | null
  presenceStatus?: string | null
  photoUrl?: string | null
  classSectionName?: string | null
  pickupVerificationRequired?: boolean
  effectivePickupRequired?: boolean
  ordinaryReleaseBlocked?: boolean
  policyEvaluationAvailable?: boolean
  policyExplanation?: string | null
}

export interface GateSettingsResponse {
  id?: string
  branchId?: string
  arrivalStartTime?: string | null
  expectedArrivalTime?: string | null
  gracePeriodMinutes?: number | null
  dismissalTime?: string | null
  earlyDepartureMinutes?: number | null
  pickupVerificationRequired?: boolean | null
  pickupCredentialTtlMinutes?: number | null
  pickupCredentialCodeLength?: number | null
  pickupCredentialSecretLength?: number | null
  collectorVerificationRequired?: boolean | null
  parentNotificationsEnabled?: boolean | null
  exceptionalReleasePolicy?: string | null
  schoolDayStartTime?: string | null
  schoolDayEndTime?: string | null
  isActive?: boolean | null
}

export interface GateSettingsUpdateRequest {
  arrivalStartTime?: string
  expectedArrivalTime?: string
  gracePeriodMinutes?: number
  dismissalTime?: string
  earlyDepartureMinutes?: number
  pickupVerificationRequired?: boolean
  pickupCredentialTtlMinutes?: number
  pickupCredentialCodeLength?: number
  pickupCredentialSecretLength?: number
  collectorVerificationRequired?: boolean
  parentNotificationsEnabled?: boolean
  exceptionalReleasePolicy?: string
  schoolDayStartTime?: string
  schoolDayEndTime?: string
  isActive?: boolean
}

export interface GateDashboardStatsResponse {
  eligibleStudents: number
  arrived: number
  notYetArrived: number
  lateArrivals: number
  currentlyOnCampus: number
  departed: number
  earlyDepartures: number
  pickupActivity: number
  exceptionalReleases: number
  currentlyOnCampusStudents: GateCampusEntryResponse[]
}

export interface GateActivityResponse {
  id?: string
  studentProfileId?: string
  firstName?: string | null
  lastName?: string | null
  admissionNumber?: string | null
  eventType?: string | null
  eventTime?: string | null
  recordedAt?: string | null
  gateLocationId?: string | null
  recordedByUserId?: string | null
  method?: string | null
  classification?: string | null
  classSectionName?: string | null
}

export interface GateActivityPage {
  content: GateActivityResponse[]
  page: { size?: number; number?: number; totalElements?: number; totalPages?: number }
}

export interface GateReportPage<T> {
  content: T[]
  page: { size?: number; number?: number; totalElements?: number; totalPages?: number }
}

export interface PickupReleaseReportRow {
  releaseId: string
  studentProfileId: string
  firstName?: string | null
  lastName?: string | null
  admissionNumber?: string | null
  classSectionName?: string | null
  releaseType: GateEventType
  status: 'COMPLETED' | 'EXCEPTIONAL'
  collectorName: string
  collectorRelationship?: string | null
  collectorVerificationMethod: string
  releaseMethod: string
  releaseTime: string
  gateLocationId?: string | null
  recordedByUserId?: string | null
}

export interface GateReconciliationItem {
  studentProfileId: string
  firstName?: string | null
  lastName?: string | null
  admissionNumber?: string | null
  classSectionName?: string | null
  lastArrivalAt: string
  gateLocationId?: string | null
}

export interface GateParentRelationshipCandidate {
  userId: string
  firstName: string
  lastName: string
}

export interface GateParentRelationshipReconciliation {
  studentProfileId: string
  firstName: string
  lastName: string
  admissionNumber?: string | null
  status: 'ZERO_PARENT_LINK' | 'MULTIPLE_PARENT_LINKS'
  candidates: GateParentRelationshipCandidate[]
}

export interface GatePickupReportParams {
  fromDate?: string
  toDate?: string
  page?: number
  size?: number
  status?: 'COMPLETED' | 'EXCEPTIONAL'
  classSectionId?: string
  search?: string
}

export interface GateReconciliationParams {
  date?: string
  page?: number
  size?: number
  search?: string
  classSectionId?: string
}

export interface GateMovementRequest {
  studentProfileId: string
  gateLocationId?: string | null
  method?: string | null
  notes?: string | null
}

export interface GateDismissalPreview {
  qrType: string
  studentProfileId: string
  studentName: string
  admissionNumber: string
  branchId: string
  branchName: string
  className: string
  classSectionName: string
  profilePhotoUrl: string | null
  cardVersion: number
  currentlyOnCampus: boolean
  decision: {
    allowed: boolean
    code: string
    explanation: string
  }
}

export interface GateDismissalConfirmRequest {
  token: string
  gateLocationId?: string
  notes?: string
}

export interface ManualStudentDepartureRequest {
  studentProfileId: string
  gateLocationId?: string
  reason: string
}

export interface StudentDismissalConfirmationResponse {
  recorded: boolean
  eventId: string
  decision: {
    allowed: boolean
    code: string
    explanation: string
  }
}

export interface DismissalTimeWindow {
  dayOfWeek: number
  startTime: string
  endTime: string
}

export interface DismissalEvaluation {
  allowed: boolean
  code: string
  explanation: string
}

export interface DismissalDecision {
  source?: string
  status?: string
  effectiveStartDate?: string | null
  effectiveEndDate?: string | null
  windows?: DismissalTimeWindow[]
  reason?: string | null
  decidedAt?: string | null
}

export interface DismissalSuspension {
  id?: string
  status?: string
  reason?: string | null
  suspendedBy?: string | null
  suspendedAt?: string | null
  suspendedThrough?: string | null
  reinstatedBy?: string | null
  reinstatedAt?: string | null
  reinstatementReason?: string | null
}

export interface DismissalHistoryItem {
  id: string
  source: string
  action: string
  actorUserId?: string | null
  reason?: string | null
  beforeState?: Record<string, unknown> | null
  afterState?: Record<string, unknown> | null
  recordedAt: string
}

export interface GateDismissalPolicyResponse {
  branchId: string
  branchName: string
  timeZone: string
  pickupVerificationRequired: boolean
  selfDismissalEnabled: boolean
  parentManagementEnabled: boolean
  schoolManagementEnabled: boolean
  minimumAge?: number | null
  maximumAge?: number | null
  eligibleClassIds: string[]
  eligibleClasses: Array<{ classId: string; className: string }>
  windows: DismissalTimeWindow[]
}

export interface GateDismissalPolicyUpdateRequest {
  selfDismissalEnabled: boolean
  parentManagementEnabled: boolean
  schoolManagementEnabled: boolean
  minimumAge?: number | null
  maximumAge?: number | null
  eligibleClassIds: string[]
  windows: DismissalTimeWindow[]
}

export type GatePolicyTargetType = 'WHOLE_SCHOOL' | 'BRANCH' | 'CLASS' | 'SECTION' | 'STUDENT' | 'GUARDIAN' | 'AGE_RANGE'

export interface GatePolicyTargetRequest {
  targetType: GatePolicyTargetType
  targetId?: string
  minimumAge?: number
  maximumAge?: number
}

export interface GateDismissalRestrictionRequest {
  reason: string
  active?: boolean
  effectiveStartDate?: string
  effectiveEndDate?: string
  expression: Record<string, unknown>
  targets: GatePolicyTargetRequest[]
}

export interface GateDismissalRestrictionResponse {
  id: string
  scope: 'WHOLE_SCHOOL' | 'BRANCH'
  status: string
  effectiveStartDate?: string
  effectiveEndDate?: string
  expression: Record<string, unknown>
  targets: GatePolicyTargetRequest[]
  reason?: string
}

export interface GateDismissalRestrictionPreviewRequest {
  studentProfileId: string
  expression: Record<string, unknown>
  effectiveStartDate?: string
  effectiveEndDate?: string
}

export interface GateDismissalRestrictionPreviewResponse {
  studentProfileId: string
  studentName: string
  matches: boolean
  evaluatedAt: string
  explanation: string
}

export interface ParentDismissalAuthorizationResponse {
  studentProfileId: string
  studentName: string
  className: string
  branchPolicy: GateDismissalPolicyResponse
  parentDecision?: DismissalDecision | null
  schoolDecision?: DismissalDecision | null
  suspension?: DismissalSuspension | null
  effectiveDecision: DismissalEvaluation
  history: DismissalHistoryItem[]
}

export interface ParentDismissalAuthorizationUpdateRequest {
  enabled: boolean
  effectiveStartDate?: string | null
  effectiveEndDate?: string | null
  windows: DismissalTimeWindow[]
}

export interface ParentPickupPreferenceRequest {
  operationId?: string
  enabled: boolean
  studentIds: string[]
  reason: string
  effectiveStartDate?: string | null
  effectiveEndDate?: string | null
  expression: Record<string, unknown>
}

export interface ParentPickupPreferenceRule {
  ruleId: string
  reason?: string | null
  effectiveStartDate?: string | null
  effectiveEndDate?: string | null
  expression: Record<string, unknown>
}

export interface ParentPickupPreferencesResponse {
  children: Array<{
    studentProfileId: string
    pickupRequired: boolean
    canManage: boolean
    rules: ParentPickupPreferenceRule[]
    effectivePickupRequired: boolean
    policyEvaluationAvailable: boolean
    ordinaryReleaseBlocked: boolean
    policyExplanation: string
    schoolRestrictionReason?: string | null
  }>
}

export interface StudentPickupRequirementResponse {
  required: boolean
  ruleId: string | null
  effectiveStartDate: string | null
  effectiveEndDate: string | null
  reason: string | null
  effectivePickupRequired: boolean
  policyEvaluationAvailable: boolean
  ordinaryReleaseBlocked: boolean
  policyExplanation: string
}

export interface StudentPickupRequirementUpdateRequest {
  required: boolean
  reason: string
}

export interface StudentDismissalAuthorizationResponse {
  studentProfileId: string
  studentName: string
  admissionNumber: string
  branchId: string
  branchName: string
  className: string
  classSectionName: string
  profilePhotoUrl?: string | null
  parentDecision?: DismissalDecision | null
  schoolDecision?: DismissalDecision | null
  suspension?: DismissalSuspension | null
  effectiveDecision: DismissalEvaluation
  history: DismissalHistoryItem[]
}

export interface SchoolDismissalAuthorizationUpdateRequest {
  status: 'ENABLED' | 'DISABLED' | 'REVOKED'
  effectiveStartDate?: string | null
  effectiveEndDate?: string | null
  windows: DismissalTimeWindow[]
  reason: string
}

export interface StudentDismissalSuspensionRequest {
  reason: string
  suspendedThrough?: string | null
}

export interface StudentDismissalReinstatementRequest {
  reason: string
}

export interface CampusParams {
  page?: number
  size?: number
  search?: string
  classSectionId?: string
  date?: string
}

export interface GateActivityParams {
  branchId?: string
  from?: string
  to?: string
  page?: number
  size?: number
  eventType?: string
  method?: string
  studentId?: string
  classification?: string
  classSectionId?: string
  search?: string
}

export const GATE_KEYS = {
  all: ['gate'] as const,
  campus: (params: CampusParams = {}) => ['gate', 'campus', params] as const,
  dashboard: (branchId?: string, date?: string) => ['gate', 'dashboard', branchId ?? 'default', date ?? 'today'] as const,
  activity: (params: GateActivityParams = {}) => ['gate', 'activity', params] as const,
  pickupReport: (params: GatePickupReportParams = {}) => ['gate', 'reports', 'pickups', params] as const,
  reconciliation: (params: GateReconciliationParams = {}) => ['gate', 'reports', 'reconciliation', params] as const,
  lateArrivals: (branchId?: string, date?: string) => ['gate', 'late-arrivals', branchId ?? 'default', date ?? 'today'] as const,
  settings: (branchId: string) => ['gate', 'settings', branchId] as const,
  dismissalPolicy: (branchId: string) => ['gate', 'dismissal-policy', branchId] as const,
  studentDismissal: (studentId: string) => ['gate', 'student-dismissal', studentId] as const,
}

export const listGateCampus = (params: CampusParams = {}) =>
  apiRequest<GateCampusEntryResponse[]>({ url: '/gate/campus', method: 'GET', params })

export const getGateSettings = (branchId: string) =>
  apiRequest<GateSettingsResponse>({ url: '/gate/settings', method: 'GET', params: { branchId } })

export const updateGateSettings = (branchId: string, data: GateSettingsUpdateRequest) =>
  apiRequest<GateSettingsResponse>({ url: `/gate/settings/${branchId}`, method: 'PATCH', data })

export const getGateDashboard = (branchId?: string, date?: string) =>
  apiRequest<GateDashboardStatsResponse>({
    url: '/gate/dashboard',
    method: 'GET',
    params: branchId || date ? { ...(branchId ? { branchId } : {}), ...(date ? { date } : {}) } : {},
  })

export const getGateActivity = (params: GateActivityParams = {}) =>
  apiRequest<GateActivityPage>({ url: '/gate/activity', method: 'GET', params })

export const getGatePickupReport = (params: GatePickupReportParams = {}) =>
  apiRequest<GateReportPage<PickupReleaseReportRow>>({ url: '/gate/reports/pickups', method: 'GET', params })

export const getGateReconciliation = (params: GateReconciliationParams = {}) =>
  apiRequest<GateReportPage<GateReconciliationItem>>({ url: '/gate/reports/reconciliation', method: 'GET', params })

export const getLateArrivals = (branchId?: string, date?: string) =>
  apiRequest<GateEventResponse[]>({
    url: '/gate/late-arrivals',
    method: 'GET',
    params: branchId || date ? { ...(branchId ? { branchId } : {}), ...(date ? { date } : {}) } : {},
  })

export const recordGateArrival = (data: GateMovementRequest) =>
  apiRequest<GateEventResponse>({ url: '/gate/arrivals', method: 'POST', data })

export const previewGateDismissal = (token: string) =>
  apiRequest<GateDismissalPreview>({ url: '/gate/dismissals/preview', method: 'POST', data: { token } })

export const confirmGateDismissal = (data: GateDismissalConfirmRequest) =>
  apiRequest<GateEventResponse>({ url: '/gate/dismissals/confirm', method: 'POST', data })

export const confirmManualGateDeparture = (data: ManualStudentDepartureRequest) =>
  apiRequest<StudentDismissalConfirmationResponse>({
    url: '/gate/dismissals/manual-confirm',
    method: 'POST',
    data,
  })

export const getGateDismissalStudentPhoto = (studentId: string) =>
  apiRequest<Blob>({
    url: `/gate/dismissals/students/${encodeURIComponent(studentId)}/photo`,
    method: 'GET',
    responseType: 'blob',
    headers: { 'Cache-Control': 'no-store', Pragma: 'no-cache' },
  })

export const useListGateCampus = (params: CampusParams = {}, enabled = true) =>
  useQuery({
    queryKey: GATE_KEYS.campus(params),
    queryFn: () => listGateCampus(params),
    enabled,
  })

export const useGetGateSettings = (branchId: string, enabled = true) =>
  useQuery({
    queryKey: GATE_KEYS.settings(branchId),
    queryFn: () => getGateSettings(branchId),
    enabled,
  })

export const useUpdateGateSettings = (branchId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: GateSettingsUpdateRequest) => updateGateSettings(branchId, data),
    onSuccess: () => {
      qc.invalidateQueries({ predicate: (q) => Array.isArray(q.queryKey) && q.queryKey[0] === 'gate' })
    },
  })
}

export const useGetGateDashboard = (branchId?: string, date?: string, enabled = true) =>
  useQuery({
    queryKey: GATE_KEYS.dashboard(branchId, date),
    queryFn: () => getGateDashboard(branchId, date),
    enabled,
  })

export const useGetGateActivity = (params: GateActivityParams = {}, enabled = true) =>
  useQuery({
    queryKey: GATE_KEYS.activity(params),
    queryFn: () => getGateActivity(params),
    enabled,
  })

export const useGetGatePickupReport = (params: GatePickupReportParams = {}, enabled = true) =>
  useQuery({
    queryKey: GATE_KEYS.pickupReport(params),
    queryFn: () => getGatePickupReport(params),
    enabled,
  })

export const useGetGateReconciliation = (params: GateReconciliationParams = {}, enabled = true) =>
  useQuery({
    queryKey: GATE_KEYS.reconciliation(params),
    queryFn: () => getGateReconciliation(params),
    enabled,
  })

export const useGetLateArrivals = (branchId?: string, date?: string, enabled = true) =>
  useQuery({
    queryKey: GATE_KEYS.lateArrivals(branchId, date),
    queryFn: () => getLateArrivals(branchId, date),
    enabled,
  })

export const useRecordGateArrival = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: GateMovementRequest) => recordGateArrival(data),
    onSuccess: () => {
      qc.invalidateQueries({ predicate: (q) => Array.isArray(q.queryKey) && q.queryKey[0] === 'gate' })
    },
  })
}

export const usePreviewGateDismissal = () =>
  useMutation({ mutationFn: (token: string) => previewGateDismissal(token) })

export const useConfirmGateDismissal = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: GateDismissalConfirmRequest) => confirmGateDismissal(data),
    onSuccess: () => {
      qc.invalidateQueries({ predicate: (q) => Array.isArray(q.queryKey) && q.queryKey[0] === 'gate' })
    },
  })
}

export const useConfirmManualGateDeparture = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: ManualStudentDepartureRequest) => confirmManualGateDeparture(data),
    onSuccess: () => {
      qc.invalidateQueries({ predicate: (q) => Array.isArray(q.queryKey) && q.queryKey[0] === 'gate' })
    },
  })
}

export const useGetGateDismissalStudentPhoto = () =>
  useMutation({ mutationFn: (studentId: string) => getGateDismissalStudentPhoto(studentId) })

export interface PickupAuthorizeRequest {
  studentProfileId: string
  authorizationType?: string | null
  collectorName?: string | null
  collectorRelationship?: string | null
  collectorPhone?: string | null
  validDays?: number | null
}

export interface PickupVerifyCredentialRequest {
  credentialId: string
  secret: string
}

export interface PickupReleaseRequest {
  credentialId: string
  secret: string
  releaseMethod: string
  collectorId: string
  collectorName?: string | null
  collectorVerificationMethod?: string | null
  notes?: string | null
}

export interface PickupExceptionalReleaseRequest {
  authorizationId: string
  collectorId: string
  collectorName: string
  collectorVerificationMethod: string
  reason: string
}

export interface PickupAuthorizationResponse {
  authorizationId?: string
  studentProfileId?: string
  parentUserId?: string
  authorizationType?: string | null
  collectorName?: string | null
  collectorRelationship?: string | null
  collectorPhone?: string | null
  status?: string | null
  validFrom?: string | null
  expiresAt?: string | null
  createdAt?: string | null
  credentialCode?: string | null
  credentialSecret?: string | null
  authorizedCollectorId?: string | null
}

export interface PickupCredentialResponse {
  credentialId?: string
  credentialType?: string | null
  status?: string | null
  expiresAt?: string | null
  usedAt?: string | null
  attempts?: number | null
  studentProfileId?: string | null
  studentName?: string | null
  admissionNumber?: string | null
  collectorName?: string | null
  collectorRelationship?: string | null
  classSectionName?: string | null
  authorizationId?: string | null
  authorizedCollectorId?: string | null
}

export interface PickupReleaseResponse {
  releaseId?: string
  gateEventId?: string
  authorizationId?: string
  status?: string | null
  releaseMethod?: string | null
  releaseTime?: string | null
}

export const authorizePickup = (data: PickupAuthorizeRequest) =>
  apiRequest<PickupAuthorizationResponse>({ url: '/gate/pickups/authorize', method: 'POST', data })

export const verifyPickupCredential = (data: PickupVerifyCredentialRequest) =>
  apiRequest<PickupCredentialResponse>({ url: '/gate/pickups/verify', method: 'POST', data })

export const getVerifiedPickupStudentPhoto = (data: PickupVerifyCredentialRequest) =>
  apiRequest<Blob>({ url: '/gate/pickups/student-photo', method: 'POST', data, responseType: 'blob' })

export const releasePickup = (data: PickupReleaseRequest) =>
  apiRequest<PickupReleaseResponse>({ url: '/gate/pickups/release', method: 'POST', data })

export const exceptionalReleasePickup = (data: PickupExceptionalReleaseRequest) =>
  apiRequest<PickupReleaseResponse>({ url: '/gate/pickups/exceptional-release', method: 'POST', data })

export const useAuthorizePickup = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: PickupAuthorizeRequest) => authorizePickup(data),
    onSuccess: () => {
      qc.invalidateQueries({ predicate: (q) => Array.isArray(q.queryKey) && q.queryKey[0] === 'gate' })
    },
  })
}

export const useVerifyPickupCredential = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: PickupVerifyCredentialRequest) => verifyPickupCredential(data),
    onSuccess: () => {
      qc.invalidateQueries({ predicate: (q) => Array.isArray(q.queryKey) && q.queryKey[0] === 'gate' })
    },
  })
}

export const useGetVerifiedPickupStudentPhoto = () => useMutation({
  mutationFn: (data: PickupVerifyCredentialRequest) => getVerifiedPickupStudentPhoto(data),
})

export const useReleasePickup = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: PickupReleaseRequest) => releasePickup(data),
    onSuccess: () => {
      qc.invalidateQueries({ predicate: (q) => Array.isArray(q.queryKey) && q.queryKey[0] === 'gate' })
    },
  })
}

export const useExceptionalReleasePickup = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: PickupExceptionalReleaseRequest) => exceptionalReleasePickup(data),
    onSuccess: () => {
      qc.invalidateQueries({ predicate: (q) => Array.isArray(q.queryKey) && q.queryKey[0] === 'gate' })
    },
  })
}

export interface ParentGateSummary {
  studentProfileId: string
  firstName: string
  lastName: string
  admissionNumber: string
  classSectionName?: string | null
  branchName?: string | null
  presenceStatus: 'INSIDE' | 'OUTSIDE'
  arrivalAt?: string | null
  departureAt?: string | null
  arrivalClassification?: string | null
  lastMovementAt?: string | null
  branchTimezone?: string | null
  photoUrl?: string | null
}

export interface ParentGateTimelineItem {
  id: string
  eventType: string
  eventTime: string
  status?: string | null
  classification?: string | null
  collectorName?: string | null
  collectorRelationship?: string | null
}

export interface ParentGateAuthorization {
  authorizationId: string
  studentProfileId: string
  authorizationType: string
  collectorName: string
  collectorRelationship?: string | null
  collectorPhone?: string | null
  status: string
  validFrom: string
  expiresAt: string
  createdAt: string
  cancelledAt?: string | null
  credentialAvailable: boolean
}

export interface ParentPickupCredentialResponse {
  credentialCode: string
  credentialSecret: string
  expiresAt: string
}

const PARENT_GATE_KEYS = {
  all: ['parent-gate'] as const,
  summary: (studentId: string) => ['parent-gate', studentId, 'summary'] as const,
  timeline: (studentId: string) => ['parent-gate', studentId, 'timeline'] as const,
  authorizations: (studentId: string) => ['parent-gate', studentId, 'authorizations'] as const,
  photo: (studentId: string) => ['parent-gate', studentId, 'photo'] as const,
  dismissalAuthorization: (studentId: string) => ['parent-gate', studentId, 'dismissal-authorization'] as const,
}

const parentGateBase = (studentId: string) => `/parents/me/gate/children/${encodeURIComponent(studentId)}`

export const getParentGateSummary = (studentId: string) =>
  apiRequest<ParentGateSummary>({ url: `${parentGateBase(studentId)}/summary`, method: 'GET' })

export const getParentDismissalAuthorization = (studentId: string) =>
  apiRequest<ParentDismissalAuthorizationResponse>({
    url: `${parentGateBase(studentId)}/dismissal-authorization`,
    method: 'GET',
  })

export const updateParentDismissalAuthorization = (
  studentId: string,
  data: ParentDismissalAuthorizationUpdateRequest,
) =>
  apiRequest<ParentDismissalAuthorizationResponse>({
    url: `${parentGateBase(studentId)}/dismissal-authorization`,
    method: 'PUT',
    data,
  })

export const getGateDismissalPolicy = (branchId: string) =>
  apiRequest<GateDismissalPolicyResponse>({
    url: `/gate/settings/${encodeURIComponent(branchId)}/dismissal-policy`,
    method: 'GET',
  })

export const updateGateDismissalPolicy = (branchId: string, data: GateDismissalPolicyUpdateRequest) =>
  apiRequest<GateDismissalPolicyResponse>({
    url: `/gate/settings/${encodeURIComponent(branchId)}/dismissal-policy`,
    method: 'PUT',
    data,
  })

export const listGateDismissalRestrictions = () =>
  apiRequest<GateDismissalRestrictionResponse[]>({
    url: '/gate/dismissal-restrictions',
    method: 'GET',
  })

export const listGateParentRelationshipReconciliations = (page = 0, size = 20) =>
  apiRequest<GateReportPage<GateParentRelationshipReconciliation>>({
    url: '/gate/parent-reconciliations',
    method: 'GET',
    params: { page, size },
  })

export const resolveGateParentRelationship = (
  studentId: string,
  resolvedParentUserId: string,
  reason: string,
) =>
  apiRequest<void>({
    url: `/gate/students/${encodeURIComponent(studentId)}/parent-reconciliation/resolve`,
    method: 'POST',
    data: { resolvedParentUserId, reason },
  })

export const previewGateDismissalRestriction = (data: GateDismissalRestrictionPreviewRequest) =>
  apiRequest<GateDismissalRestrictionPreviewResponse>({
    url: '/gate/dismissal-restrictions/preview',
    method: 'POST',
    data,
  })

export const createGateDismissalRestriction = (data: GateDismissalRestrictionRequest) =>
  apiRequest<string>({
    url: '/gate/dismissal-restrictions',
    method: 'POST',
    data,
  })

export const updateGateDismissalRestriction = (ruleId: string, data: GateDismissalRestrictionRequest) =>
  apiRequest<string>({
    url: `/gate/dismissal-restrictions/${encodeURIComponent(ruleId)}`,
    method: 'PUT',
    data,
  })

export const disableGateDismissalRestriction = (ruleId: string, reason: string) =>
  apiRequest<void>({
    url: `/gate/dismissal-restrictions/${encodeURIComponent(ruleId)}/disable`,
    method: 'POST',
    data: { reason },
  })

const studentDismissalBase = (studentId: string) =>
  `/gate/students/${encodeURIComponent(studentId)}/dismissal-authorization`

export const getStudentDismissalAuthorization = (studentId: string) =>
  apiRequest<StudentDismissalAuthorizationResponse>({
    url: studentDismissalBase(studentId),
    method: 'GET',
  })

export const updateStudentDismissalAuthorization = (
  studentId: string,
  data: SchoolDismissalAuthorizationUpdateRequest,
) =>
  apiRequest<StudentDismissalAuthorizationResponse>({
    url: studentDismissalBase(studentId),
    method: 'PUT',
    data,
  })

export const suspendStudentDismissal = (studentId: string, data: StudentDismissalSuspensionRequest) =>
  apiRequest<StudentDismissalAuthorizationResponse>({
    url: `${studentDismissalBase(studentId)}/suspend`,
    method: 'POST',
    data,
  })

export const reinstateStudentDismissal = (studentId: string, data: StudentDismissalReinstatementRequest) =>
  apiRequest<StudentDismissalAuthorizationResponse>({
    url: `${studentDismissalBase(studentId)}/reinstate`,
    method: 'POST',
    data,
  })

export const getParentGateTimeline = (studentId: string) =>
  apiRequest<ParentGateTimelineItem[]>({ url: `${parentGateBase(studentId)}/timeline`, method: 'GET' })

export const getParentGateAuthorizations = (studentId: string) =>
  apiRequest<ParentGateAuthorization[]>({ url: `${parentGateBase(studentId)}/authorizations`, method: 'GET' })

export const getParentPickupCredential = (studentId: string, authorizationId: string) =>
  apiRequest<ParentPickupCredentialResponse>({
    url: `${parentGateBase(studentId)}/authorizations/${encodeURIComponent(authorizationId)}/credential`,
    method: 'GET',
  })

export const getParentGatePhoto = (studentId: string) =>
  apiRequest<Blob>({ url: `${parentGateBase(studentId)}/photo`, method: 'GET', responseType: 'blob' })

export const getGateCampusPhoto = (studentId: string) =>
  apiRequest<Blob>({
    url: `/gate/campus/${encodeURIComponent(studentId)}/photo`,
    method: 'GET',
    responseType: 'blob',
  })

export const authorizeParentPickup = (studentId: string, data: PickupAuthorizeRequest) =>
  apiRequest<PickupAuthorizationResponse>({
    url: `${parentGateBase(studentId)}/authorizations`,
    method: 'POST',
    data: { ...data, studentProfileId: studentId },
  })

export const cancelParentPickupAuthorization = (authorizationId: string) =>
  apiRequest<void>({
    url: `/parents/me/gate/authorizations/${encodeURIComponent(authorizationId)}/cancel`,
    method: 'POST',
  })

export const updateParentPickupPreferences = (data: ParentPickupPreferenceRequest) =>
  apiRequest<string>({
    url: '/parents/me/gate/pickup-preferences',
    method: 'PUT',
    data,
  })

export const getStudentPickupRequirement = (studentId: string) =>
  apiRequest<StudentPickupRequirementResponse>({
    url: `/gate/students/${encodeURIComponent(studentId)}/pickup-requirement`,
    method: 'GET',
  })

export const updateStudentPickupRequirement = (
  studentId: string,
  data: StudentPickupRequirementUpdateRequest,
) =>
  apiRequest<string | null>({
    url: `/gate/students/${encodeURIComponent(studentId)}/pickup-requirement`,
    method: 'PUT',
    data,
  })

export const getParentPickupPreferences = () =>
  apiRequest<ParentPickupPreferencesResponse>({
    url: '/parents/me/gate/pickup-preferences',
    method: 'GET',
  })

export const useGetParentGateSummary = (studentId: string, enabled = true) =>
  useQuery({
    queryKey: PARENT_GATE_KEYS.summary(studentId),
    queryFn: () => getParentGateSummary(studentId),
    enabled: enabled && !!studentId,
    staleTime: 15_000,
  })

export const useGetParentDismissalAuthorization = (studentId: string, enabled = true) =>
  useQuery({
    queryKey: PARENT_GATE_KEYS.dismissalAuthorization(studentId),
    queryFn: () => getParentDismissalAuthorization(studentId),
    enabled: enabled && !!studentId,
    staleTime: 15_000,
  })

export const useUpdateParentDismissalAuthorization = (studentId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: ParentDismissalAuthorizationUpdateRequest) => updateParentDismissalAuthorization(studentId, data),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: PARENT_GATE_KEYS.dismissalAuthorization(studentId) })
      qc.invalidateQueries({ queryKey: PARENT_GATE_KEYS.all })
    },
  })
}

export const useGetGateDismissalPolicy = (branchId: string, enabled = true) =>
  useQuery({
    queryKey: GATE_KEYS.dismissalPolicy(branchId),
    queryFn: () => getGateDismissalPolicy(branchId),
    enabled: enabled && !!branchId,
    staleTime: 30_000,
  })

export const useUpdateGateDismissalPolicy = (branchId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: GateDismissalPolicyUpdateRequest) => updateGateDismissalPolicy(branchId, data),
    onSuccess: () => qc.invalidateQueries({ queryKey: GATE_KEYS.dismissalPolicy(branchId) }),
  })
}

export const useGetStudentDismissalAuthorization = (studentId: string, enabled = true) =>
  useQuery({
    queryKey: GATE_KEYS.studentDismissal(studentId),
    queryFn: () => getStudentDismissalAuthorization(studentId),
    enabled: enabled && !!studentId,
    staleTime: 15_000,
  })

export const useUpdateStudentDismissalAuthorization = (studentId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: SchoolDismissalAuthorizationUpdateRequest) =>
      updateStudentDismissalAuthorization(studentId, data),
    onSuccess: () => qc.invalidateQueries({ queryKey: GATE_KEYS.studentDismissal(studentId) }),
  })
}

export const useSuspendStudentDismissal = (studentId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: StudentDismissalSuspensionRequest) => suspendStudentDismissal(studentId, data),
    onSuccess: () => qc.invalidateQueries({ queryKey: GATE_KEYS.studentDismissal(studentId) }),
  })
}

export const useReinstateStudentDismissal = (studentId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: StudentDismissalReinstatementRequest) =>
      reinstateStudentDismissal(studentId, data),
    onSuccess: () => qc.invalidateQueries({ queryKey: GATE_KEYS.studentDismissal(studentId) }),
  })
}

export const useGetParentGateTimeline = (studentId: string, enabled = true) =>
  useQuery({
    queryKey: PARENT_GATE_KEYS.timeline(studentId),
    queryFn: () => getParentGateTimeline(studentId),
    enabled: enabled && !!studentId,
    staleTime: 15_000,
  })

export const useGetParentGateAuthorizations = (studentId: string, enabled = true) =>
  useQuery({
    queryKey: PARENT_GATE_KEYS.authorizations(studentId),
    queryFn: () => getParentGateAuthorizations(studentId),
    enabled: enabled && !!studentId,
    staleTime: 15_000,
    refetchInterval: (query) => query.state.data?.some((authorization) => authorization.credentialAvailable)
      ? 10_000
      : false,
  })

export const useGetParentGatePhoto = (studentId: string, enabled = true) =>
  useQuery({
    queryKey: PARENT_GATE_KEYS.photo(studentId),
    queryFn: () => getParentGatePhoto(studentId),
    enabled: enabled && !!studentId,
    staleTime: 60_000,
  })

export const useGetGateCampusPhoto = (studentId: string, enabled = true) =>
  useQuery({
    queryKey: ['gate', 'campus', studentId, 'photo'],
    queryFn: () => getGateCampusPhoto(studentId),
    enabled: enabled && !!studentId,
    staleTime: 60_000,
  })

export const useCancelParentPickupAuthorization = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (authorizationId: string) => cancelParentPickupAuthorization(authorizationId),
    onSuccess: () => qc.invalidateQueries({ queryKey: PARENT_GATE_KEYS.all }),
  })
}

