import type { ReactNode } from 'react'

/** Only these address types become links. Anything else (javascript:, data:) is shown as plain text. */
export const safeHref = (href: string): string | null => (/^(https?:\/\/|mailto:)/i.test(href.trim()) ? href.trim() : null)

function inline(text: string, keyBase: string): ReactNode[] {
  const out: ReactNode[] = []
  const re = /\[([^\]]+)\]\(([^)\s]+)\)|\*\*([^*]+)\*\*|\*([^*]+)\*|`([^`]+)`/g
  let last = 0, i = 0
  for (let m = re.exec(text); m; m = re.exec(text)) {
    if (m.index > last) out.push(text.slice(last, m.index))
    const key = `${keyBase}-${i++}`
    if (m[1] !== undefined) {
      const href = safeHref(m[2]!)
      out.push(href ? <a key={key} href={href} target="_blank" rel="noopener noreferrer" className="font-medium text-brand underline">{m[1]}</a> : m[1])
    } else if (m[3] !== undefined) out.push(<strong key={key}>{m[3]}</strong>)
    else if (m[4] !== undefined) out.push(<em key={key}>{m[4]}</em>)
    else out.push(<code key={key} className="rounded bg-surface-2 px-1 text-[0.9em]">{m[5]}</code>)
    last = m.index + m[0].length
  }
  if (last < text.length) out.push(text.slice(last))
  return out
}

/** Turns HTML into plain lines of text without ever inserting HTML into the page. */
export function htmlToMarkdownish(html: string): string {
  const doc = new DOMParser().parseFromString(html, 'text/html')
  doc.querySelectorAll('script,style').forEach((n) => n.remove())
  const lines: string[] = []
  const walk = (el: Element) => {
    for (const child of Array.from(el.children)) {
      const tag = child.tagName.toLowerCase()
      if (/^h[1-6]$/.test(tag)) lines.push('', `${'#'.repeat(Number(tag[1]))} ${child.textContent?.trim() ?? ''}`, '')
      else if (tag === 'li') lines.push(`- ${child.textContent?.trim() ?? ''}`)
      else if (tag === 'p') lines.push('', child.textContent?.trim() ?? '', '')
      else if (child.children.length) walk(child)
      else if (child.textContent?.trim()) lines.push('', child.textContent.trim(), '')
    }
  }
  walk(doc.body)
  return lines.length ? lines.join('\n') : (doc.body.textContent ?? '')
}

/**
 * A small, safe renderer for the legal text: headings, paragraphs, lists, quotes, bold, italics, code and links.
 * It builds React elements only, so nothing in the document can run as script.
 */
export function RichText({ content, format }: { content: string; format?: string }) {
  const source = (format ?? '').toUpperCase() === 'HTML' ? htmlToMarkdownish(content) : content
  const blocks: ReactNode[] = []
  const lines = source.replace(/\r\n?/g, '\n').split('\n')
  let i = 0, k = 0
  while (i < lines.length) {
    const line = lines[i]!
    if (!line.trim()) { i++; continue }
    const h = /^(#{1,4})\s+(.*)$/.exec(line)
    if (h) {
      const level = h[1]!.length
      const cls = level === 1 ? 'mt-6 text-xl font-semibold text-ink' : level === 2 ? 'mt-5 text-lg font-semibold text-ink' : 'mt-4 text-base font-semibold text-ink'
      blocks.push(<h3 key={k++} className={cls}>{inline(h[2]!, `h${k}`)}</h3>)
      i++; continue
    }
    if (/^\s*([-*]|\d+\.)\s+/.test(line)) {
      const ordered = /^\s*\d+\./.test(line)
      const items: string[] = []
      while (i < lines.length && /^\s*([-*]|\d+\.)\s+/.test(lines[i]!)) { items.push(lines[i]!.replace(/^\s*([-*]|\d+\.)\s+/, '')); i++ }
      const Tag = ordered ? 'ol' : 'ul'
      blocks.push(<Tag key={k++} className={`mt-2 space-y-1 pl-5 ${ordered ? 'list-decimal' : 'list-disc'}`}>{items.map((t, n) => <li key={n}>{inline(t, `l${k}-${n}`)}</li>)}</Tag>)
      continue
    }
    if (/^>\s?/.test(line)) {
      const quote: string[] = []
      while (i < lines.length && /^>\s?/.test(lines[i]!)) { quote.push(lines[i]!.replace(/^>\s?/, '')); i++ }
      blocks.push(<blockquote key={k++} className="mt-3 border-l-4 border-line pl-3 text-ink-2">{inline(quote.join(' '), `q${k}`)}</blockquote>)
      continue
    }
    if (/^(-{3,}|\*{3,})\s*$/.test(line)) { blocks.push(<hr key={k++} className="my-4 border-line" />); i++; continue }
    const para: string[] = []
    while (i < lines.length && lines[i]!.trim() && !/^(#{1,4}\s|\s*([-*]|\d+\.)\s|>)/.test(lines[i]!)) { para.push(lines[i]!.trim()); i++ }
    blocks.push(<p key={k++} className="mt-3">{inline(para.join(' '), `p${k}`)}</p>)
  }
  return <div className="text-sm leading-relaxed text-ink-2">{blocks}</div>
}
