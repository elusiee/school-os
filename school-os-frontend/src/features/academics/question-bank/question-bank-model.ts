import type { QuestionType } from './question-bank-api'

export function questionTypeLabel(type: QuestionType): string {
  return type
    .toLowerCase()
    .split('_')
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ')
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function text(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

export function questionPromptPreview(prompt: unknown): string {
  if (!isRecord(prompt) || !Array.isArray(prompt.blocks)) return ''

  const parts: string[] = []
  for (const block of prompt.blocks) {
    if (!isRecord(block)) continue
    switch (block.type) {
      case 'paragraph':
      case 'heading':
        parts.push(text(block.text))
        break
      case 'equation':
        parts.push(text(block.latex))
        break
      case 'media':
        parts.push(text(block.caption) || text(block.altText))
        break
      case 'table':
        if (Array.isArray(block.rows)) {
          for (const row of block.rows) {
            if (!Array.isArray(row)) continue
            parts.push(row.map((cell) => isRecord(cell) ? text(cell.text) : '').join(' '))
          }
        }
        break
    }
  }
  return parts.map((part) => part.trim()).filter(Boolean).join(' ').replace(/\s+/g, ' ')
}

export function questionStatusTone(status: string): 'neutral' | 'ok' | 'warn' | 'danger' {
  switch (status) {
    case 'APPROVED': return 'ok'
    case 'SUBMITTED': return 'warn'
    case 'REJECTED': return 'danger'
    default: return 'neutral'
  }
}
