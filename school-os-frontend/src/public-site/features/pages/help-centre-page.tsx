import { Link } from '@tanstack/react-router'
import { config } from '@/public-site/lib/config'
import { Button } from '@/public-site/components/ui/button'
import { Card, CardHeader, CardTitle, CardDescription } from '@/public-site/components/ui/card'
import { Container } from '@/public-site/components/ui/container'

const topics = [
  {
    title: 'Getting started',
    description: 'Set up your school, configure academic sessions, and onboard staff.',
  },
  {
    title: 'Account and access',
    description: 'Parent/guardian login, role-based permissions, and branch scoping.',
  },
  {
    title: 'Academic operations',
    description: 'Classes, sections, subjects, timetables, and teaching assignments.',
  },
  {
    title: 'Attendance and results',
    description: 'Mark attendance, record assessments, and publish results.',
  },
  {
    title: 'Fees and payments',
    description: 'Fee catalogue, billing, payments, receipts, and financial reports.',
  },
  {
    title: 'Parent/guardian access',
    description: 'View results, attendance, timetables, bills, and messages for linked children.',
  },
  {
    title: 'Troubleshooting',
    description: 'Common issues and how to resolve them.',
  },
]

export function HelpCentrePage() {
  return (
    <section className="py-12 lg:py-24">
      <Container>
        <div className="mx-auto max-w-3xl text-center mb-12">
          <h1 className="text-3xl lg:text-5xl font-bold tracking-tight mb-4">Help Centre</h1>
          <p className="text-lg text-muted-foreground">
            Find assistance for School OS. Browse help topics or contact support.
          </p>
        </div>

        <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3 mb-12">
          {topics.map((topic) => (
            <Card key={topic.title}>
              <CardHeader>
                <CardTitle>{topic.title}</CardTitle>
                <CardDescription>{topic.description}</CardDescription>
              </CardHeader>
            </Card>
          ))}
        </div>

        <div className="rounded-lg border border-border bg-muted/50 p-6 text-center">
          <h3 className="font-semibold mb-2">Need more help?</h3>
          <p className="text-sm text-muted-foreground mb-4">
            Contact our support team through your verified support channel.
          </p>
          <Button asChild variant="ghost">
            <a href={config.schoolDocsUrl} target="_blank" rel="noreferrer">
              View documentation
            </a>
          </Button>
        </div>
      </Container>
    </section>
  )
}
