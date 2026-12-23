import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ParentCurriculum } from '@/features/academics/curriculum/curriculum-api'
import { getParentCurriculumSchemes } from '@/features/academics/curriculum/curriculum-api'
import { ChildCurriculumPage } from './child-curriculum-page'

const parentChildren = vi.hoisted(() => ({
  data: [
    { studentProfileId: 'linked-child-1', firstName: 'Amina', lastName: 'Learner', classSectionName: 'Year 4 Blue' },
    { studentProfileId: 'linked-child-2', firstName: 'Tomi', lastName: 'Learner', classSectionName: 'Year 2 Green' },
  ],
  isPending: false,
  isError: false,
  error: undefined as unknown,
  refetch: vi.fn(),
}))

vi.mock('@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller', () => ({
  useGetMyChildrenCrossBranch: () => parentChildren,
}))

vi.mock('@/features/academics/curriculum/curriculum-api', () => ({
  curriculumKeys: { parentSchemes: (studentId: string) => ['parent-curriculum-schemes', studentId] },
  getParentCurriculumSchemes: vi.fn(),
}))

const loadCurriculum = vi.mocked(getParentCurriculumSchemes)

const firstChildCurriculum: ParentCurriculum = {
  studentName: 'Amina Learner',
  academicSessionName: '2026-2027',
  termName: 'Term 1',
  className: 'Year 4',
  sectionName: 'Blue',
  schemes: [{
    termName: 'Term 1',
    subjectName: 'Science',
    publishedAt: '2026-09-01T10:00:00Z',
    lastUpdatedAt: '2026-10-05T11:30:00Z',
    coverage: { totalItems: 4, notStartedItems: 1, inProgressItems: 1, pendingItems: 1, completedItems: 1 },
    weeks: [{
      order: 1,
      label: 'Week 1',
      topics: [
        {
          order: 1,
          title: 'Living things',
          progress: 'IN_PROGRESS',
          lastUpdatedAt: '2026-10-03T10:00:00Z',
          subtopics: [{
            order: 1,
            title: 'Plant needs',
            progress: 'PENDING',
            lastUpdatedAt: '2026-10-05T11:30:00Z',
          }],
        },
        {
          order: 2,
          title: 'Materials',
          progress: 'COMPLETED',
          subtopics: [{
            order: 1,
            title: 'Uses of materials',
            progress: 'NOT_STARTED',
          }],
        },
      ],
    }],
  }],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><ChildCurriculumPage /></QueryClientProvider>)
}

describe('ChildCurriculumPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    parentChildren.data = [
      { studentProfileId: 'linked-child-1', firstName: 'Amina', lastName: 'Learner', classSectionName: 'Year 4 Blue' },
      { studentProfileId: 'linked-child-2', firstName: 'Tomi', lastName: 'Learner', classSectionName: 'Year 2 Green' },
    ]
    parentChildren.isPending = false
    parentChildren.isError = false
    parentChildren.error = undefined
    loadCurriculum.mockResolvedValue(firstChildCurriculum)
  })

  it('shows school context, published plan, actual coverage and all four progress states without private notes', async () => {
    renderPage()

    expect(await screen.findByText('Living things')).toBeInTheDocument()
    expect(screen.getByText('Science')).toBeInTheDocument()
    expect(screen.getByText('2026-2027')).toBeInTheDocument()
    expect(screen.getByText('Year 4')).toBeInTheDocument()
    expect(screen.getByText('Blue')).toBeInTheDocument()
    expect(screen.getByText('1 of 4 learning items completed')).toBeInTheDocument()
    expect(screen.getAllByText('Not started')).toHaveLength(2)
    expect(screen.getAllByText('In progress')).toHaveLength(2)
    expect(screen.getAllByText('Pending')).toHaveLength(2)
    expect(screen.getAllByText('Completed')).toHaveLength(2)
    expect(screen.getByText(/Last teaching update:/)).toBeInTheDocument()
    expect(loadCurriculum).toHaveBeenCalledWith('linked-child-1')
    expect(screen.queryByText(/teacher note|internal progress note/i)).not.toBeInTheDocument()
  })

  it('loads a different curriculum when the parent selects another linked child', async () => {
    loadCurriculum.mockImplementation(async (studentId) => ({
      ...firstChildCurriculum,
      studentName: studentId === 'linked-child-2' ? 'Tomi Learner' : 'Amina Learner',
      schemes: studentId === 'linked-child-2'
        ? [{ ...firstChildCurriculum.schemes[0], subjectName: 'Art' }]
        : firstChildCurriculum.schemes,
    }))
    renderPage()

    fireEvent.change(screen.getByLabelText('Child'), { target: { value: 'linked-child-2' } })

    expect(await screen.findByText('Art')).toBeInTheDocument()
    expect(loadCurriculum).toHaveBeenCalledWith('linked-child-2')
  })

  it('shows the selected child context when no schemes are published', async () => {
    loadCurriculum.mockResolvedValue({ ...firstChildCurriculum, schemes: [] })
    renderPage()

    expect(await screen.findByText('No published learning plans yet')).toBeInTheDocument()
    expect(screen.getByText('Term 1')).toBeInTheDocument()
    expect(screen.getByText('Blue')).toBeInTheDocument()
  })

  it('shows an error and allows retry when curriculum cannot be loaded', async () => {
    loadCurriculum.mockRejectedValueOnce(new Error('Network unavailable'))
      .mockResolvedValueOnce(firstChildCurriculum)
    renderPage()

    expect(await screen.findByRole('alert')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText('Living things')).toBeInTheDocument()
  })
})
