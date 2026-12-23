import { beforeEach, describe, expect, it, vi } from 'vitest'
import { apiRequest } from '@/lib/api/mutator'
import { getCurriculumProgressHistory, listCurriculumTeachingSections } from './curriculum-api'

vi.mock('@/lib/api/mutator', () => ({
  apiRequest: vi.fn(),
}))

describe('curriculum progress API contracts', () => {
  beforeEach(() => vi.clearAllMocks())

  it('loads sections filtered by a published scheme from the server', async () => {
    vi.mocked(apiRequest).mockResolvedValue([])

    await listCurriculumTeachingSections('scheme-1')

    expect(apiRequest).toHaveBeenCalledWith({
      url: '/curriculum/schemes/scheme-1/sections',
      method: 'GET',
    })
  })

  it('loads item history scoped to the selected scheme and section', async () => {
    vi.mocked(apiRequest).mockResolvedValue([])

    await getCurriculumProgressHistory('scheme-1', 'section-1', 'item-1')

    expect(apiRequest).toHaveBeenCalledWith({
      url: '/curriculum/schemes/scheme-1/sections/section-1/items/item-1/history',
      method: 'GET',
    })
  })
})
