import type { PlatformThemeResponse } from '@/lib/api/generated/model'

export type ThemeMode = 'light' | 'dark'

export const PLATFORM_THEME_FONTS = [
  'Bricolage Grotesque',
  'Inter',
  'System default',
  'Georgia',
  'Verdana',
  'Trebuchet MS',
] as const

export type PlatformThemeFont = (typeof PLATFORM_THEME_FONTS)[number]

const FONT_STACKS: Record<PlatformThemeFont, string> = {
  'Bricolage Grotesque': '"Bricolage Grotesque Variable", "Bricolage Grotesque", ui-sans-serif, system-ui, sans-serif',
  Inter: '"Inter Variable", "Inter", ui-sans-serif, system-ui, sans-serif',
  'System default': 'ui-sans-serif, system-ui, -apple-system, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif',
  Georgia: 'Georgia, "Times New Roman", serif',
  Verdana: 'Verdana, Geneva, sans-serif',
  'Trebuchet MS': '"Trebuchet MS", Tahoma, sans-serif',
}

export const DEFAULT_PLATFORM_FONT: PlatformThemeFont = 'Bricolage Grotesque'

/** Platform-wide defaults. These are never derived from a school's branding config. */
export const DEFAULT_PLATFORM_THEME: PlatformThemeResponse = {
  productName: 'School OS',
  primaryColor: '#039C88',
  accentColor: '#f59e0b',
  secondaryColor: '#10b981',
  backgroundColor: '#F4FAF9',
  sidebarColor: '#ffffff',
  fontFamily: DEFAULT_PLATFORM_FONT,
}

type Rgb = readonly [number, number, number]

const WHITE: Rgb = [255, 255, 255]
const DARK_INK: Rgb = [11, 31, 28]

export function isPlatformThemeFont(value: unknown): value is PlatformThemeFont {
  return typeof value === 'string' && (PLATFORM_THEME_FONTS as readonly string[]).includes(value)
}

/** Accepts #RGB / #RRGGBB (with or without the leading #) and returns a normalized #RRGGBB. */
export function normalizeHexColor(value: unknown): string | null {
  if (typeof value !== 'string') return null
  const match = /^#?([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(value.trim())
  if (!match) return null

  const digits = match[1]
  const expanded = digits.length === 3
    ? digits
        .split('')
        .map((digit) => digit + digit)
        .join('')
    : digits
  return `#${expanded.toUpperCase()}`
}

function hexToRgb(value: string): Rgb {
  const normalized = normalizeHexColor(value)
  if (!normalized) return DARK_INK
  const hex = normalized.slice(1)
  return [
    Number.parseInt(hex.slice(0, 2), 16),
    Number.parseInt(hex.slice(2, 4), 16),
    Number.parseInt(hex.slice(4, 6), 16),
  ]
}

function rgbToHex([red, green, blue]: Rgb): string {
  const part = (value: number) => Math.max(0, Math.min(255, Math.round(value))).toString(16).padStart(2, '0')
  return `#${part(red)}${part(green)}${part(blue)}`.toUpperCase()
}

function mix(from: Rgb, to: Rgb, amount: number): Rgb {
  return [
    from[0] + (to[0] - from[0]) * amount,
    from[1] + (to[1] - from[1]) * amount,
    from[2] + (to[2] - from[2]) * amount,
  ]
}

function luminance(color: Rgb): number {
  const [red, green, blue] = color.map((channel) => {
    const normalized = channel / 255
    return normalized <= 0.03928
      ? normalized / 12.92
      : Math.pow((normalized + 0.055) / 1.055, 2.4)
  })
  return 0.2126 * red + 0.7152 * green + 0.0722 * blue
}

function contrastRatio(a: Rgb, b: Rgb): number {
  const first = luminance(a)
  const second = luminance(b)
  return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05)
}

/** Chooses the more readable of white and the platform ink for a given background. */
function readableInk(background: Rgb): Rgb {
  return contrastRatio(background, WHITE) >= contrastRatio(background, DARK_INK) ? WHITE : DARK_INK
}

/** Keeps a chosen brand color visible by nudging it toward the reading surface when needed. */
function readableBrand(chosen: Rgb, surface: Rgb): Rgb {
  const isReadable = (candidate: Rgb) =>
    contrastRatio(candidate, readableInk(candidate)) >= 4.5 && contrastRatio(candidate, surface) >= 3

  if (isReadable(chosen)) return chosen
  const toward = luminance(surface) > 0.35 ? DARK_INK : WHITE
  let candidate = chosen
  for (let attempt = 1; attempt <= 20; attempt += 1) {
    candidate = mix(chosen, toward, attempt / 20)
    if (isReadable(candidate)) return candidate
  }
  return toward
}

/** Darkens/lightens a muted ink until it stays readable on the given background. */
function readableMutedInk(background: Rgb): Rgb {
  let candidate = mix(readableInk(background), background, 0.28)
  const target: Rgb = luminance(background) > 0.5 ? [0, 0, 0] : WHITE
  for (let attempt = 0; attempt < 12 && contrastRatio(candidate, background) < 4.5; attempt += 1) {
    candidate = mix(candidate, target, 0.12)
  }
  return candidate
}

export function normalizePlatformTheme(input?: Partial<PlatformThemeResponse> | null): PlatformThemeResponse {
  const fallback = DEFAULT_PLATFORM_THEME
  const fontFamily = input?.fontFamily
  const trimmedName = typeof input?.productName === 'string' ? input.productName.trim() : ''
  return {
    productName: trimmedName || fallback.productName,
    primaryColor: normalizeHexColor(input?.primaryColor) ?? fallback.primaryColor,
    accentColor: normalizeHexColor(input?.accentColor) ?? fallback.accentColor,
    secondaryColor: normalizeHexColor(input?.secondaryColor) ?? fallback.secondaryColor,
    backgroundColor: normalizeHexColor(input?.backgroundColor) ?? fallback.backgroundColor,
    sidebarColor: normalizeHexColor(input?.sidebarColor) ?? fallback.sidebarColor,
    fontFamily: isPlatformThemeFont(fontFamily) ? fontFamily : fallback.fontFamily,
  }
}

/** CSS variables shared with the public School OS surfaces. */
export function platformThemeCssVars(theme: PlatformThemeResponse, mode: ThemeMode): Record<string, string> {
  const values = normalizePlatformTheme(theme)
  const surface = hexToRgb(mode === 'dark' ? '#151b23' : values.backgroundColor)
  const primary = readableBrand(hexToRgb(values.primaryColor), surface)
  const sidebar = hexToRgb(values.sidebarColor)
  const sidebarInk = readableInk(sidebar)
  const activeBackground = mode === 'dark' ? mix(primary, sidebar, 0.18) : primary
  const softBase: Rgb = mode === 'dark' ? [13, 17, 23] : WHITE
  const font = isPlatformThemeFont(values.fontFamily) ? values.fontFamily : DEFAULT_PLATFORM_FONT
  // The platform background can itself be dark even while the personal theme is
  // light. In that case the CSS `:root` ink/surface colours are unreadable, so
  // derive them from the actual configured background instead of the mode flag.
  const darkBackground = mode === 'dark' || luminance(hexToRgb(values.backgroundColor)) < 0.35

  return {
    ...(darkBackground ? {
      '--ink': '#e8ecf2',
      '--ink-2': '#a9b3c1',
      '--ink-3': '#8592a3',
      '--surface': '#151b23',
      '--surface-2': '#1c2430',
      '--line': '#28313d',
    } : {}),
    '--brand': rgbToHex(primary),
    '--brand-ink': rgbToHex(readableInk(primary)),
    '--brand-soft': rgbToHex(mix(primary, softBase, mode === 'dark' ? 0.82 : 0.88)),
    '--accent': values.accentColor,
    '--secondary': values.secondaryColor,
    '--bg': mode === 'dark' ? '#0d1117' : values.backgroundColor,
    '--sidebar-bg': values.sidebarColor,
    '--sidebar-ink': rgbToHex(sidebarInk),
    '--sidebar-ink-2': rgbToHex(readableMutedInk(sidebar)),
    '--sidebar-hover': rgbToHex(mix(sidebar, sidebarInk, 0.08)),
    '--sidebar-active-bg': rgbToHex(activeBackground),
    '--sidebar-active-ink': rgbToHex(readableInk(activeBackground)),
    '--sidebar-line': rgbToHex(mix(sidebar, sidebarInk, 0.16)),
    '--font-sans': FONT_STACKS[font],
  }
}

export function applyPlatformTheme(theme: PlatformThemeResponse, mode: ThemeMode): void {
  if (typeof document === 'undefined') return
  const root = document.documentElement
  for (const [name, value] of Object.entries(platformThemeCssVars(theme, mode))) {
    root.style.setProperty(name, value)
  }
}
