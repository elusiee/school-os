import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/lib/api/errors'
import {
  getAssessmentPaper, listAssessmentPaperDifficulties, listAssessmentPaperTemplates,
  listAssessmentPaperTopics, saveAssessmentPaper, searchAssessmentPaperQuestions,
  validateAssessmentPaper,
} from '@/lib/api/assessment-papers'
import { AssessmentPaperBuilder } from './assessment-paper-builder'

vi.mock('@/lib/api/assessment-papers', () => ({
  getAssessmentPaper: vi.fn(),
  listAssessmentPaperDifficulties: vi.fn(),
  listAssessmentPaperTemplates: vi.fn(),
  listAssessmentPaperTopics: vi.fn(),
  previewAssessmentPaper: vi.fn(),
  saveAssessmentPaper: vi.fn(),
  searchAssessmentPaperQuestions: vi.fn(),
  validateAssessmentPaper: vi.fn(),
}))
vi.mock('@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller', () => ({
  useListClasses: () => ({ data: [{ id: 'class-1', name: 'Class 1' }], isError: false, isPending: false }),
  useListSubjects: () => ({ data: [{ id: 'subject-1', name: 'Mathematics' }], isError: false, isPending: false }),
}))
vi.mock('@/features/shared/actions', () => ({
  useRun: () => async (action: () => Promise<unknown>) => {
    await action()
    return true
  },
}))

const getPaper = vi.mocked(getAssessmentPaper)
const savePaper = vi.mocked(saveAssessmentPaper)
const listTopics = vi.mocked(listAssessmentPaperTopics)
const listDifficulties = vi.mocked(listAssessmentPaperDifficulties)
const listTemplates = vi.mocked(listAssessmentPaperTemplates)
const searchQuestions = vi.mocked(searchAssessmentPaperQuestions)
const validatePaper = vi.mocked(validateAssessmentPaper)

const assessmentId = 'assessment-1'
const versionId = 'version-1'

function renderBuilder() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={queryClient}>
      <AssessmentPaperBuilder assessmentId={assessmentId} versionId={versionId} canEdit />
    </QueryClientProvider>,
  )
}

describe('AssessmentPaperBuilder', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getPaper.mockRejectedValue(new ApiError({ message: 'No paper configured.', status: 404, kind: 'not_found' }))
    savePaper.mockResolvedValue({
      buildMode: 'MANUAL',
      durationMinutes: 60,
      totalMarks: 100,
      sections: [],
    } as never)
    listTopics.mockResolvedValue([])
    listDifficulties.mockResolvedValue([])
    listTemplates.mockResolvedValue([])
    searchQuestions.mockResolvedValue({
      content: [{
        versionId: 'question-version-1',
        questionType: 'SINGLE_CHOICE',
        maxMarks: 5,
        prompt: { blocks: [{ text: 'What is 2 + 2?' }] },
        versionStatus: 'APPROVED',
      }],
    } as never)
  })

  it('saves selected approved questions into a fixed paper pool', async () => {
    const user = userEvent.setup()
    renderBuilder()

    await user.click(await screen.findByRole('button', { name: 'Add section' }))
    await user.click(screen.getByRole('button', { name: 'Add question pool' }))
    await user.click(screen.getByRole('button', { name: 'Choose questions' }))
    await user.click(await screen.findByRole('checkbox', { name: 'Select What is 2 + 2?' }))
    await user.click(screen.getByRole('button', { name: 'Done' }))
    await user.click(screen.getByRole('button', { name: 'Save paper' }))

    expect(savePaper).toHaveBeenCalledWith(assessmentId, versionId, expect.objectContaining({
      buildMode: 'MANUAL',
      sections: [expect.objectContaining({
        subjectId: 'subject-1',
        pools: [expect.objectContaining({
          selectionStrategy: 'FIXED',
          selectionCount: 1,
          questionVersionIds: ['question-version-1'],
        })],
      })],
    }))
  })

  it('preserves a saved section class when loading and saving the paper', async () => {
    getPaper.mockResolvedValue({
      buildMode: 'MANUAL',
      durationMinutes: 60,
      totalMarks: 5,
      sections: [{
        id: 'section-1',
        subjectId: 'subject-1',
        classId: 'class-1',
        title: 'Section A',
        sectionOrder: 1,
        pools: [],
      }],
    } as never)

    const user = userEvent.setup()
    renderBuilder()
    await screen.findByDisplayValue('Section A')
    await user.click(screen.getByRole('button', { name: 'Save paper' }))

    expect(savePaper).toHaveBeenCalledWith(assessmentId, versionId, expect.objectContaining({
      sections: [expect.objectContaining({ subjectId: 'subject-1', classId: 'class-1' })],
    }))
  })

  it('renders validation feedback returned by the server', async () => {
    validatePaper.mockResolvedValue({
      valid: false,
      calculatedTotalMarks: 0,
      errors: [{ code: 'PAPER_SECTIONS_REQUIRED', message: 'At least one paper section is required.' }],
      warnings: [],
    } as never)

    const user = userEvent.setup()
    renderBuilder()
    await user.click(await screen.findByRole('button', { name: 'Validate paper' }))

    expect(await screen.findByText('At least one paper section is required.')).toBeInTheDocument()
  })
})
