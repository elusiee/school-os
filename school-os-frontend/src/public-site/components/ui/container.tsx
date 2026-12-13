import * as React from 'react'
import { cn } from '@/public-site/lib/utils'

export interface ContainerProps extends React.HTMLAttributes<HTMLDivElement> {
  className?: string
}

export const Container = React.forwardRef<HTMLDivElement, ContainerProps>(({ className, ...props }, ref) => (
  <div ref={ref} className={cn('mx-auto max-w-6xl px-4 sm:px-6 lg:px-8', className)} {...props} />
))
Container.displayName = 'Container'
