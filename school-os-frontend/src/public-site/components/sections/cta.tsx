import * as React from 'react'
import { Link } from '@tanstack/react-router'
import { ArrowRight, Mail, Phone, Building } from 'lucide-react'
import { SectionHeader } from '@/public-site/components/ui/section-header'
import { ScrollReveal } from '@/public-site/components/ui/scroll-reveal'
import { Button } from '@/public-site/components/ui/button'
import { Container } from '@/public-site/components/ui/container'

interface CTAProps {
  heading?: string
  description?: string
  primaryLabel?: string
  primaryUrl?: string
  secondaryLabel?: string
  secondaryUrl?: string
}

export function CTASection({
  heading = 'Ready to modernise your school?',
  description = 'Get in touch with the School OS team. We respond to every enquiry within one business day.',
  primaryLabel = 'Get started',
  primaryUrl = '/contact',
  secondaryLabel = 'Book a demo',
  secondaryUrl = '/demo',
}: CTAProps) {
  return (
    <section className="relative overflow-hidden py-24 lg:py-32">
      <div className="absolute inset-0 bg-brand/10 -z-10" />
      <div className="absolute top-0 left-1/2 -translate-x-1/2 w-[600px] h-[400px] bg-brand/20 rounded-full blur-3xl -z-10" />
      <div className="absolute bottom-0 right-1/2 -translate-x-1/2 w-[500px] h-[300px] bg-brand/10 rounded-full blur-3xl -z-10" />
      
      <Container className="relative z-10">
        <div className="bg-surface border border-line rounded-[24px] shadow-2xl p-8 lg:p-16">
          <div className="lg:flex lg:items-center lg:justify-between gap-8">
            <div className="lg:w-1/2">
              <ScrollReveal variant="fade-up" delay={100}>
                <h2 className="text-3xl lg:text-4xl font-bold tracking-tight text-ink mb-4">
                  {heading}
                </h2>
                <p className="text-lg text-ink-2 leading-relaxed mb-8 max-w-xl">
                  {description}
                </p>
                <div className="flex flex-wrap gap-4">
                  <Button asChild size="md" variant="primary">
                    <Link to={primaryUrl}>{primaryLabel} <ArrowRight className="ml-2 h-4 w-4" /></Link>
                  </Button>
                  <Button asChild size="md" variant="ghost">
                    <Link to={secondaryUrl}>{secondaryLabel}</Link>
                  </Button>
                </div>
              </ScrollReveal>
            </div>
            <div className="lg:w-1/2 mt-8 lg:mt-0">
              <ScrollReveal variant="fade-up" delay={150}>
                <div className="space-y-6">
                  <div className="flex items-start gap-3">
                    <Building className="h-5 w-5 text-brand flex-shrink-0 mt-0.5" />
                    <div>
                      <div className="font-semibold text-ink">Admissions & enquiries</div>
                      <div className="text-sm text-ink-2">hello@schoolos.example</div>
                    </div>
                  </div>
                  <div className="flex items-start gap-3">
                    <Phone className="h-5 w-5 text-brand flex-shrink-0 mt-0.5" />
                    <div>
                      <div className="font-semibold text-ink">Call us</div>
                      <div className="text-sm text-ink-2">+1 (555) 010-2030</div>
                    </div>
                  </div>
                  <div className="flex items-start gap-3">
                    <Mail className="h-5 w-5 text-brand flex-shrink-0 mt-0.5" />
                    <div>
                      <div className="font-semibold text-ink">Documentation</div>
                      <div className="text-sm text-ink-2">docs.schoolos.example</div>
                    </div>
                  </div>
                </div>
              </ScrollReveal>
            </div>
          </div>
        </div>
      </Container>
    </section>
  )
}
