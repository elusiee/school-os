import { useMemo, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Plus, Trash2, ArrowUp, ArrowDown } from 'lucide-react'
import type { RichTextDoc, RichTextBlock, RichTextInline, RichTextMark } from './types'
import { emptyRichTextDoc } from './types'

type Props = { value: unknown; onChange: (doc: RichTextDoc) => void }

function isMark(m: unknown): m is RichTextMark { return m === 'bold' || m === 'italic' || m === 'underline' || m === 'inline_code' }
function textNode(text: string, marks: RichTextMark[] = []): RichTextInline { return marks.length ? { text, marks } : { text } }
function inlineToPlain(children: RichTextInline[] | undefined): string {
  if (!Array.isArray(children)) return ''
  return children.map((c) => ('type' in c && c.type === 'link') ? inlineToPlain(c.children) : ((c as {text?:string}).text ?? '')).join('')
}
function marksOf(children: RichTextInline[] | undefined): RichTextMark[] {
  if (!Array.isArray(children) || children.length === 0) return []
  const first = children[0] as any
  if (first && first.type === 'link') return []
  return Array.isArray(first?.marks) ? first.marks.filter(isMark) : []
}
function plainToInline(text: string, marks: RichTextMark[] = []): RichTextInline[] { return [textNode(text, marks)] }
function normalizeDoc(value: unknown): RichTextDoc {
  const v = (value && typeof value === 'object') ? value as Record<string, unknown> : null
  if (v && v.format === 'cms-richtext-v1' && v.version === 1 && Array.isArray(v.doc) && v.doc.length > 0) return v as unknown as RichTextDoc
  return emptyRichTextDoc()
}
type EditableBlock =
  | { kind: 'paragraph'; text: string; marks: RichTextMark[] }
  | { kind: 'heading'; level: 2|3|4; text: string; marks: RichTextMark[] }
  | { kind: 'blockquote'; text: string; marks: RichTextMark[] }
  | { kind: 'bullet_list'; items: string[] }
  | { kind: 'ordered_list'; items: string[] }

function isSimpleInline(children: RichTextInline[] | undefined): boolean {
  if (!Array.isArray(children) || children.length !== 1) return children?.length === 0
  const c = children[0] as any
  return c && typeof c.text === 'string' && !('type' in c) && (c.marks === undefined || (Array.isArray(c.marks) && c.marks.every(isMark)))
}
function isSimpleDoc(doc: RichTextDoc): boolean {
  return doc.doc.every((b: any) => {
    if (b.type === 'paragraph' || b.type === 'heading') return isSimpleInline(b.children)
    if (b.type === 'blockquote') return Array.isArray(b.children) && b.children.length === 1 && b.children[0].type === 'paragraph' && isSimpleInline(b.children[0].children)
    if (b.type === 'bullet_list' || b.type === 'ordered_list') return Array.isArray(b.items) && b.items.every((it: any) => it?.type === 'list_item' && isSimpleInline(it.children))
    return false
  })
}
function fromDoc(doc: RichTextDoc): EditableBlock[] {
  return doc.doc.map((b): EditableBlock => {
    switch (b.type) {
      case 'paragraph': return { kind: 'paragraph', text: inlineToPlain(b.children), marks: marksOf(b.children) }
      case 'heading': return { kind: 'heading', level: b.level, text: inlineToPlain(b.children), marks: marksOf(b.children) }
      case 'blockquote': { const first = Array.isArray(b.children) && b.children[0] && (b.children[0] as any).type === 'paragraph' ? (b.children[0] as any) : null; return { kind: 'blockquote', text: first ? inlineToPlain(first.children) : '', marks: first ? marksOf(first.children) : [] } }
      case 'bullet_list': return { kind: 'bullet_list', items: b.items.map((it: any) => inlineToPlain(it.children)) }
      case 'ordered_list': return { kind: 'ordered_list', items: b.items.map((it: any) => inlineToPlain(it.children)) }
      default: return { kind: 'paragraph', text: '', marks: [] }
    }
  })
}
function toDoc(blocks: EditableBlock[]): RichTextDoc {
  const doc: RichTextBlock[] = blocks.map((b): RichTextBlock => {
    switch (b.kind) {
      case 'paragraph': return { type: 'paragraph', children: plainToInline(b.text, b.marks) }
      case 'heading': return { type: 'heading', level: b.level, children: plainToInline(b.text, b.marks) }
      case 'blockquote': return { type: 'blockquote', children: [{ type: 'paragraph', children: plainToInline(b.text, b.marks) }] }
      case 'bullet_list': return { type: 'bullet_list', items: (b.items.length ? b.items : ['']).map((t) => ({ type: 'list_item', children: plainToInline(t) })) }
      case 'ordered_list': return { type: 'ordered_list', items: (b.items.length ? b.items : ['']).map((t) => ({ type: 'list_item', children: plainToInline(t) })) }
    }
  })
  return { format: 'cms-richtext-v1', version: 1, doc: doc.length ? doc : [{ type: 'paragraph', children: [{ text: '' }] }] }
}

const MARKS: RichTextMark[] = ['bold', 'italic', 'underline', 'inline_code']

export function RichTextEditor({ value, onChange }: Props) {
  const normalized = useMemo(() => normalizeDoc(value), []) // eslint-disable-line react-hooks/exhaustive-deps
  const simple = useMemo(() => isSimpleDoc(normalized), []) // eslint-disable-line react-hooks/exhaustive-deps
  const [mode, setMode] = useState<'visual'|'json'>(simple ? 'visual' : 'json')
  const [blocks, setBlocks] = useState<EditableBlock[]>(() => fromDoc(normalized))
  const [jsonText, setJsonText] = useState(() => JSON.stringify(normalized, null, 2))
  const [jsonError, setJsonError] = useState<string | null>(null)

  const emit = (next: EditableBlock[]) => { setBlocks(next); const doc = toDoc(next); setJsonText(JSON.stringify(doc, null, 2)); setJsonError(null); onChange(doc) }
  const update = (i: number, patch: any) => emit(blocks.map((b, idx) => idx === i ? ({ ...b, ...patch } as EditableBlock) : b))
  const remove = (i: number) => emit(blocks.filter((_, idx) => idx !== i))
  const move = (i: number, dir: -1|1) => { const j = i+dir; if(j<0||j>=blocks.length) return; const n=[...blocks]; [n[i],n[j]]=[n[j],n[i]]; emit(n) }
  const add = (kind: EditableBlock['kind']) => {
    const b: EditableBlock = kind === 'heading' ? {kind:'heading',level:2,text:'',marks:[]} : kind === 'bullet_list' || kind==='ordered_list' ? {kind, items:['']} : {kind, text:'', marks:[]}
    emit([...blocks, b])
  }
  const toggleMark = (i: number, mark: RichTextMark) => {
    const b = blocks[i]; if (b.kind === 'bullet_list' || b.kind === 'ordered_list') return
    const has = b.marks.includes(mark); update(i, { marks: has ? b.marks.filter(m=>m!==mark) : [...b.marks, mark] })
  }
  const applyJson = () => {
    try {
      const parsed = JSON.parse(jsonText)
      // basic shape check; backend does strict validation
      if (!parsed || parsed.format !== 'cms-richtext-v1' || parsed.version !== 1 || !Array.isArray(parsed.doc)) {
        setJsonError('JSON must be a cms-richtext-v1 document with a doc array.')
        return
      }
      setJsonError(null)
      onChange(parsed as RichTextDoc)
      if (isSimpleDoc(parsed as RichTextDoc)) { setBlocks(fromDoc(parsed as RichTextDoc)); setMode('visual') }
    } catch (e) { setJsonError(e instanceof Error ? e.message : 'Invalid JSON') }
  }

  return (
    <div className="space-y-3">
      <div className="flex items-center gap-2">
        <span className="text-xs text-ink-3">Rich text ({mode} mode)</span>
        <div className="ml-auto flex gap-2">
          <Button type="button" variant={mode==='visual'?'secondary':'ghost'} size="sm" onClick={() => { if (isSimpleDoc(normalizeDoc(JSON.parse(jsonText || '{}')))) { setMode('visual') } else { setMode('visual') } }}>Visual</Button>
          <Button type="button" variant={mode==='json'?'secondary':'ghost'} size="sm" onClick={() => { setJsonText(JSON.stringify(normalizeDoc(value), null, 2)); setMode('json') }}>JSON</Button>
        </div>
      </div>
      {!simple && mode === 'visual' && <p className="text-xs text-amber-700">This content uses advanced inline formatting (links/mixed marks). Use JSON mode to preserve it exactly.</p>}
      {mode === 'json' ? (
        <div className="space-y-2">
          <textarea className="w-full rounded-md border border-line bg-surface px-3 py-2 text-xs font-mono min-h-[180px]" value={jsonText} onChange={(e)=>{ setJsonText(e.target.value); setJsonError(null) }} />
          {jsonError && <p className="text-xs text-danger">{jsonError}</p>}
          <Button type="button" variant="secondary" size="sm" onClick={applyJson}>Apply JSON</Button>
        </div>
      ) : (
        <>
          <div className="flex flex-wrap gap-2">
            <Button type="button" variant="secondary" size="sm" onClick={() => add('paragraph')}><Plus className="mr-1 h-3.5 w-3.5" />Paragraph</Button>
            <Button type="button" variant="secondary" size="sm" onClick={() => add('heading')}><Plus className="mr-1 h-3.5 w-3.5" />Heading</Button>
            <Button type="button" variant="secondary" size="sm" onClick={() => add('bullet_list')}><Plus className="mr-1 h-3.5 w-3.5" />Bullet list</Button>
            <Button type="button" variant="secondary" size="sm" onClick={() => add('ordered_list')}><Plus className="mr-1 h-3.5 w-3.5" />Numbered list</Button>
            <Button type="button" variant="secondary" size="sm" onClick={() => add('blockquote')}><Plus className="mr-1 h-3.5 w-3.5" />Quote</Button>
          </div>
          {blocks.map((b, i) => (
            <div key={i} className="rounded-md border border-line bg-surface p-3 space-y-2">
              <div className="flex items-center gap-2">
                <span className="text-xs font-medium text-ink-3 uppercase">{b.kind.replace('_',' ')}</span>
                {b.kind === 'heading' && (
                  <select className="rounded border border-line bg-surface px-2 py-1 text-xs" value={b.level} onChange={(e)=>update(i,{level:Number(e.target.value) as 2|3|4})}>
                    <option value={2}>H2</option><option value={3}>H3</option><option value={4}>H4</option>
                  </select>
                )}
                <div className="ml-auto flex gap-1">
                  <Button type="button" variant="ghost" size="sm" onClick={()=>move(i,-1)} disabled={i===0}><ArrowUp className="h-3.5 w-3.5" /></Button>
                  <Button type="button" variant="ghost" size="sm" onClick={()=>move(i,1)} disabled={i===blocks.length-1}><ArrowDown className="h-3.5 w-3.5" /></Button>
                  <Button type="button" variant="ghost" size="sm" onClick={()=>remove(i)}><Trash2 className="h-3.5 w-3.5 text-danger" /></Button>
                </div>
              </div>
              {(b.kind === 'bullet_list' || b.kind === 'ordered_list') ? (
                <div className="space-y-2">
                  {b.items.map((item, j) => (
                    <div key={j} className="flex gap-2">
                      <input className="flex-1 rounded-md border border-line bg-surface px-3 py-2 text-sm" value={item} onChange={(e)=>{ const items=[...b.items]; items[j]=e.target.value; update(i,{items}) }} placeholder={`Item ${j+1}`} />
                      <Button type="button" variant="ghost" size="sm" onClick={()=>{ const items=b.items.filter((_,k)=>k!==j); update(i,{items: items.length?items:['']}) }}><Trash2 className="h-3.5 w-3.5" /></Button>
                    </div>
                  ))}
                  <Button type="button" variant="secondary" size="sm" onClick={()=>update(i,{items:[...b.items,'']})}><Plus className="mr-1 h-3.5 w-3.5" />Item</Button>
                </div>
              ) : (
                <>
                  <div className="flex flex-wrap gap-1">
                    {MARKS.map((m) => (
                      <button key={m} type="button" className={`rounded px-2 py-1 text-xs border ${b.marks.includes(m) ? 'bg-brand/10 border-brand text-brand' : 'border-line text-ink-3'}`} onClick={()=>toggleMark(i,m)}>{m === 'inline_code' ? 'code' : m}</button>
                    ))}
                    <span className="text-[11px] text-ink-3 self-center ml-2">Marks apply to the whole block text.</span>
                  </div>
                  <textarea className="w-full rounded-md border border-line bg-surface px-3 py-2 text-sm min-h-[80px]" value={b.text} onChange={(e)=>update(i,{text:e.target.value})} placeholder={b.kind==='heading' ? 'Heading text' : 'Write text...'} />
                </>
              )}
            </div>
          ))}
          {blocks.length === 0 && <p className="text-sm text-ink-3">No content blocks yet. Add a paragraph to start.</p>}
        </>
      )}
    </div>
  )
}
