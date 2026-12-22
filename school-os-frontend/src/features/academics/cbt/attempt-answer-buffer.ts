const STORAGE_KEY = 'schoolos.cbt.answer-buffer.v1'
const EXPIRY_MS = 15 * 60 * 1000
const MAX_BUFFER_BYTES = 1024 * 1024

export interface AttemptBufferContext {
  attemptId: string
  candidateId: string
  sessionId: string
  computerId: string
  deadlineAt: string
}

export interface BufferedAnswer {
  questionNumber: number
  questionVersionId: string
  answer: Record<string, unknown>
  syncVersion: number
  updatedAt: number
}

interface BufferEnvelope extends AttemptBufferContext {
  expiresAt: number
  answers: Record<string, BufferedAnswer>
}

function matchingContext(value: BufferEnvelope, context: AttemptBufferContext) {
  return value.attemptId === context.attemptId
    && value.candidateId === context.candidateId
    && value.sessionId === context.sessionId
    && value.computerId === context.computerId
    && value.deadlineAt === context.deadlineAt
}

function readEnvelope(context: AttemptBufferContext, now: number): BufferEnvelope | null {
  const raw = window.sessionStorage.getItem(STORAGE_KEY)
  if (!raw) return null
  let value: BufferEnvelope
  try {
    value = JSON.parse(raw) as BufferEnvelope
  } catch {
    window.sessionStorage.removeItem(STORAGE_KEY)
    throw new Error('The local answer buffer is unreadable and has been cleared.')
  }
  if (!matchingContext(value, context) || value.expiresAt <= now
      || Date.parse(value.deadlineAt) <= now || !value.answers || typeof value.answers !== 'object') {
    window.sessionStorage.removeItem(STORAGE_KEY)
    return null
  }
  return value
}

export function readBufferedAnswers(
  context: AttemptBufferContext, now = Date.now(),
): BufferedAnswer[] {
  return Object.values(readEnvelope(context, now)?.answers ?? {})
    .sort((left, right) => left.questionNumber - right.questionNumber)
}

export function writeBufferedAnswer(
  context: AttemptBufferContext,
  answer: Omit<BufferedAnswer, 'updatedAt'>,
  now = Date.now(),
) {
  const existing = readEnvelope(context, now)
  const deadlineAt = Date.parse(context.deadlineAt)
  const envelope: BufferEnvelope = {
    ...context,
    expiresAt: Math.min(now + EXPIRY_MS, deadlineAt),
    answers: existing?.answers ?? {},
  }
  envelope.answers[String(answer.questionNumber)] = { ...answer, updatedAt: now }
  const serialized = JSON.stringify(envelope)
  if (new TextEncoder().encode(serialized).byteLength > MAX_BUFFER_BYTES) {
    throw new Error('The temporary answer buffer is full. Reconnect before entering more answers.')
  }
  window.sessionStorage.setItem(STORAGE_KEY, serialized)
}

export function removeBufferedAnswer(context: AttemptBufferContext, questionNumber: number, now = Date.now()) {
  const envelope = readEnvelope(context, now)
  if (!envelope) return
  delete envelope.answers[String(questionNumber)]
  if (Object.keys(envelope.answers).length === 0) {
    window.sessionStorage.removeItem(STORAGE_KEY)
    return
  }
  window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(envelope))
}

export function removeBufferedAnswerIfMatches(
  context: AttemptBufferContext,
  questionNumber: number,
  answer: Record<string, unknown>,
  syncVersion: number,
  now = Date.now(),
) {
  const envelope = readEnvelope(context, now)
  const current = envelope?.answers[String(questionNumber)]
  if (!envelope || !current || current.syncVersion !== syncVersion
      || JSON.stringify(current.answer) !== JSON.stringify(answer)) return false
  removeBufferedAnswer(context, questionNumber, now)
  return true
}

export function clearBufferedAnswers() {
  window.sessionStorage.removeItem(STORAGE_KEY)
}
