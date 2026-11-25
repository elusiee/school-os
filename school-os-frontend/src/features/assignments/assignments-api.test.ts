import { beforeEach, describe, expect, it, vi } from 'vitest'

const request = vi.fn()
vi.mock('@/lib/api/mutator', () => ({ apiRequest: (config: unknown) => request(config) }))

import {
  archiveAssignment, assignmentKeys, audienceLabel, createAssignment, getAssignment,
  getAssignmentRoster, listAssignments, listParentAssignments, publishAssignment,
  recordCompletion, typeLabel,
} from '@/lib/api/assignments'

beforeEach(() => request.mockReset())

describe('assignment API client', () => {
  it('lists staff assignments with the query parameters the page builds', async () => {
    await listAssignments({ page: 1, size: 20, status: 'PUBLISHED', type: 'HOMEWORK' })
    expect(request).toHaveBeenCalledWith({
      url: '/assignments', method: 'GET',
      params: { page: 1, size: 20, status: 'PUBLISHED', type: 'HOMEWORK' },
    })
  })

  it('uses the short school-relative paths for every operation', async () => {
    await getAssignment('a1')
    await createAssignment({ title: 'Reading', assignmentType: 'HOMEWORK', audience: 'SCHOOL', academicSessionId: 's1', assignedDate: '2026-11-25' })
    await publishAssignment('a1')
    await archiveAssignment('a1')
    await getAssignmentRoster('a1', { page: 0, status: 'PENDING' })
    await recordCompletion('a1', 'st1', { status: 'SUBMITTED', awardedScore: 8, feedback: 'Well done' })
    await listParentAssignments('st1')
    expect(request.mock.calls.map(([c]) => `${(c as { method: string }).method} ${(c as { url: string }).url}`)).toEqual([
      'GET /assignments/a1',
      'POST /assignments',
      'POST /assignments/a1/publish',
      'POST /assignments/a1/archive',
      'GET /assignments/a1/roster',
      'PATCH /assignments/a1/tracking/st1',
      'GET /parents/me/assignments',
    ])
  })

  it('never lets the parent list fall back to a guessed student id', async () => {
    await listParentAssignments('child-1')
    expect(request.mock.calls[0][0]).toMatchObject({ params: { childStudentProfileId: 'child-1' } })
  })

  it('keeps cache keys scoped per assignment, child and filter set', () => {
    expect(assignmentKeys.detail('a1')).toEqual(['assignments', 'detail', 'a1'])
    expect(assignmentKeys.parent('st1')).toEqual(['assignments', 'parent', 'st1'])
    expect(assignmentKeys.list({ page: 1 })).not.toEqual(assignmentKeys.list({ page: 2 }))
  })

  it('formats classification labels without inventing translations', () => {
    expect(typeLabel('HOLIDAY_PROJECT')).toBe('Holiday project')
    expect(audienceLabel('CLASS_SECTIONS')).toBe('Class sections')
  })
})
