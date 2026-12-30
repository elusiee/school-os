import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useToasts } from './toast'

describe('toast lifetime', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    useToasts.setState({ toasts: [] })
  })

  afterEach(() => {
    useToasts.setState({ toasts: [] })
    vi.clearAllTimers()
    vi.useRealTimers()
  })

  it('keeps error messages visible for ten seconds', () => {
    useToasts.getState().push('Check the conflicting schedule details.', 'danger')

    expect(useToasts.getState().toasts).toHaveLength(1)
    vi.advanceTimersByTime(9_999)
    expect(useToasts.getState().toasts).toHaveLength(1)
    vi.advanceTimersByTime(1)
    expect(useToasts.getState().toasts).toHaveLength(0)
  })
})
