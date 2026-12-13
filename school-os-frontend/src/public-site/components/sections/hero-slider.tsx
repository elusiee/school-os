import * as React from 'react'
import { ArrowLeft, ArrowRight, ChevronLeft, ChevronRight } from 'lucide-react'
import { Button } from '@/public-site/components/ui/button'
import { Container } from '@/public-site/components/ui/container'
import { ScrollReveal } from '@/public-site/components/ui/scroll-reveal'
import { cn } from '@/public-site/lib/utils'

interface HeroSlide {
  heading: string
  description: string
  ctaLabel: string
  ctaUrl: string
  image: string
  imageAlt: string
  mobileImage?: string
  mobileImageAlt?: string
}

const slides: HeroSlide[] = [
  {
    heading: 'Manage your entire school from one platform.',
    description: 'Admissions, academics, finance, attendance, and communication - all unified in a single system.',
    ctaLabel: 'Explore features',
    ctaUrl: '/solutions',
    image: '/images/product/dashboard-admin.png',
    imageAlt: 'School OS admin dashboard',
    mobileImage: '/images/product/mobile-home.png',
    mobileImageAlt: 'School OS mobile home screen',
  },
  {
    heading: 'Make academic administration easier.',
    description: 'Classes, sections, subjects, timetables, and teaching assignments - set up once and manage effortlessly.',
    ctaLabel: 'See academic tools',
    ctaUrl: '/product/academic-management',
    image: '/images/product/classes-sections.png',
    imageAlt: 'Classes and sections management',
    mobileImage: '/images/product/mobile-modules.png',
    mobileImageAlt: 'School OS mobile modules view',
  },
  {
    heading: 'Keep parents connected to school activities.',
    description: 'Parent portal with real-time access to results, attendance, timetables, bills, and messages.',
    ctaLabel: 'Learn about parent portal',
    ctaUrl: '/product/parent-portal',
    image: '/images/product/dashboard-parent.png',
    imageAlt: 'Parent dashboard',
    mobileImage: '/images/product/mobile-parent-dashboard.png',
    mobileImageAlt: 'Parent dashboard on mobile',
  },
  {
    heading: 'Simplify attendance, assessments and report cards.',
    description: 'Mark attendance, record scores, generate results, and publish report cards - all in a few clicks.',
    ctaLabel: 'Explore academic tools',
    ctaUrl: '/product/assessments-grading',
    image: '/images/product/assessments-detail.png',
    imageAlt: 'Assessments and grading',
    mobileImage: '/images/product/mobile-attendance.png',
    mobileImageAlt: 'Attendance screen on mobile',
  },
  {
    heading: 'Manage school finances and communication.',
    description: 'Fee catalogue, billing, payments, receipts, news, announcements, and internal messages.',
    ctaLabel: 'Explore finance tools',
    ctaUrl: '/product/fees-finance',
    image: '/images/product/finance-overview.png',
    imageAlt: 'Finance overview',
    mobileImage: '/images/product/mobile-menu.png',
    mobileImageAlt: 'School OS mobile menu',
  },
]

interface HeroSliderProps {
  slides?: HeroSlide[]
  autoplay?: boolean
  interval?: number
}

export function HeroSlider({ slides: propSlides = slides, autoplay = true, interval = 5000 }: HeroSliderProps) {
  const [current, setCurrent] = React.useState(0)
  const [isPaused, setIsPaused] = React.useState(false)

  React.useEffect(() => {
    if (!autoplay || isPaused) return
    const timer = setInterval(() => setCurrent((c) => (c + 1) % propSlides.length), interval)
    return () => clearInterval(timer)
  }, [autoplay, isPaused, interval, propSlides.length])

  const slide = propSlides[current]
  const slideCount = propSlides.length

  const goTo = (index: number) => setCurrent(((index % slideCount) + slideCount) % slideCount)
  const next = () => goTo(current + 1)
  const prev = () => goTo(current - 1)

  return (
    <section className="relative overflow-hidden">
      <div className="absolute inset-0 -z-10 bg-surface-2/50" />
      <Container className="pt-20 lg:pt-32 pb-24 lg:pb-32 relative z-10">
        <div className="flex flex-col items-center justify-center gap-8">
          {/* Slide content */}
          <div className="relative w-full max-w-4xl">
            <ScrollReveal variant="fade-up" delay={100}>
              <div className="flex items-center gap-2 text-sm font-semibold text-brand uppercase tracking-wider mb-2">
                <span>Featured capability {current + 1} of {slideCount}</span>
              </div>
              <h2 className="text-4xl lg:text-6xl font-bold tracking-tight text-ink text-center leading-tight mb-6">
                {slide.heading}
              </h2>
              <p className="text-lg leading-relaxed text-ink-2 text-center max-w-2xl mx-auto mb-10">
                {slide.description}
              </p>
              <Button asChild variant="primary">
                <a href={slide.ctaUrl}>{slide.ctaLabel} <ArrowRight className="ml-2 h-4 w-4" /></a>
              </Button>
            </ScrollReveal>

            {/* Navigation arrows */}
            <button
              onClick={prev}
              className="absolute left-0 top-1/2 -translate-y-1/2 h-12 w-12 rounded-full border border-line bg-surface text-ink hover:bg-brand hover:text-brand-ink transition-colors z-10"
              aria-label="Previous slide"
            >
              <ChevronLeft className="h-5 w-5" />
            </button>
            <button
              onClick={next}
              className="absolute right-0 top-1/2 -translate-y-1/2 h-12 w-12 rounded-full border border-line bg-surface text-ink hover:bg-brand hover:text-brand-ink transition-colors z-10"
              aria-label="Next slide"
            >
              <ChevronRight className="h-5 w-5" />
            </button>
          </div>

          {/* Slide image */}
          <div className="mt-16 lg:mt-24 relative">
            <ScrollReveal variant="fade-up" delay={200}>
              <div className="relative group">
                <div className="relative rounded-[24px] border border-line bg-surface shadow-xl overflow-hidden">
                  <img
                    src={slide.image}
                    alt={slide.imageAlt}
                    className="w-full h-auto block"
                    loading="lazy"
                    decoding="async"
                  />
                  {/* Overlay gradient for text readability */}
                  <div className="absolute inset-0 bg-gradient-to-t from-surface/80 via-surface/40 to-transparent" />
                </div>
                <div className="absolute -bottom-6 -right-2 hidden sm:block w-[170px] h-[340px] lg:w-[200px] lg:h-[400px] rounded-[28px] border border-line bg-surface shadow-2xl ring-2 ring-line overflow-hidden">
                  <div className="absolute inset-x-0 top-0 z-10 mx-auto mt-2 h-5 w-20 rounded-full bg-surface-2/90 border border-line/60" />
                  {slide.mobileImage ? (
                    <img
                      src={slide.mobileImage}
                      alt={slide.mobileImageAlt ?? `${slide.imageAlt} mobile view`}
                      className="h-full w-full object-cover object-top"
                      loading="lazy"
                      decoding="async"
                    />
                  ) : (
                    <div className="h-full w-full bg-surface-2" />
                  )}
                </div>
              </div>
            </ScrollReveal>
          </div>

          {/* Pagination dots */}
          <div className="mt-8 flex gap-2">
            {propSlides.map((_, i) => (
              <button
                key={i}
                onClick={() => goTo(i)}
                className={cn(
                  'h-2 w-8 rounded-full transition-all',
                  i === current ? 'bg-brand' : 'bg-line/50 hover:bg-line',
                )}
                aria-label={`Go to slide ${i + 1}`}
                aria-current={i === current ? 'true' : undefined}
              />
            ))}
          </div>
        </div>
      </Container>
    </section>
  )
}
