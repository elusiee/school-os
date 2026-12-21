import { describe, expect, it } from 'vitest'
import { createAttemptClock } from './attempt-clock'

describe('CBT attempt clock', () => {
  const snapshot = {
    serverNow: '2026-12-21T19:00:00.000Z',
    deadlineAt: '2026-12-21T19:00:05.001Z',
  }

  it('uses the server snapshot and monotonic elapsed time', () => {
    let monotonicTime = 100
    const clock = createAttemptClock(snapshot, () => monotonicTime)

    expect(clock.remainingMilliseconds()).toBe(5001)
    expect(clock.remainingSeconds()).toBe(6)

    monotonicTime += 1250
    expect(clock.remainingMilliseconds()).toBe(3751)
    expect(clock.remainingSeconds()).toBe(4)
    expect(clock.isExpired()).toBe(false)
  })

  it('clamps expired deadlines to zero', () => {
    let monotonicTime = 0
    const clock = createAttemptClock({
      serverNow: '2026-12-21T19:00:05.002Z',
      deadlineAt: snapshot.deadlineAt,
    }, () => monotonicTime)

    expect(clock.remainingMilliseconds()).toBe(0)
    expect(clock.remainingSeconds()).toBe(0)
    expect(clock.isExpired()).toBe(true)

    monotonicTime += 1000
    expect(clock.remainingMilliseconds()).toBe(0)
  })

  it('rejects invalid server timestamps and monotonic readings', () => {
    expect(() => createAttemptClock({
      serverNow: 'not-a-timestamp',
      deadlineAt: snapshot.deadlineAt,
    }, () => 0)).toThrow(RangeError)

    expect(() => createAttemptClock(snapshot, () => Number.NaN)).toThrow(RangeError)
  })
})
