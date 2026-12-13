export type BlockStyle = {
  background?: 'default' | 'muted' | 'brand' | 'dark' | 'white'
  textColor?: string
  align?: 'left' | 'center' | 'right'
  paddingY?: 'none' | 'sm' | 'md' | 'lg'
  maxWidth?: 'narrow' | 'default' | 'wide'
  hideOnMobile?: boolean
}

export type CmsBlock = {
  id: string
  type: string
  props: Record<string, unknown>
  style?: BlockStyle
  [key: string]: unknown // preserve legacy fields when normalizing
}

export type RichTextMark = 'bold' | 'italic' | 'underline' | 'inline_code'
export type RichTextInline = { text: string; marks?: RichTextMark[] } | { type: 'link'; href: string; children: RichTextInline[] }
export type RichTextBlock =
  | { type: 'paragraph'; children: RichTextInline[] }
  | { type: 'heading'; level: 2 | 3 | 4; children: RichTextInline[] }
  | { type: 'blockquote'; children: RichTextBlock[] }
  | { type: 'ordered_list'; items: { type: 'list_item'; children: RichTextInline[] }[] }
  | { type: 'bullet_list'; items: { type: 'list_item'; children: RichTextInline[] }[] }

export type RichTextDoc = { format: 'cms-richtext-v1'; version: 1; doc: RichTextBlock[] }

export const BLOCK_TYPES = ['hero', 'text', 'heading', 'features', 'cta', 'image', 'rich_text'] as const
export type BlockType = typeof BLOCK_TYPES[number]

export const STYLE_OPTIONS = {
  background: ['default', 'muted', 'brand', 'dark', 'white'],
  align: ['left', 'center', 'right'],
  paddingY: ['none', 'sm', 'md', 'lg'],
  maxWidth: ['narrow', 'default', 'wide'],
} as const

export function newBlockId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  return `blk_${Math.random().toString(36).slice(2, 10)}_${Date.now().toString(36)}`
}

export function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v)
}

export function asString(v: unknown, fallback = ''): string {
  return typeof v === 'string' ? v : v == null ? fallback : String(v)
}

export function emptyRichTextDoc(): RichTextDoc {
  return { format: 'cms-richtext-v1', version: 1, doc: [{ type: 'paragraph', children: [{ text: '' }] }] }
}

export function defaultProps(type: string): Record<string, unknown> {
  switch (type) {
    case 'hero': return { heading: '', subheading: '', ctaLabel: '', ctaUrl: '' }
    case 'text': return { content: '' }
    case 'heading': return { text: '', level: 2 }
    case 'features': return { items: [{ title: '', description: '', actionLabel: '', actionUrl: '' }] }
    case 'cta': return { heading: '', text: '', primaryLabel: '', primaryUrl: '', secondaryLabel: '', secondaryUrl: '' }
    case 'image': return { src: '', alt: '', caption: '' }
    case 'rich_text': return { content: emptyRichTextDoc() }
    default: return {}
  }
}

export function createBlock(type: string): CmsBlock {
  return { id: newBlockId(), type, props: defaultProps(type), style: {} }
}

/** Normalize any block (legacy v1 flat or v2 envelope) into a v2 editor block. Preserves unknown legacy fields in _legacy. */
export function normalizeBlock(input: unknown): CmsBlock {
  if (!isRecord(input)) return createBlock('text')
  const type = asString(input.type, 'text')
  const id = typeof input.id === 'string' && input.id ? input.id : newBlockId()
  const v2Props = isRecord(input.props) ? { ...input.props } : null
  const style = isRecord(input.style) ? { ...(input.style as BlockStyle) } : {}

  if (v2Props) {
    return { id, type, props: v2Props, style }
  }

  // Legacy v1 flat -> lift known fields into props, keep unknowns in _legacy for preservation.
  const knownKeys = new Set(['id', 'type', 'props', 'style'])
  const legacyRest: Record<string, unknown> = {}
  const props: Record<string, unknown> = {}
  for (const [k, v] of Object.entries(input)) {
    if (knownKeys.has(k)) continue
    // keep common known fields as props; unknowns preserved
    if (['heading','subheading','ctaLabel','ctaUrl','content','text','level','items','primaryLabel','primaryUrl','secondaryLabel','secondaryUrl','src','alt','caption'].includes(k)) {
      props[k] = v
    } else {
      legacyRest[k] = v
    }
  }
  const block: CmsBlock = { id, type, props: { ...defaultProps(type), ...props }, style }
  if (Object.keys(legacyRest).length > 0) block._legacy = legacyRest
  return block
}

export function normalizeBlocks(input: unknown): CmsBlock[] {
  if (!Array.isArray(input)) return []
  return input.map(normalizeBlock)
}

/** Serialize for API. Emits v2 envelope; preserves _legacy fields at top level to avoid data loss. */
export function serializeBlock(block: CmsBlock): Record<string, unknown> {
  const out: Record<string, unknown> = { id: block.id, type: block.type, props: block.props }
  const style = block.style && Object.keys(block.style).length > 0 ? block.style : undefined
  if (style) out.style = style
  if (isRecord(block._legacy)) {
    for (const [k, v] of Object.entries(block._legacy)) {
      if (!(k in out)) out[k] = v
    }
  }
  return out
}

export function serializeBlocks(blocks: CmsBlock[]): Record<string, unknown>[] {
  return blocks.map(serializeBlock)
}

export const BLOCK_LABELS: Record<string, string> = {
  hero: 'Hero',
  text: 'Text',
  heading: 'Heading',
  features: 'Features',
  cta: 'Call to action',
  image: 'Image',
  rich_text: 'Rich text',
}
