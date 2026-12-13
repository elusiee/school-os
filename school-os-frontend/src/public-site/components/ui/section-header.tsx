import * as React from 'react'
import { cn } from '@/public-site/lib/utils'

export interface SectionHeaderProps {
  title: string
  description?: string
  titleTag?: 'h1' | 'h2' | 'h3'
  align?: 'left' | 'center'
  className?: string
}

const TagMap: Record<'h1' | 'h2' | 'h3', React.ElementType> = {
  h1: 'h1',
  h2: 'h2',
  h3: 'h3',
}

export function SectionHeader({
  title,
  description,
  titleTag = 'h2',
  align = 'left',
  className,
}: SectionHeaderProps) {
  const Tag = TagMap[titleTag]
  const textAlign = align === 'center' ? 'text-center' : 'text-left'
  return (
    <div className={cn('space-y-2 mb-8', className)}>
      <Tag className={cn('text-3xl lg:text-4xl font-bold tracking-tight text-ink', textAlign)}>
        {title}
      </Tag>
      {description && (
        <p className={cn('text-lg leading-relaxed text-ink-2 max-w-2xl', align === 'center' ? 'mx-auto' : '')}>
          {description}
        </p>
      )}
    </div>
  )
}
