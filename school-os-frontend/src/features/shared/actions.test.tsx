import { act, renderHook } from '@testing-library/react'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useRun } from './actions'

const mocks = vi.hoisted(() => ({ push: vi.fn() }))

vi.mock('@/stores/toast', () => ({
  useToasts: (selector: (state: { push: typeof mocks.push }) => unknown) =>
    selector({ push: mocks.push }),
}))

describe('useRun validation notifications', () => {
  beforeEach(() => mocks.push.mockClear())

  it('sends the structured validation reason to the shared error toast', async () => {
    const config = {} as InternalAxiosRequestConfig
    const requestError = new AxiosError('Request failed', undefined, config, null, {
      data: {
        status: 400,
        message: 'The assessment schedule contains conflicts.',
        errors: { invigilators: 'Assign an invigilator before publishing.' },
        issues: [{
          code: 'NO_INVIGILATOR',
          message: 'Assign an invigilator before publishing.',
          field: 'invigilators',
        }],
      },
      status: 400,
      statusText: '',
      headers: {},
      config,
    })
    const { result } = renderHook(() => useRun())
    let succeeded = true

    await act(async () => {
      succeeded = await result.current(async () => {
        throw requestError
      })
    })

    expect(succeeded).toBe(false)
    expect(mocks.push).toHaveBeenCalledWith('Assign an invigilator before publishing.', 'danger')
  })
})
