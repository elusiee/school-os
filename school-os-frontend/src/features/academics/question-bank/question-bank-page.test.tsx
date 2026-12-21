import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '@/lib/api/client'
import { QuestionBankPage } from './question-bank-page'

vi.mock('@/lib/api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/client')>()
  return {
    ...actual,
    api: Object.assign(actual.api, { get: vi.fn() }),
  }
})

const apiGet = vi.mocked(api.get)

function renderPage() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={queryClient}>
      <QuestionBankPage />
    </QueryClientProvider>,
  )
}

describe('QuestionBankPage', () => {
  beforeEach(() => {
    apiGet.mockReset()
  })

  it('loads the scoped question list and never renders answer keys', async () => {
    apiGet.mockResolvedValue({
      data: {
        content: [{
          id: 'question-1',
          questionType: 'SINGLE_CHOICE',
          maxMarks: 2,
          difficulty: 'EASY',
          prompt: {
            format: 'assessment-richtext-v1',
            blocks: [{ type: 'paragraph', text: 'What is the capital of Ghana?' }],
          },
          tags: [],
          versionNumber: 1,
          versionStatus: 'APPROVED',
          archived: false,
          answerKey: { correctOptionId: 'secret-answer' },
        }],
        page: { number: 0, size: 20, totalElements: 1, totalPages: 1 },
      },
    } as never)

    renderPage()

    expect(await screen.findAllByText('What is the capital of Ghana?')).toHaveLength(2)
    expect(screen.getByRole('option', { name: 'Single Choice' })).toBeInTheDocument()
    expect(screen.queryByText(/secret-answer/)).not.toBeInTheDocument()
    expect(apiGet).toHaveBeenCalledWith('/question-bank/questions', {
      params: { page: 0, size: 20 },
    })
  })

  it('sends search and type filters to the existing search endpoint', async () => {
    apiGet.mockResolvedValue({
      data: { content: [], page: { number: 0, size: 20, totalElements: 0, totalPages: 0 } },
    } as never)

    renderPage()
    const search = screen.getByLabelText('Search questions')
    fireEvent.change(search, { target: { value: 'fractions' } })
    fireEvent.change(screen.getByLabelText('Question type'), { target: { value: 'NUMERICAL' } })

    await waitFor(() => {
      expect(apiGet).toHaveBeenLastCalledWith('/question-bank/questions', {
        params: { page: 0, size: 20, q: 'fractions', type: 'NUMERICAL' },
      })
    })
  })
})
