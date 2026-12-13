import * as React from 'react'
import { BrowserFrame } from '@/public-site/components/ui/browser-frame'
import { DeviceFrame } from '@/public-site/components/ui/browser-frame'
import { SectionHeader } from '@/public-site/components/ui/section-header'
import { ScrollReveal } from '@/public-site/components/ui/scroll-reveal'
import { Container } from '@/public-site/components/ui/container'

interface ProductShot {
  src: string
  alt: string
  label: string
}

const shots: ProductShot[] = [
  { src: '/images/product/assessments-detail.png', alt: 'Assessments detail', label: 'Assessments & grading' },
  { src: '/images/product/report-cards.png', alt: 'Report cards', label: 'Report cards' },
  { src: '/images/product/messages-thread.png', alt: 'Messages thread', label: 'Communication' },
  { src: '/images/product/finance-fees.png', alt: 'Finance fees', label: 'Fees & billing' },
  { src: '/images/product/library-books.png', alt: 'Library books', label: 'Library management' },
  { src: '/images/product/assignments-list.png', alt: 'Assignments list', label: 'Assignments' },
]

interface ProductPreviewProps {
  title?: string
  description?: string
}

export function ProductPreviewSection({ title = 'See School OS in action', description = 'Genuine application screens — real interfaces used by school administrators every day.' }: ProductPreviewProps) {
  return (
    <section className="py-20 lg:py-32 bg-surface-2/50">
      <Container>
        <div className="text-center mb-16">
          <ScrollReveal variant="fade-up" delay={100}>
            <SectionHeader title={title} description={description} align="center" />
          </ScrollReveal>
        </div>

        <div className="grid gap-8 lg:grid-cols-3">
          {/* Large featured shot */}
          <ScrollReveal variant="fade-up" delay={100} className="lg:col-span-2">
            <BrowserFrame src={shots[0].src} alt={shots[0].alt} width={900} height={600} className="shadow-2xl" />
            <div className="mt-4 text-sm text-ink-3">{shots[0].label}</div>
          </ScrollReveal>

          {/* Smaller shots in a grid */}
          {shots.slice(1).map((shot, i) => (
            <ScrollReveal key={shot.src} variant="fade-up" delay={150 + i * 80}>
              <div className="relative group">
                <div className="relative rounded-[20px] border border-line bg-surface shadow-lg overflow-hidden h-[320px]">
                  <img
                    src={shot.src}
                    alt={shot.alt}
                    className="w-full h-full object-cover block"
                    loading="lazy"
                    decoding="async"
                  />
                  <div className="absolute inset-0 bg-black/20 group-hover:bg-black/10 transition-colors" />
                  <div className="absolute bottom-0 left-0 right-0 p-4 bg-gradient-to-t from-surface/90 via-transparent to-transparent">
                    <div className="text-sm font-medium text-ink">{shot.label}</div>
                  </div>
                </div>
              </div>
            </ScrollReveal>
          ))}
        </div>
      </Container>
    </section>
  )
}
