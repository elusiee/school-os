import * as React from 'react'
import { cva, type VariantProps } from 'class-variance-authority'
import { cn } from '@/public-site/lib/utils'

const badgeVariants = cva(
  'inline-flex items-center rounded-lg border px-2.5 py-0.5 text-xs font-semibold',
  {
    variants: {
      variant: {
        brand: 'border-brand-soft bg-brand-soft text-brand',
        ok: 'border-ok-soft bg-ok-soft text-ok',
        danger: 'border-danger-soft bg-danger-soft text-danger',
        neutral: 'border-line bg-surface text-ink-2',
      },
    },
    defaultVariants: {
      variant: 'neutral',
    },
  }
)

export interface BadgeProps extends React.HTMLAttributes<HTMLDivElement>, VariantProps<typeof badgeVariants> {}

const Badge = React.forwardRef<HTMLDivElement, BadgeProps>(({ className, variant, ...props }, ref) => (
  <div ref={ref} className={cn(badgeVariants({ variant }), className)} {...props} />
))
Badge.displayName = 'Badge'

export { Badge, badgeVariants }
