import { apiRequest } from '@/lib/api/mutator'

export interface AttendanceSubjectAllocation {
  classSectionId: string
  classSectionName: string
  subjectId: string
  subjectName: string
  teacherId: string
}

export interface AttendanceStudentCardScanRequest {
  token: string
  classSectionId: string
  subjectId?: string
}

export interface AttendanceStudentCardScanResponse {
  studentProfileId: string
}

export function listAttendanceSubjectAllocations() {
  return apiRequest<AttendanceSubjectAllocation[]>({
    url: '/attendance/subject-allocations',
    method: 'GET',
  })
}

export function resolveAttendanceStudentCard(request: AttendanceStudentCardScanRequest) {
  return apiRequest<AttendanceStudentCardScanResponse>({
    url: '/attendance/student-card/scan',
    method: 'POST',
    data: request,
  })
}
