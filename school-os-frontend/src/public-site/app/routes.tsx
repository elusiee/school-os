import { createRoute } from '@tanstack/react-router'
import { RootLayout } from '@/public-site/app/layout/root-layout'
import { HomePage } from '@/public-site/features/pages/home-page'
import { PageView } from '@/public-site/features/pages/page-view'
import { ContactPage } from '@/public-site/features/pages/contact-page'
import { DocumentationPage } from '@/public-site/features/pages/documentation-page'
import { HelpCentrePage } from '@/public-site/features/pages/help-centre-page'
import { InsightsPage } from '@/public-site/features/pages/insights-page'
import { InsightsArticlePage } from '@/public-site/features/pages/insights-article-page'
import { WhatsNewPage } from '@/public-site/features/pages/whats-new-page'
import { SystemStatusPage } from '@/public-site/features/pages/system-status-page'
import { CareersPage } from '@/public-site/features/pages/careers-page'
import { PartnersPage } from '@/public-site/features/pages/partners-page'
import { PricingPage } from '@/public-site/features/pages/pricing-page'
import { NotFoundPage } from '@/components/layout/forbidden'

export function buildPublicSiteRoute(root: any) {
  const publicLayout = createRoute({
    getParentRoute: () => root,
    id: 'public-site',
    component: RootLayout,
    notFoundComponent: NotFoundPage,
  })

  const r = (path: string, component: any) => createRoute({ getParentRoute: () => publicLayout, path, component })
  const pv = (path: string, slug: string, breadcrumbHref?: string) =>
    createRoute({ getParentRoute: () => publicLayout, path, component: () => <PageView slug={slug} breadcrumbHref={breadcrumbHref} /> })

  const home = createRoute({ getParentRoute: () => publicLayout, path: '/', component: HomePage })

  return publicLayout.addChildren([
    home,
    r('contact', ContactPage),
    pv('about', 'about'),
    pv('solutions', 'solutions'),
    r('pricing', PricingPage),
    pv('faq', 'faq'),
    pv('product', 'product'),
    pv('product/student-records', 'student-records'),
    pv('product/academic-management', 'academic-management'),
    pv('product/attendance', 'attendance'),
    pv('product/assessments-grading', 'assessments-grading'),
    pv('product/report-cards', 'report-cards'),
    pv('product/fees-finance', 'fees-finance'),
    pv('product/parent-portal', 'parent-portal'),
    pv('product/communication', 'communication'),
    pv('product/assignments', 'assignments'),
    pv('product/library', 'library'),
    pv('product/multi-branch', 'multi-branch'),
    r('demo', () => <ContactPage defaultEnquiryType="demo" />),
    pv('downloads', 'downloads'),
    r('documentation', DocumentationPage),
    r('help-centre', HelpCentrePage),
    r('insights', InsightsPage),
    r('insights/$slug', InsightsArticlePage),
    r('whats-new', WhatsNewPage),
    r('system-status', SystemStatusPage),
    pv('security', 'security', '/security'),
    pv('our-story', 'our-story', '/our-story'),
    r('careers', CareersPage),
    r('partners', PartnersPage),
    pv('privacy-policy', 'privacy-policy', '/privacy-policy'),
    pv('terms-of-service', 'terms-of-service', '/terms-of-service'),
    pv('cookie-policy', 'cookie-policy', '/cookie-policy'),
    pv('acceptable-use-policy', 'acceptable-use-policy', '/acceptable-use-policy'),
    r('pages/$slug', PageView),
  ])
}
