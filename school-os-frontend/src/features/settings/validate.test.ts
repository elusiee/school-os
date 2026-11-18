import { describe, expect, it } from 'vitest'
import { DEFAULT_BRAND, type BrandConfig } from './brand'
import { validateBrand } from './validate'

const ok = (): BrandConfig => structuredClone(DEFAULT_BRAND)
describe('validateBrand', () => {
  it('accepts the defaults', () => expect(validateBrand(ok())).toEqual({}))
  it('requires {SEQ} in the admission format', () => { const b = ok(); b.admissionConfig.format = '{PREFIX}/{YEAR}'; expect(validateBrand(b).admissionFormat).toBeTruthy() })
  it('accepts {BRANCH} in the admission format', () => { const b = ok(); b.admissionConfig.format = '{PREFIX}/{BRANCH}/{YEAR}/{SEQ}'; expect(validateBrand(b).admissionFormat).toBeFalsy() })
  it('rejects unsupported tokens in admission format', () => { const b = ok(); b.admissionConfig.format = '{PREFIX}/{FOO}/{SEQ}'; expect(validateBrand(b).admissionFormat).toContain('Unsupported token') })
  it('rejects unmatched braces in admission format', () => { const b = ok(); b.admissionConfig.format = '{PREFIX}/{SEQ'; expect(validateBrand(b).admissionFormat).toContain('unmatched brace') })
  it('ignores the automatic settings when numbering is manual', () => { const b = ok(); b.admissionConfig.enabled = false; b.admissionConfig.format = 'nothing'; b.admissionConfig.paddingLength = 0; expect(validateBrand(b)).toEqual({}) })
  it('checks padding range', () => { const b = ok(); b.admissionConfig.paddingLength = 0; expect(validateBrand(b).paddingLength).toBeTruthy(); b.admissionConfig.paddingLength = 11; expect(validateBrand(b).paddingLength).toBeTruthy() })
  it('rejects an unknown time zone and a bad currency code', () => { const b = ok(); b.localization.timezone = 'Mars/Base'; b.localization.currency = 'naira'; const e = validateBrand(b); expect(e.timezone).toBeTruthy(); expect(e.currency).toBeTruthy() })
  it('limits text lengths', () => { const b = ok(); b.school.shortName = 'WAYTOOLONGNAME'; b.assets.watermark = 'x'.repeat(61); const e = validateBrand(b); expect(e.shortName).toBeTruthy(); expect(e.watermark).toBeTruthy() })
})
