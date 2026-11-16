import { Font } from '@react-pdf/renderer'
import inter400 from '@fontsource/inter/files/inter-latin-400-normal.woff?url'
import inter600 from '@fontsource/inter/files/inter-latin-600-normal.woff?url'
import inter700 from '@fontsource/inter/files/inter-latin-700-normal.woff?url'
import ext400 from '@fontsource/inter/files/inter-latin-ext-400-normal.woff?url'
import ext600 from '@fontsource/inter/files/inter-latin-ext-600-normal.woff?url'
import ext700 from '@fontsource/inter/files/inter-latin-ext-700-normal.woff?url'
import vi400 from '@fontsource/inter/files/inter-vietnamese-400-normal.woff?url'
import vi600 from '@fontsource/inter/files/inter-vietnamese-600-normal.woff?url'
import vi700 from '@fontsource/inter/files/inter-vietnamese-700-normal.woff?url'
import script700 from '@fontsource/dancing-script/files/dancing-script-latin-700-normal.woff?url'
import type { PdfFonts } from './report-card-document'

let done = false

/**
 * Inter is split by character range. Names with letters like ọ, ẹ or ṣ live in the other two files,
 * so all three are registered and the PDF falls back from one to the next automatically.
 */
export function registerPdfFonts(): PdfFonts {
  if (!done) {
    const family = (name: string, files: [string, string, string]) =>
      Font.register({ family: name, fonts: [{ src: files[0], fontWeight: 400 }, { src: files[1], fontWeight: 600 }, { src: files[2], fontWeight: 700 }] })
    family('Inter', [inter400, inter600, inter700])
    family('InterExt', [ext400, ext600, ext700])
    family('InterVi', [vi400, vi600, vi700])
    Font.register({ family: 'Signature', src: script700 })
    Font.registerHyphenationCallback((word) => [word]) // never split words with hyphens
    done = true
  }
  return { body: ['Inter', 'InterExt', 'InterVi'], script: ['Signature', 'Inter', 'InterExt', 'InterVi'] }
}
