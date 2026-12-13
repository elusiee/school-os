import { render, screen } from '@testing-library/react'
import { describe, it, expect, vi, beforeEach } from 'vitest'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { HomePage } from './home-page'

vi.mock('@/public-site/app/meta', () => ({ applyMeta: vi.fn() }))

vi.mock('@/public-site/lib/api/pages', () => ({
  getPage: vi.fn(),
}))

vi.mock('@/public-site/components/sections/hero', () => ({ HeroSection: (p: any) => <div data-testid="fallback-hero">{p.heading}</div> }))
vi.mock('@/public-site/components/sections/hero-slider', () => ({ HeroSlider: () => <div data-testid="fallback-slider" /> }))
vi.mock('@/public-site/components/sections/platform-overview', () => ({ PlatformOverview: () => <div data-testid="fallback-overview" /> }))
vi.mock('@/public-site/components/sections/features', () => ({ FeaturesSection: () => <div data-testid="fallback-features" /> }))
vi.mock('@/public-site/components/sections/product-preview', () => ({ ProductPreviewSection: () => <div data-testid="fallback-preview" /> }))
vi.mock('@/public-site/components/sections/roles', () => ({ RolesSection: () => <div data-testid="fallback-roles" /> }))
vi.mock('@/public-site/components/sections/how-it-works', () => ({ HowItWorksSection: () => <div data-testid="fallback-how" /> }))
vi.mock('@/public-site/components/sections/why-school-os', () => ({ WhySchoolOSSection: () => <div data-testid="fallback-why" /> }))
vi.mock('@/public-site/components/sections/cta', () => ({ CTASection: (p: any) => <div data-testid="fallback-cta">{p.heading}</div> }))

import { getPage } from '@/public-site/lib/api/pages'

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><HomePage /></QueryClientProvider>)
}

describe('HomePage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('renders CMS blocks when home page content is available', async () => {
    vi.mocked(getPage).mockResolvedValue({
      slug: 'home',
      title: 'Home',
      publishedBlocks: [
        { type: 'hero', heading: 'CMS Hero', subheading: 'CMS Sub', ctaLabel: 'Go', ctaUrl: '/pricing', secondaryLabel: 'Demo', secondaryUrl: '/demo' },
        { type: 'text', content: 'CMS body text' },
        { type: 'heading', text: 'CMS section', level: 2 },
        { type: 'features', items: [{ title: 'Feat', description: 'Desc' }] },
        { type: 'cta', heading: 'CMS CTA', text: 'Body', primaryLabel: 'Start', primaryUrl: '/contact' },
      ],
    } as any)

    renderPage()
    expect(await screen.findByText('CMS Hero')).toBeInTheDocument()
    expect(screen.getByText('CMS body text')).toBeInTheDocument()
    expect(screen.getByText('CMS section')).toBeInTheDocument()
    expect(screen.getByText('Feat')).toBeInTheDocument()
    expect(screen.getByText('CMS CTA')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Demo' })).toHaveAttribute('href', '/demo')
    expect(screen.queryByTestId('fallback-hero')).not.toBeInTheDocument()
  })

  it('falls back to default home when CMS page is unavailable', async () => {
    vi.mocked(getPage).mockRejectedValue(new Error('not found'))
    renderPage()
    expect(await screen.findByTestId('fallback-hero')).toBeInTheDocument()
    expect(screen.getByTestId('fallback-cta')).toBeInTheDocument()
    expect(screen.getByTestId('fallback-slider')).toBeInTheDocument()
  })

  it('falls back to default home when CMS page has no blocks', async () => {
    vi.mocked(getPage).mockResolvedValue({ slug: 'home', title: 'Home', publishedBlocks: [] } as any)
    renderPage()
    expect(await screen.findByTestId('fallback-hero')).toBeInTheDocument()
    expect(screen.queryByText('CMS Hero')).not.toBeInTheDocument()
  })
})
