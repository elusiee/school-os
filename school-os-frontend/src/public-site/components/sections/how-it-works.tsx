import * as React from 'react'
import { SectionHeader } from '@/public-site/components/ui/section-header'
import { ScrollReveal } from '@/public-site/components/ui/scroll-reveal'
import { Badge } from '@/public-site/components/ui/badge'
import { Container } from '@/public-site/components/ui/container'
import { ArrowRight, GraduationCap, Calendar, BarChart3, CreditCard, Users } from 'lucide-react'

const stepIcons: Record<string, React.ReactNode> = {
  '1': <GraduationCap className="h-5 w-5" />,
  '2': <Calendar className="h-5 w-5" />,
  '3': <BarChart3 className="h-5 w-5" />,
  '4': <CreditCard className="h-5 w-5" />,
}

const steps = [
  {
    number: '1',
    title: 'Set up your school',
    description: 'Configure academic sessions, classes, sections, subjects, and teaching assignments.',
    icon: stepIcons['1'],
  },
  {
    number: '2',
    title: 'Enrol students & staff',
    description: 'Add students, guardians, and staff with role-based permissions and branch scoping.',
    icon: stepIcons['2'],
  },
  {
    title: 'Run daily operations',
    description: 'Mark attendance, record assessments, manage fees, and send communications.',
    number: '3',
    icon: stepIcons['3'],
  },
  {
    number: '4',
    title: 'Generate results & reports',
    description: 'Finalise grades, publish report cards, and review financial and academic reports.',
    icon: stepIcons['4'],
  },
]

interface HowItWorksProps {
  title?: string
  description?: string
}

export function HowItWorksSection({ title = 'How School OS works', description = 'From setup to daily operations, everything follows a clear, connected workflow.' }: HowItWorksProps) {
  return (
    <section className="py-20 lg:py-32 bg-surface-2/50">
      <Container>
        <div className="text-center mb-16">
          <ScrollReveal variant="fade-up" delay={100}>
            <SectionHeader title={title} description={description} align="center" />
          </ScrollReveal>
        </div>

        <div className="relative">
          {/* Vertical connector line for mobile */}
          <div className="hidden lg:block absolute left-1/2 -translate-x-1/2 top-20 bottom-20 w-px bg-line/30" />
          
          <div className="grid grid-cols-1 lg:grid-cols-4 gap-8">
            {steps.map((step, i) => (
              <ScrollReveal key={step.title} variant="fade-up" delay={100 + i * 100} className="text-center">
                <div className="relative mb-8">
                  <div className="flex items-center justify-center gap-2 mb-6">
                    <div className="w-12 h-12 rounded-full bg-brand text-brand-ink flex items-center justify-center font-bold text-lg shadow-lg">
                      {step.number}
                    </div>
                    {step.icon && <span className="absolute -top-4 -right-4 w-8 h-8 rounded-full bg-surface border border-line flex items-center justify-center text-brand">{step.icon}</span>}
                  </div>
                  <div className="text-xl font-bold text-ink mb-3">{step.title}</div>
                  <p className="text-sm text-ink-2 leading-relaxed">{step.description}</p>
                </div>
                {/* Connector between steps (desktop) */}
                {i < steps.length - 1 && (
                  <div className="hidden lg:block absolute left-1/2 -translate-x-1/2 top-[calc(50%+60px)] bottom-[calc(50%+60px)] w-px bg-line/30" />
                )}
              </ScrollReveal>
            ))}
          </div>
        </div>
      </Container>
    </section>
  )
}
