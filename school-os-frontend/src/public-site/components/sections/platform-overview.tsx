import * as React from 'react'
import { BrowserFrame } from '@/public-site/components/ui/browser-frame'
import { DeviceFrame } from '@/public-site/components/ui/browser-frame'
import { SectionHeader } from '@/public-site/components/ui/section-header'
import { ScrollReveal } from '@/public-site/components/ui/scroll-reveal'
import { Container } from '@/public-site/components/ui/container'
import { Link } from '@tanstack/react-router'
import { Button } from '@/public-site/components/ui/button'
import { Users, GraduationCap, CreditCard, Mail } from 'lucide-react'

interface PlatformOverviewProps {
  title?: string
  description?: string
  image?: string
  imageAlt?: string
  ctaLabel?: string
  ctaUrl?: string
}

export function PlatformOverview({
  title = 'Everything your school needs, in one place.',
  description =
    'From admissions to report cards, School OS brings every academic and administrative function into a single, connected platform. No more switching between tools — everything works together.',
  image = '/images/product/gate-dashboard.png',
  imageAlt = 'School OS main dashboard',
  ctaLabel = 'See all features',
  ctaUrl = '/solutions',
}: PlatformOverviewProps) {
  return (
    <section className="py-20 lg:py-32 bg-surface-2/50">
      <div className="relative z-10">
        <Container className="lg:grid lg:grid-cols-2 lg:gap-16 lg:items-center">
          <div className="order-2 lg:order-1 space-y-6">
            <ScrollReveal variant="fade-up" delay={100}>
              <SectionHeader title={title} description={description} align="left" />
            </ScrollReveal>
            <ScrollReveal variant="fade-up" delay={150}>
              <div className="flex flex-wrap gap-4">
                <Button asChild variant="primary">
                  <Link to={ctaUrl}>{ctaLabel}</Link>
                </Button>
              </div>
            </ScrollReveal>
            <ScrollReveal variant="fade-up" delay={200}>
              <div className="mt-10 grid grid-cols-2 sm:grid-cols-4 gap-4">
                {[
                  { label: 'Admissions', icon: 'Users' },
                  { label: 'Academics', icon: 'GraduationCap' },
                  { label: 'Finance', icon: 'CreditCard' },
                  { label: 'Communication', icon: 'Mail' },
                ].map((item, i) => (
                  <div key={i} className="flex items-center gap-3 px-4 py-3 rounded-lg border border-line bg-surface">
                    <div className="h-8 w-8 rounded-lg flex items-center justify-center bg-brand-soft text-brand">
                      <span aria-hidden>{item.icon === 'Users' ? <Users className="h-4 w-4" /> : item.icon === 'GraduationCap' ? <GraduationCap className="h-4 w-4" /> : item.icon === 'CreditCard' ? <CreditCard className="h-4 w-4" /> : <span>💬</span>}</span>
                    </div>
                    <div>
                      <div className="text-sm font-semibold text-ink">{item.label}</div>
                    </div>
                  </div>
                ))}
              </div>
            </ScrollReveal>
          </div>
          <div className="order-1 lg:order-2 mt-12 lg:mt-0">
            <ScrollReveal variant="fade-up" delay={100}>
              <div className="relative group">
                <BrowserFrame src={image} alt={imageAlt} width={700} height={500} className="shadow-2xl" />
                <DeviceFrame src="/images/product/mobile-attendance.png" alt="Attendance screen on mobile" device="phone" className="absolute -bottom-4 -right-4 w-[150px] h-[300px] shadow-2xl ring-2 ring-line bg-surface" />
              </div>
            </ScrollReveal>
          </div>
        </Container>
      </div>
    </section>
  )
}
