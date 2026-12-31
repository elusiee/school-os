import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'

export type HostelGenderPolicy = 'BOYS' | 'GIRLS' | 'MIXED'
export type RoomOperationalStatus = 'ACTIVE' | 'MAINTENANCE' | 'OUT_OF_SERVICE' | 'INACTIVE'
export type BedStatus = 'AVAILABLE' | 'OCCUPIED' | 'RESERVED' | 'MAINTENANCE' | 'OUT_OF_SERVICE'
export type HostelStaffRoleLabel = 'WARDEN' | 'HOUSE_PARENT' | 'DEPUTY_WARDEN' | 'SUPERVISOR'
export type BoardingCategoryType = 'FULL_TIME' | 'TEMPORARY' | 'EXTENDED_TEMPORARY' | 'EMERGENCY'
export type BoardingAllocationStatus =
  | 'DRAFT'
  | 'PENDING_GUARDIAN_AUTH'
  | 'PENDING_APPROVAL'
  | 'APPROVED'
  | 'SCHEDULED'
  | 'ACTIVE'
  | 'TRANSFERRED'
  | 'ENDED'
  | 'REJECTED'
  | 'CANCELLED'

export interface FacilityCapacitySummary {
  branchId: string
  buildings: number
  rooms: number
  totalBeds: number
  usableBeds: number
  occupiedBeds: number
  reservedBeds: number
  availableBeds: number
  maintenanceBeds: number
  outOfServiceBeds: number
  activeAllocations: number
}

export interface BuildingResponse {
  id: string
  branchId: string
  name: string
  code: string
  genderPolicy: HostelGenderPolicy
  categoryLabel: string | null
  description: string | null
  accessibilityNotes: string | null
  active: boolean
  effectiveFrom: string
  effectiveTo: string | null
  totalBeds: number
  usableBeds: number
  occupiedBeds: number
  reservedBeds: number
  availableBeds: number
}

export interface BlockResponse {
  id: string
  buildingId: string
  name: string
  code: string
  description: string | null
  active: boolean
}

export interface FloorResponse {
  id: string
  blockId: string
  name: string
  floorNumber: number
  active: boolean
}

export interface RoomResponse {
  id: string
  buildingId: string
  blockId: string
  floorId: string
  roomNumber: string
  roomType: string
  genderPolicy: HostelGenderPolicy | null
  declaredCapacity: number
  accessible: boolean
  operationalStatus: RoomOperationalStatus
  notes: string | null
  totalBeds: number
  usableBeds: number
  occupiedBeds: number
  reservedBeds: number
  availableBeds: number
}

export interface BedResponse {
  id: string
  roomId: string
  bedCode: string
  bedLabel: string | null
  status: BedStatus
  accessible: boolean
  notes: string | null
  version: number
}

export interface StaffAssignmentResponse {
  id: string
  userId: string
  userName: string
  buildingId: string
  blockId: string | null
  roleLabel: HostelStaffRoleLabel
  effectiveFrom: string
  effectiveTo: string | null
  active: boolean
  notes: string | null
}

export interface BoardingCategoryResponse {
  id: string
  branchId: string | null
  code: string
  name: string
  categoryType: BoardingCategoryType
  description: string | null
  requiresGuardianAuthorisation: boolean
  requiresPlannedEndDate: boolean
  maxDurationDays: number | null
  active: boolean
}

export interface AllocationResponse {
  id: string
  branchId: string
  studentProfileId: string
  studentName: string
  admissionNumber: string | null
  boardingCategoryId: string
  categoryName: string | null
  categoryType: BoardingCategoryType | null
  buildingId: string
  buildingName: string | null
  roomId: string
  roomNumber: string | null
  bedId: string
  bedCode: string | null
  academicSessionId: string | null
  termId: string | null
  effectiveStartDate: string
  plannedEndDate: string | null
  actualEndDate: string | null
  status: BoardingAllocationStatus
  guardianAuthRequired: boolean
  guardianAuthorisedByName: string | null
  guardianAuthorisedAt: string | null
  reason: string | null
  endReason: string | null
  createdAt: string
  updatedAt: string
}

export interface AllocationHistoryResponse {
  id: string
  allocationId: string
  action: string
  fromStatus: BoardingAllocationStatus | null
  toStatus: BoardingAllocationStatus
  fromBedId: string | null
  toBedId: string | null
  effectiveDate: string | null
  reason: string | null
  actorUserId: string | null
  details: string | null
  createdAt: string
}

export const hostelKeys = {
  all: ['hostel'] as const,
  summary: (branchId?: string | null) => ['hostel', 'summary', branchId ?? ''] as const,
  buildings: (branchId?: string | null) => ['hostel', 'buildings', branchId ?? ''] as const,
  blocks: (buildingId: string) => ['hostel', 'blocks', buildingId] as const,
  floors: (blockId: string) => ['hostel', 'floors', blockId] as const,
  rooms: (branchId?: string | null, buildingId?: string | null) => ['hostel', 'rooms', branchId ?? '', buildingId ?? ''] as const,
  beds: (roomId: string) => ['hostel', 'beds', roomId] as const,
  supervisors: (branchId?: string | null) => ['hostel', 'supervisors', branchId ?? ''] as const,
  categories: (branchId?: string | null) => ['hostel', 'categories', branchId ?? ''] as const,
  allocations: (branchId?: string | null, status?: string) => ['hostel', 'allocations', branchId ?? '', status ?? 'ALL'] as const,
  history: (allocationId: string) => ['hostel', 'history', allocationId] as const,
}

export function useHostelSummary(branchId: string | null | undefined, enabled = true) {
  return useQuery({
    queryKey: hostelKeys.summary(branchId),
    enabled: enabled && !!branchId,
    queryFn: async () => (await api.get<FacilityCapacitySummary>('/hostel/summary')).data,
  })
}

export function useHostelBuildings(branchId: string | null | undefined, enabled = true) {
  return useQuery({
    queryKey: hostelKeys.buildings(branchId),
    enabled: enabled && !!branchId,
    queryFn: async () => (await api.get<BuildingResponse[]>('/hostel/buildings')).data,
  })
}

export function useHostelBlocks(buildingId: string | null | undefined) {
  return useQuery({
    queryKey: hostelKeys.blocks(buildingId ?? ''),
    enabled: !!buildingId,
    queryFn: async () => (await api.get<BlockResponse[]>(`/hostel/buildings/${buildingId}/blocks`)).data,
  })
}

export function useHostelFloors(blockId: string | null | undefined) {
  return useQuery({
    queryKey: hostelKeys.floors(blockId ?? ''),
    enabled: !!blockId,
    queryFn: async () => (await api.get<FloorResponse[]>(`/hostel/blocks/${blockId}/floors`)).data,
  })
}

export function useHostelRooms(branchId: string | null | undefined, buildingId?: string | null, enabled = true) {
  return useQuery({
    queryKey: hostelKeys.rooms(branchId, buildingId),
    enabled: enabled && !!branchId,
    queryFn: async () => (await api.get<RoomResponse[]>('/hostel/rooms', { params: buildingId ? { buildingId } : undefined })).data,
  })
}

export function useHostelBeds(roomId: string | null | undefined) {
  return useQuery({
    queryKey: hostelKeys.beds(roomId ?? ''),
    enabled: !!roomId,
    queryFn: async () => (await api.get<BedResponse[]>(`/hostel/rooms/${roomId}/beds`)).data,
  })
}

export function useHostelSupervisors(branchId: string | null | undefined, enabled = true) {
  return useQuery({
    queryKey: hostelKeys.supervisors(branchId),
    enabled: enabled && !!branchId,
    queryFn: async () => (await api.get<StaffAssignmentResponse[]>('/hostel/supervisors')).data,
  })
}

export function useBoardingCategories(branchId: string | null | undefined, enabled = true) {
  return useQuery({
    queryKey: hostelKeys.categories(branchId),
    enabled: enabled && !!branchId,
    queryFn: async () => (await api.get<BoardingCategoryResponse[]>('/hostel/categories')).data,
  })
}

export function useBoardingAllocations(branchId: string | null | undefined, status?: string, enabled = true) {
  return useQuery({
    queryKey: hostelKeys.allocations(branchId, status),
    enabled: enabled && !!branchId,
    queryFn: async () => (await api.get<AllocationResponse[]>('/hostel/allocations', { params: status ? { status } : undefined })).data,
  })
}

export function useAllocationHistory(allocationId: string | null) {
  return useQuery({
    queryKey: hostelKeys.history(allocationId ?? ''),
    enabled: !!allocationId,
    queryFn: async () => (await api.get<AllocationHistoryResponse[]>(`/hostel/allocations/${allocationId}/history`)).data,
  })
}

export function useHostelMutation<TVariables>(fn: (vars: TVariables) => Promise<unknown>) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: () => qc.invalidateQueries({ queryKey: hostelKeys.all }),
  })
}
