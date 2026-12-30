import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { HidScanInput } from './hid-scan-input'
import type { ScanResult } from './scan-coordinator'

afterEach(() => {
  vi.useRealTimers()
})

describe('HidScanInput', () => {
  it('uses the focused visible field for Enter-framed scans', async () => {
    const user = userEvent.setup()
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) => undefined)
    render(<HidScanInput id="usb-scan" label="Student scanner" source="usb-hid" onScan={onScan} />)

    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    expect(input).toBeVisible()
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    expect(document.activeElement).toBe(input)

    fireEvent.change(input, { target: { value: 'SCHOOL-OS-ID:opaque-token' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(onScan).toHaveBeenCalledOnce())
    expect(onScan.mock.calls[0][0].payload).toBe('SCHOOL-OS-ID:opaque-token')
    expect(onScan.mock.calls[0][0].source).toBe('usb-hid')
    expect(onScan.mock.calls[0][1]).toBeInstanceOf(AbortSignal)
  })

  it('frames Tab suffixes while leaving empty-field keyboard navigation available', async () => {
    const user = userEvent.setup()
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) => undefined)
    render(<HidScanInput id="tab-scan" label="Scanner" suffix="tab" onScan={onScan} />)
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))

    fireEvent.change(input, { target: { value: 'STUDENT-A' } })
    fireEvent.keyDown(input, { key: 'Tab', code: 'Tab' })
    await waitFor(() => expect(onScan).toHaveBeenCalledOnce())
    expect(onScan.mock.calls[0][0].payload).toBe('STUDENT-A')

    await user.tab()
    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Focus scanner input' }))
  })

  it('completes no-suffix input after the configured idle timeout', async () => {
    vi.useFakeTimers()
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) => undefined)
    render(<HidScanInput id="idle-scan" label="Scanner" suffix="none" idleTimeoutMs={100} onScan={onScan} />)
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'STUDENT-B' } })

    await act(async () => {
      vi.advanceTimersByTime(100)
      await Promise.resolve()
    })
    expect(onScan).toHaveBeenCalledOnce()
    expect(onScan.mock.calls[0][0].payload).toBe('STUDENT-B')
  })

  it('does not emit scans for suffix keys without input or unrelated key events', () => {
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) => undefined)
    render(<HidScanInput id="empty-scan" label="Scanner" onScan={onScan} />)
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    fireEvent.focus(input)
    fireEvent.keyDown(input, { key: 'a', code: 'KeyA' })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    expect(onScan).not.toHaveBeenCalled()
    expect(screen.getByRole('status')).toHaveTextContent('Scanner input is focused.')
  })

  it('quarantines malformed input and recovers after explicit rearm', async () => {
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) => undefined)
    const onError = vi.fn()
    render(<HidScanInput id="malformed-scan" label="Scanner" onScan={onScan} onError={onError} />)
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'BAD\u0000ID' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    expect(onError).toHaveBeenCalledWith('invalid-character')
    expect(onScan).not.toHaveBeenCalled()
    expect(screen.getByRole('status')).not.toHaveTextContent('BAD')

    await userEvent.click(screen.getByRole('button', { name: 'Resume scanner input' }))
    fireEvent.change(input, { target: { value: 'STUDENT-C' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(onScan).toHaveBeenCalledOnce())
    expect(onScan.mock.calls[0][0].payload).toBe('STUDENT-C')
  })

  it('requires explicit rearm after oversized input and then recovers', async () => {
    const user = userEvent.setup()
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) => undefined)
    render(<HidScanInput id="bounded-scan" label="Scanner" maximumPayloadLength={8} onScan={onScan} />)
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'TOO-LONG-IDENTIFIER' } })
    expect(screen.getByRole('status')).toHaveTextContent('exceeded the allowed length')
    expect(onScan).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Resume scanner input' }))
    expect(document.activeElement).toBe(input)
    fireEvent.change(input, { target: { value: 'CARD-1' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(onScan).toHaveBeenCalledOnce())
  })

  it('reports consumer failure without exposing payloads and permits retry', async () => {
    const secret = 'SCHOOL-OS-ID:secret-token'
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal): void | Promise<void> => undefined)
      .mockImplementationOnce(() => Promise.reject(new Error(secret)))
      .mockImplementationOnce(() => Promise.resolve())
    render(<HidScanInput id="retry-scan" label="Scanner" onScan={onScan} />)
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    fireEvent.focus(input)

    fireEvent.change(input, { target: { value: secret } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('could not be processed'))
    expect(screen.getByRole('status')).not.toHaveTextContent(secret)

    fireEvent.change(input, { target: { value: secret } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(onScan).toHaveBeenCalledTimes(2))
  })

  it('clears partial input on focus loss and explicitly restores focus for retry', async () => {
    const user = userEvent.setup()
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) => undefined)
    render(
      <>
        <input aria-label="Unrelated form field" />
        <HidScanInput id="focus-scan" label="Scanner" onScan={onScan} />
      </>,
    )
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    const unrelated = screen.getByRole('textbox', { name: 'Unrelated form field' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: 'PARTIAL' } })
    await user.click(unrelated)
    expect(screen.getByRole('status')).toHaveTextContent('Focus was lost')
    expect(input).toHaveValue('')
    expect(onScan).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Resume scanner input' }))
    expect(document.activeElement).toBe(input)
    fireEvent.change(input, { target: { value: 'STUDENT-D' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(onScan).toHaveBeenCalledOnce())
  })

  it('does not capture unrelated form fields or submit their Enter key', async () => {
    const user = userEvent.setup()
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) => undefined)
    const onSubmit = vi.fn()
    render(
      <form onSubmit={(event) => {
        event.preventDefault()
        onSubmit()
      }}>
        <input aria-label="Ordinary field" />
        <HidScanInput id="isolated-scan" label="Scanner" onScan={onScan} />
        <button type="submit">Submit form</button>
      </form>,
    )

    const ordinary = screen.getByRole('textbox', { name: 'Ordinary field' })
    await user.type(ordinary, 'ordinary text')
    await user.keyboard('{Enter}')
    expect(onSubmit).toHaveBeenCalledOnce()
    expect(onScan).not.toHaveBeenCalled()

    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'STUDENT-E' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(onScan).toHaveBeenCalledOnce())
    expect(onSubmit).toHaveBeenCalledOnce()
  })

  it('suppresses duplicate in-flight scans and aborts consumer work on disposal', async () => {
    let resolveScan: (() => void) | undefined
    const pending = new Promise<void>((resolve) => { resolveScan = resolve })
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) => pending)
    const { unmount } = render(<HidScanInput id="lifecycle-scan" label="Scanner" onScan={onScan} />)
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    fireEvent.focus(input)

    fireEvent.change(input, { target: { value: 'STUDENT-F' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(onScan).toHaveBeenCalledOnce())
    const signal = onScan.mock.calls[0][1]

    fireEvent.change(input, { target: { value: 'STUDENT-F' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    expect(onScan).toHaveBeenCalledOnce()

    unmount()
    expect(signal.aborted).toBe(true)
    await act(async () => {
      resolveScan?.()
      await pending
    })
  })

  it('keeps new consumer cancellation registered when configuration changes', async () => {
    const resolvers: Array<() => void> = []
    const onScan = vi.fn((_result: ScanResult, _signal: AbortSignal) =>
      new Promise<void>((resolve) => resolvers.push(resolve)))
    const view = render(<HidScanInput id="reconfigure-scan" label="Scanner" onScan={onScan} />)
    let input = screen.getByRole('textbox', { name: 'Scanner input' })
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'STUDENT-G' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(onScan).toHaveBeenCalledOnce())
    const firstSignal = onScan.mock.calls[0][1]

    view.rerender(<HidScanInput id="reconfigure-scan" label="Scanner" suffix="tab" onScan={onScan} />)
    expect(firstSignal.aborted).toBe(true)
    input = screen.getByRole('textbox', { name: 'Scanner input' })
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'STUDENT-H' } })
    fireEvent.keyDown(input, { key: 'Tab', code: 'Tab' })
    await waitFor(() => expect(onScan).toHaveBeenCalledTimes(2))
    const secondSignal = onScan.mock.calls[1][1]

    await act(async () => {
      resolvers[0]()
      await Promise.resolve()
    })
    view.unmount()
    expect(secondSignal.aborted).toBe(true)
    await act(async () => {
      resolvers[1]()
      await Promise.resolve()
    })
  })
})
