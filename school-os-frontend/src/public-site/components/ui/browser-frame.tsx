import * as React from 'react'
import { cn } from '@/public-site/lib/utils'

interface BrowserFrameProps {
  src: string
  alt: string
  width?: number
  height?: number
  className?: string
}

export function BrowserFrame({ src, alt, width = 800, height = 500, className }: BrowserFrameProps) {
  return (
    <div className={cn('relative rounded-[20px] border border-line bg-surface shadow-xl overflow-hidden', className)}>
      <div className="flex items-center gap-1 px-4 py-2 border-b border-line bg-surface-2">
        <div className="flex gap-1">
          <div className="h-2.5 w-2.5 rounded-full bg-danger" />
          <div className="h-2.5 w-2.5 rounded-full bg-warn-soft" />
          <div className="h-2.5 w-2.5 rounded-full bg-ok-soft" />
        </div>
      </div>
      <img
        src={src}
        alt={alt}
        width={width}
        height={height}
        className="w-full h-auto block"
        loading="lazy"
        decoding="async"
      />
    </div>
  )
}

interface DeviceFrameProps {
  src: string
  alt: string
  device?: 'phone' | 'tablet'
  className?: string
}

export function DeviceFrame({ src, alt, device = 'phone', className }: DeviceFrameProps) {
  const isPhone = device === 'phone'
  return (
    <div
      className={cn(
        'relative rounded-[32px] border border-line bg-surface shadow-2xl overflow-hidden flex items-center justify-center',
        isPhone ? 'w-[320px] h-[640px]' : 'w-[520px] h-[720px]',
        className,
      )}
    >
      <div className="absolute inset-0 flex items-center justify-center bg-surface-2/50 pointer-events-none">
        <img
          src={src}
          alt={alt}
          className={cn('max-h-[90%] max-w-[90%] block rounded-[20px]')}
          loading="lazy"
          decoding="async"
        />
      </div>
      {/* Device bezel notch for phone */}
      {isPhone && (
        <div className="absolute top-4 left-1/2 -translate-x-1/2 w-[120px] h-[24px] rounded-full bg-surface z-10" />
      )}
    </div>
  )
}
