import { normalizeHexColor } from './platform-theme'

export const PRELOADER_VARIANTS = ['RING', 'PULSE', 'MINIMAL'] as const
export type PreloaderVariant = (typeof PRELOADER_VARIANTS)[number]

export interface PlatformPreloaderConfig {
  enabled: boolean
  name: string
  tagline: string
  variant: PreloaderVariant
  showProgressBar: boolean
  transitionOnRouteChange: boolean
  accentColor: string | null
}

export const DEFAULT_PLATFORM_PRELOADER: PlatformPreloaderConfig = {
  enabled: true,
  name: 'School OS',
  tagline: 'Preparing your workspace...',
  variant: 'RING',
  showProgressBar: true,
  transitionOnRouteChange: true,
  accentColor: null,
}

export function isPreloaderVariant(value: unknown): value is PreloaderVariant {
  return typeof value === 'string' && (PRELOADER_VARIANTS as readonly string[]).includes(value.trim().toUpperCase())
}

export function normalizePlatformPreloader(raw: Partial<PlatformPreloaderConfig> | null | undefined): PlatformPreloaderConfig {
  const name = typeof raw?.name === 'string' && raw.name.trim()
    ? raw.name.trim().replace(/\s+/g, ' ').slice(0, 80)
    : DEFAULT_PLATFORM_PRELOADER.name
  const tagline = typeof raw?.tagline === 'string'
    ? raw.tagline.trim().replace(/\s+/g, ' ').slice(0, 140)
    : DEFAULT_PLATFORM_PRELOADER.tagline
  const variant = isPreloaderVariant(raw?.variant)
    ? (raw!.variant!.trim().toUpperCase() as PreloaderVariant)
    : DEFAULT_PLATFORM_PRELOADER.variant
  const accentColor = typeof raw?.accentColor === 'string' && raw.accentColor.trim()
    ? (normalizeHexColor(raw.accentColor) ?? null)
    : null

  return {
    enabled: typeof raw?.enabled === 'boolean' ? raw.enabled : DEFAULT_PLATFORM_PRELOADER.enabled,
    name,
    tagline,
    variant,
    showProgressBar: typeof raw?.showProgressBar === 'boolean'
      ? raw.showProgressBar
      : DEFAULT_PLATFORM_PRELOADER.showProgressBar,
    transitionOnRouteChange: typeof raw?.transitionOnRouteChange === 'boolean'
      ? raw.transitionOnRouteChange
      : DEFAULT_PLATFORM_PRELOADER.transitionOnRouteChange,
    accentColor,
  }
}
