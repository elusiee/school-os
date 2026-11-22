/**
 * The PLATFORM theme is global: public pages (login, register, school picker, policies and
 * published schedules) wear it. The school theme in brand.ts is applied only inside the
 * authenticated workspace and never writes back into this module's state.
 */
import { ensureContrast, FONTS, mix, readableOn } from './brand'

export interface PlatformTheme {
  productName: string
  primaryColor: string
  accentColor: string
  secondaryColor: string
  backgroundColor: string
  sidebarColor: string
  fontFamily: string
}

export const DEFAULT_PLATFORM_THEME: PlatformTheme = {
  productName: 'School OS',
  primaryColor: '#039C88',
  accentColor: '#f59e0b',
  secondaryColor: '#10b981',
  backgroundColor: '#F4FAF9',
  sidebarColor: '#ffffff',
  fontFamily: 'Bricolage Grotesque',
}

/** Every root-level variable this module owns. Clearing all of them also removes school leftovers. */
export const THEME_VARS = [
  '--brand', '--brand-ink', '--brand-soft', '--accent', '--secondary', '--bg',
  '--sidebar-bg', '--sidebar-ink', '--sidebar-ink-2', '--sidebar-hover',
  '--sidebar-active-bg', '--sidebar-active-ink', '--sidebar-line', '--font-sans', '--product-name',
] as const

const isObj = (v: unknown): v is Record<string, unknown> => !!v && typeof v === 'object' && !Array.isArray(v)
const text = (v: unknown, fallback: string) => (typeof v === 'string' && v.trim() ? v.trim().replace(/[\r\n]/g, ' ') : fallback)

/** Accepts #rgb and #rrggbb; anything else falls back to the product default. */
function hex(v: unknown, fallback: string): string {
  if (typeof v !== 'string') return fallback
  const s = v.trim()
  if (/^#[0-9a-f]{3}$/i.test(s)) return `#${s[1]}${s[1]}${s[2]}${s[2]}${s[3]}${s[3]}`
  return /^#[0-9a-f]{6}$/i.test(s) ? s : fallback
}

/** Tolerant parser for the theme object in GET /public/config (or a legacy JSON string). */
export function parsePlatformTheme(raw: unknown): PlatformTheme {
  let value = raw
  if (typeof value === 'string') { try { value = JSON.parse(value) } catch { value = {} } }
  const o = isObj(value) ? value : {}
  const d = DEFAULT_PLATFORM_THEME
  return {
    productName: text(o.productName, d.productName),
    primaryColor: hex(o.primaryColor, d.primaryColor),
    accentColor: hex(o.accentColor, d.accentColor),
    secondaryColor: hex(o.secondaryColor, d.secondaryColor),
    backgroundColor: hex(o.backgroundColor, d.backgroundColor),
    sidebarColor: hex(o.sidebarColor, d.sidebarColor),
    fontFamily: text(o.fontFamily, d.fontFamily),
  }
}

/** Known font names map to the stacks the app actually ships with; custom CSS stacks pass through. */
export const fontStack = (family: string) => FONTS[family] ?? text(family, FONTS['Bricolage Grotesque'])

export function clearThemeVars(root: HTMLElement = document.documentElement) {
  THEME_VARS.forEach((v) => root.style.removeProperty(v))
}

/** Set the platform CSS variables. Low-contrast choices are nudged, never ignored. */
export function applyTheme(theme: PlatformTheme, dark: boolean, root: HTMLElement = document.documentElement) {
  clearThemeVars(root)
  const set = (k: string, v: string) => root.style.setProperty(k, v)
  const surface = dark ? '#151b23' : theme.backgroundColor
  const primary = ensureContrast(theme.primaryColor, surface, 3)
  set('--brand', primary)
  set('--brand-ink', readableOn(primary))
  set('--brand-soft', mix(surface, primary, dark ? 0.22 : 0.12))
  set('--accent', ensureContrast(theme.accentColor, surface, 2))
  set('--secondary', ensureContrast(theme.secondaryColor, surface, 3))
  set('--font-sans', fontStack(theme.fontFamily))
  set('--product-name', theme.productName)
  if (dark) return

  set('--bg', theme.backgroundColor)
  const side = theme.sidebarColor
  const ink = readableOn(side)
  set('--sidebar-bg', side)
  set('--sidebar-ink', ink)
  set('--sidebar-ink-2', mix(side, ink, 0.7))
  set('--sidebar-line', mix(side, ink, 0.15))
  set('--sidebar-hover', mix(side, ink, 0.1))
  set('--sidebar-active-bg', mix(side, ink, 0.18))
  set('--sidebar-active-ink', ink)
}

/** Alias with an explicit name for callers that also use the theme store's applyTheme. */
export const applyPlatformTheme = applyTheme

let latestTheme: PlatformTheme = DEFAULT_PLATFORM_THEME
let latestDark = false
/** While the workspace is mounted its school theme owns the same CSS variables. */
let workspaceActive = false

/** Remember the newest platform theme for the school provider's cleanup. */
export function publishPlatformTheme(theme: PlatformTheme, dark: boolean, root?: HTMLElement) {
  latestTheme = theme
  latestDark = dark
  if (!workspaceActive) applyTheme(theme, dark, root)
}

export const getPlatformTheme = () => ({ theme: latestTheme, dark: latestDark })

export const setWorkspaceThemeActive = (active: boolean) => { workspaceActive = active }

/** Called when the school theme unmounts (logout, leaving the workspace, config reload). */
export function restorePlatformTheme(root: HTMLElement = document.documentElement) {
  const dark = root === document.documentElement ? document.documentElement.classList.contains('dark') : latestDark
  applyTheme(latestTheme, dark, root)
  if (typeof document !== 'undefined') {
    document.title = latestTheme.productName === 'School OS' ? 'School OS — One Platform, Every School' : latestTheme.productName
  }
}
