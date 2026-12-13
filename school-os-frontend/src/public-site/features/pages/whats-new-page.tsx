import { Link } from '@tanstack/react-router'
import { Button } from '@/public-site/components/ui/button'
import { Container } from '@/public-site/components/ui/container'

const updates = [
  {
    label: 'Website',
    title: 'Public website with CMS-managed pages and Insights',
    description:
      'School OS includes a public website where pages and Insights articles can be managed from the admin CMS. Content can be drafted, reviewed, and published before it appears publicly.',
    links: [
      { label: 'Read Insights', to: '/insights' },
      { label: 'Explore product', to: '/product' },
    ],
  },
  {
    label: 'Plans',
    title: 'Public pricing based on active plans',
    description:
      'The pricing page shows currently active public plans configured in School OS. When a school selects a plan, that selection can be carried into the account registration flow.',
    links: [
      { label: 'View pricing', to: '/pricing' },
      { label: 'Get started', to: '/pricing' },
    ],
  },
  {
    label: 'Platform',
    title: 'Connected tools for everyday school operations',
    description:
      'School OS brings key school workflows into one system, including student records, academics, attendance, assessments and grading, report cards, fees and payments, communication, parent access, and role-based administration.',
    links: [
      { label: 'See solutions', to: '/solutions' },
      { label: 'View all modules', to: '/product' },
    ],
  },
] as const

export function WhatsNewPage() {
  return (
    <section className="py-12 lg:py-24">
      <Container>
        <div className="mx-auto max-w-3xl text-center mb-12">
          <h1 className="text-3xl lg:text-5xl font-bold tracking-tight mb-4">What&apos;s New</h1>
          <p className="text-lg text-muted-foreground">
            A look at the latest School OS product updates and highlights.
          </p>
        </div>

        <div className="mx-auto max-w-4xl space-y-6">
          {updates.map((item) => (
            <article key={item.title} className="rounded-lg border border-border bg-background p-6 lg:p-8">
              <p className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-3">{item.label}</p>
              <h2 className="text-xl lg:text-2xl font-semibold tracking-tight mb-3">{item.title}</h2>
              <p className="text-muted-foreground leading-relaxed mb-5">{item.description}</p>
              <div className="flex flex-wrap gap-3">
                {item.links.map((link) => (
                  <Button key={link.label} asChild variant="secondary" size="sm">
                    <Link to={link.to}>{link.label}</Link>
                  </Button>
                ))}
              </div>
            </article>
          ))}
        </div>

        <div className="mx-auto max-w-4xl mt-10 rounded-lg border border-border bg-muted/50 p-6 lg:p-8 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div>
            <h3 className="font-semibold mb-1">Want to see School OS in action?</h3>
            <p className="text-sm text-muted-foreground">Book a demo or create an account to explore the platform.</p>
          </div>
          <div className="flex gap-3">
            <Button asChild>
              <Link to="/demo">Book a demo</Link>
            </Button>
            <Button asChild variant="secondary">
              <Link to="/pricing">Get started</Link>
            </Button>
          </div>
        </div>
      </Container>
    </section>
  )
}

