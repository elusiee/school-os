import * as React from 'react'
import { SectionHeader } from '@/public-site/components/ui/section-header'
import { ScrollReveal } from '@/public-site/components/ui/scroll-reveal'
import { Card, CardContent, CardHeader, CardTitle } from '@/public-site/components/ui/card'
import { Badge } from '@/public-site/components/ui/badge'
import { Container } from '@/public-site/components/ui/container'

interface ReasonItem {
  title: string
  description: string
  badge: string
}

const reasons: ReasonItem[] = [
  {
    title: 'One platform, not ten tools',
    description: 'Admissions, academics, finance, attendance, and communication — unified in a single system with shared data.',
    badge: 'Unified',
  },
  {
    title: 'Built for schools, not adapted from office software',
    description: 'Every feature is designed around how schools actually work — terms, classes, guardians, and academic sessions.',
    badge: 'Purpose-built',
  },
  {
    title: 'Role-based access, always audited',
    description: 'Granular permissions with full audit history. Every action is tracked, and access is scoped by role and branch.',
    badge: 'Secure',
  },
  {
    title: 'Parents stay connected',
    description: 'A dedicated parent portal gives guardians real-time visibility into results, attendance, timetables, and bills.',
    badge: 'Engagement',
  },
]

interface WhySchoolOSProps {
  title?: string
  description?: string
}

export function WhySchoolOSSection({ title = 'Why schools choose School OS', description = 'A modern platform built around the real needs of school administrators, teachers, and families.' }: WhySchoolOSProps) {
  return (
    <section className="py-20 lg:py-32">
      <Container>
        <div className="text-center mb-16">
          <ScrollReveal variant="fade-up" delay={100}>
            <SectionHeader title={title} description={description} align="center" />
          </ScrollReveal>
        </div>

        <div className="grid gap-6 md:grid-cols-2 lg:grid-cols-2">
          {reasons.map((reason, i) => (
            <ScrollReveal key={reason.title} variant="fade-up" delay={100 + i * 80}>
              <Card className="p-6 hover:shadow-xl transition-shadow">
                <CardHeader className="pb-3">
                  <div className="flex items-start gap-3">
                    <Badge variant="brand">{reason.badge}</Badge>
                    <CardTitle className="text-lg">{reason.title}</CardTitle>
                  </div>
                </CardHeader>
                <CardContent>
                  <p className="text-ink-2 leading-relaxed">{reason.description}</p>
                </CardContent>
              </Card>
            </ScrollReveal>
          ))}
        </div>
      </Container>
    </section>
  )
}
