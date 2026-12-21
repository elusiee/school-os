import { describe, expect, it } from 'vitest'
import { questionPromptPreview, questionStatusTone, questionTypeLabel } from './question-bank-model'

describe('question bank model', () => {
  it('extracts readable prompt text from supported rich-text blocks', () => {
    expect(questionPromptPreview({
      format: 'assessment-richtext-v1',
      blocks: [
        { type: 'heading', text: 'Solve this' },
        { type: 'paragraph', text: '  2 + 2 = ?  ' },
        { type: 'equation', latex: 'x^2' },
        { type: 'media', assetId: 'private-id', altText: 'A diagram' },
        { type: 'table', rows: [[{ text: 'A' }, { text: 'B' }]] },
      ],
    })).toBe('Solve this 2 + 2 = ? x^2 A diagram A B')
  })

  it('ignores malformed prompt values and formats type/status labels', () => {
    expect(questionPromptPreview(null)).toBe('')
    expect(questionTypeLabel('SINGLE_CHOICE')).toBe('Single Choice')
    expect(questionStatusTone('APPROVED')).toBe('ok')
    expect(questionStatusTone('SUBMITTED')).toBe('warn')
    expect(questionStatusTone('DRAFT')).toBe('neutral')
  })
})
