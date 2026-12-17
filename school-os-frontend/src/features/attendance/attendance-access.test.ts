import { describe, expect, it } from 'vitest'
import { dailyAttendanceSections, visibleSubjectAllocations } from './attendance-access'

describe('attendance responsibility access', () => {
  const sections = [
    { id: 'class-a', isActive: true, classTeacherId: 'teacher-a' },
    { id: 'class-b', isActive: true, classTeacherId: 'teacher-b' },
    { id: 'archived', isActive: false, classTeacherId: 'teacher-a' },
  ]
  const allocations = [
    { classSectionId: 'class-b', classSectionName: 'Class B', subjectId: 'math', subjectName: 'Math', teacherId: 'teacher-a' },
    { classSectionId: 'class-b', classSectionName: 'Class B', subjectId: 'science', subjectName: 'Science', teacherId: 'teacher-b' },
    { classSectionId: 'class-c', classSectionName: 'Class C', subjectId: 'english', subjectName: 'English', teacherId: 'teacher-a' },
  ]

  it('limits daily attendance to active appointments, not subject-teaching sections', () => {
    expect(dailyAttendanceSections(sections, 'teacher-a', false).map((section) => section.id))
      .toEqual(['class-a'])
  })

  it('does not give a subject-only teacher daily attendance access', () => {
    expect(dailyAttendanceSections(sections, 'teacher-c', false)).toEqual([])
  })

  it('limits subject attendance to the signed-in teacher allocation and its classes', () => {
    expect(visibleSubjectAllocations(allocations, 'teacher-a', false).map((allocation) => [
      allocation.classSectionId, allocation.subjectId,
    ])).toEqual([['class-b', 'math'], ['class-c', 'english']])
  })

  it('keeps the two responsibilities independent for a teacher with both', () => {
    const daily = dailyAttendanceSections(sections, 'teacher-a', false)
    const subjects = visibleSubjectAllocations(allocations, 'teacher-a', false)

    expect(daily.map((section) => section.id)).toEqual(['class-a'])
    expect(subjects.map((allocation) => allocation.subjectId)).toEqual(['math', 'english'])
    expect(daily.some((section) => subjects.some((allocation) => allocation.classSectionId === section.id)))
      .toBe(false)
  })

  it('allows explicit organization-wide attendance administrators', () => {
    expect(dailyAttendanceSections(sections, undefined, true).map((section) => section.id))
      .toEqual(['class-a', 'class-b'])
    expect(visibleSubjectAllocations(allocations, undefined, true)).toHaveLength(3)
  })
})
