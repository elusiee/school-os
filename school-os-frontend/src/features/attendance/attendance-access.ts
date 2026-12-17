import type { AttendanceSubjectAllocation } from '@/lib/api/attendance'

export interface AttendanceSection {
  id?: string
  isActive?: boolean
  classTeacherId?: string
}

export function dailyAttendanceSections(
  sections: readonly AttendanceSection[],
  userId: string | undefined,
  organizationWide: boolean,
) {
  return sections.filter((section) => section.id && section.isActive !== false
    && (organizationWide || (!!userId && section.classTeacherId === userId)))
}

export function visibleSubjectAllocations(
  allocations: readonly AttendanceSubjectAllocation[],
  userId: string | undefined,
  organizationWide: boolean,
) {
  return allocations.filter((allocation) => allocation.classSectionId && allocation.subjectId
    && (organizationWide || (!!userId && allocation.teacherId === userId)))
}
