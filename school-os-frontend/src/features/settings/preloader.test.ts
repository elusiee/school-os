import { beforeEach, describe, expect, it } from 'vitest'
import {
  DEFAULT_PLATFORM_PRELOADER,
  extractSchoolSlugFromPath,
  parsePlatformPreloader,
  parseSchoolPreloader,
  readPreloaderSnapshot,
  resolveEffectivePreloader,
  writePlatformPreloaderSnapshot,
  writeSchoolPreloaderSnapshot,
} from './preloader'

beforeEach(() => {
  localStorage.clear()
})

describe('extractSchoolSlugFromPath', () => {
  it('returns null for platform routes and normalized slug for school routes', () => {
    expect(extractSchoolSlugFromPath('/')).toBeNull()
    expect(extractSchoolSlugFromPath('/login')).toBeNull()
    expect(extractSchoolSlugFromPath('/register')).toBeNull()
    expect(extractSchoolSlugFromPath('/careers/vacancies')).toBeNull()
    expect(extractSchoolSlugFromPath('/pricing')).toBeNull()
    expect(extractSchoolSlugFromPath('/Sunrise/students')).toBe('sunrise')
    expect(extractSchoolSlugFromPath('/greenwich-academy/login')).toBe('greenwich-academy')
  })
})

describe('resolveEffectivePreloader and tenant isolation', () => {
  const sunriseOverride = {
    slug: 'sunrise',
    config: parseSchoolPreloader({
      mode: 'CUSTOM',
      name: 'Sunrise Portal',
      tagline: 'Opening Sunrise...',
      variant: 'PULSE',
      accentColor: '#1e3a8a',
      showSchoolLogo: true,
      showProgressBar: false,
      transitionOnRouteChange: true,
    }),
    logoUrl: '/assets/sunrise-logo.png',
    schoolName: 'Sunrise Academy',
    fallbackPrimaryColor: '#0f172a',
  }

  it('defaults to School OS platform preloader when no school override exists', () => {
    const resolved = resolveEffectivePreloader(DEFAULT_PLATFORM_PRELOADER, null, null)
    expect(resolved.enabled).toBe(true)
    expect(resolved.name).toBe('School OS')
    expect(resolved.source).toBe('platform')
  })

  it('never leaks school A custom preloader onto platform routes or school B', () => {
    const onPlatform = resolveEffectivePreloader(DEFAULT_PLATFORM_PRELOADER, sunriseOverride, null)
    expect(onPlatform.source).toBe('platform')
    expect(onPlatform.name).toBe('School OS')
    expect(onPlatform.logoUrl).toBeNull()

    const onOtherSchool = resolveEffectivePreloader(DEFAULT_PLATFORM_PRELOADER, sunriseOverride, 'riverside')
    expect(onOtherSchool.source).toBe('platform')
    expect(onOtherSchool.name).toBe('School OS')
    expect(onOtherSchool.logoUrl).toBeNull()

    const onOwnSchool = resolveEffectivePreloader(DEFAULT_PLATFORM_PRELOADER, sunriseOverride, 'sunrise')
    expect(onOwnSchool.enabled).toBe(true)
    expect(onOwnSchool.source).toBe('school')
    expect(onOwnSchool.name).toBe('Sunrise Portal')
    expect(onOwnSchool.variant).toBe('PULSE')
    expect(onOwnSchool.accentColor).toBe('#1e3a8a')
    expect(onOwnSchool.logoUrl).toBe('/assets/sunrise-logo.png')
  })

  it('allows a school to disable the preloader for its own workspace even when enabled globally', () => {
    const disabledSchool = {
      slug: 'riverside',
      config: parseSchoolPreloader({ mode: 'DISABLED' }),
    }
    const resolved = resolveEffectivePreloader(DEFAULT_PLATFORM_PRELOADER, disabledSchool, 'riverside')
    expect(resolved.enabled).toBe(false)
    expect(resolved.source).toBe('disabled')

    // Platform remains enabled everywhere else.
    expect(resolveEffectivePreloader(DEFAULT_PLATFORM_PRELOADER, disabledSchool, null).enabled).toBe(true)
  })

  it('respects platform disabled default for schools set to INHERIT while allowing CUSTOM opt-in', () => {
    const platformOff = parsePlatformPreloader({ enabled: false, name: 'Custom Platform' })
    const inheritSchool = { slug: 'oakwood', config: parseSchoolPreloader({ mode: 'INHERIT' }) }
    expect(resolveEffectivePreloader(platformOff, inheritSchool, 'oakwood').enabled).toBe(false)
    expect(resolveEffectivePreloader(platformOff, sunriseOverride, 'sunrise').enabled).toBe(true)
  })

  it('partitions localStorage snapshots strictly by school slug vs platform', () => {
    writePlatformPreloaderSnapshot(DEFAULT_PLATFORM_PRELOADER)
    const own = resolveEffectivePreloader(DEFAULT_PLATFORM_PRELOADER, sunriseOverride, 'sunrise')
    writeSchoolPreloaderSnapshot('sunrise', own)

    expect(readPreloaderSnapshot(null)?.name).toBe('School OS')
    expect(readPreloaderSnapshot('riverside')).toBeNull()
    expect(readPreloaderSnapshot('sunrise')?.name).toBe('Sunrise Portal')
  })
})
