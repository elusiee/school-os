import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen } from '@testing-library/react'
import { RecruitmentVacanciesPage } from './recruitment-vacancies-page'

vi.mock('@tanstack/react-router', () => ({
  useNavigate: () => vi.fn(),
  useSearch: () => ({ q: '', status: 'ALL', employmentType: 'ALL', page: '0', size: '20', scope: 'CURRENT_BRANCH' }),
}))

vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({ hasAny: (codes: string[]) => codes.includes('CAREER_VACANCY_MANAGE') || codes.includes('CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES') }),
}))

vi.mock('@/stores/toast', () => ({ useToasts: () => ({ push: vi.fn() }) }))
vi.mock('@/lib/tenant/scope', () => ({ scope: { setRecruitmentScope: vi.fn(), getBranchId: () => null } }))
vi.mock('../recruitment-api', () => ({
  recruitmentApi: {
    listVacancies: vi.fn().mockResolvedValue({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
    createVacancy: vi.fn(),
    updateVacancy: vi.fn(),
    publishVacancy: vi.fn(),
    closeVacancy: vi.fn(),
    archiveVacancy: vi.fn(),
  },
}))

describe('RecruitmentVacanciesPage', () => {
  beforeEach(() => vi.clearAllMocks())

  it('renders recruitment scope controls', async () => {
    render(<RecruitmentVacanciesPage />)
    expect(await screen.findByText(/Recruitment vacancies/i)).toBeTruthy()
    expect(screen.getAllByText(/Recruitment scope/i).length).toBeGreaterThan(0)
    expect(screen.getByText(/Current branch/i)).toBeTruthy()
  })
})
