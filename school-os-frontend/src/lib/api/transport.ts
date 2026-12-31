import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'

export type OwnershipMode = 'SCHOOL_OWNED' | 'CONTRACTED'
export type ProviderStatus = 'ACTIVE' | 'SUSPENDED' | 'INACTIVE' | 'ENDED'
export type ContractStatus = 'DRAFT' | 'ACTIVE' | 'SUSPENDED' | 'EXPIRED' | 'TERMINATED'
export type VehicleOwnershipType = 'SCHOOL_OWNED' | 'PROVIDER_OWNED'
export type VehicleType = 'BUS' | 'MINIBUS' | 'COASTER' | 'VAN' | 'CAR' | 'ACCESSIBLE_VAN' | 'OTHER'
export type VehicleStatus = 'ACTIVE' | 'MAINTENANCE' | 'OUT_OF_SERVICE' | 'RETIRED'
export type StaffRoleType = 'DRIVER' | 'ATTENDANT' | 'DUAL_DRIVER_ATTENDANT'
export type EmploymentType = 'SCHOOL_EMPLOYED' | 'CONTRACTED'
export type TransportStaffStatus = 'ACTIVE' | 'SUSPENDED' | 'INACTIVE' | 'TERMINATED'
export type StaffAssignmentRole = 'PRIMARY_DRIVER' | 'RELIEF_DRIVER' | 'ATTENDANT' | 'RELIEF_ATTENDANT'
export type GpsDeviceType = 'DEDICATED_TRACKER' | 'DRIVER_PHONE_APP'
export type GpsDeviceStatus = 'REGISTERED' | 'ACTIVE' | 'INACTIVE' | 'REVOKED' | 'RETIRED'

export interface TransportSummary {
  branchId: string
  providers: number
  activeContracts: number
  vehicles: number
  activeVehicles: number
  unavailableVehicles: number
  activeStaffProfiles: number
  activeStaffAssignments: number
  registeredGpsDevices: number
}

export interface TransportProvider {
  id: string
  code: string
  name: string
  ownershipMode: OwnershipMode
  status: ProviderStatus
  contactName: string | null
  contactEmail: string | null
  contactPhone: string | null
  address: string | null
  registrationRef: string | null
  notes: string | null
  createdAt: string
}

export interface TransportContract {
  id: string
  branchId: string | null
  providerId: string
  contractReference: string
  title: string
  status: ContractStatus
  effectiveFrom: string
  effectiveTo: string | null
  renewalDate: string | null
  renewalNoticeDays: number | null
  serviceScopeNotes: string | null
  documentAttachmentId: string | null
  createdAt: string
}

export interface TransportVehicle {
  id: string
  homeBranchId: string
  ownershipType: VehicleOwnershipType
  providerId: string | null
  registrationNumber: string
  fleetCode: string | null
  vinOrChassis: string | null
  make: string | null
  model: string | null
  modelYear: number | null
  vehicleType: VehicleType
  seatingCapacity: number
  accessible: boolean
  fuelType: string | null
  status: VehicleStatus
  notes: string | null
  createdAt: string
}

export interface TransportInspection {
  id: string
  vehicleId: string
  inspectionType: string
  result: 'PASS' | 'PASS_WITH_ADVISORY' | 'FAIL'
  inspectedAt: string
  odometerKm: number | null
  nextDueDate: string | null
  blocksOperation: boolean
  findings: string | null
}

export interface TransportMaintenance {
  id: string
  vehicleId: string
  maintenanceType: string
  severity: string
  status: 'REPORTED' | 'SCHEDULED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'
  blocksOperation: boolean
  clearedForUse: boolean
  summary: string
  scheduledDate: string | null
  createdAt: string
}

export interface TransportStaffProfile {
  id: string
  userId: string
  userDisplayName: string
  homeBranchId: string
  staffRoleType: StaffRoleType
  employmentType: EmploymentType
  providerId: string | null
  status: TransportStaffStatus
  userActive: boolean
  employeeReference: string | null
  createdAt: string
}

export interface TransportStaffAssignment {
  id: string
  branchId: string
  providerId: string | null
  staffProfileId: string
  vehicleId: string | null
  assignmentRole: StaffAssignmentRole
  temporary: boolean
  status: 'ACTIVE' | 'ENDED' | 'CANCELLED'
  effectiveFrom: string
  effectiveTo: string | null
  reason: string | null
}

export interface TransportGpsDevice {
  id: string
  branchId: string | null
  providerId: string | null
  deviceType: GpsDeviceType
  vendorCode: string | null
  deviceIdentifier: string
  label: string
  credentialKeyId: string | null
  status: GpsDeviceStatus
  createdAt: string
}

export interface TransportGpsBinding {
  id: string
  branchId: string
  vehicleId: string
  gpsDeviceId: string
  primary: boolean
  status: 'ACTIVE' | 'ENDED' | 'CANCELLED'
  effectiveFrom: string
  effectiveTo: string | null
  notes: string | null
}

export const transportKeys = {
  all: ['transport'] as const,
  summary: (b: string | null) => ['transport', 'summary', b] as const,
  providers: (b: string | null) => ['transport', 'providers', b] as const,
  vehicles: (b: string | null) => ['transport', 'vehicles', b] as const,
  inspections: (b: string | null) => ['transport', 'inspections', b] as const,
  maintenance: (b: string | null) => ['transport', 'maintenance', b] as const,
  staff: (b: string | null) => ['transport', 'staff', b] as const,
  staffAssignments: (b: string | null) => ['transport', 'staff-assignments', b] as const,
  gpsDevices: (b: string | null) => ['transport', 'gps-devices', b] as const,
  gpsBindings: (b: string | null) => ['transport', 'gps-bindings', b] as const,
}

export function useTransportSummary(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: transportKeys.summary(branchId),
    queryFn: async () => (await api.get<TransportSummary>('/transport/summary')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportProviders(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: transportKeys.providers(branchId),
    queryFn: async () => (await api.get<TransportProvider[]>('/transport/providers')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportContracts(providerId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: ['transport', 'contracts', providerId],
    queryFn: async () => (await api.get<TransportContract[]>(`/transport/providers/${providerId}/contracts`)).data,
    enabled: !!providerId && enabled,
  })
}

export function useTransportVehicles(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: transportKeys.vehicles(branchId),
    queryFn: async () => (await api.get<TransportVehicle[]>('/transport/vehicles')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportInspections(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: transportKeys.inspections(branchId),
    queryFn: async () => (await api.get<TransportInspection[]>('/transport/inspections')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportMaintenance(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: transportKeys.maintenance(branchId),
    queryFn: async () => (await api.get<TransportMaintenance[]>('/transport/maintenance')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportStaff(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: transportKeys.staff(branchId),
    queryFn: async () => (await api.get<TransportStaffProfile[]>('/transport/staff')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportStaffAssignments(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: transportKeys.staffAssignments(branchId),
    queryFn: async () => (await api.get<TransportStaffAssignment[]>('/transport/staff-assignments')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportGpsDevices(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: transportKeys.gpsDevices(branchId),
    queryFn: async () => (await api.get<TransportGpsDevice[]>('/transport/gps-devices')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportGpsBindings(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: transportKeys.gpsBindings(branchId),
    queryFn: async () => (await api.get<TransportGpsBinding[]>('/transport/gps-bindings')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportMutation<TBody, TResult = unknown>(
  fn: (body: TBody) => Promise<TResult>,
) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: () => qc.invalidateQueries({ queryKey: transportKeys.all }),
  })
}

// ---------------- Phase F (T2): Calendars, Routes, Revisions, Stops, Schedules & Allocations ----------------

export type RouteDirectionMode = 'ROUND_TRIP' | 'AM_ONLY' | 'PM_ONLY'
export type RouteStatus = 'DRAFT' | 'ACTIVE' | 'SUSPENDED' | 'RETIRED'
export type RouteRevisionStatus = 'DRAFT' | 'PUBLISHED' | 'SUPERSEDED' | 'ARCHIVED'
export type AllocationDirection = 'AM' | 'PM'
export type AllocationServicePattern = 'ROUND_TRIP' | 'AM_ONLY' | 'PM_ONLY' | 'ONE_WAY'
export type AllocationStatus =
  | 'PENDING_APPROVAL' | 'APPROVED' | 'ACTIVE' | 'REJECTED' | 'CANCELLED' | 'EXPIRED' | 'ENDED'

export interface TransportServiceCalendar {
  id: string
  code: string
  name: string
  operatingDays: number[]
  effectiveFrom: string
  effectiveTo: string | null
  excludedDates: string[]
  status: 'ACTIVE' | 'INACTIVE'
  notes: string | null
}

export interface TransportRoute {
  id: string
  branchId: string
  providerId: string | null
  code: string
  name: string
  description: string | null
  directionMode: RouteDirectionMode
  seatCapacity: number
  status: RouteStatus
  currentRevisionId: string | null
  createdAt: string
}

export interface TransportRouteRevision {
  id: string
  routeId: string
  revisionNumber: number
  label: string | null
  summaryNotes: string | null
  seatCapacity: number
  effectiveFrom: string
  effectiveTo: string | null
  status: RouteRevisionStatus
  lockedByTrip: boolean
  tripReferenceCount: number
  publishedAt: string | null
  createdAt: string
}

export interface TransportRouteStop {
  id: string
  routeRevisionId: string
  stopSequence: number
  stopCode: string
  stopName: string
  locationLabel: string | null
  address: string | null
  pickupEligible: boolean
  dropoffEligible: boolean
  plannedAmTime: string | null
  plannedPmTime: string | null
  active: boolean
}

export interface TransportRouteSchedule {
  id: string
  routeId: string
  routeRevisionId: string
  serviceCalendarId: string
  direction: AllocationDirection
  plannedStartTime: string
  plannedEndTime: string
  effectiveFrom: string
  effectiveTo: string | null
  status: 'ACTIVE' | 'SUSPENDED' | 'ENDED'
  notes: string | null
}

export interface TransportAllocation {
  id: string
  allocationGroupId: string
  studentProfileId: string
  studentName: string
  routeId: string
  routeCode: string
  routeName: string
  routeRevisionId: string
  direction: AllocationDirection
  servicePattern: AllocationServicePattern
  pickupStopId: string | null
  pickupStopName: string | null
  dropoffStopId: string | null
  dropoffStopName: string | null
  serviceDays: number[]
  effectiveFrom: string
  effectiveTo: string | null
  temporary: boolean
  overrideReason: string | null
  status: AllocationStatus
  requestedBySource: 'STAFF' | 'PARENT_REQUEST'
  decisionNotes: string | null
  createdAt: string
}

export interface StudentSearchItem {
  id: string
  firstName: string
  lastName: string
  admissionNumber?: string | null
}

export function useTransportCalendars(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: ['transport', 'calendars', branchId],
    queryFn: async () => (await api.get<TransportServiceCalendar[]>('/transport/calendars')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportRoutes(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: ['transport', 'routes', branchId],
    queryFn: async () => (await api.get<TransportRoute[]>('/transport/routes')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportRouteRevisions(routeId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: ['transport', 'route-revisions', routeId],
    queryFn: async () => (await api.get<TransportRouteRevision[]>(`/transport/routes/${routeId}/revisions`)).data,
    enabled: !!routeId && enabled,
  })
}

export function useTransportRouteStops(revisionId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: ['transport', 'route-stops', revisionId],
    queryFn: async () => (await api.get<TransportRouteStop[]>(`/transport/revisions/${revisionId}/stops`)).data,
    enabled: !!revisionId && enabled,
  })
}

export function useTransportSchedules(branchId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: ['transport', 'schedules', branchId],
    queryFn: async () => (await api.get<TransportRouteSchedule[]>('/transport/schedules')).data,
    enabled: !!branchId && enabled,
  })
}

export function useTransportAllocations(branchId: string | null, status: AllocationStatus | undefined, enabled: boolean) {
  return useQuery({
    queryKey: ['transport', 'allocations', branchId, status ?? 'ALL'],
    queryFn: async () =>
      (await api.get<TransportAllocation[]>('/transport/allocations', { params: status ? { status } : undefined })).data,
    enabled: !!branchId && enabled,
  })
}

export function useStudentSearch(search: string, enabled: boolean) {
  return useQuery({
    queryKey: ['transport', 'student-search', search],
    queryFn: async () => {
      const res = await api.get<{ content: StudentSearchItem[] }>('/students', {
        params: { search: search.trim() || undefined, page: 0, size: 20 },
      })
      return res.data.content ?? []
    },
    enabled,
  })
}
