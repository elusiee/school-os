import { cn } from '@/lib/utils'
import type { PreloaderVariant } from '@/features/settings/preloader'

export interface PreloaderSurfaceProps {
  name: string
  tagline?: string
  variant: PreloaderVariant
  accentColor?: string | null
  showProgressBar?: boolean
  logoUrl?: string | null
  compact?: boolean
  statusLabel?: string
  className?: string
}

function monogramFrom(name: string): string {
  const words = name.trim().split(/\s+/).filter(Boolean)
  if (words.length === 0) return 'S'
  if (words.length === 1) return words[0].slice(0, 2).toUpperCase()
  return `${words[0][0]}${words[1][0]}`.toUpperCase()
}

/** Pure visual pre-loader artwork shared between the full-page overlay and settings previews. */
export function PreloaderArtwork({
  name,
  tagline,
  variant,
  accentColor,
  showProgressBar = true,
  logoUrl,
  compact = false,
  statusLabel,
  className,
}: PreloaderSurfaceProps) {
  const displayName = name.trim() || 'School OS'
  const accent = accentColor?.trim() || 'var(--brand)'
  const monogram = monogramFrom(displayName)

  const badge = logoUrl ? (
    <img
      src={logoUrl}
      alt={displayName}
      className={cn(compact ? 'h-10 w-10' : 'h-12 w-12', 'rounded-xl object-contain')}
    />
  ) : (
    <span className="font-bold tracking-tight">{monogram}</span>
  )

  return (
    <div className={cn('relative flex flex-col items-center text-center', compact ? 'gap-3' : 'gap-5', className)}>
      {variant === 'RING' && (
        <div className={cn('relative flex items-center justify-center', compact ? 'h-16 w-16' : 'h-24 w-24')}>
          <span
            aria-hidden
            className="absolute inset-0 rounded-full border-2 border-transparent"
            style={{
              borderTopColor: accent,
              borderRightColor: accent,
              animation: 'preloader-orbit 1.15s cubic-bezier(.55,.15,.45,.85) infinite',
            }}
          />
          <span
            aria-hidden
            className="absolute inset-2 rounded-full border-2 border-transparent opacity-65"
            style={{
              borderBottomColor: 'var(--accent)',
              borderLeftColor: 'var(--accent)',
              animation: 'preloader-orbit-reverse 1.75s linear infinite',
            }}
          />
          <div
            className={cn(
              'flex items-center justify-center rounded-2xl bg-surface shadow-sm ring-1 ring-line',
              compact ? 'h-10 w-10 text-xs' : 'h-14 w-14 text-base',
            )}
            style={{ color: accent }}
          >
            {badge}
          </div>
        </div>
      )}

      {variant === 'PULSE' && (
        <div className={cn('relative flex items-center justify-center', compact ? 'h-16 w-16' : 'h-24 w-24')}>
          <span
            aria-hidden
            className="absolute inset-2 rounded-full border-2"
            style={{
              borderColor: accent,
              animation: 'preloader-pulse-ring 1.7s cubic-bezier(0.22, 1, 0.36, 1) infinite',
            }}
          />
          <span
            aria-hidden
            className="absolute inset-2 rounded-full border-2"
            style={{
              borderColor: accent,
              animation: 'preloader-pulse-ring 1.7s cubic-bezier(0.22, 1, 0.36, 1) 0.7s infinite',
            }}
          />
          <div
            className={cn(
              'relative flex items-center justify-center rounded-2xl shadow-md',
              logoUrl ? 'bg-surface ring-1 ring-line' : 'text-white',
              compact ? 'h-12 w-12 text-sm' : 'h-16 w-16 text-lg',
            )}
            style={logoUrl ? undefined : { backgroundColor: accent }}
          >
            {badge}
          </div>
        </div>
      )}

      {variant === 'MINIMAL' && (
        <div
          className={cn(
            'flex items-center justify-center rounded-2xl border border-line bg-surface shadow-xs',
            compact ? 'h-10 w-10 text-xs' : 'h-12 w-12 text-sm',
          )}
          style={{ color: accent }}
        >
          {badge}
        </div>
      )}

      <div className="max-w-sm space-y-1 px-4">
        <p className={cn('font-semibold tracking-tight text-ink', compact ? 'text-base' : 'text-xl sm:text-2xl')}>
          {displayName}
        </p>
        {(statusLabel || tagline) && (
          <p className={cn('text-ink-3', compact ? 'text-xs' : 'text-sm')}>
            {statusLabel || tagline}
          </p>
        )}
      </div>

      {showProgressBar && (
        <div className={cn('overflow-hidden rounded-full bg-surface-2 ring-1 ring-line/60', compact ? 'h-1 w-36' : 'h-1.5 w-48 sm:w-56')}>
          <div
            className="h-full w-2/5 rounded-full"
            style={{
              background: `linear-gradient(90deg, transparent, ${accent}, transparent)`,
              animation: 'preloader-bar 1.35s ease-in-out infinite',
            }}
          />
        </div>
      )}
    </div>
  )
}

export function PreloaderOverlay({
  visible,
  exiting,
  ...props
}: PreloaderSurfaceProps & { visible: boolean; exiting: boolean }) {
  if (!visible && !exiting) return null
  const accent = props.accentColor?.trim() || 'var(--brand)'

  return (
    <div
      role="status"
      aria-live="polite"
      aria-label={`Loading ${props.name.trim() || 'School OS'}`}
      data-preloader-overlay
      className={cn(
        'fixed inset-0 z-[120] flex items-center justify-center overflow-hidden bg-bg/95 backdrop-blur-md transition-[opacity,transform] duration-200 ease-out',
        exiting ? 'pointer-events-none scale-[1.01] opacity-0' : 'opacity-100',
      )}
    >
      <div
        aria-hidden
        className="pointer-events-none absolute -top-28 right-0 h-80 w-80 rounded-full opacity-20 blur-3xl"
        style={{ background: accent }}
      />
      <div
        aria-hidden
        className="pointer-events-none absolute -bottom-28 left-0 h-80 w-80 rounded-full opacity-15 blur-3xl"
        style={{ background: 'var(--accent)' }}
      />
      <PreloaderArtwork {...props} />
    </div>
  )
}
