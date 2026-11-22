import { afterEach, describe, expect, it } from 'vitest'
import { contrastRatio } from './brand'
import {
  applyTheme, clearThemeVars, DEFAULT_PLATFORM_THEME, getPlatformTheme, parsePlatformTheme,
  publishPlatformTheme, restorePlatformTheme, setWorkspaceThemeActive, THEME_VARS,
} from './platform-theme'

afterEach(() => {
  setWorkspaceThemeActive(false)
  clearThemeVars()
})

describe('parsePlatformTheme', () => {
  it('falls back to product defaults for junk', () => {
    for (const raw of [undefined, null, 42, [], 'not json']) expect(parsePlatformTheme(raw)).toEqual(DEFAULT_PLATFORM_THEME)
  })
  it('reads the API object and a legacy JSON string', () => {
    const api = {
      productName: 'Fresco Schools', primaryColor: '#1e3a8a', accentColor: '#abc',
      secondaryColor: '#10b981', backgroundColor: '#f1f5f9', sidebarColor: '#0f172a', fontFamily: 'Inter',
    }
    expect(parsePlatformTheme(api)).toEqual({ ...api, accentColor: '#aabbcc' })
    expect(parsePlatformTheme(JSON.stringify(api)).productName).toBe('Fresco Schools')
  })
  it('ignores individual bad fields', () => {
    expect(parsePlatformTheme({ primaryColor: 'red', sidebarColor: 5, fontFamily: '' })).toEqual(DEFAULT_PLATFORM_THEME)
  })
})

describe('applyTheme', () => {
  it('sets the full platform variable set without blocking the UI', () => {
    const el = document.createElement('div')
    applyTheme({ ...DEFAULT_PLATFORM_THEME, productName: 'Fresco', sidebarColor: '#0f172a', fontFamily: 'Inter' }, false, el)
    expect(el.style.getPropertyValue('--brand')).toBe('#039C88')
    expect(el.style.getPropertyValue('--bg')).toBe('#F4FAF9')
    expect(el.style.getPropertyValue('--sidebar-bg')).toBe('#0f172a')
    expect(el.style.getPropertyValue('--font-sans')).toContain('Inter Variable')
    expect(el.style.getPropertyValue('--product-name')).toBe('Fresco')
    clearThemeVars(el)
    for (const v of THEME_VARS) expect(el.style.getPropertyValue(v)).toBe('')
  })
  it('derives a readable primary for a light chosen color', () => {
    const el = document.createElement('div')
    applyTheme({ ...DEFAULT_PLATFORM_THEME, primaryColor: '#f1f5f9', backgroundColor: '#f1f5f9' }, false, el)
    const primary = el.style.getPropertyValue('--brand')
    expect(primary).not.toBe('')
    expect(primary).not.toBe(DEFAULT_PLATFORM_THEME.primaryColor)
    expect(contrastRatio(primary, '#f1f5f9')).toBeGreaterThanOrEqual(3)
  })
  it('keeps dark mode readable without school surfaces', () => {
    const el = document.createElement('div')
    applyTheme({ ...DEFAULT_PLATFORM_THEME, primaryColor: '#0b1020' }, true, el)
    expect(el.style.getPropertyValue('--brand')).not.toBe('#0b1020')
    expect(contrastRatio(el.style.getPropertyValue('--brand'), '#151b23')).toBeGreaterThanOrEqual(3)
    expect(el.style.getPropertyValue('--bg')).toBe('')
  })
})

describe('platform/school theme hand-off', () => {
  it('stores the latest platform theme and restores it when the workspace unmounts', () => {
    const el = document.createElement('div')
    publishPlatformTheme(DEFAULT_PLATFORM_THEME, false, el)
    expect(el.style.getPropertyValue('--brand')).toBe('#039C88')

    setWorkspaceThemeActive(true)
    applyTheme({ ...DEFAULT_PLATFORM_THEME, primaryColor: '#1e3a8a' }, false, el) // school theme
    expect(el.style.getPropertyValue('--brand')).toBe('#1e3a8a')

    const next = { ...DEFAULT_PLATFORM_THEME, primaryColor: '#2563eb' }
    publishPlatformTheme(next, false, el)
    expect(el.style.getPropertyValue('--brand')).toBe('#1e3a8a') // school theme untouched
    expect(getPlatformTheme().theme.primaryColor).toBe('#2563eb')

    setWorkspaceThemeActive(false)
    restorePlatformTheme(el)
    expect(el.style.getPropertyValue('--brand')).toBe('#2563eb')
  })
})
