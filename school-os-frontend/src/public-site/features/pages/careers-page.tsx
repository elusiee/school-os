import { Button } from '@/public-site/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/public-site/components/ui/card'
import { Container } from '@/public-site/components/ui/container'

const areas = [
  {
    title: 'Product and engineering',
    description:
      'Build practical tools that help schools manage real work: student records, academics, attendance, fees, communication, and administration. This work involves understanding school workflows and turning them into clear, reliable software.',
  },
  {
    title: 'Implementation and customer success',
    description:
      'Help schools get started with School OS, set up their structure, train staff, and adopt workflows that fit their daily operations. Good implementation makes the difference between software that is bought and software that is actually used.',
  },
  {
    title: 'Design and product quality',
    description:
      'Make complex school workflows simple to understand. We value clear interfaces, useful documentation, and product decisions that respect how school teams actually work.',
  },
  {
    title: 'Sales and partnerships',
    description:
      'Work with schools, education consultants, and partner organizations to understand their needs and explain how School OS can support their operations.',
  },
]

export function CareersPage() {
  return (
    <section className="py-12 lg:py-24">
      <Container>
        <div className="mx-auto max-w-3xl text-center mb-12">
          <h1 className="text-3xl lg:text-5xl font-bold tracking-tight mb-4">Careers at School OS</h1>
          <p className="text-lg text-muted-foreground">
            Help build software that makes school operations clearer, more connected, and easier to manage.
          </p>
        </div>

        <div className="mx-auto max-w-4xl space-y-8 mb-12">
          <div className="rounded-lg border border-border bg-background p-6 lg:p-8">
            <h2 className="text-2xl font-semibold tracking-tight mb-4">Why work on School OS</h2>
            <div className="space-y-4 text-muted-foreground leading-relaxed">
              <p>
                Schools handle important work every day. Administrators manage records and operations, teachers handle classes and results, bursars track fees and payments, and parents need clear information about their children. When these workflows are scattered across paper, spreadsheets, and disconnected tools, school teams lose time and visibility.
              </p>
              <p>
                School OS exists to solve that problem. We are building a connected school management system that brings academics, administration, finance, communication, and parent access into one platform. Working on School OS means working on software that has a direct impact on how schools run.
              </p>
              <p>
                We value practical thinking, clear communication, and respect for the real needs of schools. The best work on this product comes from people who care about understanding users, building reliable systems, and making complex operations feel simple.
              </p>
            </div>
          </div>

          <div>
            <h2 className="text-2xl font-semibold tracking-tight mb-4">Areas we build in</h2>
            <div className="grid gap-4 md:grid-cols-2">
              {areas.map((area) => (
                <Card key={area.title}>
                  <CardHeader>
                    <CardTitle className="text-lg">{area.title}</CardTitle>
                  </CardHeader>
                  <CardContent>
                    <p className="text-sm text-muted-foreground leading-relaxed">{area.description}</p>
                  </CardContent>
                </Card>
              ))}
            </div>
          </div>

          <div className="rounded-lg border border-border bg-muted/50 p-6 lg:p-8">
            <h2 className="text-xl font-semibold tracking-tight mb-3">Open vacancies</h2>
            <p className="text-muted-foreground leading-relaxed mb-4">
              Schools using School OS can publish teaching and non-teaching vacancies here. Browse open roles, view details, and apply with your Careers account.
            </p>
            <div className="flex flex-wrap gap-3">
              <Button asChild>
                <a href="/careers/vacancies">Browse vacancies</a>
              </Button>
              <Button asChild variant="secondary">
                <a href="/careers/register">Create candidate account</a>
              </Button>
              <Button asChild variant="ghost">
                <a href="/careers/login">Candidate sign in</a>
              </Button>
            </div>
          </div>
        </div>
      </Container>
    </section>
  )
}


