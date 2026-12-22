import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  clearBufferedAnswers, readBufferedAnswers, removeBufferedAnswerIfMatches,
  writeBufferedAnswer, type AttemptBufferContext,
} from './attempt-answer-buffer'

const context: AttemptBufferContext = {
  attemptId: 'attempt-a',
  candidateId: 'candidate-a',
  sessionId: 'session-a',
  computerId: 'computer-a',
  deadlineAt: '2026-12-19T11:00:00.000Z',
}

describe('temporary CBT answer buffer', () => {
  beforeEach(() => {
    sessionStorage.clear()
    vi.restoreAllMocks()
  })

  it('binds buffered answers to the attempt, candidate, session and kiosk', () => {
    writeBufferedAnswer(context, {
      questionNumber: 1,
      questionVersionId: 'question-a',
      answer: { text: 'draft' },
      syncVersion: 2,
    }, Date.parse('2026-12-19T10:00:00.000Z'))

    expect(readBufferedAnswers(context, Date.parse('2026-12-19T10:01:00.000Z'))[0]?.answer)
      .toEqual({ text: 'draft' })
    expect(readBufferedAnswers({ ...context, candidateId: 'candidate-b' },
      Date.parse('2026-12-19T10:01:00.000Z'))).toEqual([])
    expect(sessionStorage.length).toBe(0)
  })

  it('expires a draft and only removes it after an exact matching server confirmation', () => {
    const now = Date.parse('2026-12-19T10:00:00.000Z')
    writeBufferedAnswer(context, {
      questionNumber: 2,
      questionVersionId: 'question-b',
      answer: { value: 42 },
      syncVersion: 4,
    }, now)

    expect(removeBufferedAnswerIfMatches(context, 2, { value: 41 }, 4, now + 1)).toBe(false)
    expect(readBufferedAnswers(context, now + 2)).toHaveLength(1)
    expect(removeBufferedAnswerIfMatches(context, 2, { value: 42 }, 4, now + 3)).toBe(true)
    expect(readBufferedAnswers(context, now + 4)).toEqual([])

    writeBufferedAnswer(context, {
      questionNumber: 1,
      questionVersionId: 'question-a',
      answer: { text: 'expired' },
      syncVersion: 0,
    }, now)
    expect(readBufferedAnswers(context, now + 16 * 60 * 1000)).toEqual([])
  })

  it('purges buffered answers when the attempt is closed', () => {
    writeBufferedAnswer(context, {
      questionNumber: 1,
      questionVersionId: 'question-a',
      answer: { text: 'draft' },
      syncVersion: 0,
    })

    clearBufferedAnswers()

    expect(readBufferedAnswers(context)).toEqual([])
  })
})
