import * as React from 'react'
import { SectionHeader } from '@/public-site/components/ui/section-header'
import { ScrollReveal } from '@/public-site/components/ui/scroll-reveal'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/public-site/components/ui/card'
import { Badge } from '@/public-site/components/ui/badge'
import { Container } from '@/public-site/components/ui/container'

interface RoleItem {
  title: string
  subtitle: string
  description: string
  benefits: string[]
  badge: string
  image: string
  imageAlt: string
}

const roles: RoleItem[] = [
  {
    title: 'School Administrators',
    subtitle: 'Full oversight and control',
    description: 'Manage admissions, academics, finance, staff, and communications from a single dashboard with role-based permissions.',
    benefits: ['Admissions & enrolment', 'Staff & role management', 'Financial oversight', 'Audit trails'],
    badge: 'Administrator',
    image: '/images/product/dashboard-admin.png',
    imageAlt: 'Admin dashboard',
  },
  {
    title: 'Teachers & Staff',
    subtitle: 'Focus on teaching, not paperwork',
    description: 'Mark attendance, record assessments, manage classes, and communicate with parents — all from one interface.',
    benefits: ['Attendance marking', 'Assessment scoring', 'Class management', 'Parent messaging'],
    badge: 'Teacher',
    image: '/images/product/attendance-mark.png',
    imageAlt: 'Teacher interface',
  },
  {
    title: 'Parents & Guardians',
    subtitle: 'Stay connected to your child',
    description: 'Secure parent portal with real-time access to results, attendance, timetables, bills, and school messages.',
    benefits: ['Results & report cards', 'Attendance tracking', 'Fee balances', 'School announcements'],
    badge: 'Parent',
    image: '/images/product/dashboard-parent.png',
    imageAlt: 'Parent portal',
  },
]

interface RolesProps {
  title?: string
  description?: string
}

export function RolesSection({ title = 'Designed for every role in your school', description = 'Each user gets a tailored experience with the tools they actually need.' }: RolesProps) {
  return (
    <section className="py-20 lg:py-32">
      <Container>
        <div className="text-center mb-16">
          <ScrollReveal variant="fade-up" delay={100}>
            <SectionHeader title={title} description={description} align="center" />
          </ScrollReveal>
        </div>

        <div className="grid gap-8 lg:grid-cols-3">
          {roles.map((role, i) => (
            <ScrollReveal key={role.title} variant="fade-up" delay={100 + i * 80}>
              <Card className="p-6 group hover:border-brand/50 transition-colors">
                <CardHeader className="pb-4">
                  <div className="relative h-32 w-full rounded-xl overflow-hidden mb-6">
                    <img
                      src={role.image}
                      alt={role.imageAlt}
                      className="w-full h-full object-cover block"
                      loading="lazy"
                      decoding="async"
                    />
                    <div className="absolute inset-0 bg-black/10 group-hover:bg-black/20 transition-colors" />
                  </div>
                  <Badge variant="brand">{role.badge}</Badge>
                  <CardTitle className="text-xl">{role.title}</CardTitle>
                  <p className="text-sm text-brand font-medium">{role.subtitle}</p>
                </CardHeader>
                <CardContent>
                  <CardDescription className="text-ink-2 leading-relaxed mb-4">
                    {role.description}
                  </CardDescription>
                  <div className="space-y-2">
                    {role.benefits.map((benefit, j) => (
                      <div key={j} className="flex items-start gap-2 text-sm text-ink-2">
                        <span className="mt-0.5 text-brand">▹</span>
                        {benefit}
                      </div>
                    ))}
                  </div>
                </CardContent>
              </Card>
            </ScrollReveal>
          ))}
        </div>
      </Container>
    </section>
  )
}
