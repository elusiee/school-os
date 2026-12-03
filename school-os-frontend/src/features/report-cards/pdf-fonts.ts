import { Font } from '@react-pdf/renderer'
import inter400 from '@fontsource/inter/files/inter-latin-400-normal.woff?url'
import inter400Italic from '@fontsource/inter/files/inter-latin-400-italic.woff?url'
import inter600 from '@fontsource/inter/files/inter-latin-600-normal.woff?url'
import inter600Italic from '@fontsource/inter/files/inter-latin-600-italic.woff?url'
import inter700 from '@fontsource/inter/files/inter-latin-700-normal.woff?url'
import inter700Italic from '@fontsource/inter/files/inter-latin-700-italic.woff?url'
import ext400 from '@fontsource/inter/files/inter-latin-ext-400-normal.woff?url'
import ext400Italic from '@fontsource/inter/files/inter-latin-ext-400-italic.woff?url'
import ext600 from '@fontsource/inter/files/inter-latin-ext-600-normal.woff?url'
import ext600Italic from '@fontsource/inter/files/inter-latin-ext-600-italic.woff?url'
import ext700 from '@fontsource/inter/files/inter-latin-ext-700-normal.woff?url'
import ext700Italic from '@fontsource/inter/files/inter-latin-ext-700-italic.woff?url'
import vi400 from '@fontsource/inter/files/inter-vietnamese-400-normal.woff?url'
import vi400Italic from '@fontsource/inter/files/inter-vietnamese-400-italic.woff?url'
import vi600 from '@fontsource/inter/files/inter-vietnamese-600-normal.woff?url'
import vi600Italic from '@fontsource/inter/files/inter-vietnamese-600-italic.woff?url'
import vi700 from '@fontsource/inter/files/inter-vietnamese-700-normal.woff?url'
import vi700Italic from '@fontsource/inter/files/inter-vietnamese-700-italic.woff?url'
import script700 from '@fontsource/dancing-script/files/dancing-script-latin-700-normal.woff?url'
import scriptExt700 from '@fontsource/dancing-script/files/dancing-script-latin-ext-700-normal.woff?url'
import scriptVi700 from '@fontsource/dancing-script/files/dancing-script-vietnamese-700-normal.woff?url'
import type { PdfFonts } from './report-card-document'

let done = false

/**
 * Inter is split by character range. Names with letters like ọ, ẹ or ṣ live in the other two files,
 * so all three are registered and the PDF falls back from one to the next automatically.
 */
export function registerPdfFonts(): PdfFonts {
  if (!done) {
    const family = (name: string, normal: [string, string, string], italic: [string, string, string]) =>
      Font.register({
        family: name,
        fonts: [
          { src: normal[0], fontWeight: 400 },
          { src: normal[1], fontWeight: 600 },
          { src: normal[2], fontWeight: 700 },
          { src: italic[0], fontWeight: 400, fontStyle: 'italic' },
          { src: italic[1], fontWeight: 600, fontStyle: 'italic' },
          { src: italic[2], fontWeight: 700, fontStyle: 'italic' },
        ],
      })
    family('Inter', [inter400, inter600, inter700], [inter400Italic, inter600Italic, inter700Italic])
    family('InterExt', [ext400, ext600, ext700], [ext400Italic, ext600Italic, ext700Italic])
    family('InterVi', [vi400, vi600, vi700], [vi400Italic, vi600Italic, vi700Italic])
    Font.register({ family: 'Signature', src: script700 })
    Font.register({ family: 'SignatureExt', src: scriptExt700 })
    Font.register({ family: 'SignatureVi', src: scriptVi700 })
    Font.registerHyphenationCallback((word) => [word]) // never split words with hyphens
    done = true
  }
  return {
    body: ['Inter', 'InterExt', 'InterVi'],
    script: ['Signature', 'SignatureExt', 'SignatureVi', 'Inter', 'InterExt', 'InterVi'],
  }
}
