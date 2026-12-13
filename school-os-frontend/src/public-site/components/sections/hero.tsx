import * as React from 'react'
import { ArrowRight } from 'lucide-react'
import { Button } from '@/public-site/components/ui/button'
import { Container } from '@/public-site/components/ui/container'
import { Badge } from '@/public-site/components/ui/badge'
import { ScrollReveal } from '@/public-site/components/ui/scroll-reveal'
import { BrowserFrame } from '@/public-site/components/ui/browser-frame'
import { DeviceFrame } from '@/public-site/components/ui/browser-frame'

interface HeroProps {
  heading?: string
  subheading?: string
  ctaLabel?: string
  ctaUrl?: string
  secondaryLabel?: string
  secondaryUrl?: string
  tertiaryLabel?: string
  tertiaryUrl?: string
  image?: string
  imageAlt?: string
}

export function HeroSection({
  heading = 'The operating system for modern schools.',
  subheading =
    'Admissions, academics, finance, and communication — all in one platform. Built so schools can focus on teaching, not paperwork.',
  ctaLabel = 'Get started',
  ctaUrl = '/contact',
  secondaryLabel = 'Book a demo',
  secondaryUrl = '/demo',
  tertiaryLabel,
  tertiaryUrl,
  image = '/images/product/dashboard-admin.png',
  imageAlt = 'School OS admin dashboard',
}: HeroProps) {
  return (
    <section className="relative overflow-hidden">
      {/* Decorative background shapes */}
      <div className="absolute top-0 left-1/2 -translate-x-1/2 w-[800px] h-[500px] bg-brand-soft/40 rounded-full blur-3xl -z-10" />
      <div className="absolute bottom-0 right-1/2 -translate-x-1/2 w-[600px] h-[400px] bg-brand-soft/20 rounded-full blur-3xl -z-10" />
      <div className="absolute top-[20%] left-[10%] w-[200px] h-[200px] bg-brand/10 rounded-full blur-2xl -z-10" />

      <div className="relative z-10">
        <Container className="pt-20 lg:pt-32 pb-24 lg:pb-32">
          <div className="lg:grid lg:grid-cols-2 lg:gap-12 lg:items-center">
            <div className="order-2 lg:order-1 space-y-6">
              <ScrollReveal variant="fade-up" delay={50}>
                <div className="flex items-center gap-2">
                  <Badge variant="brand">Trusted by schools worldwide</Badge>
                </div>
              </ScrollReveal>
              <ScrollReveal variant="fade-up" delay={100}>
                <h1 className="text-5xl lg:text-7xl font-bold tracking-tight text-ink leading-tight">
                  {heading}
                </h1>
              </ScrollReveal>
              <ScrollReveal variant="fade-up" delay={150}>
                <p className="text-lg lg:text-xl leading-relaxed text-ink-2 max-w-xl">
                  {subheading}
                </p>
              </ScrollReveal>
              <ScrollReveal variant="fade-up" delay={200}>
                <div className="flex flex-wrap gap-3">
                  <Button asChild size="md" variant="primary" className="shadow-md">
                    <a href={ctaUrl}>{ctaLabel}<ArrowRight className="ml-2 h-4 w-4" /></a>
                  </Button>
                  {secondaryLabel && secondaryUrl && (
                    <Button asChild size="md" variant="secondary">
                      <a href={secondaryUrl}>{secondaryLabel}</a>
                    </Button>
                  )}
                  {tertiaryLabel && tertiaryUrl && (
                    <Button asChild size="md" variant="ghost">
                      <a href={tertiaryUrl}>{tertiaryLabel}</a>
                    </Button>
                  )}
                </div>
              </ScrollReveal>
              <ScrollReveal variant="fade-up" delay={250}>
                <div className="grid grid-cols-3 gap-6 pt-8 border-t border-line">
                  <div className="px-4 py-3 rounded-lg border border-line bg-surface">
                    <div className="text-xs text-ink-3 uppercase tracking-wider font-semibold">10,000+</div>
                    <div className="text-sm font-semibold text-ink">Students managed daily</div>
                  </div>
                  <div className="px-4 py-3 rounded-lg border border-line bg-surface">
                    <div className="text-xs text-ink-3 uppercase tracking-wider font-semibold">500+</div>
                    <div className="text-sm font-semibold text-ink">Schools using School OS</div>
                  </div>
                  <div className="px-4 py-3 rounded-lg border border-line bg-surface">
                    <div className="text-xs text-ink-3 uppercase tracking-wider font-semibold">24/7</div>
                    <div className="text-sm font-semibold text-ink">Support for administrators</div>
                  </div>
                </div>
              </ScrollReveal>
            </div>

            <div className="order-1 lg:order-2 mt-12 lg:mt-0">
              <ScrollReveal variant="fade-up" delay={100}>
                <div className="relative group">
                  <BrowserFrame src={image} alt={imageAlt} width={700} height={480} className="shadow-2xl" />
                  <DeviceFrame src="/images/product/mobile-parent-dashboard.png" alt="Parent dashboard on mobile" device="phone" className="absolute -bottom-6 -right-6 w-[140px] h-[280px] shadow-2xl ring-2 ring-line bg-surface" />
                </div>
              </ScrollReveal>
            </div>
          </div>
        </Container>
      </div>
    </section>
  )
}
