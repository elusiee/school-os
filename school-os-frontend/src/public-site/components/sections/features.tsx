import * as React from 'react'
import {
  GraduationCap,
  Calendar,
  CreditCard,
  Users,
  Mail,
  Book,
  Shield,
  BarChart3,
  Layout,
} from 'lucide-react'
import { SectionHeader } from '@/public-site/components/ui/section-header'
import { ScrollReveal } from '@/public-site/components/ui/scroll-reveal'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/public-site/components/ui/card'
import { Badge } from '@/public-site/components/ui/badge'
import { Container } from '@/public-site/components/ui/container'

interface FeatureItem {
  icon: React.ReactNode
  title: string
  description: string
  badge: string
  href: string
}

const features: FeatureItem[] = [
  {
    icon: <Users className="h-5 w-5" />,
    title: 'Admissions & Enrolment',
    description: 'Manage student applications, enrolment workflows, and guardian relationships from a single dashboard.',
    badge: 'Admissions',
    href: '/product/student-records',
  },
  {
    icon: <GraduationCap className="h-5 w-5" />,
    title: 'Academic Management',
    description: 'Classes, sections, subjects, teaching assignments, and timetables — all configurable per academic session.',
    badge: 'Academics',
    href: '/product/academic-management',
  },
  {
    icon: <Calendar className="h-5 w-5" />,
    title: 'Attendance',
    description: 'Staff mark attendance by assigned scope. Role-based reports and parent visibility for linked children.',
    badge: 'Attendance',
    href: '/product/attendance',
  },
  {
    icon: <BarChart3 className="h-5 w-5" />,
    title: 'Assessments & Grading',
    description: 'Configure assessments and weights, enter scores, define grading scales, and finalise results.',
    badge: 'Grading',
    href: '/product/assessments-grading',
  },
  {
    icon: <Book className="h-5 w-5" />,
    title: 'Report Cards',
    description: 'Generate printable report cards from published results, with parent and guardian access.',
    badge: 'Results',
    href: '/product/report-cards',
  },
  {
    icon: <CreditCard className="h-5 w-5" />,
    title: 'Fees & Finance',
    description: 'Fee catalogue, student and mass billing, balances, payment recording, receipts, and financial reports.',
    badge: 'Finance',
    href: '/product/fees-finance',
  },
  {
    icon: <Mail className="h-5 w-5" />,
    title: 'Communication',
    description: 'News, announcements, internal messages, published forms, and in-app notifications for the school community.',
    badge: 'Communication',
    href: '/product/communication',
  },
  {
    icon: <Shield className="h-5 w-5" />,
    title: 'Access Control',
    description: 'Role-based permissions, branch-scoped actions, and audit history — everything is tracked and controlled.',
    badge: 'Security',
    href: '/product/multi-branch',
  },
]

interface FeaturesProps {
  title?: string
  description?: string
}

export function FeaturesSection({ title = 'Everything in one place', description = 'Every major function of school administration, connected in a single platform.' }: FeaturesProps) {
  return (
    <section className="py-20 lg:py-32">
      <Container>
        <div className="text-center mb-16">
          <ScrollReveal variant="fade-up" delay={100}>
            <SectionHeader title={title} description={description} align="center" />
          </ScrollReveal>
        </div>

        <div className="grid gap-6 md:grid-cols-2 lg:grid-cols-4">
          {features.map((feature, i) => (
            <ScrollReveal key={feature.title} variant="fade-up" delay={100 + i * 80}>
              <Card className="p-6 hover:shadow-xl transition-shadow group cursor-pointer">
                <CardHeader className="pb-3">
                  <div className="flex items-center gap-2">
                    <div className="h-10 w-10 rounded-xl flex items-center justify-center bg-brand-soft text-brand">
                      {feature.icon}
                    </div>
                    <Badge variant="brand" className="ml-auto text-xs">{feature.badge}</Badge>
                  </div>
                  <CardTitle className="text-lg">{feature.title}</CardTitle>
                </CardHeader>
                <CardContent>
                  <CardDescription className="text-ink-2 leading-relaxed">
                    {feature.description}
                  </CardDescription>
                </CardContent>
                <a href={feature.href} className="mt-4 inline-flex items-center gap-1.5 text-sm font-medium text-brand hover:opacity-80">
                  Learn more <span aria-hidden>→</span>
                </a>
              </Card>
            </ScrollReveal>
          ))}
        </div>
      </Container>
    </section>
  )
}
