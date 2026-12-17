import { apiRequest } from '@/lib/api/mutator'

export interface AttendanceSubjectAllocation {
  classSectionId: string
  classSectionName: string
  subjectId: string
  subjectName: string
  teacherId: string
}

export function listAttendanceSubjectAllocations() {
  return apiRequest<AttendanceSubjectAllocation[]>({
    url: '/attendance/subject-allocations',
    method: 'GET',
  })
}
