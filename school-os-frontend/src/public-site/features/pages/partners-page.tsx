import { Button } from '@/public-site/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/public-site/components/ui/card'
import { Container } from '@/public-site/components/ui/container'

const partnerTypes = [
  {
    title: 'Education consultants',
    description:
      'Work with schools that need guidance on improving their operations. Consultants can recommend School OS where it fits and help schools think through process, structure, and adoption.',
  },
  {
    title: 'School associations and networks',
    description:
      'Support groups of schools looking for a shared approach to school management. School OS can be introduced to member schools that need better systems for records, academics, fees, and communication.',
  },
  {
    title: 'Implementation and training partners',
    description:
      'Help schools onboard successfully by setting up school structures, training administrators and teachers, and supporting day-to-day adoption. This is especially useful for schools moving from manual or fragmented systems.',
  },
  {
    title: 'Technology and service providers',
    description:
      'Collaborate where there is a clear fit around school operations, deployment support, or complementary services. Partnerships should be practical and focused on real value for schools.',
  },
]

const partnershipAreas = [
  {
    title: 'School onboarding',
    description:
      'Support new schools during setup, including school profile creation, academic structure, user roles, fee setup, and staff training.',
  },
  {
    title: 'Training and enablement',
    description:
      'Provide practical training for school owners, administrators, teachers, bursars, and other staff so they can use School OS confidently in daily work.',
  },
  {
    title: 'Referral and advisory relationships',
    description:
      'Introduce School OS to schools that need a better way to manage operations, and help them evaluate whether the platform fits their needs.',
  },
  {
    title: 'Operational support',
    description:
      'Work with schools on process improvement, change management, and adoption so the system becomes part of how the school actually runs.',
  },
]

export function PartnersPage() {
  return (
    <section className="py-12 lg:py-24">
      <Container>
        <div className="mx-auto max-w-3xl text-center mb-12">
          <h1 className="text-3xl lg:text-5xl font-bold tracking-tight mb-4">Partner with School OS</h1>
          <p className="text-lg text-muted-foreground">
            Work with us to help schools run better with a connected, practical school management system.
          </p>
        </div>

        <div className="mx-auto max-w-5xl space-y-10">
          <div className="rounded-lg border border-border bg-background p-6 lg:p-8">
            <h2 className="text-2xl font-semibold tracking-tight mb-4">Why partnerships matter</h2>
            <div className="space-y-4 text-muted-foreground leading-relaxed">
              <p>
                Schools adopt new systems best when they have the right guidance and support. School OS is built to handle real school workflows across academics, administration, finance, communication, and parent access. Partners can play an important role in helping schools understand these workflows, set up the system properly, and use it consistently.
              </p>
              <p>
                We are open to practical partnerships that create real value for schools. That includes organizations and professionals who work closely with schools and can support implementation, training, advisory, or responsible product distribution.
              </p>
            </div>
          </div>

          <div>
            <h2 className="text-2xl font-semibold tracking-tight mb-4">Who can partner with us</h2>
            <div className="grid gap-4 md:grid-cols-2">
              {partnerTypes.map((item) => (
                <Card key={item.title}>
                  <CardHeader>
                    <CardTitle className="text-lg">{item.title}</CardTitle>
                  </CardHeader>
                  <CardContent>
                    <p className="text-sm text-muted-foreground leading-relaxed">{item.description}</p>
                  </CardContent>
                </Card>
              ))}
            </div>
          </div>

          <div>
            <h2 className="text-2xl font-semibold tracking-tight mb-4">What partnerships can involve</h2>
            <div className="grid gap-4 md:grid-cols-2">
              {partnershipAreas.map((item) => (
                <Card key={item.title}>
                  <CardHeader>
                    <CardTitle className="text-lg">{item.title}</CardTitle>
                  </CardHeader>
                  <CardContent>
                    <p className="text-sm text-muted-foreground leading-relaxed">{item.description}</p>
                  </CardContent>
                </Card>
              ))}
            </div>
          </div>

          <div className="rounded-lg border border-border bg-muted/50 p-6 lg:p-8">
            <h2 className="text-xl font-semibold tracking-tight mb-3">Start a partnership conversation</h2>
            <p className="text-muted-foreground leading-relaxed mb-4">
              If you work with schools and see a good fit for School OS, we would like to hear from you. Tell us about your organization, the schools you support, and the kind of partnership you have in mind.
            </p>
            <p className="text-sm text-muted-foreground leading-relaxed mb-6">
              We review partnership enquiries based on fit, relevance to schools, and the ability to deliver real value to school communities.
            </p>
            <Button asChild>
              <a href="/contact">Contact us</a>
            </Button>
          </div>
        </div>
      </Container>
    </section>
  )
}
