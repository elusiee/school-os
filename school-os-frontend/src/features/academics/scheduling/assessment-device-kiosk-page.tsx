import { useCallback, useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ShieldCheck } from 'lucide-react'
import { ApiError } from '@/lib/api/errors'
import {
  assessmentKioskHeartbeat, enrollAssessmentKiosk, redeemKioskCandidateCredential,
  confirmAssessmentKioskRelease,
} from '@/lib/api/assessment-devices'
import {
  resumeAssessmentAttempt, startAssessmentAttempt, submitAssessmentAttempt,
  saveAssessmentAttemptAnswer,
  type AssessmentAttempt, type AssessmentAttemptResume,
} from '@/lib/api/assessment-attempts'
import { createAttemptClock } from '@/features/academics/cbt/attempt-clock'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const HEARTBEAT_INTERVAL = 15_000
const displayStatus = (status?: string) => (status ?? 'unknown').replaceAll('_', ' ').toLowerCase()

type SavedAnswer = { answer: Record<string, unknown>; syncVersion: number }
type SaveAnswerInput = {
  questionNumber: number
  questionVersionId: string
  answer: Record<string, unknown>
  syncVersion: number
}
type PaperOption = { id?: string; text?: string }
type PaperOptionGroups = { leftItems?: PaperOption[]; rightItems?: PaperOption[]; items?: PaperOption[] }

export function AssessmentDeviceKioskPage() {
  const queryClient = useQueryClient()
  const [enrollmentCode, setEnrollmentCode] = useState('')
  const [candidateCode, setCandidateCode] = useState('')
  const [activeCandidate, setActiveCandidate] = useState<{ candidateId: string; sessionId: string; expiresAt: string } | null>(null)
  const [attempt, setAttempt] = useState<AssessmentAttempt | null>(null)
  const [submitted, setSubmitted] = useState(false)
  const [currentQuestion, setCurrentQuestion] = useState(0)
  const [answerDraft, setAnswerDraft] = useState<Record<string, unknown>>({})
  const [savedAnswers, setSavedAnswers] = useState<Record<number, SavedAnswer>>({})
  const [answerDirty, setAnswerDirty] = useState(false)

  const heartbeat = useQuery({
    queryKey: ['assessment-device-kiosk-heartbeat'],
    queryFn: assessmentKioskHeartbeat,
    refetchInterval: HEARTBEAT_INTERVAL,
    retry: false,
  })
  const resumeAttempt = useQuery<AssessmentAttemptResume>({
    queryKey: ['assessment-attempt-resume'],
    queryFn: resumeAssessmentAttempt,
    enabled: heartbeat.data?.status === 'IN_USE' && !attempt,
    retry: false,
    refetchOnWindowFocus: false,
  })
  const enroll = useMutation({
    mutationFn: () => enrollAssessmentKiosk(enrollmentCode.trim()),
    onSuccess: async () => {
      setEnrollmentCode('')
      await queryClient.invalidateQueries({ queryKey: ['assessment-device-kiosk-heartbeat'] })
    },
  })
  const redeem = useMutation({
    mutationFn: () => redeemKioskCandidateCredential(candidateCode.trim()),
    onSuccess: async (access) => {
      setCandidateCode('')
      setActiveCandidate(access)
      setAttempt(null)
      setSavedAnswers({})
      setCurrentQuestion(0)
      setAnswerDraft({})
      setAnswerDirty(false)
      setSubmitted(false)
      queryClient.removeQueries({ queryKey: ['assessment-attempt-resume'] })
      await queryClient.invalidateQueries({ queryKey: ['assessment-device-kiosk-heartbeat'] })
      startAttempt.mutate(access.sessionId)
    },
  })
  const release = useMutation({
    mutationFn: confirmAssessmentKioskRelease,
    onSuccess: async () => {
      setActiveCandidate(null)
      setAttempt(null)
      setSavedAnswers({})
      setCurrentQuestion(0)
      setAnswerDraft({})
      setAnswerDirty(false)
      setSubmitted(false)
      queryClient.removeQueries({ queryKey: ['assessment-attempt-resume'] })
      await queryClient.invalidateQueries({ queryKey: ['assessment-device-kiosk-heartbeat'] })
    },
  })
  const startAttempt = useMutation({
    mutationFn: (sessionId: string) => startAssessmentAttempt(sessionId),
    onSuccess: (value) => {
      setAttempt(value)
      setSavedAnswers({})
      setCurrentQuestion(0)
      setAnswerDraft({})
      setAnswerDirty(false)
      setSubmitted(false)
    },
  })
  const submitAttempt = useMutation({
    mutationFn: () => {
      if (!attempt) throw new Error('No active attempt.')
      return submitAssessmentAttempt(attempt.attemptId)
    },
    onSuccess: async () => {
      setSubmitted(true)
      await queryClient.invalidateQueries({ queryKey: ['assessment-device-kiosk-heartbeat'] })
    },
  })
  const saveAnswer = useMutation({
    mutationFn: (input: SaveAnswerInput) => {
      if (!attempt) throw new Error('No active examination.')
      return saveAssessmentAttemptAnswer(attempt.attemptId, {
        ...input,
        clientUpdatedAt: new Date().toISOString(),
      })
    },
    onSuccess: (saved, input) => {
      setSavedAnswers((current) => ({
        ...current,
        [saved.questionNumber]: { answer: saved.answer, syncVersion: saved.syncVersion },
      }))
      if (currentQuestion + 1 === input.questionNumber
          && JSON.stringify(answerDraft) === JSON.stringify(input.answer)) {
        setAnswerDirty(false)
      }
    },
  })

  const notEnrolled = heartbeat.error instanceof ApiError && heartbeat.error.status === 401
  const unexpectedError = heartbeat.isError && !notEnrolled
  const status = heartbeat.data?.status
  const remainingSeconds = attempt
    ? createAttemptClock({ serverNow: attempt.serverNow, deadlineAt: attempt.deadlineAt }).remainingSeconds()
    : null
  const paper = useMemo(() => {
    if (!attempt) return null
    try { return JSON.parse(attempt.paperJson) as { sections?: Array<{ title?: string; questions?: Array<Record<string, unknown>> }> } }
    catch { return null }
  }, [attempt])

  useEffect(() => {
    if (!resumeAttempt.data) return
    const restored = Object.fromEntries(resumeAttempt.data.answers.map((answer) => [
      answer.questionNumber,
      { answer: answer.answer, syncVersion: answer.syncVersion },
    ])) as Record<number, SavedAnswer>
    setAttempt(resumeAttempt.data.attempt)
    setSavedAnswers(restored)
    setCurrentQuestion(0)
    setAnswerDraft(restored[1]?.answer ?? {})
    setAnswerDirty(false)
    setSubmitted(false)
  }, [resumeAttempt.data])

  const saveCurrentAnswer = useCallback(() => {
    if (!attempt || !paper) return
    const questionNumber = currentQuestion + 1
    const question = paper.sections?.flatMap((section) => section.questions ?? [])[currentQuestion]
    if (!question) return
    saveAnswer.mutate({
      questionNumber,
      questionVersionId: String(question.questionVersionId),
      answer: answerDraft,
      syncVersion: savedAnswers[questionNumber]?.syncVersion ?? 0,
    })
  }, [answerDraft, attempt, currentQuestion, paper, saveAnswer, savedAnswers])

  useEffect(() => {
    if (!attempt || !paper || submitted || !answerDirty || saveAnswer.isPending) return
    const timeout = window.setTimeout(saveCurrentAnswer, 1500)
    return () => window.clearTimeout(timeout)
  }, [answerDirty, attempt, paper, saveAnswer.isPending, saveCurrentAnswer, submitted])

  const changeQuestion = useCallback((next: number) => {
    setCurrentQuestion(next)
    setAnswerDraft(savedAnswers[next + 1]?.answer ?? {})
    setAnswerDirty(false)
  }, [savedAnswers])

  const updateAnswer = (next: Record<string, unknown>) => {
    setAnswerDraft(next)
    setAnswerDirty(true)
  }

  return (
    <main className="mx-auto min-h-screen w-full max-w-3xl bg-bg px-4 py-8 text-ink sm:px-6">
      <PageHeader title="Assessment kiosk" description="This registered computer is secured for an examination sitting." />

      {heartbeat.isPending && <Skeleton className="h-36 w-full" />}
      {unexpectedError && <ErrorState error={heartbeat.error} onRetry={() => heartbeat.refetch()} />}

      {notEnrolled && (
        <Card className="p-5">
          <div className="mb-4 flex items-start gap-3">
            <ShieldCheck className="mt-0.5 h-5 w-5 text-brand" aria-hidden />
            <div>
              <h2 className="font-semibold text-ink">Enroll this computer</h2>
              <p className="text-sm text-ink-2">Ask an assessment administrator for a one-time enrollment code.</p>
            </div>
          </div>
          <form onSubmit={(event) => { event.preventDefault(); enroll.mutate() }} className="space-y-4">
            <Field id="kiosk-enrollment-code" label="Enrollment code" required>
              {(a) => <Input {...a} value={enrollmentCode} onChange={(event) => setEnrollmentCode(event.target.value)} autoComplete="off" autoFocus maxLength={128} />}
            </Field>
            {enroll.isError && <p role="alert" className="text-sm text-danger">{enroll.error.message}</p>}
            <Button type="submit" loading={enroll.isPending} disabled={!enrollmentCode.trim()}>Enroll kiosk</Button>
          </form>
        </Card>
      )}

      {heartbeat.data && (
        <div className="space-y-4">
          <Card className="flex flex-wrap items-center justify-between gap-4 p-5">
            <div>
              <p className="text-xs font-medium uppercase tracking-wide text-ink-3">Registered computer</p>
              <h2 className="mt-1 text-lg font-semibold text-ink">{heartbeat.data.displayName} · {heartbeat.data.computerCode}</h2>
              <p className="mt-1 text-sm text-ink-2">Last checked with the school server at {new Date(heartbeat.data.serverTime).toLocaleTimeString()}.</p>
            </div>
            <Badge tone={status === 'AVAILABLE' ? 'ok' : status === 'DISCONNECTED' ? 'warn' : 'brand'}>{displayStatus(status)}</Badge>
          </Card>

          {status === 'AVAILABLE' && (
            <Card className="p-5">
              <h2 className="font-semibold text-ink">Candidate sign-in</h2>
              <p className="mb-4 mt-1 text-sm text-ink-2">Enter the single-use access code issued by the invigilator. Codes expire after five minutes.</p>
              <form onSubmit={(event) => { event.preventDefault(); redeem.mutate() }} className="space-y-4">
                <Field id="kiosk-candidate-code" label="Candidate access code" required>
                  {(a) => <Input {...a} value={candidateCode} onChange={(event) => setCandidateCode(event.target.value)} autoComplete="off" inputMode="text" maxLength={128} />}
                </Field>
                {redeem.isError && <p role="alert" className="text-sm text-danger">{redeem.error.message}</p>}
                <Button type="submit" loading={redeem.isPending} disabled={!candidateCode.trim()}>Start candidate sign-in</Button>
              </form>
            </Card>
          )}

          {activeCandidate && (
            <Card className="border-brand/40 p-5">
              <h2 className="font-semibold text-ink">Candidate access verified</h2>
              <p className="mt-1 text-sm text-ink-2">Session {activeCandidate.sessionId} · candidate {activeCandidate.candidateId}</p>
              <p className="mt-1 text-xs text-ink-3">Access expires at {new Date(activeCandidate.expiresAt).toLocaleString()}.</p>
              {startAttempt.isPending && <p className="mt-3 text-sm text-ink-2">Loading the server-authoritative attempt…</p>}
              {startAttempt.isError && <p className="mt-3 text-sm text-danger">{startAttempt.error.message}</p>}
            </Card>
          )}

          {status === 'IN_USE' && !attempt && (
            <Card className="border-brand/40 p-5">
              <h2 className="font-semibold text-ink">Restoring your active examination</h2>
              <p className="mt-1 text-sm text-ink-2">Saved answers and the server deadline are being restored. Keep this computer assigned to you.</p>
              {resumeAttempt.isPending && <p role="status" className="mt-3 text-sm text-ink-2">Loading saved attempt…</p>}
              {resumeAttempt.isError && <p role="alert" className="mt-3 text-sm text-danger">The active attempt could not be restored. Keep this computer locked and contact the invigilator.</p>}
              {resumeAttempt.isError && <Button className="mt-3" variant="secondary" onClick={() => resumeAttempt.refetch()}>Retry restore</Button>}
            </Card>
          )}

          {attempt && paper && (
            <Card className="p-5">
              <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
                <div>
                  <h2 className="font-semibold text-ink">Examination attempt</h2>
                  <p className="text-sm text-ink-2">Attempt {attempt.attemptNumber} · server deadline</p>
                </div>
                <Badge tone={remainingSeconds !== null && remainingSeconds < 300 ? 'danger' : 'brand'}>
                  {remainingSeconds === null ? 'Synchronising' : `${Math.floor(remainingSeconds / 60)}:${String(remainingSeconds % 60).padStart(2, '0')}`}
                </Badge>
              </div>
              {submitted ? (
                <EmptyState title="Attempt submitted" description="Your answers are locked. Wait for the invigilator to confirm secure computer release." />
              ) : (() => {
                const questions = paper.sections?.flatMap((section) => section.questions ?? []) ?? []
                const question = questions[currentQuestion]
                if (!question) return <EmptyState title="No attempt questions" description="The published candidate paper contains no visible questions." />
                const prompt = question.prompt as { blocks?: Array<{ text?: string; latex?: string }> } | undefined
                const promptText = (prompt?.blocks ?? []).map((block) => block.text ?? block.latex ?? '').filter(Boolean).join(' ')
                const options = Array.isArray(question.options) ? question.options as PaperOption[] : []
                const optionGroups: PaperOptionGroups = question.options && typeof question.options === 'object' && !Array.isArray(question.options)
                  ? question.options as PaperOptionGroups
                  : {}
                const questionType = String(question.questionType ?? '')
                const selectedOptionIds = Array.isArray(answerDraft.optionIds)
                  ? answerDraft.optionIds.filter((value): value is string => typeof value === 'string')
                  : []
                const blankValues: Record<string, unknown> = answerDraft.blanks && typeof answerDraft.blanks === 'object'
                  && !Array.isArray(answerDraft.blanks) ? answerDraft.blanks as Record<string, unknown> : {}
                const matchingPairs = Array.isArray(answerDraft.pairs)
                  ? answerDraft.pairs.filter((pair): pair is Record<string, unknown> => typeof pair === 'object' && pair !== null)
                  : []
                const orderItems = optionGroups.items ?? []
                const currentOrder = Array.isArray(answerDraft.order)
                  ? answerDraft.order.filter((value): value is string => typeof value === 'string')
                  : orderItems.map((item) => item.id).filter((id): id is string => !!id)
                const promptParts = promptText.split(/(\{\{[0-9a-fA-F-]{36}\}\})/g)
                return (
                  <div>
                    <p className="mb-2 text-xs font-medium uppercase tracking-wide text-ink-3">Question {currentQuestion + 1} of {questions.length}</p>
                    {questionType === 'FILL_IN_THE_BLANK'
                      ? <div className="mb-4 flex flex-wrap items-center gap-2 text-base font-semibold text-ink">
                          {promptParts.map((part, index) => {
                            const blankId = part.match(/^\{\{([0-9a-fA-F-]{36})\}\}$/)?.[1]
                            if (!blankId) return <span key={index}>{part}</span>
                            return <label key={blankId} className="inline-flex items-center gap-1">
                              <span className="sr-only">Blank answer</span>
                              <Input className="w-40" value={typeof blankValues[blankId] === 'string' ? blankValues[blankId] as string : ''}
                                onChange={(event) => updateAnswer({ ...answerDraft, blanks: { ...blankValues, [blankId]: event.target.value } })} />
                            </label>
                          })}
                        </div>
                      : <h3 className="mb-4 text-base font-semibold text-ink">{promptText || 'Question'}</h3>}
                    {questionType === 'SINGLE_CHOICE' && (
                      <div className="space-y-2">
                        {options.map((option) => (
                          <label key={option.id} className="flex cursor-pointer items-center gap-2 rounded-lg border border-line px-3 py-2 text-sm text-ink">
                            <input
                              type="radio"
                              name={`question-${currentQuestion}`}
                              checked={answerDraft.optionId === option.id}
                              onChange={() => updateAnswer({ optionId: option.id })}
                              className="h-4 w-4"
                            />
                            {option.text ?? 'Option'}
                          </label>
                        ))}
                      </div>
                    )}
                    {questionType === 'MULTIPLE_CHOICE' && (
                      <div className="space-y-2">
                        {options.map((option) => (
                          <label key={option.id} className="flex cursor-pointer items-center gap-2 rounded-lg border border-line px-3 py-2 text-sm text-ink">
                            <input type="checkbox" checked={!!option.id && selectedOptionIds.includes(option.id)}
                              onChange={(event) => {
                                if (!option.id) return
                                const next = event.target.checked
                                  ? [...selectedOptionIds, option.id]
                                  : selectedOptionIds.filter((id) => id !== option.id)
                                updateAnswer({ optionIds: next })
                              }} className="h-4 w-4" />
                            {option.text ?? 'Option'}
                          </label>
                        ))}
                      </div>
                    )}
                    {questionType === 'TRUE_FALSE' && (
                      <div className="flex gap-2">
                        {[true, false].map((value) => (
                          <label key={String(value)} className="flex cursor-pointer items-center gap-2 rounded-lg border border-line px-3 py-2 text-sm text-ink">
                            <input type="radio" name={`question-${currentQuestion}`} checked={answerDraft.value === value} onChange={() => updateAnswer({ value })} />
                            {value ? 'True' : 'False'}
                          </label>
                        ))}
                      </div>
                    )}
                    {questionType === 'SHORT_ANSWER' && (
                      <Field id="candidate-short-answer" label="Answer">
                        {(a) => <Input {...a} value={typeof answerDraft.text === 'string' ? answerDraft.text : ''} onChange={(event) => updateAnswer({ text: event.target.value })} />}
                      </Field>
                    )}
                    {questionType === 'ESSAY' && (
                      <Field id="candidate-essay-answer" label="Answer">
                        {(a) => <Textarea {...a} rows={8} maxLength={20000}
                          value={typeof answerDraft.text === 'string' ? answerDraft.text : ''}
                          onChange={(event) => updateAnswer({ text: event.target.value })} />}
                      </Field>
                    )}
                    {questionType === 'NUMERICAL' && (
                      <div className="grid gap-3 sm:grid-cols-2">
                        <Field id="candidate-numerical-value" label="Value">
                          {(a) => <Input {...a} type="number" step="any"
                            value={answerDraft.value === null || answerDraft.value === undefined ? '' : String(answerDraft.value)}
                            onChange={(event) => updateAnswer({
                              ...answerDraft,
                              value: event.target.value === '' ? null : Number(event.target.value),
                            })} />}
                        </Field>
                        <Field id="candidate-numerical-unit" label="Unit" hint="Use the unit shown or expected by the question.">
                          {(a) => <Input {...a} maxLength={80}
                            value={typeof answerDraft.unit === 'string' ? answerDraft.unit : ''}
                            onChange={(event) => updateAnswer({ ...answerDraft, unit: event.target.value })} />}
                        </Field>
                      </div>
                    )}
                    {questionType === 'MATCHING' && (
                      <div className="space-y-3">
                        {(optionGroups.leftItems ?? []).map((left) => (
                          <Field key={left.id} id={`matching-${left.id}`} label={left.text ?? 'Match this item'}>
                            {(a) => <Select {...a}
                              value={String(matchingPairs.find((pair) => pair.leftId === left.id)?.rightId ?? '')}
                              onChange={(event) => {
                                const pairs = matchingPairs
                                  .filter((pair) => pair.leftId !== left.id && pair.rightId !== event.target.value)
                                  .map((pair) => ({ leftId: String(pair.leftId), rightId: String(pair.rightId) }))
                                if (event.target.value) pairs.push({ leftId: left.id ?? '', rightId: event.target.value })
                                updateAnswer({ pairs })
                              }}>
                              <option value="">Choose a match</option>
                              {(optionGroups.rightItems ?? []).map((right) => (
                                <option key={right.id} value={right.id}>{right.text ?? 'Match'}</option>
                              ))}
                            </Select>}
                          </Field>
                        ))}
                      </div>
                    )}
                    {questionType === 'ORDERING' && (
                      <ol className="space-y-2">
                        {currentOrder.map((id, index) => {
                          const item = orderItems.find((value) => value.id === id)
                          return <li key={id} className="flex items-center justify-between gap-3 rounded-lg border border-line px-3 py-2 text-sm">
                            <span>{index + 1}. {item?.text ?? 'Item'}</span>
                            <span className="flex gap-2">
                              <Button type="button" variant="secondary" size="sm" disabled={index === 0}
                                aria-label={`Move item ${index + 1} up`} onClick={() => {
                                  const next = [...currentOrder]
                                  ;[next[index - 1], next[index]] = [next[index], next[index - 1]]
                                  updateAnswer({ order: next })
                                }}>Up</Button>
                              <Button type="button" variant="secondary" size="sm" disabled={index === currentOrder.length - 1}
                                aria-label={`Move item ${index + 1} down`} onClick={() => {
                                  const next = [...currentOrder]
                                  ;[next[index], next[index + 1]] = [next[index + 1], next[index]]
                                  updateAnswer({ order: next })
                                }}>Down</Button>
                            </span>
                          </li>
                        })}
                      </ol>
                    )}
                    {!['SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'TRUE_FALSE', 'SHORT_ANSWER', 'ESSAY',
                      'FILL_IN_THE_BLANK', 'MATCHING', 'ORDERING', 'NUMERICAL'].includes(questionType) && (
                      <p className="rounded-lg border border-line bg-surface-2 p-3 text-sm text-danger">This question type cannot be answered by this kiosk. Keep the attempt open and contact the invigilator.</p>
                    )}
                    {saveAnswer.isError && <p className="mt-3 text-sm text-danger">{saveAnswer.error.message}</p>}
                    {!saveAnswer.isError && <p role="status" className="mt-3 text-xs text-ink-3">{saveAnswer.isPending ? 'Saving answer…' : answerDirty ? 'Answer changed; saving shortly…' : savedAnswers[currentQuestion + 1] ? 'Answer saved on the school server.' : 'No answer saved yet.'}</p>}
                    <div className="mt-5 flex flex-wrap justify-between gap-2">
                      <Button variant="secondary" disabled={currentQuestion === 0} onClick={() => changeQuestion(currentQuestion - 1)}>Previous</Button>
                      <div className="flex gap-2">
                        <Button variant="secondary" loading={saveAnswer.isPending} disabled={!answerDirty} onClick={saveCurrentAnswer}>Save answer</Button>
                        {currentQuestion < questions.length - 1
                          ? <Button onClick={() => changeQuestion(currentQuestion + 1)}>Next</Button>
                          : <Button variant="danger" loading={submitAttempt.isPending} disabled={answerDirty || saveAnswer.isPending} onClick={() => {
                              if (window.confirm('Submit this attempt? Answers will be locked.')) submitAttempt.mutate()
                            }}>Submit attempt</Button>}
                      </div>
                    </div>
                  </div>
                )
              })()}
            </Card>
          )}

          {status === 'SUBMITTED_PENDING_RELEASE' && (
            <Card className="border-ok/40 p-5">
              <h2 className="font-semibold text-ink">Submission received</h2>
              <p className="mb-4 mt-1 text-sm text-ink-2">The server has confirmed the submission. Confirm secure release before allowing another candidate to use this kiosk.</p>
              {release.isError && <p role="alert" className="mb-3 text-sm text-danger">{release.error.message}</p>}
              <Button onClick={() => release.mutate()} loading={release.isPending}>Confirm secure release</Button>
            </Card>
          )}

          {status === 'RECOVERY_REQUIRED' && (
            <Card className="border-danger/40 p-5">
              <h2 className="font-semibold text-ink">Kiosk locked for recovery</h2>
              <p className="mt-1 text-sm text-ink-2">An administrator must verify the candidate in person before this computer can be reassigned.</p>
            </Card>
          )}

          {status === 'RESERVED' && (
            <EmptyState title="Waiting for candidate code" description="The invigilator has reserved this kiosk. Ask them to issue the one-time candidate access code." />
          )}
        </div>
      )}
    </main>
  )
}
