import { useCallback, useEffect, useMemo, useRef, useState, type KeyboardEvent } from 'react'
import { Button } from '@/components/ui/button'
import { Card, Field, Input } from '@/components/ui/primitives'
import {
  ScanCoordinator,
  type ScanError,
  type ScanInputSource,
  type ScanResult,
  type ScanSuffix,
} from './scan-coordinator'

export type HidScanInputError = ScanError | 'focus-lost' | 'handler-failed'

export interface HidScanInputProps {
  id: string
  label: string
  /** Reuse one coordinator when camera and HID inputs feed the same workflow. */
  coordinator?: ScanCoordinator
  suffix?: ScanSuffix
  /** Advisory configuration only; browsers cannot prove USB vs Bluetooth HID. */
  source?: Extract<ScanInputSource, 'usb-hid' | 'bluetooth-hid' | 'unknown'>
  enabled?: boolean
  idleTimeoutMs?: number
  maximumPayloadLength?: number
  /** Map `result.payload` to the consumer's existing backend request; honor the signal for cancellation. */
  onScan: (result: ScanResult, signal: AbortSignal) => void | Promise<void>
  onError?: (error: HidScanInputError) => void
}

const ERROR_MESSAGES: Record<ScanError, string> = {
  empty: 'No scan data was received.',
  'too-long': 'The scan exceeded the allowed length. Clear the scanner buffer and retry.',
  'invalid-character': 'The scan contained unsupported control characters. Clear the scanner buffer and retry.',
  incomplete: 'The scan was incomplete and has been cleared. Resume scanning to try again.',
  'source-changed': 'The input source changed during a scan. Resume scanning before trying again.',
  backpressure: 'Too many scans are pending. Wait for processing or retry after the current scans finish.',
  disposed: 'This scanner input is no longer active.',
}

export function HidScanInput({
  id,
  label,
  coordinator: sharedCoordinator,
  suffix = 'enter',
  source = 'unknown',
  enabled = true,
  idleTimeoutMs = 750,
  maximumPayloadLength = 2048,
  onScan,
  onError,
}: HidScanInputProps) {
  const coordinator = useMemo(
    () => sharedCoordinator ?? new ScanCoordinator({ suffix, idleTimeoutMs, maximumPayloadLength }),
    [sharedCoordinator, suffix, idleTimeoutMs, maximumPayloadLength],
  )
  const inputRef = useRef<HTMLInputElement>(null)
  const onScanRef = useRef(onScan)
  const onErrorRef = useRef(onError)
  const controllersRef = useRef(new Set<AbortController>())
  const lifecycleRef = useRef(0)
  const draftRef = useRef('')
  const [draft, setDraft] = useState('')
  const [focused, setFocused] = useState(false)
  const [needsRearm, setNeedsRearm] = useState(false)
  const [status, setStatus] = useState('Focus the scan field before scanning.')

  onScanRef.current = onScan
  onErrorRef.current = onError

  const setCurrentDraft = useCallback((value: string) => {
    draftRef.current = value
    setDraft(value)
  }, [])

  const setScanError = useCallback((reason: ScanError | 'focus-lost' | 'handler-failed') => {
    const message = reason === 'focus-lost'
      ? 'Focus was lost; the partial scan was cleared. Resume scanning to try again.'
      : reason === 'handler-failed'
        ? 'The scan could not be processed. Check connectivity and retry.'
        : ERROR_MESSAGES[reason]
    setStatus(message)
    onErrorRef.current?.(reason)
  }, [])

  const submitAcceptedScan = useCallback((submissionId: number, result: ScanResult) => {
    const controller = new AbortController()
    const lifecycle = lifecycleRef.current
    controllersRef.current.add(controller)
    setStatus('Scan received. The consuming workflow must validate it.')

    void Promise.resolve()
      .then(() => onScanRef.current(result, controller.signal))
      .then(() => {
        coordinator.complete(submissionId, Date.now())
      })
      .catch(() => {
        coordinator.fail(submissionId)
        if (!controller.signal.aborted && lifecycleRef.current === lifecycle) {
          setScanError('handler-failed')
        }
      })
      .finally(() => {
        controllersRef.current.delete(controller)
      })
  }, [coordinator, setScanError])

  const consumeEvents = useCallback((events: ReturnType<ScanCoordinator['feedText']>) => {
    for (const event of events) {
      if (event.kind === 'accepted') {
        submitAcceptedScan(event.submissionId, event.result)
      } else if (event.kind === 'rejected') {
        setScanError(event.reason)
      } else if (event.kind === 'duplicate') {
        setStatus('Duplicate scan ignored.')
      } else {
        setScanError('backpressure')
      }
    }
    setNeedsRearm(coordinator.requiresRearm)
  }, [coordinator, setScanError, submitAcceptedScan])

  useEffect(() => {
    const lifecycle = ++lifecycleRef.current
    return () => {
      if (lifecycleRef.current === lifecycle) lifecycleRef.current += 1
      controllersRef.current.forEach((controller) => controller.abort())
      controllersRef.current.clear()
      if (sharedCoordinator) coordinator.cancelPartial()
      else coordinator.dispose()
    }
  }, [coordinator, sharedCoordinator])

  useEffect(() => {
    if (!enabled || !draft || !focused || needsRearm) return
    const timer = window.setTimeout(() => {
      const now = Date.now()
      consumeEvents(coordinator.feedText(draft, source, now))
      const expired = coordinator.expire(now + idleTimeoutMs)
      if (expired) consumeEvents([expired])
      setCurrentDraft('')
      setNeedsRearm(coordinator.requiresRearm)
    }, idleTimeoutMs)
    return () => window.clearTimeout(timer)
  }, [coordinator, consumeEvents, draft, enabled, focused, idleTimeoutMs, needsRearm, setCurrentDraft, source])

  const focusScanField = () => {
    if (!enabled) return
    if (needsRearm || coordinator.requiresRearm) {
      coordinator.rearm()
      setNeedsRearm(coordinator.requiresRearm)
      setStatus('Scanner input is ready.')
    }
    inputRef.current?.focus()
  }

  const cancelDraft = () => {
    if (!draftRef.current) return
    consumeEvents(coordinator.feedText(draftRef.current, source, Date.now()))
    const cancelled = coordinator.cancelPartial()
    if (cancelled?.kind === 'rejected') setScanError('focus-lost')
    setCurrentDraft('')
    setNeedsRearm(coordinator.requiresRearm)
  }

  const handleChange = (value: string) => {
    if (value.length > maximumPayloadLength) {
      consumeEvents([coordinator.offerPayload(value, source, Date.now())])
      setCurrentDraft('')
      setNeedsRearm(true)
      setScanError('too-long')
      return
    }
    if (needsRearm || coordinator.requiresRearm) {
      setCurrentDraft('')
      return
    }
    setCurrentDraft(value)
    if (value) setStatus('Scan input in progress.')
  }

  const handleKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'Escape') {
      event.preventDefault()
      cancelDraft()
      setStatus('Partial scan cleared. Resume scanning when ready.')
      return
    }
    if (event.key === 'Enter') {
      event.preventDefault()
      event.stopPropagation()
      if (draftRef.current && !needsRearm && !coordinator.requiresRearm) {
        consumeEvents(coordinator.feedText(`${draftRef.current}\r`, source, Date.now()))
        setCurrentDraft('')
      }
      return
    }
    if (event.key === 'Tab' && suffix === 'tab' && draftRef.current) {
      if (needsRearm || coordinator.requiresRearm) return
      event.preventDefault()
      event.stopPropagation()
      consumeEvents(coordinator.feedText(`${draftRef.current}\t`, source, Date.now()))
      setCurrentDraft('')
    }
  }

  return (
    <Card className="space-y-3 p-4">
      <div>
        <h3 className="text-sm font-semibold text-ink">{label}</h3>
        <p className="mt-1 text-xs text-ink-3">
          USB and Bluetooth HID scanners type into this focused field. Input source is advisory, not proof of scanner hardware.
        </p>
      </div>
      <Field
        id={id}
        label="Scanner input"
        hint={suffix === 'none'
          ? `No suffix: a scan completes after ${idleTimeoutMs} ms of idle input.`
          : `Configured suffix: ${suffix === 'enter' ? 'Enter' : 'Tab'}. Press Escape to clear a partial scan.`}
      >
        {(aria) => (
          <Input
            {...aria}
            ref={inputRef}
            type="text"
            autoComplete="off"
            autoCapitalize="off"
            spellCheck={false}
            inputMode="text"
            disabled={!enabled}
            readOnly={needsRearm || coordinator.requiresRearm}
            value={draft}
            onChange={(event) => handleChange(event.currentTarget.value)}
            onKeyDown={handleKeyDown}
            onFocus={() => {
              setFocused(true)
              setStatus('Scanner input is focused.')
            }}
            onBlur={() => {
              setFocused(false)
              cancelDraft()
            }}
          />
        )}
      </Field>
      <div className="flex flex-wrap items-center gap-3">
        <Button type="button" variant="secondary" onClick={focusScanField} disabled={!enabled}>
          {needsRearm ? 'Resume scanner input' : 'Focus scanner input'}
        </Button>
        <span role="status" aria-live="polite" className="text-xs text-ink-2">{status}</span>
      </div>
    </Card>
  )
}
