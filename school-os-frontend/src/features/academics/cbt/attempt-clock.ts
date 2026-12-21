export interface ServerAttemptClockSnapshot {
  serverNow: string
  deadlineAt: string
}

export interface AttemptClock {
  remainingMilliseconds(): number
  remainingSeconds(): number
  isExpired(): boolean
}

type MonotonicNow = () => number

const browserMonotonicNow: MonotonicNow = () => globalThis.performance.now()

function parseTimestamp(value: string, field: string): number {
  const timestamp = Date.parse(value)
  if (!Number.isFinite(timestamp)) {
    throw new RangeError(`${field} must be a valid timestamp.`)
  }
  return timestamp
}

/**
 * Displays remaining time from a server snapshot; only the server can enforce the deadline.
 */
export function createAttemptClock(
  snapshot: ServerAttemptClockSnapshot,
  monotonicNow: MonotonicNow = browserMonotonicNow,
): AttemptClock {
  const serverNow = parseTimestamp(snapshot.serverNow, 'serverNow')
  const deadlineAt = parseTimestamp(snapshot.deadlineAt, 'deadlineAt')
  const remainingAtSync = Math.max(0, deadlineAt - serverNow)
  const syncPoint = monotonicNow()
  if (!Number.isFinite(syncPoint)) {
    throw new RangeError('The monotonic clock must return a finite number.')
  }

  const remainingMilliseconds = () => {
    const currentPoint = monotonicNow()
    if (!Number.isFinite(currentPoint)) {
      throw new RangeError('The monotonic clock must return a finite number.')
    }
    const elapsed = Math.max(0, currentPoint - syncPoint)
    return Math.max(0, remainingAtSync - elapsed)
  }

  return {
    remainingMilliseconds,
    remainingSeconds: () => Math.ceil(remainingMilliseconds() / 1000),
    isExpired: () => remainingMilliseconds() === 0,
  }
}
