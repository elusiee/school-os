import type { BrandConfig } from './brand'

export type BrandErrors = Record<string, string>

const validZone = (z: string) => { try { new Intl.DateTimeFormat('en', { timeZone: z }); return true } catch { return false } }
const validLocale = (l: string) => { try { return Intl.getCanonicalLocales(l).length > 0 } catch { return false } }

/** Field-level checks for the branding form. Keys match the form's field names. */
export function validateBrand(b: BrandConfig): BrandErrors {
  const e: BrandErrors = {}
  if (b.school.name.length > 120) e.schoolName = 'Keep the school name under 120 characters.'
  if (b.school.shortName.length > 12) e.shortName = 'Use 12 characters or fewer.'
  if (b.school.motto.length > 160) e.motto = 'Keep the motto under 160 characters.'
  if (b.principalName.length > 100) e.principalName = 'Keep the name under 100 characters.'
  if (b.assets.watermark.length > 60) e.watermark = 'Use 60 characters or fewer.'
  if (b.preloader.mode === 'CUSTOM') {
    if (b.preloader.name.trim().length > 80) e.preloaderName = 'Keep the pre-loader name under 80 characters.'
    if (b.preloader.tagline.trim().length > 140) e.preloaderTagline = 'Keep the loading message under 140 characters.'
    if (b.preloader.accentColor.trim() && !/^#(?:[0-9a-f]{3}|[0-9a-f]{6}|[0-9a-f]{8})$/i.test(b.preloader.accentColor.trim())) {
      e.preloaderAccentColor = 'Enter a valid hex color like #039C88.'
    }
  }
  if (!validLocale(b.localization.locale)) e.locale = 'Enter a valid locale such as en-NG.'
  if (!validZone(b.localization.timezone)) e.timezone = 'Choose a valid time zone.'
  if (!/^[A-Z]{3}$/.test(b.localization.currency)) e.currency = 'Use a 3-letter currency code such as NGN.'
  if (!b.localization.currencySymbol.trim() || b.localization.currencySymbol.length > 4) e.currencySymbol = 'Enter a symbol of up to 4 characters.'
  const a = b.admissionConfig
  if (!a.enabled) return e // manual numbering: none of the automatic settings are used
  if (!a.format || !a.format.trim()) {
    e.admissionFormat = 'The admission number format is required.'
  } else {
    const tokens = a.format.match(/\{([^{}]*)\}/g) ?? []
    const allowed = new Set(['{PREFIX}', '{SEPARATOR}', '{YEAR}', '{BRANCH}', '{SEQ}'])
    const invalidToken = tokens.find((t) => !allowed.has(t))
    if (invalidToken) {
      e.admissionFormat = `Unsupported token ${invalidToken}. Supported tokens are {PREFIX}, {SEPARATOR}, {YEAR}, {BRANCH}, and {SEQ}.`
    } else {
      const withoutTokens = a.format.replace(/\{([^{}]*)\}/g, '')
      if (withoutTokens.includes('{') || withoutTokens.includes('}')) {
        e.admissionFormat = 'The admission number format contains an unmatched brace.'
      } else if (!a.format.includes('{SEQ}')) {
        e.admissionFormat = 'The format must include {SEQ}, or two students could get the same number.'
      }
    }
  }
  if (a.prefix.length > 10) e.prefix = 'Use 10 characters or fewer.'
  if (a.separator.length > 3) e.separator = 'Use up to 3 characters.'
  if (!Number.isInteger(a.paddingLength) || a.paddingLength < 1 || a.paddingLength > 10) e.paddingLength = 'Enter a number from 1 to 10.'
  return e
}

export const TIMEZONES: string[] = (() => {
  try { return (Intl as unknown as { supportedValuesOf(k: string): string[] }).supportedValuesOf('timeZone') } catch { return ['Africa/Lagos', 'Africa/Accra', 'Africa/Nairobi', 'Africa/Johannesburg', 'Europe/London', 'UTC'] }
})()

export const CURRENCIES: { code: string; symbol: string; name: string }[] = [
  { code: 'NGN', symbol: '₦', name: 'Nigerian naira' }, { code: 'GHS', symbol: 'GH₵', name: 'Ghanaian cedi' }, { code: 'KES', symbol: 'KSh', name: 'Kenyan shilling' },
  { code: 'ZAR', symbol: 'R', name: 'South African rand' }, { code: 'USD', symbol: '$', name: 'US dollar' }, { code: 'GBP', symbol: '£', name: 'British pound' }, { code: 'EUR', symbol: '€', name: 'Euro' },
]
