import { logoBranding } from '@/lib/api/generated/endpoints/branding-controller/branding-controller'

export async function blobDataUrl(blob: Blob): Promise<string> {
  if (blob.type.toLowerCase().startsWith('image/webp')) {
    const bitmap = await createImageBitmap(blob)
    try {
      const canvas = document.createElement('canvas')
      canvas.width = bitmap.width
      canvas.height = bitmap.height
      const context = canvas.getContext('2d')
      if (!context) throw new Error('Could not prepare the school image for the PDF')
      context.drawImage(bitmap, 0, 0)
      return canvas.toDataURL('image/png')
    } finally {
      bitmap.close()
    }
  }

  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => typeof reader.result === 'string' ? resolve(reader.result) : reject(new Error('Could not read report-card image'))
    reader.onerror = () => reject(reader.error ?? new Error('Could not read report-card image'))
    reader.readAsDataURL(blob)
  })
}

/** Loads the school's active uploaded logo as a PDF-safe data URL, returning undefined if none is set. */
export async function fetchSchoolLogoDataUrl(): Promise<string | undefined> {
  try {
    const blob = (await logoBranding({ responseType: 'blob' })) as unknown as Blob
    if (!(blob instanceof Blob) || blob.size === 0) return undefined
    return await blobDataUrl(blob)
  } catch {
    return undefined
  }
}
