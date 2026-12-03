import { afterEach, describe, expect, it, vi } from 'vitest'
import { blobDataUrl } from './pdf-image'

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('PDF image conversion', () => {
  it('converts WebP branding images to PNG for the PDF renderer', async () => {
    const bitmap = { width: 120, height: 80, close: vi.fn() }
    const drawImage = vi.fn()
    vi.stubGlobal('createImageBitmap', vi.fn().mockResolvedValue(bitmap))
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue({ drawImage } as unknown as CanvasRenderingContext2D)
    vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL').mockReturnValue('data:image/png;base64,converted')

    const result = await blobDataUrl(new Blob(['webp'], { type: 'image/webp' }))

    expect(result).toBe('data:image/png;base64,converted')
    expect(drawImage).toHaveBeenCalledWith(bitmap, 0, 0)
    expect(bitmap.close).toHaveBeenCalledOnce()
  })

  it('keeps supported image formats in their original data URL form', async () => {
    const result = await blobDataUrl(new Blob(['jpeg'], { type: 'image/jpeg' }))

    expect(result).toMatch(/^data:image\/jpeg;base64,/)
  })
})
