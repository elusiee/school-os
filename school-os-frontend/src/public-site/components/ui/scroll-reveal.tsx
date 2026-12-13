import * as React from 'react'
import { cn } from '@/public-site/lib/utils'

interface ScrollRevealProps {
  children: React.ReactNode
  className?: string
  once?: boolean
  threshold?: number
  rootMargin?: string
  delay?: number
  variant?: 'fade-up' | 'fade-in' | 'slide-left' | 'slide-right' | 'scale-up'
}

const variantStyles: Record<'fade-up' | 'fade-in' | 'slide-left' | 'slide-right' | 'scale-up', string> = {
  'fade-up': 'opacity-0 translate-y-4',
  'fade-in': 'opacity-0',
  'slide-left': 'opacity-0 -translate-x-4',
  'slide-right': 'opacity-0 translate-x-4',
  'scale-up': 'opacity-0 scale-95',
}

export function ScrollReveal({
  children,
  className,
  once = true,
  threshold = 0.15,
  rootMargin = '0px 0px -10% 0px',
  delay = 0,
  variant = 'fade-up',
}: ScrollRevealProps) {
  const ref = React.useRef<HTMLDivElement>(null)
  const [isVisible, setIsVisible] = React.useState(false)
  const [hasAnimated, setHasAnimated] = React.useState(false)

  React.useEffect(() => {
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) {
          setIsVisible(true)
          if (once && !hasAnimated) {
            setHasAnimated(true)
            observer.disconnect()
          }
        } else if (!once) {
          setIsVisible(false)
        }
      },
      { threshold, rootMargin },
    )

    const el = ref.current
    if (el) observer.observe(el)
    return () => observer.disconnect()
  }, [threshold, rootMargin, once, hasAnimated])

  const style = {
    animationDelay: `${delay}ms`,
    transition: 'opacity 0.6s ease-out, transform 0.6s ease-out',
  }

  const resolvedVariant = variant ?? 'fade-up'
  const base = variantStyles[resolvedVariant]
  const visible = isVisible ? 'opacity-100 translate-x-0 translate-y-0 scale-100' : base

  return (
    <div
      ref={ref}
      className={cn(className)}
      style={style}
    >
      <div className={cn(visible)}>{children}</div>
    </div>
  )
}
