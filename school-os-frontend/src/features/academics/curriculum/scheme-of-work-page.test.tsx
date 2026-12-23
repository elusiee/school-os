import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  createCurriculumScheme,
  getCurriculumProgressHistory,
  getCurriculumProgress,
  listCurriculumSchemes,
  listCurriculumTeachingSections,
  updateCurriculumDraft,
  updateCurriculumProgress,
} from './curriculum-api'
import { SchemeOfWorkPage } from './scheme-of-work-page'

const permissionState = vi.hoisted(() => ({ manage: false, publish: false, progressView: false, historyView: false }))

vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({
    has: (permission: string) =>
      permission === 'CURRICULUM_PROGRESS_UPDATE'
      || (permission === 'CURRICULUM_PROGRESS_VIEW' && permissionState.progressView)
      || (permission === 'CURRICULUM_PROGRESS_HISTORY_VIEW' && permissionState.historyView),
    hasSchoolWide: (permission: string) =>
      (permission === 'SCHEME_OF_WORK_MANAGE' && permissionState.manage)
      || (permission === 'SCHEME_OF_WORK_PUBLISH' && permissionState.publish),
  }),
}))

vi.mock('@/lib/api/generated/endpoints/academic-controller/academic-controller', () => ({
  useListSessions: () => ({ data: [{ id: 'session-1', name: '2026/2027' }], isError: false, isPending: false }),
  useListTerms: () => ({ data: [{ id: 'term-1', name: 'Term 1' }], isError: false, isPending: false }),
}))

vi.mock('@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller', () => ({
  useListClasses: () => ({ data: [{ id: 'class-1', name: 'JSS 1' }], isError: false, isPending: false }),
  useListSubjects: () => ({ data: [{ id: 'subject-1', name: 'Mathematics' }], isError: false, isPending: false }),
}))

vi.mock('@/features/shared/actions', () => ({
  useRun: () => async (action: () => Promise<unknown>) => {
    await action()
    return true
  },
}))

vi.mock('./curriculum-api', () => ({
  archiveCurriculumScheme: vi.fn(),
  createCurriculumScheme: vi.fn(),
  curriculumKeys: {
    schemesBase: () => ['curriculum-schemes'],
    schemes: (filters: Record<string, string | undefined> = {}) => ['curriculum-schemes', filters],
    teachingSections: (schemeId: string) => ['curriculum-teaching-sections', schemeId],
    progress: (schemeId: string, sectionId: string) => ['curriculum-progress', schemeId, sectionId],
    progressHistory: (schemeId: string, sectionId: string, itemId: string) =>
      ['curriculum-progress-history', schemeId, sectionId, itemId],
  },
  getCurriculumProgressHistory: vi.fn(),
  getCurriculumProgress: vi.fn(),
  listCurriculumSchemes: vi.fn(),
  listCurriculumTeachingSections: vi.fn(),
  publishCurriculumScheme: vi.fn(),
  startCurriculumRevision: vi.fn(),
  updateCurriculumDraft: vi.fn(),
  updateCurriculumProgress: vi.fn(),
}))

const loadSchemes = vi.mocked(listCurriculumSchemes)
const loadProgress = vi.mocked(getCurriculumProgress)
const loadProgressHistory = vi.mocked(getCurriculumProgressHistory)
const loadTeachingSections = vi.mocked(listCurriculumTeachingSections)
const saveProgress = vi.mocked(updateCurriculumProgress)
const createScheme = vi.mocked(createCurriculumScheme)
const updateDraft = vi.mocked(updateCurriculumDraft)

describe('SchemeOfWorkPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    permissionState.manage = false
    permissionState.publish = false
    permissionState.progressView = false
    permissionState.historyView = false
    loadSchemes.mockResolvedValue([{
      id: 'scheme-1',
      revisionId: 'revision-1',
      revisionNumber: 1,
      status: 'PUBLISHED',
      academicSessionId: 'session-1',
      termId: 'term-1',
      classId: 'class-1',
      subjectId: 'subject-1',
      weeks: [{
        id: 'week-1',
        label: 'Week 1',
        topics: [{ id: 'item-1', title: 'Patterns', subtopics: [] }],
      }],
    }])
    loadProgress.mockResolvedValue([{
      itemId: 'item-1',
      sectionId: 'section-1',
      status: 'IN_PROGRESS',
      note: null,
      version: 3,
    }])
    loadTeachingSections.mockResolvedValue([{ id: 'section-1', name: 'JSS 1A' }])
    loadProgressHistory.mockResolvedValue([])
    saveProgress.mockResolvedValue({
      itemId: 'item-1',
      sectionId: 'section-1',
      status: 'COMPLETED',
      version: 4,
    })
  })

  it('updates teaching progress for the selected assigned section using its expected version', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const user = userEvent.setup()
    render(<QueryClientProvider client={client}><SchemeOfWorkPage /></QueryClientProvider>)

    await user.click(await screen.findByRole('button', { name: /Revision 1/ }))
    await user.selectOptions(screen.getByRole('combobox', { name: 'Class section' }), 'section-1')
    const progress = await screen.findByRole('combobox', { name: /Delivery status/ })
    await user.selectOptions(progress, 'COMPLETED')
    await user.type(screen.getByRole('textbox', { name: /Progress note/ }), 'Covered examples')
    await user.click(screen.getByRole('button', { name: 'Save progress' }))

    expect(saveProgress).toHaveBeenCalledWith('scheme-1', 'section-1', 'item-1', {
      status: 'COMPLETED',
      expectedVersion: 3,
      note: 'Covered examples',
    })
  })

  it('loads append-only item history when permitted', async () => {
    permissionState.historyView = true
    loadProgressHistory.mockResolvedValue([{
      sectionId: 'section-1',
      itemId: 'item-1',
      previousStatus: 'NOT_STARTED',
      newStatus: 'PENDING',
      note: 'Waiting for materials',
      changedBy: 'teacher-1',
      createdAt: '2026-12-23T10:00:00Z',
    }])
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const user = userEvent.setup()
    render(<QueryClientProvider client={client}><SchemeOfWorkPage /></QueryClientProvider>)

    await user.click(await screen.findByRole('button', { name: /Revision 1/ }))
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Class section' }), 'section-1')
    await user.click(await screen.findByRole('button', { name: 'View history' }))

    expect(await screen.findByText('Not started → Pending')).toBeInTheDocument()
    expect(screen.getByText('Waiting for materials')).toBeInTheDocument()
    expect(loadProgressHistory).toHaveBeenCalledWith('scheme-1', 'section-1', 'item-1')
  })

  it('creates a draft with a selected academic context and validates topic titles', async () => {
    permissionState.manage = true
    createScheme.mockResolvedValue({
      id: 'scheme-new',
      revisionId: 'revision-new',
      revisionNumber: 1,
      status: 'DRAFT',
      academicSessionId: 'session-1',
      termId: 'term-1',
      classId: 'class-1',
      subjectId: 'subject-1',
      weeks: [],
    })
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const user = userEvent.setup()
    render(<QueryClientProvider client={client}><SchemeOfWorkPage /></QueryClientProvider>)

    await user.click(await screen.findByRole('button', { name: 'New scheme' }))
    await user.selectOptions(screen.getAllByRole('combobox', { name: /Academic session/ }).at(-1)!, 'session-1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: /Term/ }).at(-1)!, 'term-1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: /Class/ }).at(-1)!, 'class-1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: /Subject/ }).at(-1)!, 'subject-1')
    await user.click(screen.getByRole('button', { name: 'Add topic' }))

    await user.click(screen.getByRole('button', { name: 'Save draft' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Every topic needs a title')
    expect(createScheme).not.toHaveBeenCalled()

    await user.type(screen.getByRole('textbox', { name: /Topic/ }), 'Number Patterns')
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(createScheme).toHaveBeenCalledWith({
      academicSessionId: 'session-1',
      termId: 'term-1',
      classId: 'class-1',
      subjectId: 'subject-1',
      weeks: [{
        label: 'Week 1',
        description: '',
        topics: [{
          title: 'Number Patterns',
          description: '',
          teachingNotes: '',
          subtopics: [],
        }],
      }],
    })
  })

  it('filters scheme list by academic context and clears term when session changes', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const user = userEvent.setup()
    render(<QueryClientProvider client={client}><SchemeOfWorkPage /></QueryClientProvider>)

    await screen.findByText('Revision 1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: 'Academic session' }).at(0)!, 'session-1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: 'Term' }).at(0)!, 'term-1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: 'Academic session' }).at(0)!, '')

    expect(loadSchemes).toHaveBeenCalledWith({
      sessionId: undefined,
      termId: undefined,
      classId: undefined,
      subjectId: undefined,
    })
  })

  it('reorders draft topics and saves the array order through the draft API', async () => {
    permissionState.manage = true
    loadSchemes.mockResolvedValue([{
      id: 'scheme-draft',
      revisionId: 'revision-draft',
      revisionNumber: 2,
      status: 'DRAFT',
      academicSessionId: 'session-1',
      termId: 'term-1',
      classId: 'class-1',
      subjectId: 'subject-1',
      weeks: [{
        id: 'week-1',
        order: 1,
        label: 'Week 1',
        topics: [
          { id: 'topic-1', order: 1, title: 'First Topic', subtopics: [] },
          { id: 'topic-2', order: 2, title: 'Second Topic', subtopics: [] },
        ],
      }],
    }])
    updateDraft.mockResolvedValue({
      id: 'scheme-draft',
      revisionId: 'revision-draft',
      revisionNumber: 2,
      status: 'DRAFT',
      academicSessionId: 'session-1',
      termId: 'term-1',
      classId: 'class-1',
      subjectId: 'subject-1',
      weeks: [],
    })
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const user = userEvent.setup()
    render(<QueryClientProvider client={client}><SchemeOfWorkPage /></QueryClientProvider>)

    await user.click(await screen.findByRole('button', { name: 'Edit draft' }))
    await user.click(screen.getByRole('button', { name: 'Move topic 2 up' }))
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(updateDraft).toHaveBeenCalledWith('scheme-draft', {
      weeks: [{
        label: 'Week 1',
        description: '',
        topics: [
          { title: 'Second Topic', description: '', teachingNotes: '', subtopics: [] },
          { title: 'First Topic', description: '', teachingNotes: '', subtopics: [] },
        ],
      }],
    })
  })
})
