/** Adapter-supplied diagnostic metadata, never proof of hardware or authorization. */
export type ScanInputSource = 'camera' | 'usb-hid' | 'bluetooth-hid' | 'unknown'
export type ScanSuffix = 'enter' | 'tab' | 'none'

export type ScanError =
  | 'empty'
  | 'too-long'
  | 'invalid-character'
  | 'incomplete'
  | 'source-changed'
  | 'backpressure'
  | 'disposed'

export interface ScanCoordinatorOptions {
  suffix?: ScanSuffix
  idleTimeoutMs?: number
  duplicateWindowMs?: number
  maximumPayloadLength?: number
  maximumInputLength?: number
  maximumEventsPerFeed?: number
  maximumInFlightSubmissions?: number
  maximumTrackedSubmissions?: number
}

export class ScanResult {
  constructor(
    readonly payload: string,
    readonly source: ScanInputSource,
    readonly capturedAtMs: number,
  ) {}

  toString() {
    return `ScanResult(source=${this.source}, capturedAtMs=${this.capturedAtMs}, payload=<redacted>)`
  }

  /** Diagnostic serialization is redacted; API callers must explicitly map `payload`. */
  toJSON() {
    return { source: this.source, capturedAtMs: this.capturedAtMs, payload: '<redacted>' }
  }
}

export type ScanEvent =
  | { kind: 'accepted'; submissionId: number; result: ScanResult }
  | { kind: 'duplicate' }
  | { kind: 'rejected'; reason: ScanError }
  | { kind: 'backpressure' }

const DEFAULT_IDLE_TIMEOUT_MS = 750
const DEFAULT_DUPLICATE_WINDOW_MS = 750
const DEFAULT_MAXIMUM_PAYLOAD_LENGTH = 2048
const DEFAULT_MAXIMUM_INPUT_LENGTH = 8192
const DEFAULT_MAXIMUM_EVENTS_PER_FEED = 32
const DEFAULT_MAXIMUM_IN_FLIGHT_SUBMISSIONS = 16
const DEFAULT_MAXIMUM_TRACKED_SUBMISSIONS = 128

export class ScanCoordinator {
  private readonly suffix: ScanSuffix
  private readonly idleTimeoutMs: number
  private readonly duplicateWindowMs: number
  private readonly maximumPayloadLength: number
  private readonly maximumInputLength: number
  private readonly maximumEventsPerFeed: number
  private readonly maximumInFlightSubmissions: number
  private readonly maximumTrackedSubmissions: number
  private buffer = ''
  private bufferSource: ScanInputSource | undefined
  private lastInputAtMs: number | undefined
  private rearmRequired = false
  private nextSubmissionId = 1
  private readonly inFlight = new Map<number, string>()
  private readonly inFlightPayloads = new Set<string>()
  private readonly recentlyCompleted = new Map<string, number>()
  private disposed = false
  private currentError: ScanError | undefined

  constructor(options: ScanCoordinatorOptions = {}) {
    this.suffix = options.suffix ?? 'enter'
    this.idleTimeoutMs = options.idleTimeoutMs ?? DEFAULT_IDLE_TIMEOUT_MS
    this.duplicateWindowMs = options.duplicateWindowMs ?? DEFAULT_DUPLICATE_WINDOW_MS
    this.maximumPayloadLength = options.maximumPayloadLength ?? DEFAULT_MAXIMUM_PAYLOAD_LENGTH
    this.maximumInputLength = options.maximumInputLength ?? DEFAULT_MAXIMUM_INPUT_LENGTH
    this.maximumEventsPerFeed = options.maximumEventsPerFeed ?? DEFAULT_MAXIMUM_EVENTS_PER_FEED
    this.maximumInFlightSubmissions = options.maximumInFlightSubmissions ?? DEFAULT_MAXIMUM_IN_FLIGHT_SUBMISSIONS
    this.maximumTrackedSubmissions = options.maximumTrackedSubmissions ?? DEFAULT_MAXIMUM_TRACKED_SUBMISSIONS

    if (!Number.isFinite(this.idleTimeoutMs) || this.idleTimeoutMs <= 0) {
      throw new RangeError('idleTimeoutMs must be a positive finite number')
    }
    if (!Number.isFinite(this.duplicateWindowMs) || this.duplicateWindowMs < 0) {
      throw new RangeError('duplicateWindowMs must be a non-negative finite number')
    }
    if (!Number.isInteger(this.maximumPayloadLength) || this.maximumPayloadLength <= 0) {
      throw new RangeError('maximumPayloadLength must be a positive integer')
    }
    if (!Number.isInteger(this.maximumInputLength) || this.maximumInputLength <= 0) {
      throw new RangeError('maximumInputLength must be a positive integer')
    }
    if (!Number.isInteger(this.maximumEventsPerFeed) || this.maximumEventsPerFeed < 2) {
      throw new RangeError('maximumEventsPerFeed must be an integer of at least 2')
    }
    if (!Number.isInteger(this.maximumInFlightSubmissions) || this.maximumInFlightSubmissions <= 0) {
      throw new RangeError('maximumInFlightSubmissions must be a positive integer')
    }
    if (!Number.isInteger(this.maximumTrackedSubmissions)
      || this.maximumTrackedSubmissions < this.maximumInFlightSubmissions) {
      throw new RangeError('maximumTrackedSubmissions must be at least maximumInFlightSubmissions')
    }
  }

  get isBuffering() {
    return this.buffer.length > 0
  }

  get requiresRearm() {
    return this.rearmRequired
  }

  get error() {
    return this.currentError
  }

  /**
   * Accept text explicitly supplied by an input adapter. This does not
   * attach listeners, infer hardware, or validate student identity.
   */
  feedText(text: string, source: ScanInputSource, nowMs: number): ScanEvent[] {
    if (this.disposed) return [this.reject('disposed')]
    if (text.length > this.maximumInputLength) {
      this.requireRearm()
      return [this.reject('too-long')]
    }
    if (this.rearmRequired) return []

    const events: ScanEvent[] = []
    if (this.buffer.length > 0 && this.bufferSource !== source) {
      this.requireRearm()
      this.appendFeedEvent(events, () => this.reject('source-changed'))
      return events
    }

    for (let index = 0; index < text.length; index += 1) {
      const character = text[index]

      if (this.isSuffix(character)) {
        if (this.buffer.length === 0) continue
        if (!this.hasFeedEventCapacity(events)) break
        const payload = this.buffer
        this.clearBuffer()
        this.appendFeedEvent(events, () => this.offerPayload(payload, source, nowMs))
        if (this.rearmRequired) break
        continue
      }

      if (this.isFrameBoundary(character)) {
        if (this.buffer.length > 0) {
          this.requireRearm()
          if (!this.appendFeedEvent(events, () => this.reject('invalid-character'))) break
          break
        }
        continue
      }

      if (this.isControlCharacter(character)) {
        this.requireRearm()
        if (!this.appendFeedEvent(events, () => this.reject('invalid-character'))) break
        break
      }

      this.bufferSource ??= source
      this.buffer += character
      this.lastInputAtMs = nowMs
      if (this.buffer.length > this.maximumPayloadLength) {
        this.requireRearm()
        if (!this.appendFeedEvent(events, () => this.reject('too-long'))) break
        break
      }
    }
    return events
  }

  /**
   * Camera adapters can submit a complete decoded payload without passing
   * through keyboard suffix framing.
   */
  offerPayload(payload: string, source: ScanInputSource, capturedAtMs: number): ScanEvent {
    if (this.disposed) return this.reject('disposed')
    if (payload.length > this.maximumPayloadLength) return this.reject('too-long')
    if (payload.trim().length === 0) return this.reject('empty')
    for (let index = 0; index < payload.length; index += 1) {
      if (this.isControlCharacter(payload[index])) return this.reject('invalid-character')
    }

    this.pruneCompleted(capturedAtMs)
    if (this.inFlightPayloads.has(payload) || this.recentlyCompleted.has(payload)) {
      return { kind: 'duplicate' }
    }
    if (this.inFlight.size >= this.maximumInFlightSubmissions
      || this.inFlight.size + this.recentlyCompleted.size >= this.maximumTrackedSubmissions) {
      this.currentError = 'backpressure'
      return { kind: 'backpressure' }
    }

    this.currentError = undefined
    const submissionId = this.nextSubmissionId++
    this.inFlight.set(submissionId, payload)
    this.inFlightPayloads.add(payload)
    return {
      kind: 'accepted',
      submissionId,
      result: new ScanResult(payload, source, capturedAtMs),
    }
  }

  /**
   * No-suffix input completes after idle timeout. In suffix mode, an
   * incomplete timeout requires an explicit rearm; delayed tails are ignored.
   */
  expire(nowMs: number): ScanEvent | undefined {
    if (this.disposed || this.rearmRequired) return undefined
    this.pruneCompleted(nowMs)
    if (this.lastInputAtMs === undefined) return undefined
    if (nowMs - this.lastInputAtMs < this.idleTimeoutMs) return undefined

    if (this.buffer.length === 0) return undefined

    const payload = this.buffer
    const source = this.bufferSource ?? 'unknown'
    this.clearBuffer()
    if (this.suffix !== 'none') {
      this.rearmRequired = true
      return this.reject('incomplete')
    }
    return this.offerPayload(payload, source, nowMs)
  }

  /** Clear and quarantine a partial frame after focus loss or user cancellation. */
  cancelPartial(): ScanEvent | undefined {
    if (this.disposed) return this.reject('disposed')
    if (this.buffer.length === 0) return undefined
    this.requireRearm()
    return this.reject('incomplete')
  }

  /** Release a successfully processed scan while retaining exact duplicate protection. */
  complete(submissionId: number, completedAtMs: number): boolean {
    const payload = this.release(submissionId)
    if (payload === undefined) return false
    if (this.duplicateWindowMs > 0) {
      this.pruneCompleted(completedAtMs)
      this.recentlyCompleted.set(payload, completedAtMs + this.duplicateWindowMs)
    }
    return true
  }

  /** Release a failed operation without suppressing a safe retry. */
  fail(submissionId: number): boolean {
    return this.release(submissionId) !== undefined
  }

  clearError() {
    this.currentError = undefined
  }

  /** Deliberately re-arm framing without restoring invalidated submission IDs. */
  rearm(): boolean {
    if (this.disposed) return false
    this.resetFrame()
    this.rearmRequired = false
    this.currentError = undefined
    return true
  }

  /** Reset the active workflow; old in-flight completions become invalid. */
  reset() {
    if (this.disposed) return
    this.resetFrame()
    this.rearmRequired = false
    this.inFlight.clear()
    this.inFlightPayloads.clear()
    this.recentlyCompleted.clear()
    this.currentError = undefined
  }

  /** Dispose clears all transient scan data and permanently disables this coordinator. */
  dispose() {
    if (this.disposed) return
    this.resetFrame()
    this.rearmRequired = true
    this.inFlight.clear()
    this.inFlightPayloads.clear()
    this.recentlyCompleted.clear()
    this.currentError = undefined
    this.disposed = true
  }

  private release(submissionId: number) {
    const payload = this.inFlight.get(submissionId)
    if (payload === undefined) return undefined
    this.inFlight.delete(submissionId)
    this.inFlightPayloads.delete(payload)
    return payload
  }

  private pruneCompleted(nowMs: number) {
    for (const [payload, expiresAtMs] of this.recentlyCompleted) {
      if (expiresAtMs <= nowMs) this.recentlyCompleted.delete(payload)
    }
  }

  private clearBuffer() {
    this.buffer = ''
    this.bufferSource = undefined
    this.lastInputAtMs = undefined
  }

  private resetFrame() {
    this.clearBuffer()
  }

  private requireRearm() {
    this.resetFrame()
    this.rearmRequired = true
  }

  private reject(reason: ScanError): ScanEvent {
    this.currentError = reason
    return { kind: 'rejected', reason }
  }

  private hasFeedEventCapacity(events: ScanEvent[]) {
    if (events.length < this.maximumEventsPerFeed - 1) return true
    events.push({ kind: 'backpressure' })
    this.currentError = 'backpressure'
    this.requireRearm()
    return false
  }

  private appendFeedEvent(events: ScanEvent[], createEvent: () => ScanEvent) {
    if (!this.hasFeedEventCapacity(events)) return false
    events.push(createEvent())
    return true
  }

  private isSuffix(character: string) {
    if (this.suffix === 'enter') return character === '\r' || character === '\n'
    if (this.suffix === 'tab') return character === '\t'
    return false
  }

  private isFrameBoundary(character: string) {
    return character === '\r' || character === '\n' || character === '\t'
  }

  private isControlCharacter(character: string) {
    const code = character.codePointAt(0) ?? 0
    return code < 0x20 || code === 0x7f
  }
}
