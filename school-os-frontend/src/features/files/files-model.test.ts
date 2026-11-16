import { describe, expect, it } from 'vitest'
import { assetTitle, canDeleteAsset, categoryLabel, isImage, usageTone, usedFraction } from './files-model'

describe('files', () => {
  it('names categories in plain words and tolerates others', () => {
    expect(categoryLabel('IMPORT_FILE')).toBe('Import files')
    expect(categoryLabel('SOMETHING_NEW')).toBe('SOMETHING_NEW')
    expect(categoryLabel(undefined)).toBe('')
  })
  it('recognises pictures by content type', () => {
    expect(isImage('image/png')).toBe(true)
    expect(isImage('IMAGE/JPEG')).toBe(true)
    expect(isImage('application/pdf')).toBe(false)
    expect(isImage(undefined)).toBe(false)
  })
  it('works out how full the storage is', () => {
    expect(usedFraction(50, 200)).toBe(0.25)
    expect(usedFraction(300, 200)).toBe(1)
    expect(usedFraction(0, 200)).toBe(0)
    expect(usedFraction(50, 0)).toBeUndefined()
    expect(usedFraction(50, undefined)).toBeUndefined()
    expect(usedFraction(undefined, 100)).toBeUndefined()
  })
  it('turns warning colours on as storage fills up', () => {
    expect(usageTone(0.5)).toBe('ok')
    expect(usageTone(0.75)).toBe('warn')
    expect(usageTone(0.9)).toBe('danger')
  })
  it('titles a file by its name, then its file name', () => {
    expect(assetTitle({ name: 'Crest', fileName: 'crest.png' })).toBe('Crest')
    expect(assetTitle({ fileName: 'crest.png' })).toBe('crest.png')
    expect(assetTitle({})).toBe('File')
  })
  it('does not offer to delete the school logo', () => {
    expect(canDeleteAsset({ schoolLogo: true })).toBe(false)
    expect(canDeleteAsset({ schoolLogo: false })).toBe(true)
    expect(canDeleteAsset({})).toBe(true)
  })
})
