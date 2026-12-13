import { useMemo, useState } from 'react'
import { Plus, Trash2, ArrowUp, ArrowDown, Copy, GripVertical, Monitor, Tablet, Smartphone, Eye, Code } from 'lucide-react'
import { Card, Input, Textarea } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { RichTextEditor } from './RichTextEditor'
import { BLOCK_LABELS, BLOCK_TYPES, STYLE_OPTIONS, createBlock, normalizeBlocks, serializeBlocks, asString, isRecord, type CmsBlock } from './types'

type Props = {
  value: unknown
  onChange: (blocks: unknown[]) => void
  disabled?: boolean
}

function LField({label, children}:{label:string; children:React.ReactNode}) { return <label className="block text-xs text-ink-3">{label}<div className="mt-1">{children}</div></label> }
function getProps(block: CmsBlock): Record<string, unknown> { return isRecord(block.props) ? block.props : {} }
function setProp(block: CmsBlock, key: string, value: unknown): CmsBlock { return { ...block, props: { ...getProps(block), [key]: value } } }
function setStyle(block: CmsBlock, key: string, value: unknown): CmsBlock {
  const style = { ...(block.style || {}) } as any
  if (value === '' || value === undefined || value === null || value === false) delete style[key]; else style[key] = value
  return { ...block, style }
}

function BlockFields({ block, onChange }: { block: CmsBlock; onChange: (b: CmsBlock) => void }) {
  const p = getProps(block)
  const s = (block.style || {}) as any
  const set = (k: string, v: unknown) => onChange(setProp(block, k, v))

  const styleFields = (
    <details className="mt-3">
      <summary className="cursor-pointer text-xs font-medium text-ink-3">Style options</summary>
      <div className="mt-2 grid gap-2 sm:grid-cols-2">
        <label className="text-xs text-ink-3">Background
          <select className="mt-1 w-full rounded-md border border-line bg-surface px-2 py-2 text-sm" value={s.background || 'default'} onChange={(e)=>onChange(setStyle(block,'background',e.target.value==='default'?'':e.target.value))}>
            {STYLE_OPTIONS.background.map(o=><option key={o} value={o}>{o}</option>)}
          </select>
        </label>
        <label className="text-xs text-ink-3">Alignment
          <select className="mt-1 w-full rounded-md border border-line bg-surface px-2 py-2 text-sm" value={s.align || 'left'} onChange={(e)=>onChange(setStyle(block,'align',e.target.value==='left'?'':e.target.value))}>
            {STYLE_OPTIONS.align.map(o=><option key={o} value={o}>{o}</option>)}
          </select>
        </label>
        <label className="text-xs text-ink-3">Padding
          <select className="mt-1 w-full rounded-md border border-line bg-surface px-2 py-2 text-sm" value={s.paddingY || ''} onChange={(e)=>onChange(setStyle(block,'paddingY',e.target.value))}>
            <option value="">default</option>{STYLE_OPTIONS.paddingY.map(o=><option key={o} value={o}>{o}</option>)}
          </select>
        </label>
        <label className="text-xs text-ink-3">Max width
          <select className="mt-1 w-full rounded-md border border-line bg-surface px-2 py-2 text-sm" value={s.maxWidth || ''} onChange={(e)=>onChange(setStyle(block,'maxWidth',e.target.value))}>
            <option value="">default</option>{STYLE_OPTIONS.maxWidth.map(o=><option key={o} value={o}>{o}</option>)}
          </select>
        </label>
        <label className="text-xs text-ink-3">Text color (token/hex)
          <input className="mt-1 w-full rounded-md border border-line bg-surface px-2 py-2 text-sm" value={s.textColor || ''} onChange={(e)=>onChange(setStyle(block,'textColor',e.target.value))} placeholder="e.g. #1f2937" />
        </label>
        <label className="text-xs text-ink-3 flex items-center gap-2 mt-5">
          <input type="checkbox" checked={!!s.hideOnMobile} onChange={(e)=>onChange(setStyle(block,'hideOnMobile',e.target.checked))} /> Hide on mobile
        </label>
      </div>
    </details>
  )

  switch (block.type) {
    case 'hero':
      return <div className="space-y-3">
        <LField label="Heading"><Input value={asString(p.heading)} onChange={(e)=>set('heading', e.target.value)} /></LField>
        <LField label="Subheading"><Textarea rows={3} value={asString(p.subheading)} onChange={(e)=>set('subheading', e.target.value)} /></LField>
        <div className="grid gap-3 sm:grid-cols-2">
          <LField label="CTA label"><Input value={asString(p.ctaLabel)} onChange={(e)=>set('ctaLabel', e.target.value)} /></LField>
          <LField label="CTA URL"><Input value={asString(p.ctaUrl)} onChange={(e)=>set('ctaUrl', e.target.value)} placeholder="/contact" /></LField>
        </div>
        {styleFields}
      </div>
    case 'text':
      return <div className="space-y-3">
        <LField label="Content"><Textarea rows={5} value={asString(p.content)} onChange={(e)=>set('content', e.target.value)} /></LField>
        {styleFields}
      </div>
    case 'heading':
      return <div className="space-y-3">
        <LField label="Text"><Input value={asString(p.text)} onChange={(e)=>set('text', e.target.value)} /></LField>
        <LField label="Level"><select className="w-full rounded-md border border-line bg-surface px-3 py-2 text-sm" value={Number(p.level || 2)} onChange={(e)=>set('level', Number(e.target.value))}><option value={1}>H1</option><option value={2}>H2</option><option value={3}>H3</option><option value={4}>H4</option><option value={5}>H5</option><option value={6}>H6</option></select></LField>
        {styleFields}
      </div>
    case 'image':
      return <div className="space-y-3">
        <LField label="Image URL / media URL"><Input value={asString(p.src)} onChange={(e)=>set('src', e.target.value)} placeholder="/api/v1/public/website/media/..." /></LField>
        <LField label="Alt text"><Input value={asString(p.alt)} onChange={(e)=>set('alt', e.target.value)} /></LField>
        <LField label="Caption"><Input value={asString(p.caption)} onChange={(e)=>set('caption', e.target.value)} /></LField>
        {styleFields}
      </div>
    case 'cta':
      return <div className="space-y-3">
        <LField label="Heading"><Input value={asString(p.heading)} onChange={(e)=>set('heading', e.target.value)} /></LField>
        <LField label="Text"><Textarea rows={3} value={asString(p.text)} onChange={(e)=>set('text', e.target.value)} /></LField>
        <div className="grid gap-3 sm:grid-cols-2">
          <LField label="Primary label"><Input value={asString(p.primaryLabel)} onChange={(e)=>set('primaryLabel', e.target.value)} /></LField>
          <LField label="Primary URL"><Input value={asString(p.primaryUrl)} onChange={(e)=>set('primaryUrl', e.target.value)} /></LField>
          <LField label="Secondary label"><Input value={asString(p.secondaryLabel)} onChange={(e)=>set('secondaryLabel', e.target.value)} /></LField>
          <LField label="Secondary URL"><Input value={asString(p.secondaryUrl)} onChange={(e)=>set('secondaryUrl', e.target.value)} /></LField>
        </div>
        {styleFields}
      </div>
    case 'features': {
      const items = Array.isArray(p.items) ? p.items as Record<string, unknown>[] : []
      const updateItem = (idx: number, patch: Record<string, unknown>) => {
        const next = items.map((it, i) => i === idx ? { ...(isRecord(it)?it:{}), ...patch } : it)
        onChange(setProp(block, 'items', next))
      }
      const addItem = () => onChange(setProp(block, 'items', [...items, { title:'', description:'', actionLabel:'', actionUrl:'' }]))
      const removeItem = (idx: number) => onChange(setProp(block, 'items', items.filter((_,i)=>i!==idx)))
      return <div className="space-y-3">
        {items.map((it, idx) => {
          const item = isRecord(it) ? it : {}
          return <div key={idx} className="rounded-md border border-line p-3 space-y-2">
            <div className="flex items-center justify-between"><span className="text-xs font-medium text-ink-3">Feature {idx+1}</span><Button type="button" variant="ghost" size="sm" onClick={()=>removeItem(idx)}><Trash2 className="h-3.5 w-3.5" /></Button></div>
            <Input value={asString(item.title)} onChange={(e)=>updateItem(idx,{title:e.target.value})} placeholder="Title" />
            <Textarea rows={2} value={asString(item.description)} onChange={(e)=>updateItem(idx,{description:e.target.value})} placeholder="Description" />
            <div className="grid gap-2 sm:grid-cols-2">
              <Input value={asString(item.actionLabel)} onChange={(e)=>updateItem(idx,{actionLabel:e.target.value})} placeholder="Action label" />
              <Input value={asString(item.actionUrl)} onChange={(e)=>updateItem(idx,{actionUrl:e.target.value})} placeholder="Action URL" />
            </div>
          </div>
        })}
        <Button type="button" variant="secondary" size="sm" onClick={addItem}><Plus className="mr-1 h-3.5 w-3.5" />Add feature</Button>
        {styleFields}
      </div>
    }
    case 'rich_text':
      return <div className="space-y-3">
        <RichTextEditor value={p.content} onChange={(doc) => onChange(setProp(block, 'content', doc))} />
        {styleFields}
      </div>
    default:
      return <p className="text-sm text-ink-3">This block type is not editable in the visual builder yet. Use Advanced JSON mode.</p>
  }
}

function Preview({ blocks, mode }: { blocks: CmsBlock[]; mode: 'desktop'|'tablet'|'mobile' }) {
  const width = mode === 'mobile' ? 390 : mode === 'tablet' ? 768 : '100%'
  return (
    <div className="overflow-auto rounded-md border border-line bg-surface-2 p-4">
      <div className="mx-auto bg-surface border border-line rounded-md p-4" style={{ width, maxWidth: '100%' }}>
        {blocks.length === 0 && <p className="text-sm text-ink-3 text-center py-10">No blocks yet. Add a block to see a preview.</p>}
        {blocks.map((b) => {
          const p = getProps(b)
          const t = b.type
          if (t === 'hero') return <div key={b.id} className="py-8 text-center"><h1 className="text-3xl font-bold">{asString(p.heading,'Hero heading')}</h1>{asString(p.subheading) && <p className="mt-3 text-ink-2">{asString(p.subheading)}</p>}{asString(p.ctaLabel) && <div className="mt-4"><span className="inline-block rounded bg-brand px-4 py-2 text-white text-sm">{asString(p.ctaLabel)}</span></div>}</div>
          if (t === 'text') return <p key={b.id} className="py-4 text-ink-2 whitespace-pre-line">{asString(p.content,'Text content')}</p>
          if (t === 'heading') return <h2 key={b.id} className="py-3 text-2xl font-bold">{asString(p.text,'Heading')}</h2>
          if (t === 'image') return <div key={b.id} className="py-4">{p.src ? <img src={asString(p.src)} alt={asString(p.alt)} className="max-w-full rounded border border-line" /> : <div className="h-32 rounded bg-surface-2 border border-dashed border-line flex items-center justify-center text-sm text-ink-3">Image</div>}{asString(p.caption) && <p className="text-xs text-ink-3 mt-2 text-center">{asString(p.caption)}</p>}</div>
          if (t === 'cta') return <div key={b.id} className="py-8 text-center border-t border-line"><h2 className="text-2xl font-bold">{asString(p.heading,'Call to action')}</h2>{asString(p.text) && <p className="mt-2 text-ink-2">{asString(p.text)}</p>}</div>
          if (t === 'features') return <div key={b.id} className="py-6 grid gap-3 sm:grid-cols-2">{(Array.isArray(p.items)?p.items:[]).map((it:any, i:number)=><div key={i} className="rounded border border-line p-3"><div className="font-medium">{asString(it?.title,'Feature')}</div><div className="text-sm text-ink-2">{asString(it?.description)}</div></div>)}</div>
          if (t === 'rich_text') return <div key={b.id} className="py-4 text-sm text-ink-2"><div className="rounded border border-line p-3"><em>Rich text block (preview simplified in admin; public renderer shows full formatting).</em></div></div>
          return <div key={b.id} className="py-3 text-sm text-ink-3">Unsupported block: {t}</div>
        })}
      </div>
    </div>
  )
}

export function PageBlockBuilder({ value, onChange, disabled }: Props) {
  const [blocks, setBlocks] = useState<CmsBlock[]>(() => normalizeBlocks(value))
  const [selectedId, setSelectedId] = useState<string | null>(() => normalizeBlocks(value)[0]?.id ?? null)
  const [previewMode, setPreviewMode] = useState<'desktop'|'tablet'|'mobile'>('desktop')
  const [showPreview, setShowPreview] = useState(false)
  const [jsonMode, setJsonMode] = useState(false)
  const [jsonText, setJsonText] = useState(() => JSON.stringify(serializeBlocks(normalizeBlocks(value)), null, 2))
  const [jsonError, setJsonError] = useState<string | null>(null)

  const selected = blocks.find((b) => b.id === selectedId) ?? null

  const emit = (next: CmsBlock[]) => {
    setBlocks(next)
    setJsonText(JSON.stringify(serializeBlocks(next), null, 2))
    setJsonError(null)
    onChange(serializeBlocks(next))
  }

  const addBlock = (type: string) => { const b = createBlock(type); const next = [...blocks, b]; emit(next); setSelectedId(b.id) }
  const updateBlock = (id: string, updated: CmsBlock) => emit(blocks.map((b) => b.id === id ? updated : b))
  const removeBlock = (id: string) => { if (!window.confirm('Remove this block?')) return; const next = blocks.filter((b)=>b.id!==id); emit(next); if (selectedId===id) setSelectedId(next[0]?.id ?? null) }
  const duplicateBlock = (id: string) => { const idx = blocks.findIndex((b)=>b.id===id); if (idx<0) return; const copy = { ...JSON.parse(JSON.stringify(blocks[idx])), id: crypto?.randomUUID?.() ?? `blk_${Date.now()}` }; const next=[...blocks]; next.splice(idx+1,0,copy); emit(next); setSelectedId(copy.id) }
  const move = (id: string, dir: -1|1) => { const idx = blocks.findIndex((b)=>b.id===id); const j=idx+dir; if(idx<0||j<0||j>=blocks.length) return; const next=[...blocks]; [next[idx],next[j]]=[next[j],next[idx]]; emit(next) }

  const applyJson = () => {
    try {
      const parsed = JSON.parse(jsonText)
      if (!Array.isArray(parsed)) { setJsonError('Blocks JSON must be an array.'); return }
      const normalized = normalizeBlocks(parsed)
      emit(normalized)
      setSelectedId(normalized[0]?.id ?? null)
      setJsonMode(false)
    } catch (e) { setJsonError(e instanceof Error ? e.message : 'Invalid JSON') }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2">
        <div className="flex flex-wrap gap-2">
          {BLOCK_TYPES.map((t) => <Button key={t} type="button" variant="secondary" size="sm" disabled={disabled} onClick={()=>addBlock(t)}><Plus className="mr-1 h-3.5 w-3.5" />{BLOCK_LABELS[t]}</Button>)}
        </div>
        <div className="ml-auto flex gap-2">
          <Button type="button" variant={showPreview?'secondary':'ghost'} size="sm" onClick={()=>setShowPreview(v=>!v)}><Eye className="mr-1 h-3.5 w-3.5" />Preview</Button>
          <Button type="button" variant={jsonMode?'secondary':'ghost'} size="sm" onClick={()=>{ setJsonText(JSON.stringify(serializeBlocks(blocks), null, 2)); setJsonMode(v=>!v) }}><Code className="mr-1 h-3.5 w-3.5" />Advanced JSON</Button>
        </div>
      </div>

      {jsonMode && (
        <Card className="p-3 space-y-2">
          <p className="text-xs text-ink-3">Advanced JSON (must be an array of block objects). Backend validation still applies on save.</p>
          <textarea className="w-full rounded-md border border-line bg-surface px-3 py-2 text-xs font-mono min-h-[220px]" value={jsonText} onChange={(e)=>{ setJsonText(e.target.value); setJsonError(null) }} />
          {jsonError && <p className="text-xs text-danger">{jsonError}</p>}
          <Button type="button" variant="secondary" size="sm" onClick={applyJson}>Apply JSON to builder</Button>
        </Card>
      )}

      <div className="grid gap-4 lg:grid-cols-[320px_minmax(0,1fr)]">
        <Card className="p-3">
          <div className="text-xs font-medium text-ink-3 mb-2">Blocks</div>
          <div className="space-y-2">
            {blocks.map((b, i) => (
              <button key={b.id} type="button" onClick={()=>setSelectedId(b.id)} className={`w-full rounded-md border px-3 py-2 text-left text-sm ${selectedId===b.id ? 'border-brand bg-brand/5' : 'border-line bg-surface hover:bg-surface-2'}`}>
                <div className="flex items-center gap-2">
                  <GripVertical className="h-3.5 w-3.5 text-ink-3" />
                  <span className="font-medium">{BLOCK_LABELS[b.type] || b.type}</span>
                  <span className="ml-auto text-[11px] text-ink-3">#{i+1}</span>
                </div>
              </button>
            ))}
            {blocks.length === 0 && <p className="text-sm text-ink-3">No blocks. Add one above.</p>}
          </div>
        </Card>

        <Card className="p-4">
          {!selected ? <p className="text-sm text-ink-3">Select a block to edit its properties.</p> : (
            <div className="space-y-4">
              <div className="flex flex-wrap items-center gap-2">
                <div>
                  <div className="font-medium">{BLOCK_LABELS[selected.type] || selected.type}</div>
                  <div className="text-xs text-ink-3">ID: {selected.id}</div>
                </div>
                <div className="ml-auto flex gap-1">
                  <Button type="button" variant="ghost" size="sm" onClick={()=>move(selected.id,-1)} disabled={blocks[0]?.id===selected.id}><ArrowUp className="h-4 w-4" /></Button>
                  <Button type="button" variant="ghost" size="sm" onClick={()=>move(selected.id,1)} disabled={blocks[blocks.length-1]?.id===selected.id}><ArrowDown className="h-4 w-4" /></Button>
                  <Button type="button" variant="ghost" size="sm" onClick={()=>duplicateBlock(selected.id)}><Copy className="h-4 w-4" /></Button>
                  <Button type="button" variant="ghost" size="sm" onClick={()=>removeBlock(selected.id)}><Trash2 className="h-4 w-4 text-danger" /></Button>
                </div>
              </div>
              <BlockFields block={selected} onChange={(b)=>updateBlock(selected.id,b)} />
            </div>
          )}
        </Card>
      </div>

      {showPreview && (
        <Card className="p-4 space-y-3">
          <div className="flex items-center gap-2">
            <span className="text-sm font-medium">Preview</span>
            <div className="ml-auto flex gap-1">
              <Button type="button" variant={previewMode==='desktop'?'secondary':'ghost'} size="sm" onClick={()=>setPreviewMode('desktop')}><Monitor className="h-4 w-4" /></Button>
              <Button type="button" variant={previewMode==='tablet'?'secondary':'ghost'} size="sm" onClick={()=>setPreviewMode('tablet')}><Tablet className="h-4 w-4" /></Button>
              <Button type="button" variant={previewMode==='mobile'?'secondary':'ghost'} size="sm" onClick={()=>setPreviewMode('mobile')}><Smartphone className="h-4 w-4" /></Button>
            </div>
          </div>
          <p className="text-xs text-ink-3">Preview is approximate. Published content changes only after save/publish.</p>
          <Preview blocks={blocks} mode={previewMode} />
        </Card>
      )}
    </div>
  )
}
