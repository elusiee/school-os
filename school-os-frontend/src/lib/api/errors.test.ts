import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { describe, expect, it } from 'vitest'
import { normalizeError } from './errors'

const failed = (status: number, headers: Record<string, string> = {}, data: unknown = {}) => {
  const cfg = {} as InternalAxiosRequestConfig
  return new AxiosError('x', undefined, cfg, null, { data, status, statusText: '', headers, config: cfg })
}

describe('machine-readable error codes', () => {
  it('keeps a code from a 4xx body even when the message is hidden', () => {
    const e = normalizeError(failed(403, {}, { status: 403, error: 'Forbidden', code: 'EMAIL_NOT_VERIFIED' }))
    expect(e.kind).toBe('forbidden')
    expect(e.code).toBe('EMAIL_NOT_VERIFIED')
  })

  it('preserves structured assessment schedule issues and safely omits missing details', () => {
    const e = normalizeError(failed(400, {}, {
      message: 'The assessment schedule contains conflicts.',
      issues: [
        {
          code: 'VENUE_SESSION_OVERLAP',
          message: 'The venue is already hosting another assessment session in this time slot.',
          entityId: 'session-1',
          conflictDetails: {
            resourceType: 'VENUE',
            resourceName: 'Room 3',
            sessions: [{
              sessionId: 'session-2',
              assessmentName: 'English Examination',
              subjectName: 'English',
              assessmentDate: '2026-12-01',
              startTime: '10:00:00',
              endTime: '11:00:00',
              classSections: ['JSS 1A'],
              venueName: 'Room 3',
            }],
            relatedSchedules: [{
              scheduleId: 'timetable-entry-1',
              scheduleType: 'TIMETABLE_LESSON',
              name: 'Published timetable lesson',
              subjectName: 'Science',
              date: '2026-12-01',
              startTime: '09:00:00',
              endTime: '10:00:00',
              classSections: ['JSS 1B'],
              venueName: 'Lab 2',
            }],
          },
        },
        { code: 'CLASS_SESSION_OVERLAP', message: 'Another class session overlaps.' },
      ],
    }))

    expect(e.issues).toHaveLength(2)
    expect(e.issues[0].conflictDetails?.resourceName).toBe('Room 3')
    expect(e.issues[0].conflictDetails?.sessions?.[0].assessmentName).toBe('English Examination')
    expect(e.issues[0].conflictDetails?.relatedSchedules?.[0].scheduleId).toBe('timetable-entry-1')
    expect(e.issues[1]).toEqual({ code: 'CLASS_SESSION_OVERLAP', message: 'Another class session overlaps.' })
  })

  it('uses one structured validation reason instead of the generic API message', () => {
    const reason = 'At least one invigilator must be assigned before publication.'
    const e = normalizeError(failed(400, {}, {
      message: 'The assessment schedule contains conflicts.',
      errors: { invigilators: reason },
      issues: [{ code: 'NO_INVIGILATOR', message: reason, field: 'invigilators' }],
    }))

    expect(e.message).toBe(reason)
    expect(e.issues).toHaveLength(1)
    expect(e.fieldErrors).toEqual({ invigilators: reason })
  })

  it('summarizes several validation reasons and points to full validation details', () => {
    const e = normalizeError(failed(400, {}, {
      message: 'The assessment schedule contains conflicts.',
      errors: { venue: 'The venue is unavailable.' },
      issues: [
        { code: 'VENUE_SESSION_OVERLAP', message: 'The venue is unavailable.' },
        { code: 'CLASS_SESSION_OVERLAP', message: 'The class section is already booked.' },
        { code: 'INVIGILATOR_SESSION_OVERLAP', message: 'The invigilator is already assigned.' },
        { code: 'STUDENT_SESSION_OVERLAP', message: 'A candidate has another session.' },
      ],
    }))

    expect(e.message).toBe(
      '4 validation issues: The venue is unavailable. The class section is already booked. ' +
      'The invigilator is already assigned. 1 more issue. See the validation panel for full details.',
    )
    expect(e.issues).toHaveLength(4)
  })

  it('does not repeat duplicate messages from field errors and issues', () => {
    const reason = 'The venue is unavailable.'
    const e = normalizeError(failed(400, {}, {
      message: 'The assessment schedule contains conflicts.',
      errors: { venue: reason, room: reason },
      issues: [{ code: 'VENUE_SESSION_OVERLAP', message: reason }],
    }))

    expect(e.message).toBe(reason)
  })

  it('retains useful fallbacks when structured validation details are absent', () => {
    const responseError = normalizeError(failed(400, {}, { message: 'The request is not valid.' }))
    const cfg = {} as InternalAxiosRequestConfig
    const networkError = normalizeError(new AxiosError('Network Error', undefined, cfg))

    expect(responseError.message).toBe('The request is not valid.')
    expect(networkError.kind).toBe('network')
    expect(networkError.message).toMatch(/couldn't reach the server/i)
  })
})

describe('subscription restrictions', () => {
  it('explains an inactive subscription instead of hiding it behind RBAC copy', () => {
    const e = normalizeError(failed(403, {}, { status: 403, error: 'Forbidden', code: 'SUBSCRIPTION_INACTIVE' }))
    expect(e.kind).toBe('forbidden')
    expect(e.code).toBe('SUBSCRIPTION_INACTIVE')
    expect(e.message).toMatch(/active subscription/i)
    expect(e.message).not.toMatch(/don't have permission/i)
  })
  it('explains a feature that the plan does not include', () => {
    const e = normalizeError(failed(403, {}, { status: 403, error: 'Forbidden', code: 'FEATURE_NOT_ENTITLED', resource: 'reports' }))
    expect(e.code).toBe('FEATURE_NOT_ENTITLED')
    expect(e.message).toMatch(/current subscription does not include this feature/i)
  })
  it('explains a reached plan limit', () => {
    const e = normalizeError(failed(409, {}, { status: 409, error: 'Conflict', code: 'PLAN_LIMIT_REACHED' }))
    expect(e.kind).toBe('conflict')
    expect(e.code).toBe('PLAN_LIMIT_REACHED')
    expect(e.message).toMatch(/reached its limit/i)
  })
  it('keeps the ordinary RBAC message for other 403s', () => {
    const e = normalizeError(failed(403, {}, { status: 403, error: 'Forbidden', message: 'secret backend detail' }))
    expect(e.message).toMatch(/don't have permission/i)
  })
})

describe('rate limiting', () => {
  it('says how long to wait when the server does', () => {
    const e = normalizeError(failed(429, { 'retry-after': '12' }))
    expect(e.kind).toBe('rate_limited')
    expect(e.retryAfter).toBe(12)
    expect(e.message).toBe('Too many requests. Please wait 12 seconds and try again.')
  })
  it('still helps when there is no Retry-After', () => {
    const e = normalizeError(failed(429))
    expect(e.kind).toBe('rate_limited')
    expect(e.retryAfter).toBeNull()
    expect(e.message).toMatch(/wait a moment/)
  })
})
