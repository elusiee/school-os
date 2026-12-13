import type { PlatformPreloaderResponse, SchoolPreloaderConfigResponse } from '@/lib/api/generated/model'

export const PRELOADER_VARIANTS = ['RING', 'PULSE', 'MINIMAL'] as const
export type PreloaderVariant = (typeof PRELOADER_VARIANTS)[number]

export const SCHOOL_PRELOADER_MODES = ['INHERIT', 'CUSTOM', 'DISABLED'] as const
export type SchoolPreloaderMode = (typeof SCHOOL_PRELOADER_MODES)[number]

export interface PlatformPreloaderConfig {
  enabled: boolean
  name: string
  tagline: string
  variant: PreloaderVariant
  showProgressBar: boolean
  transitionOnRouteChange: boolean
  accentColor: string | null
}

export interface SchoolPreloaderConfig {
  mode: SchoolPreloaderMode
  name: string
  tagline: string
  variant: PreloaderVariant
  accentColor: string
  showSchoolLogo: boolean
  showProgressBar: boolean
  transitionOnRouteChange: boolean
}

export interface EffectivePreloaderConfig {
  enabled: boolean
  name: string
  tagline: string
  variant: PreloaderVariant
  accentColor: string | null
  showProgressBar: boolean
  transitionOnRouteChange: boolean
  logoUrl: string | null
  source: 'platform' | 'school' | 'disabled'
  tenantSlug: string | null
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

export const DEFAULT_SCHOOL_PRELOADER: SchoolPreloaderConfig = {
  mode: 'INHERIT',
  name: '',
  tagline: 'Preparing your workspace...',
  variant: 'RING',
  accentColor: '',
  showSchoolLogo: true,
  showProgressBar: true,
  transitionOnRouteChange: true,
}

/** Top-level route segments owned by the platform/marketing site (not a school slug). */
export const PLATFORM_ROOT_SEGMENTS = new Set([
  '',
  'login',
  'school-finder',
  'careers',
  'register',
  'impersonate',
  'policies',
  'privacy-request',
  '404',
  'contact',
  'about',
  'solutions',
  'pricing',
  'faq',
  'product',
  'demo',
  'downloads',
  'documentation',
  'help-centre',
  'insights',
  'whats-new',
  'system-status',
  'security',
  'our-story',
  'partners',
  'privacy-policy',
  'terms-of-service',
  'cookie-policy',
  'acceptable-use-policy',
  'pages',
])

export function extractSchoolSlugFromPath(pathname: string): string | null {
  const cleaned = pathname.split('?')[0].split('#')[0].replace(/^\/+/, '')
  if (!cleaned) return null
  const first = cleaned.split('/')[0].trim().toLowerCase()
  if (!first || PLATFORM_ROOT_SEGMENTS.has(first)) return null
  return first
}

const HEX_COLOR = /^#(?:[0-9a-f]{3}|[0-9a-f]{6}|[0-9a-f]{8})$/i
const LOGO_SOURCE = /^(https?:\/\/|\/|\.\/|\.\.\/|data:image\/)|\.(png|jpe?g|gif|svg|webp|avif)(\?.*)?$/i

function cleanText(value: unknown, maxLen: number, fallback: string): string {
  if (typeof value !== 'string') return fallback
  const sanitized = value.trim().replace(/[\r\n\t]+/g, ' ').replace(/\s+/g, ' ')
  return sanitized ? sanitized.slice(0, maxLen) : fallback
}

function cleanOptionalText(value: unknown, maxLen: number, fallback: string): string {
  if (typeof value !== 'string') return fallback
  return value.trim().replace(/[\r\n\t]+/g, ' ').replace(/\s+/g, ' ').slice(0, maxLen)
}

function pickVariant(value: unknown, fallback: PreloaderVariant): PreloaderVariant {
  if (typeof value !== 'string') return fallback
  const upper = value.trim().toUpperCase()
  return (PRELOADER_VARIANTS as readonly string[]).includes(upper) ? (upper as PreloaderVariant) : fallback
}

function pickMode(value: unknown): SchoolPreloaderMode {
  if (typeof value !== 'string') return 'INHERIT'
  const upper = value.trim().toUpperCase()
  return (SCHOOL_PRELOADER_MODES as readonly string[]).includes(upper) ? (upper as SchoolPreloaderMode) : 'INHERIT'
}

function cleanHex(value: unknown): string | null {
  if (typeof value !== 'string') return null
  const trimmed = value.trim()
  return HEX_COLOR.test(trimmed) ? trimmed : null
}

export function safePreloaderLogo(logo: string | null | undefined): string | null {
  if (typeof logo !== 'string') return null
  const trimmed = logo.trim()
  return trimmed && LOGO_SOURCE.test(trimmed) ? trimmed : null
}

export function parsePlatformPreloader(raw: PlatformPreloaderResponse | unknown): PlatformPreloaderConfig {
  const o = raw && typeof raw === 'object' ? (raw as Record<string, unknown>) : {}
  const d = DEFAULT_PLATFORM_PRELOADER
  return {
    enabled: typeof o.enabled === 'boolean' ? o.enabled : d.enabled,
    name: cleanText(o.name, 80, d.name),
    tagline: typeof o.tagline === 'string' ? cleanOptionalText(o.tagline, 140, d.tagline) : d.tagline,
    variant: pickVariant(o.variant, d.variant),
    showProgressBar: typeof o.showProgressBar === 'boolean' ? o.showProgressBar : d.showProgressBar,
    transitionOnRouteChange: typeof o.transitionOnRouteChange === 'boolean' ? o.transitionOnRouteChange : d.transitionOnRouteChange,
    accentColor: cleanHex(o.accentColor),
  }
}

export function parseSchoolPreloader(raw: unknown): SchoolPreloaderConfig {
  const o = raw && typeof raw === 'object' ? (raw as Record<string, unknown>) : {}
  const d = DEFAULT_SCHOOL_PRELOADER
  return {
    mode: pickMode(o.mode),
    name: cleanOptionalText(o.name, 80, d.name),
    tagline: typeof o.tagline === 'string' ? cleanOptionalText(o.tagline, 140, d.tagline) : d.tagline,
    variant: pickVariant(o.variant, d.variant),
    accentColor: cleanHex(o.accentColor) ?? '',
    showSchoolLogo: typeof o.showSchoolLogo === 'boolean' ? o.showSchoolLogo : d.showSchoolLogo,
    showProgressBar: typeof o.showProgressBar === 'boolean' ? o.showProgressBar : d.showProgressBar,
    transitionOnRouteChange: typeof o.transitionOnRouteChange === 'boolean' ? o.transitionOnRouteChange : d.transitionOnRouteChange,
  }
}

export function schoolPreloaderFromPublicResponse(
  raw: SchoolPreloaderConfigResponse | null | undefined,
): { config: SchoolPreloaderConfig; logoUrl: string | null; schoolName: string | null } | null {
  if (!raw || typeof raw !== 'object') return null
  return {
    config: parseSchoolPreloader(raw),
    logoUrl: safePreloaderLogo(raw.schoolLogo),
    schoolName: typeof raw.schoolName === 'string' && raw.schoolName.trim() ? raw.schoolName.trim() : null,
  }
}

/**
 * Resolves the active pre-loader for the current context.
 * Strict isolation rule: when `contextSlug` is null (platform routes) or when the school payload belongs
 * to a different slug, school overrides are NEVER applied.
 */
export function resolveEffectivePreloader(
  platform: PlatformPreloaderConfig,
  school: {
    slug: string
    config: SchoolPreloaderConfig
    logoUrl?: string | null
    schoolName?: string | null
    fallbackPrimaryColor?: string | null
  } | null,
  contextSlug: string | null,
): EffectivePreloaderConfig {
  const normalizedContext = contextSlug?.trim().toLowerCase() || null
  const matchingSchool =
    normalizedContext && school && school.slug.trim().toLowerCase() === normalizedContext
      ? school
      : null

  if (!matchingSchool || matchingSchool.config.mode === 'INHERIT') {
    return {
      enabled: platform.enabled,
      name: platform.name,
      tagline: platform.tagline,
      variant: platform.variant,
      accentColor: platform.accentColor,
      showProgressBar: platform.showProgressBar,
      transitionOnRouteChange: platform.transitionOnRouteChange,
      logoUrl: null,
      source: 'platform',
      tenantSlug: normalizedContext,
    }
  }

  if (matchingSchool.config.mode === 'DISABLED') {
    return {
      enabled: false,
      name: platform.name,
      tagline: '',
      variant: platform.variant,
      accentColor: platform.accentColor,
      showProgressBar: false,
      transitionOnRouteChange: false,
      logoUrl: null,
      source: 'disabled',
      tenantSlug: normalizedContext,
    }
  }

  const sc = matchingSchool.config
  const name = sc.name.trim() || matchingSchool.schoolName?.trim() || platform.name
  const accentColor = cleanHex(sc.accentColor) ?? cleanHex(matchingSchool.fallbackPrimaryColor) ?? platform.accentColor

  return {
    enabled: true,
    name,
    tagline: sc.tagline,
    variant: sc.variant,
    accentColor,
    showProgressBar: sc.showProgressBar,
    transitionOnRouteChange: sc.transitionOnRouteChange,
    logoUrl: sc.showSchoolLogo ? safePreloaderLogo(matchingSchool.logoUrl) : null,
    source: 'school',
    tenantSlug: normalizedContext,
  }
}

const PLATFORM_STORAGE_KEY = 'aula:preloader:platform'
const SCHOOL_STORAGE_PREFIX = 'aula:preloader:school:'

export interface CachedPreloaderSnapshot {
  enabled: boolean
  name: string
  tagline: string
  variant: PreloaderVariant
  accentColor: string | null
  showProgressBar: boolean
  logoUrl: string | null
}

function toSnapshot(c: EffectivePreloaderConfig): CachedPreloaderSnapshot {
  return {
    enabled: c.enabled,
    name: c.name,
    tagline: c.tagline,
    variant: c.variant,
    accentColor: c.accentColor,
    showProgressBar: c.showProgressBar,
    logoUrl: c.logoUrl,
  }
}

export function writePlatformPreloaderSnapshot(platform: PlatformPreloaderConfig) {
  try {
    localStorage.setItem(PLATFORM_STORAGE_KEY, JSON.stringify(toSnapshot(resolveEffectivePreloader(platform, null, null))))
  } catch { /* ignore storage errors */ }
}

export function writeSchoolPreloaderSnapshot(slug: string, effective: EffectivePreloaderConfig) {
  const key = slug.trim().toLowerCase()
  if (!key) return
  try {
    localStorage.setItem(`${SCHOOL_STORAGE_PREFIX}${key}`, JSON.stringify(toSnapshot(effective)))
  } catch { /* ignore storage errors */ }
}

export function readPreloaderSnapshot(contextSlug: string | null): CachedPreloaderSnapshot | null {
  try {
    const key = contextSlug?.trim().toLowerCase()
    const raw = localStorage.getItem(key ? `${SCHOOL_STORAGE_PREFIX}${key}` : PLATFORM_STORAGE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as Partial<CachedPreloaderSnapshot>
    if (typeof parsed.enabled !== 'boolean') return null
    return {
      enabled: parsed.enabled,
      name: cleanText(parsed.name, 80, DEFAULT_PLATFORM_PRELOADER.name),
      tagline: typeof parsed.tagline === 'string' ? cleanOptionalText(parsed.tagline, 140, '') : DEFAULT_PLATFORM_PRELOADER.tagline,
      variant: pickVariant(parsed.variant, 'RING'),
      accentColor: cleanHex(parsed.accentColor),
      showProgressBar: typeof parsed.showProgressBar === 'boolean' ? parsed.showProgressBar : true,
      logoUrl: safePreloaderLogo(parsed.logoUrl),
    }
  } catch {
    return null
  }
}
