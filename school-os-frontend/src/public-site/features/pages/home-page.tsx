import { useQuery } from '@tanstack/react-query'
import { applyMeta } from '@/public-site/app/meta'
import { getPage } from '@/public-site/lib/api/pages'
import { PageContent } from '@/public-site/components/content/page-content'
import { HeroSection } from '@/public-site/components/sections/hero'
import { HeroSlider } from '@/public-site/components/sections/hero-slider'
import { PlatformOverview } from '@/public-site/components/sections/platform-overview'
import { FeaturesSection } from '@/public-site/components/sections/features'
import { ProductPreviewSection } from '@/public-site/components/sections/product-preview'
import { RolesSection } from '@/public-site/components/sections/roles'
import { HowItWorksSection } from '@/public-site/components/sections/how-it-works'
import { WhySchoolOSSection } from '@/public-site/components/sections/why-school-os'
import { CTASection } from '@/public-site/components/sections/cta'

interface PageData {
  slug: string
  title: string
  seoTitle?: string | null
  seoMetaDescription?: string | null
  ogTitle?: string | null
  ogDescription?: string | null
  ogImage?: string | null
  canonicalUrl?: string | null
  isIndexable?: boolean | null
  publishedAt?: string | null
  updatedAt?: string | null
  publishedBlocks?: unknown
}

function hasRenderableBlocks(blocks: unknown): blocks is unknown[] {
  return Array.isArray(blocks) && blocks.length > 0
}

function DefaultHomeContent() {
  return (
    <>
      <HeroSection
        heading="The operating system for modern schools."
        subheading="Admissions, academics, finance, and communication - all in one platform. Built so schools can focus on teaching, not paperwork."
        ctaLabel="Get started"
        ctaUrl="/register"
        secondaryLabel="Find your school"
        secondaryUrl="/school-finder"
        tertiaryLabel="Login to school"
        tertiaryUrl="/login"
        image="/images/product/dashboard-admin.png"
        imageAlt="School OS admin dashboard"
      />
      <HeroSlider />
      <PlatformOverview />
      <FeaturesSection />
      <ProductPreviewSection />
      <RolesSection />
      <HowItWorksSection />
      <WhySchoolOSSection />
      <section className="py-16 lg:py-24 bg-surface-2">
        <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8 text-center">
          <h2 className="text-3xl lg:text-4xl font-bold tracking-tight text-ink mb-4">Careers at School OS</h2>
          <p className="text-lg text-ink-2 max-w-2xl mx-auto mb-8">
            Join us in building software that helps schools run better. Explore open roles or sign in to your candidate account to apply.
          </p>
          <div className="flex flex-wrap justify-center gap-3">
            <a href="/careers/vacancies" className="inline-flex items-center justify-center rounded-lg bg-brand px-5 py-2.5 text-sm font-medium text-brand-ink shadow-md hover:opacity-90">Browse vacancies</a>
            <a href="/careers/login" className="inline-flex items-center justify-center rounded-lg border border-line bg-surface px-5 py-2.5 text-sm font-medium text-ink hover:bg-surface-2">Candidate sign in</a>
            <a href="/careers/register" className="inline-flex items-center justify-center rounded-lg border border-line bg-surface px-5 py-2.5 text-sm font-medium text-ink hover:bg-surface-2">Create candidate account</a>
          </div>
        </div>
      </section>
      <CTASection
        heading="Ready to modernise your school?"
        description="Get in touch with the School OS team. We respond to every enquiry within one business day."
        primaryLabel="Get started"
        primaryUrl="/register"
        secondaryLabel="Find your school"
        secondaryUrl="/school-finder"
      />
    </>
  )
}

export function HomePage() {
  const { data: page, isLoading, error } = useQuery<PageData, Error>({
    queryKey: ['page', 'home'],
    queryFn: () => getPage('home'),
    retry: false,
  })

  const blocks = page?.publishedBlocks
  const hasBlocks = hasRenderableBlocks(blocks)

  if (page) {
    applyMeta({
      title: page.seoTitle ?? page.title,
      description: page.seoMetaDescription ?? undefined,
      canonical: page.canonicalUrl ?? undefined,
      noIndex: page.isIndexable === false,
      og: {
        title: page.ogTitle ?? page.title,
        description: page.ogDescription ?? page.seoMetaDescription ?? undefined,
        image: page.ogImage ?? undefined,
        type: 'website',
      },
    })
  }

  if (isLoading && !page) {
    return (
      <div className="flex flex-col items-center justify-center min-h-[60vh] text-center px-6">
        <p className="text-ink-3">Loading.</p>
      </div>
    )
  }

  return (
    <main>
      {hasBlocks ? <PageContent blocks={blocks} /> : <DefaultHomeContent />}
      {error && !hasBlocks ? <span className="sr-only">CMS home content unavailable; showing default content.</span> : null}
    </main>
  )
}
