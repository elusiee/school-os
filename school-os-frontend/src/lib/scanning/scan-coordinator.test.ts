import { describe, expect, it } from 'vitest'
import { ScanCoordinator, type ScanEvent } from './scan-coordinator'

function accepted(events: ScanEvent[]) {
  return events.filter((event) => event.kind === 'accepted')
}

describe('ScanCoordinator', () => {
  it('frames Enter and Tab suffixes and preserves rapid distinct scans', () => {
    const enter = new ScanCoordinator({ suffix: 'enter' })
    const enterEvents = enter.feedText('STUDENT-A\r\nSTUDENT-B\n', 'usb-hid', 10)
    expect(accepted(enterEvents).map((event) => event.result.payload)).toEqual(['STUDENT-A', 'STUDENT-B'])

    const tab = new ScanCoordinator({ suffix: 'tab' })
    const tabEvents = tab.feedText('STUDENT-C\tSTUDENT-D\t', 'bluetooth-hid', 20)
    expect(accepted(tabEvents).map((event) => event.result.payload)).toEqual(['STUDENT-C', 'STUDENT-D'])
  })

  it('completes no-suffix input only after idle timeout', () => {
    const coordinator = new ScanCoordinator({ suffix: 'none', idleTimeoutMs: 100 })
    expect(coordinator.feedText('STUDENT-A', 'usb-hid', 100)).toEqual([])
    expect(coordinator.expire(199)).toBeUndefined()
    expect(coordinator.expire(200)).toMatchObject({
      kind: 'accepted',
      result: { payload: 'STUDENT-A', source: 'usb-hid', capturedAtMs: 200 },
    })
  })

  it('rejects malformed tails until explicit rearm', () => {
    const enter = new ScanCoordinator({ suffix: 'enter' })
    expect(enter.feedText('BAD\tGATE:TAIL\n', 'usb-hid', 10)).toEqual([
      { kind: 'rejected', reason: 'invalid-character' },
    ])
    expect(enter.requiresRearm).toBe(true)
    expect(enter.feedText('LATE-TAIL\n', 'usb-hid', 10)).toEqual([])
    expect(enter.rearm()).toBe(true)
    expect(enter.feedText('STUDENT-B\n', 'usb-hid', 11).map((event) => event.kind)).toEqual(['accepted'])

    const tab = new ScanCoordinator({ suffix: 'tab' })
    expect(tab.feedText('BAD\nGATE:TAIL\t', 'bluetooth-hid', 20)).toEqual([
      { kind: 'rejected', reason: 'invalid-character' },
    ])
    expect(tab.requiresRearm).toBe(true)
    expect(tab.feedText('LATE-TAIL\t', 'bluetooth-hid', 20)).toEqual([])
    expect(tab.rearm()).toBe(true)
    expect(tab.feedText('STUDENT-C\t', 'bluetooth-hid', 21).map((event) => event.kind)).toEqual(['accepted'])
  })

  it('quarantines control-character and overlong frames through explicit rearm', () => {
    const invalid = new ScanCoordinator()
    expect(invalid.feedText('BAD\u0000TAIL\nSTUDENT-A\n', 'usb-hid', 1)).toEqual([
      { kind: 'rejected', reason: 'invalid-character' },
    ])
    expect(invalid.requiresRearm).toBe(true)
    expect(invalid.feedText('STUDENT-B\n', 'usb-hid', 2)).toEqual([])
    invalid.rearm()
    expect(invalid.feedText('STUDENT-C\n', 'usb-hid', 3).map((event) => event.kind)).toEqual(['accepted'])

    const oversized = new ScanCoordinator({ maximumPayloadLength: 4 })
    expect(oversized.feedText('TOO-LONG\nSTUDENT-D\n', 'usb-hid', 4)).toEqual([
      { kind: 'rejected', reason: 'too-long' },
    ])
    expect(oversized.requiresRearm).toBe(true)
    oversized.rearm()
    expect(oversized.feedText('OK\n', 'usb-hid', 5).map((event) => event.kind)).toEqual(['accepted'])
  })

  it('quarantines no-suffix malformed input until explicit rearm', () => {
    const coordinator = new ScanCoordinator({ suffix: 'none', idleTimeoutMs: 50 })
    expect(coordinator.feedText('BAD\nGATE:TAIL', 'usb-hid', 0)).toEqual([
      { kind: 'rejected', reason: 'invalid-character' },
    ])
    expect(coordinator.requiresRearm).toBe(true)
    expect(coordinator.feedText('LATE-TAIL', 'usb-hid', 1)).toEqual([])
    expect(coordinator.expire(100)).toBeUndefined()

    expect(coordinator.rearm()).toBe(true)
    coordinator.feedText('STUDENT-A', 'usb-hid', 101)
    expect(coordinator.expire(151)).toMatchObject({
      kind: 'accepted',
      result: { payload: 'STUDENT-A' },
    })
  })

  it('requires explicit rearm after suffix idle timeout and ignores delayed continuations', () => {
    const coordinator = new ScanCoordinator({ suffix: 'enter', idleTimeoutMs: 50 })
    coordinator.feedText('PARTIAL', 'usb-hid', 0)
    expect(coordinator.expire(50)).toEqual({ kind: 'rejected', reason: 'incomplete' })
    expect(coordinator.requiresRearm).toBe(true)
    expect(coordinator.feedText('TAIL\nGATE:TAIL\n', 'usb-hid', 60)).toEqual([])
    expect(coordinator.expire(200)).toBeUndefined()

    expect(coordinator.rearm()).toBe(true)
    expect(coordinator.feedText('STUDENT-A\n', 'usb-hid', 201).map((event) => event.kind)).toEqual(['accepted'])
  })

  it('rejects malformed and oversized payloads without exposing them in diagnostics', () => {
    const coordinator = new ScanCoordinator({ maximumPayloadLength: 8 })
    expect(coordinator.offerPayload('   ', 'camera', 1)).toEqual({ kind: 'rejected', reason: 'empty' })
    expect(coordinator.offerPayload('TOO-LONG-IDENTIFIER', 'camera', 2)).toEqual({ kind: 'rejected', reason: 'too-long' })
    expect(coordinator.offerPayload('BAD\u0000ID', 'camera', 3)).toEqual({ kind: 'rejected', reason: 'invalid-character' })

    const acceptedScan = coordinator.offerPayload('CARD-1', 'camera', 4)
    expect(acceptedScan.kind).toBe('accepted')
    if (acceptedScan.kind !== 'accepted') throw new Error('Expected accepted scan')
    expect(acceptedScan.result.payload).toBe('CARD-1')
    expect(acceptedScan.result.toString()).not.toContain('CARD-1')
    expect(JSON.stringify(acceptedScan.result)).toContain('"payload":"<redacted>"')
    expect(JSON.stringify(acceptedScan.result)).not.toContain('CARD-1')
  })

  it('rejects overlong feed chunks before processing and requires deliberate rearm', () => {
    const coordinator = new ScanCoordinator({ maximumInputLength: 12 })
    expect(coordinator.feedText(`${'A'.repeat(13)}\nSTUDENT-B\n`, 'usb-hid', 1)).toEqual([
      { kind: 'rejected', reason: 'too-long' },
    ])
    expect(coordinator.requiresRearm).toBe(true)
    expect(coordinator.feedText('STUDENT-C\n', 'usb-hid', 2)).toEqual([])
    coordinator.reset()
    expect(coordinator.feedText('STUDENT-D\n', 'usb-hid', 3).map((event) => event.kind)).toEqual(['accepted'])
  })

  it('bounds feed event bursts and quarantines unprocessed tails', () => {
    const coordinator = new ScanCoordinator({ maximumEventsPerFeed: 3 })
    const events = coordinator.feedText('A\nB\nC\nD\n', 'usb-hid', 1)
    expect(events.map((event) => event.kind)).toEqual(['accepted', 'accepted', 'backpressure'])
    expect(events).toHaveLength(3)
    expect(coordinator.requiresRearm).toBe(true)
    expect(coordinator.feedText('TAIL\n', 'usb-hid', 2)).toEqual([])
    expect(coordinator.rearm()).toBe(true)
    expect(coordinator.feedText('NEXT\n', 'usb-hid', 3).map((event) => event.kind)).toEqual(['accepted'])
  })

  it('bounds in-flight submissions and returns explicit backpressure for distinct scans', () => {
    const coordinator = new ScanCoordinator({
      maximumInFlightSubmissions: 2,
      maximumTrackedSubmissions: 3,
    })
    const first = coordinator.offerPayload('STUDENT-A', 'camera', 0)
    const second = coordinator.offerPayload('STUDENT-B', 'camera', 0)
    expect(first.kind).toBe('accepted')
    expect(second.kind).toBe('accepted')
    expect(coordinator.offerPayload('STUDENT-C', 'camera', 1)).toEqual({ kind: 'backpressure' })
    if (first.kind !== 'accepted') throw new Error('Expected accepted scan')
    expect(coordinator.offerPayload('STUDENT-A', 'usb-hid', 1)).toEqual({ kind: 'duplicate' })
    expect(coordinator.fail(first.submissionId)).toBe(true)
    expect(coordinator.offerPayload('STUDENT-C', 'camera', 2).kind).toBe('accepted')
  })

  it('retains exact duplicate suppression under cache pressure without evicting live entries', () => {
    const coordinator = new ScanCoordinator({
      duplicateWindowMs: 100,
      maximumInFlightSubmissions: 2,
      maximumTrackedSubmissions: 2,
    })
    const first = coordinator.offerPayload('STUDENT-A', 'camera', 0)
    const second = coordinator.offerPayload('STUDENT-B', 'camera', 0)
    if (first.kind !== 'accepted' || second.kind !== 'accepted') throw new Error('Expected accepted scans')
    expect(coordinator.complete(first.submissionId, 1)).toBe(true)
    expect(coordinator.complete(second.submissionId, 1)).toBe(true)
    expect(coordinator.offerPayload('STUDENT-A', 'camera', 2)).toEqual({ kind: 'duplicate' })
    expect(coordinator.offerPayload('STUDENT-C', 'camera', 2)).toEqual({ kind: 'backpressure' })
    expect(coordinator.offerPayload('STUDENT-C', 'camera', 101).kind).toBe('accepted')
  })

  it('allows immediate retry after failure and reset invalidates old completions', () => {
    const coordinator = new ScanCoordinator()
    const failed = coordinator.offerPayload('STUDENT-A', 'camera', 1)
    if (failed.kind !== 'accepted') throw new Error('Expected accepted scan')
    expect(coordinator.fail(failed.submissionId)).toBe(true)
    expect(coordinator.offerPayload('STUDENT-A', 'camera', 2).kind).toBe('accepted')

    const stale = coordinator.offerPayload('STUDENT-B', 'camera', 3)
    if (stale.kind !== 'accepted') throw new Error('Expected accepted scan')
    coordinator.reset()
    expect(coordinator.error).toBeUndefined()
    expect(coordinator.offerPayload('STUDENT-A', 'camera', 4).kind).toBe('accepted')
    expect(coordinator.complete(stale.submissionId, 5)).toBe(false)
  })

  it('quarantines a source change and supports deliberate rearm', () => {
    const coordinator = new ScanCoordinator()
    expect(coordinator.feedText('PART', 'usb-hid', 1)).toEqual([])
    expect(coordinator.feedText('NEXT\n', 'bluetooth-hid', 2)).toEqual([
      { kind: 'rejected', reason: 'source-changed' },
    ])
    expect(coordinator.feedText('LATE\n', 'bluetooth-hid', 3)).toEqual([])
    expect(coordinator.rearm()).toBe(true)
    expect(coordinator.feedText('READY\n', 'bluetooth-hid', 4).map((event) => event.kind)).toEqual(['accepted'])
  })

  it('clears partial and in-flight data on cancellation and permanent disposal', () => {
    const coordinator = new ScanCoordinator()
    coordinator.feedText('PART', 'usb-hid', 1)
    expect(coordinator.cancelPartial()).toEqual({ kind: 'rejected', reason: 'incomplete' })
    expect(coordinator.requiresRearm).toBe(true)
    expect(coordinator.rearm()).toBe(true)
    const active = coordinator.offerPayload('IN-FLIGHT', 'camera', 3)
    if (active.kind !== 'accepted') throw new Error('Expected accepted scan')
    coordinator.dispose()
    expect(coordinator.complete(active.submissionId, 4)).toBe(false)
    expect(coordinator.rearm()).toBe(false)
    expect(coordinator.feedText('AFTER\n', 'camera', 5)).toEqual([
      { kind: 'rejected', reason: 'disposed' },
    ])
  })
})
