import { DEFAULT_SCHOOL_PRELOADER, parseSchoolPreloader, type SchoolPreloaderConfig } from './preloader'

/**
 * The school's configuration lives in one JSON object (organization.brandingConfig).
 * Everything here is tolerant: missing keys fall back to defaults, bad values are ignored,
 * and keys this app does not know about are preserved on save.
 */
export interface BrandConfig {
  theme: { accentColor: string; primaryColor: string; sidebarColor: string; secondaryColor: string; backgroundColor: string }
  assets: { logo: string | null; favicon: string | null; watermark: string }
  layout: { sidebar: { position: 'left' | 'right'; collapsible: boolean } }
  portal: { showSchoolBranding: boolean }
  school: { name: string; motto: string; shortName: string }
  principalName: string
  documents: { reportCard: { showLogo: boolean; showWatermark: boolean; showSchoolMotto: boolean } }
  typography: { fontFamily: string }
  localization: { locale: string; currency: string; timezone: string; dateFormat: DateFormat; timeFormat: TimeFormat; currencySymbol: string }
  admissionConfig: { format: string; prefix: string; enabled: boolean; separator: string; paddingLength: number; sequenceReset: 'YEARLY' | 'NEVER'; currentSequenceCounter: number; counterScope: 'GLOBAL' | 'BRANCH' }
  preloader: SchoolPreloaderConfig
}

export type DateFormat = 'DD/MM/YYYY' | 'MM/DD/YYYY' | 'YYYY-MM-DD'
export type TimeFormat = '12-hour' | '24-hour'

export const DATE_FORMATS: DateFormat[] = ['DD/MM/YYYY', 'MM/DD/YYYY', 'YYYY-MM-DD']
export const TIME_FORMATS: TimeFormat[] = ['24-hour', '12-hour']

/** Fonts the app can really render. Both variable fonts are bundled; the others are common system stacks. */
export const FONTS: Record<string, string> = {
  'Bricolage Grotesque': '"Bricolage Grotesque Variable", "Bricolage Grotesque", "Inter Variable", "Inter", ui-sans-serif, system-ui, sans-serif',
  Inter: '"Inter Variable", "Inter", ui-sans-serif, system-ui, sans-serif',
  'System default': 'ui-sans-serif, system-ui, -apple-system, "Segoe UI", Roboto, Arial, sans-serif',
  Georgia: 'Georgia, "Times New Roman", serif',
  Verdana: 'Verdana, Geneva, sans-serif',
  'Trebuchet MS': '"Trebuchet MS", "Lucida Grande", sans-serif',
}

export const DEFAULT_BRAND: BrandConfig = {
  theme: { accentColor: '#f59e0b', primaryColor: '#039C88', sidebarColor: '#ffffff', secondaryColor: '#10b981', backgroundColor: '#F4FAF9' },
  assets: { logo: null, favicon: null, watermark: '' },
  layout: { sidebar: { position: 'left', collapsible: true } },
  portal: { showSchoolBranding: true },
  school: { name: '', motto: '', shortName: '' },
  principalName: '',
  documents: { reportCard: { showLogo: true, showWatermark: true, showSchoolMotto: true } },
  typography: { fontFamily: 'Bricolage Grotesque' },
  localization: { locale: 'en-NG', currency: 'NGN', timezone: 'Africa/Lagos', dateFormat: 'DD/MM/YYYY', timeFormat: '24-hour', currencySymbol: '₦' },
  admissionConfig: { format: '{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}', prefix: '', enabled: true, separator: '/', paddingLength: 4, sequenceReset: 'YEARLY', currentSequenceCounter: 1, counterScope: 'GLOBAL' },
  preloader: { ...DEFAULT_SCHOOL_PRELOADER },
}

type Json = Record<string, unknown>
const isObj = (v: unknown): v is Json => !!v && typeof v === 'object' && !Array.isArray(v)

export function deepMerge<T>(base: T, over: unknown): T {
  if (!isObj(base) || !isObj(over)) return (over === undefined ? base : (over as T))
  const out: Json = { ...base }
  for (const [k, v] of Object.entries(over)) out[k] = k in base ? deepMerge((base as Json)[k], v) : v
  return out as T
}

const HEX = /^#[0-9a-f]{6}$/i
const pick = <T extends string>(v: unknown, allowed: readonly T[], fallback: T): T => (allowed.includes(v as T) ? (v as T) : fallback)
const str = (v: unknown, fallback: string) => (typeof v === 'string' ? v : fallback)
const bool = (v: unknown, fallback: boolean) => (typeof v === 'boolean' ? v : fallback)
const num = (v: unknown, fallback: number) => (typeof v === 'number' && Number.isFinite(v) ? v : fallback)
const color = (v: unknown, fallback: string) => (typeof v === 'string' && HEX.test(v) ? v : fallback)

/** Accepts an object (what the backend sends) or a JSON string (what the contract once declared). */
export function parseBrand(raw: unknown): BrandConfig {
  let r: unknown = raw
  if (typeof r === 'string') { try { r = JSON.parse(r) } catch { r = {} } }
  const o = (isObj(r) ? r : {}) as Json
  const d = DEFAULT_BRAND
  const g = (k: string): Json => (isObj(o[k]) ? (o[k] as Json) : {})
  const theme = g('theme'), assets = g('assets'), school = g('school'), docs = isObj(g('documents').reportCard) ? (g('documents').reportCard as Json) : {}
  const loc = g('localization'), adm = g('admissionConfig')
  const side = isObj(g('layout').sidebar) ? (g('layout').sidebar as Json) : {}
  return {
    theme: {
      accentColor: color(theme.accentColor, d.theme.accentColor), primaryColor: color(theme.primaryColor, d.theme.primaryColor),
      sidebarColor: color(theme.sidebarColor, d.theme.sidebarColor), secondaryColor: color(theme.secondaryColor, d.theme.secondaryColor),
      backgroundColor: color(theme.backgroundColor, d.theme.backgroundColor),
    },
    assets: { logo: typeof assets.logo === 'string' && assets.logo ? assets.logo : null, favicon: typeof assets.favicon === 'string' && assets.favicon ? assets.favicon : null, watermark: str(assets.watermark, d.assets.watermark) },
    layout: { sidebar: { position: pick(side.position, ['left', 'right'], 'left'), collapsible: bool(side.collapsible, true) } },
    portal: { showSchoolBranding: bool(g('portal').showSchoolBranding, true) },
    school: { name: str(school.name, ''), motto: str(school.motto, ''), shortName: str(school.shortName, '') },
    principalName: str(o.principalName, ''),
    documents: { reportCard: { showLogo: bool(docs.showLogo, true), showWatermark: bool(docs.showWatermark, true), showSchoolMotto: bool(docs.showSchoolMotto, true) } },
    typography: {
      fontFamily: str(g('typography').fontFamily, d.typography.fontFamily) in FONTS
        ? str(g('typography').fontFamily, d.typography.fontFamily)
        : d.typography.fontFamily,
    },
    localization: {
      locale: str(loc.locale, d.localization.locale), currency: str(loc.currency, d.localization.currency), timezone: str(loc.timezone, d.localization.timezone),
      dateFormat: pick(loc.dateFormat, DATE_FORMATS, 'DD/MM/YYYY'), timeFormat: pick(loc.timeFormat, TIME_FORMATS, '24-hour'), currencySymbol: str(loc.currencySymbol, d.localization.currencySymbol),
    },
    admissionConfig: {
      format: str(adm.format, d.admissionConfig.format), prefix: str(adm.prefix, ''), enabled: bool(adm.enabled, true), separator: str(adm.separator, '/'),
      paddingLength: Math.min(10, Math.max(1, Math.round(num(adm.paddingLength, 4)))), sequenceReset: pick(adm.sequenceReset, ['YEARLY', 'NEVER'], 'YEARLY'),
      currentSequenceCounter: Math.max(0, Math.round(num(adm.currentSequenceCounter, 1))),
      counterScope: pick(adm.counterScope, ['GLOBAL', 'BRANCH'], 'GLOBAL'),
    },
    preloader: parseSchoolPreloader(o.preloader),
  }
}

/**
 * Reset only the appearance settings a school can mess up: colors, font, sidebar
 * position/behaviour and the school-branding toggle. School identity, logos and
 * regional settings are preserved.
 */
export function resetBrandAppearance(current: BrandConfig): BrandConfig {
  return {
    ...current,
    theme: structuredClone(DEFAULT_BRAND.theme),
    typography: structuredClone(DEFAULT_BRAND.typography),
    layout: structuredClone(DEFAULT_BRAND.layout),
    portal: structuredClone(DEFAULT_BRAND.portal),
    preloader: structuredClone(DEFAULT_BRAND.preloader),
  }
}

/**
 * The backend REPLACES brandingConfig as a whole, so always send everything:
 * the original object (keeps keys we do not know), with our edits on top.
 * The admission counter belongs to the backend and is never taken from the form.
 */
export function buildBrandPayload(original: unknown, edited: BrandConfig, fallbackName?: string): Record<string, unknown> {
  let base: unknown = original
  if (typeof base === 'string') { try { base = JSON.parse(base) } catch { base = {} } }
  const merged = deepMerge((isObj(base) ? base : {}) as Json, edited) as Json
  const originalCounter = isObj(base) && isObj(base.admissionConfig) ? (base.admissionConfig as Json).currentSequenceCounter : undefined
  const adm = { ...(merged.admissionConfig as Json) }
  if (originalCounter === undefined) delete adm.currentSequenceCounter
  else adm.currentSequenceCounter = originalCounter
  merged.admissionConfig = adm

  // Backend SchoolConfig requires @Size(min = 1, max = 200) for school.name.
  // Never send an empty string for school.name, fallback to school/org name.
  if (isObj(merged.school)) {
    const school = { ...(merged.school as Json) }
    const rawName = typeof school.name === 'string' ? school.name.trim() : ''
    const fallback = typeof fallbackName === 'string' && fallbackName.trim() ? fallbackName.trim() : ''
    const baseSchoolName = isObj(base) && isObj((base as Json).school) && typeof ((base as Json).school as Json).name === 'string' ? (((base as Json).school as Json).name as string).trim() : ''
    school.name = rawName || fallback || baseSchoolName || 'School'
    merged.school = school
  }

  // Backend PreloaderConfig enforces @Size(min = 1, max = 80) when name is non-null.
  if (isObj(merged.preloader)) {
    const pre = { ...(merged.preloader as Json) }
    if (typeof pre.name === 'string' && !pre.name.trim()) delete pre.name
    if (typeof pre.accentColor === 'string' && !pre.accentColor.trim()) pre.accentColor = ''
    merged.preloader = pre
  }

  return merged
}

// ---------- colour helpers ----------
const rgb = (hex: string): [number, number, number] => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16)) as [number, number, number]
const lin = (c: number) => { const s = c / 255; return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4 }
export const luminance = (hex: string) => { const [r, g, b] = rgb(hex); return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b) }
export const contrastRatio = (a: string, b: string) => { const [x, y] = [luminance(a), luminance(b)].sort((p, q) => q - p); return (x + 0.05) / (y + 0.05) }
export const readableOn = (bg: string) => (contrastRatio(bg, '#ffffff') >= contrastRatio(bg, '#0B1F1C') ? '#ffffff' : '#0B1F1C')
export function mix(a: string, b: string, t: number) {
  const [r1, g1, b1] = rgb(a), [r2, g2, b2] = rgb(b)
  const h = (x: number, y: number) => Math.round(x + (y - x) * t).toString(16).padStart(2, '0')
  return `#${h(r1, r2)}${h(g1, g2)}${h(b1, b2)}`
}

/**
 * Keep the colour the person chose, but nudge it towards the reading surface only when it
 * would otherwise disappear. Mid greys that are close to both black and white are nudged too.
 */
export function ensureContrast(chosen: string, surface: string, minRatio = 3): string {
  const readable = (c: string) => contrastRatio(c, readableOn(c)) >= 4.5
  if (contrastRatio(chosen, surface) >= minRatio && readable(chosen)) return chosen
  const toward = luminance(surface) > 0.35 ? '#0B1F1C' : '#ffffff'
  for (let step = 1; step <= 20; step++) {
    const candidate = mix(chosen, toward, step / 20)
    if (contrastRatio(candidate, surface) >= minRatio && readable(candidate)) return candidate
  }
  return toward
}

/** Things that would make the app hard to read. Saving is blocked while any exist. */
export function themeProblems(t: BrandConfig['theme']): string[] {
  const out: string[] = []
  if (contrastRatio(t.primaryColor, readableOn(t.primaryColor)) < 4.5) out.push('The main color is too close to both white and black for button text to be readable. Pick a stronger color.')
  if (contrastRatio(t.primaryColor, t.backgroundColor) < 3) out.push('The main color is too close to the page background. Links and highlights would be hard to see.')
  return out
}

// ---------- admission numbers ----------
export function formatAdmissionNumber(
  c: BrandConfig['admissionConfig'],
  sequence: number,
  year = new Date().getFullYear(),
  branchCode?: string,
): string {
  return c.format
    .replaceAll('{PREFIX}', c.prefix)
    .replaceAll('{SEPARATOR}', c.separator)
    .replaceAll('{YEAR}', String(year))
    .replaceAll('{BRANCH}', branchCode ?? '')
    .replaceAll('{SEQ}', String(sequence).padStart(c.paddingLength, '0'))
}

// ---------- applying the theme ----------
const VARS = ['--brand', '--brand-ink', '--brand-soft', '--accent', '--secondary', '--bg', '--sidebar-bg', '--sidebar-ink', '--sidebar-ink-2', '--sidebar-hover', '--sidebar-active-bg', '--sidebar-active-ink', '--sidebar-line', '--font-sans']

export function clearBrandTheme(root: HTMLElement = document.documentElement) {
  VARS.forEach((v) => root.style.removeProperty(v))
}

/**
 * Dark mode keeps its own surfaces; the school's main colour still carries over, derived to a
 * readable shade when the exact hex would vanish. A chosen colour is never silently dropped.
 */
export function applyBrandTheme(brand: BrandConfig, dark: boolean, root: HTMLElement = document.documentElement) {
  clearBrandTheme(root)
  const set = (k: string, v: string) => root.style.setProperty(k, v)
  const surface = dark ? '#151b23' : brand.theme.backgroundColor
  set('--font-sans', FONTS[brand.typography.fontFamily])
  const primary = ensureContrast(brand.theme.primaryColor, surface, 3)
  set('--brand', primary); set('--brand-ink', readableOn(primary)); set('--brand-soft', mix(surface, primary, dark ? 0.22 : 0.12))
  set('--accent', ensureContrast(brand.theme.accentColor, surface, 2))
  set('--secondary', ensureContrast(brand.theme.secondaryColor, surface, 3))
  if (dark) return
  set('--bg', brand.theme.backgroundColor)
  const side = brand.theme.sidebarColor
  if (side.toLowerCase() !== '#ffffff') {
    const ink = readableOn(side)
    set('--sidebar-bg', side); set('--sidebar-ink', ink); set('--sidebar-ink-2', mix(side, ink, 0.7)); set('--sidebar-line', mix(side, ink, 0.15))
    set('--sidebar-hover', mix(side, ink, 0.1)); set('--sidebar-active-bg', mix(side, ink, 0.18)); set('--sidebar-active-ink', ink)
  }
}
