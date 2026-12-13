import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen } from '@testing-library/react'
import { RecruitmentOnboardingTemplatesPage } from './recruitment-onboarding-templates-page'
import { onboardingApi } from '../onboarding-api'

const mockHasAny = vi.fn()

vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({ hasAny: mockHasAny }),
}))

vi.mock('@/stores/toast', () => ({ useToasts: () => ({ push: vi.fn() }) }))

vi.mock('../onboarding-api', () => ({
  onboardingApi: {
    listTemplates: vi.fn(),
    listTemplateVersions: vi.fn(),
    getTemplateVersionDetail: vi.fn(),
    createTemplate: vi.fn(),
    updateTemplate: vi.fn(),
    createDraftTemplate: vi.fn(),
    publishTemplate: vi.fn(),
    addCategory: vi.fn(),
    updateCategory: vi.fn(),
    deleteCategory: vi.fn(),
    reorderCategories: vi.fn(),
    addItem: vi.fn(),
    updateItem: vi.fn(),
    reorderItems: vi.fn(),
  },
}))

describe('RecruitmentOnboardingTemplatesPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockHasAny.mockImplementation((codes: string[]) => codes.includes('CAREER_ONBOARDING_TEMPLATE_MANAGE') || codes.includes('CAREER_ONBOARDING_VIEW'))
    ;(onboardingApi.listTemplates as ReturnType<typeof vi.fn>).mockResolvedValue([])
    ;(onboardingApi.listTemplateVersions as ReturnType<typeof vi.fn>).mockResolvedValue([])
    ;(onboardingApi.getTemplateVersionDetail as ReturnType<typeof vi.fn>).mockResolvedValue({ version: { id: 'v1', versionNumber: 1, status: 'DRAFT', createdAt: new Date().toISOString(), publishedAt: null }, categories: [] })
  })

  it('renders heading and empty state when no templates', async () => {
    render(<RecruitmentOnboardingTemplatesPage />)
    expect(await screen.findByRole('heading', { name: /Onboarding templates/i })).toBeTruthy()
    expect(await screen.findByText(/No templates/i)).toBeTruthy()
  })

  it('hides create template section without TEMPLATE_MANAGE permission', async () => {
    mockHasAny.mockImplementation((codes: string[]) => {
      if (codes.length === 4) return codes.includes('CAREER_ONBOARDING_VIEW')
      if (codes.length === 1 && codes[0] === 'CAREER_ONBOARDING_TEMPLATE_MANAGE') return false
      return false
    })
    render(<RecruitmentOnboardingTemplatesPage />)
    await screen.findByRole('heading', { name: /Onboarding templates/i })
    expect(screen.queryByText('Create a template')).toBeNull()
  })

  it('shows error state when listing templates fails', async () => {
    ;(onboardingApi.listTemplates as ReturnType<typeof vi.fn>).mockRejectedValueOnce(new Error('Network error'))
    render(<RecruitmentOnboardingTemplatesPage />)
    expect(await screen.findByText(/That didn't work|didn't work|error/i)).toBeTruthy()
  })
})
