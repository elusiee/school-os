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

export const recordGateDeparture = (data: GateMovementRequest) =>
  apiRequest<GateEventResponse>({ url: '/gate/departures', method: 'POST', data })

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

export const useRecordGateDeparture = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (data: GateMovementRequest) => recordGateDeparture(data),
    onSuccess: () => {
      qc.invalidateQueries({ predicate: (q) => Array.isArray(q.queryKey) && q.queryKey[0] === 'gate' })
    },
  })
}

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
}

const PARENT_GATE_KEYS = {
  all: ['parent-gate'] as const,
  summary: (studentId: string) => ['parent-gate', studentId, 'summary'] as const,
  timeline: (studentId: string) => ['parent-gate', studentId, 'timeline'] as const,
  authorizations: (studentId: string) => ['parent-gate', studentId, 'authorizations'] as const,
  photo: (studentId: string) => ['parent-gate', studentId, 'photo'] as const,
}

const parentGateBase = (studentId: string) => `/parents/me/gate/children/${encodeURIComponent(studentId)}`

export const getParentGateSummary = (studentId: string) =>
  apiRequest<ParentGateSummary>({ url: `${parentGateBase(studentId)}/summary`, method: 'GET' })

export const getParentGateTimeline = (studentId: string) =>
  apiRequest<ParentGateTimelineItem[]>({ url: `${parentGateBase(studentId)}/timeline`, method: 'GET' })

export const getParentGateAuthorizations = (studentId: string) =>
  apiRequest<ParentGateAuthorization[]>({ url: `${parentGateBase(studentId)}/authorizations`, method: 'GET' })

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

export const useGetParentGateSummary = (studentId: string, enabled = true) =>
  useQuery({
    queryKey: PARENT_GATE_KEYS.summary(studentId),
    queryFn: () => getParentGateSummary(studentId),
    enabled: enabled && !!studentId,
    staleTime: 15_000,
  })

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

