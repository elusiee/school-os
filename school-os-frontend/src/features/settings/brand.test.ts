import { describe, expect, it } from 'vitest'
import { applyBrandTheme, buildBrandPayload, clearBrandTheme, contrastRatio, DEFAULT_BRAND, formatAdmissionNumber, parseBrand, readableOn, themeProblems } from './brand'

const SAMPLE = {
  theme: { accentColor: '#f59e0b', primaryColor: '#1e3a8a', sidebarColor: '#0f172a', secondaryColor: '#10b981', backgroundColor: '#f1f5f9' },
  assets: { logo: null, favicon: null, watermark: 'GREENWICH ACADEMY OFFICIAL' },
  layout: { sidebar: { position: 'left', collapsible: true } },
  portal: { showSchoolBranding: true },
  school: { name: 'Greenwich Academy', motto: 'Knowledge, Character, Excellence', shortName: 'GA' },
  documents: { reportCard: { showLogo: true, showWatermark: true, showSchoolMotto: true } },
  typography: { fontFamily: 'Inter' },
  localization: { locale: 'en-NG', currency: 'NGN', timezone: 'Africa/Lagos', dateFormat: 'DD/MM/YYYY', timeFormat: '12-hour', currencySymbol: '₦' },
  admissionConfig: { format: '{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}', prefix: 'GA', enabled: true, separator: '/', paddingLength: 4, sequenceReset: 'YEARLY', currentSequenceCounter: 7 },
  somethingNew: { keep: 'me' },
}

describe('parseBrand', () => {
  it('reads a real config', () => {
    const b = parseBrand(SAMPLE)
    expect(b.school.shortName).toBe('GA')
    expect(b.theme.primaryColor).toBe('#1e3a8a')
    expect(b.localization.timeFormat).toBe('12-hour')
    expect(b.admissionConfig.currentSequenceCounter).toBe(7)
    expect(b.typography.fontFamily).toBe('Inter')
  })
  it.each([[null], [undefined], ['not json'], [42], [[]]])('falls back to defaults for %s', (raw) => expect(parseBrand(raw)).toEqual(DEFAULT_BRAND))
  it('accepts a JSON string', () => expect(parseBrand(JSON.stringify(SAMPLE)).school.name).toBe('Greenwich Academy'))
  it('ignores invalid values instead of breaking', () => {
    const b = parseBrand({ theme: { primaryColor: 'red' }, layout: { sidebar: { position: 'top' } }, typography: { fontFamily: 'Comic Sans' }, admissionConfig: { paddingLength: 99, sequenceReset: 'WEEKLY' }, localization: { dateFormat: 'D/M' } })
    expect(b.theme.primaryColor).toBe(DEFAULT_BRAND.theme.primaryColor)
    expect(b.layout.sidebar.position).toBe('left')
    expect(b.typography.fontFamily).toBe(DEFAULT_BRAND.typography.fontFamily)
    expect(b.admissionConfig.paddingLength).toBe(10)
    expect(b.admissionConfig.sequenceReset).toBe('YEARLY')
    expect(b.localization.dateFormat).toBe('DD/MM/YYYY')
  })
  it('defaults match the agreed UI choices', () => {
    expect(DEFAULT_BRAND.localization.dateFormat).toBe('DD/MM/YYYY')
    expect(DEFAULT_BRAND.localization.timeFormat).toBe('24-hour')
    expect(DEFAULT_BRAND.typography.fontFamily).toBe('Bricolage Grotesque')
  })
})

describe('buildBrandPayload', () => {
  it('sends the whole config and keeps keys it does not know', () => {
    const edited = { ...parseBrand(SAMPLE), principalName: 'Dr. A. Obi' }
    const out = buildBrandPayload(SAMPLE, edited) as Record<string, any>
    expect(out.somethingNew).toEqual({ keep: 'me' })
    expect(out.principalName).toBe('Dr. A. Obi')
    expect(Object.keys(out)).toEqual(expect.arrayContaining(['theme', 'assets', 'layout', 'portal', 'school', 'documents', 'typography', 'localization', 'admissionConfig']))
  })
  it('never lets the form change the admission counter', () => {
    const edited = parseBrand(SAMPLE)
    edited.admissionConfig.currentSequenceCounter = 9999
    expect((buildBrandPayload(SAMPLE, edited) as any).admissionConfig.currentSequenceCounter).toBe(7)
  })
  it('does not invent a counter that the backend never had', () => {
    const out = buildBrandPayload({}, parseBrand({})) as any
    expect('currentSequenceCounter' in out.admissionConfig).toBe(false)
  })
  it('handles a string original', () => expect((buildBrandPayload(JSON.stringify(SAMPLE), parseBrand(SAMPLE)) as any).somethingNew).toEqual({ keep: 'me' }))
})

describe('colour safety', () => {
  it('picks readable text', () => { expect(readableOn('#1e3a8a')).toBe('#ffffff'); expect(readableOn('#fde68a')).toBe('#0B1F1C') })
  it('computes contrast', () => expect(contrastRatio('#000000', '#ffffff')).toBeCloseTo(21, 0))
  it('blocks a main color that blends into the background', () => {
    expect(themeProblems({ ...DEFAULT_BRAND.theme, primaryColor: '#f1f5f9', backgroundColor: '#f1f5f9' }).length).toBeGreaterThan(0)
    expect(themeProblems(DEFAULT_BRAND.theme)).toEqual([])
  })
})

describe('admission numbers', () => {
  it('fills the format', () => expect(formatAdmissionNumber(parseBrand(SAMPLE).admissionConfig, 7, 2026)).toBe('GA/2026/0007'))
  it('respects padding and separator', () => expect(formatAdmissionNumber({ ...DEFAULT_BRAND.admissionConfig, prefix: 'X', separator: '-', paddingLength: 2 }, 5, 2025)).toBe('X-2025-05'))
  it('includes branch code when format contains {BRANCH}', () => {
    const config = { ...DEFAULT_BRAND.admissionConfig, format: '{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}', prefix: 'SCH', separator: '/' }
    expect(formatAdmissionNumber(config, 42, 2026, 'PRI')).toBe('SCH/PRI/2026/0042')
  })
})

describe('applyBrandTheme', () => {
  it('sets and clears CSS variables', () => {
    const el = document.createElement('div')
    applyBrandTheme(parseBrand(SAMPLE), false, el)
    expect(el.style.getPropertyValue('--brand')).toBe('#1e3a8a')
    expect(el.style.getPropertyValue('--sidebar-bg')).toBe('#0f172a')
    expect(el.style.getPropertyValue('--font-sans')).toContain('Inter Variable')
    clearBrandTheme(el)
    expect(el.style.getPropertyValue('--brand')).toBe('')
    expect(el.style.getPropertyValue('--font-sans')).toBe('')
  })
  it('uses Bricolage Grotesque for the default font', () => {
    const el = document.createElement('div')
    applyBrandTheme(parseBrand({}), false, el)
    expect(el.style.getPropertyValue('--font-sans')).toContain('Bricolage Grotesque Variable')
  })
  it('keeps dark mode surfaces and derives a readable main color', () => {
    const el = document.createElement('div')
    applyBrandTheme(parseBrand({ theme: { primaryColor: '#111827' } }), true, el)
    const primary = el.style.getPropertyValue('--brand')
    expect(primary).not.toBe('')
    expect(primary).not.toBe('#111827')
    expect(contrastRatio(primary, '#151b23')).toBeGreaterThanOrEqual(3)
    expect(el.style.getPropertyValue('--sidebar-bg')).toBe('')
  })
  it('sets a light chosen main color instead of leaving the product default', () => {
    const el = document.createElement('div')
    applyBrandTheme(parseBrand({ theme: { primaryColor: '#f1f5f9', backgroundColor: '#f1f5f9' } }), false, el)
    const primary = el.style.getPropertyValue('--brand')
    expect(primary).not.toBe('')
    expect(primary).not.toBe(DEFAULT_BRAND.theme.primaryColor)
    expect(primary).not.toBe('#f1f5f9')
    expect(contrastRatio(primary, '#f1f5f9')).toBeGreaterThanOrEqual(3)
  })
})
