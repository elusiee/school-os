import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ShieldCheck } from 'lucide-react'
import { ApiError } from '@/lib/api/errors'
import {
  assessmentKioskHeartbeat, enrollAssessmentKiosk, redeemKioskCandidateCredential,
  confirmAssessmentKioskRelease,
} from '@/lib/api/assessment-devices'
import {
  startAssessmentAttempt, submitAssessmentAttempt,
  saveAssessmentAttemptAnswer,
  type AssessmentAttempt,
} from '@/lib/api/assessment-attempts'
import { createAttemptClock } from '@/features/academics/cbt/attempt-clock'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const HEARTBEAT_INTERVAL = 15_000
const displayStatus = (status?: string) => (status ?? 'unknown').replaceAll('_', ' ').toLowerCase()

export function AssessmentDeviceKioskPage() {
  const queryClient = useQueryClient()
  const [enrollmentCode, setEnrollmentCode] = useState('')
  const [candidateCode, setCandidateCode] = useState('')
  const [activeCandidate, setActiveCandidate] = useState<{ candidateId: string; sessionId: string; expiresAt: string } | null>(null)
  const [attempt, setAttempt] = useState<AssessmentAttempt | null>(null)
  const [submitted, setSubmitted] = useState(false)
  const [currentQuestion, setCurrentQuestion] = useState(0)
  const [answerDraft, setAnswerDraft] = useState<Record<string, unknown>>({})
  const [answerSyncVersion, setAnswerSyncVersion] = useState(0)

  const heartbeat = useQuery({
    queryKey: ['assessment-device-kiosk-heartbeat'],
    queryFn: assessmentKioskHeartbeat,
    refetchInterval: HEARTBEAT_INTERVAL,
    retry: false,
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
      await queryClient.invalidateQueries({ queryKey: ['assessment-device-kiosk-heartbeat'] })
      startAttempt.mutate(access.sessionId)
    },
  })
  const release = useMutation({
    mutationFn: confirmAssessmentKioskRelease,
    onSuccess: async () => {
      setActiveCandidate(null)
      await queryClient.invalidateQueries({ queryKey: ['assessment-device-kiosk-heartbeat'] })
    },
  })
  const startAttempt = useMutation({
    mutationFn: (sessionId: string) => startAssessmentAttempt(sessionId),
    onSuccess: (value) => setAttempt(value),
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
    mutationFn: () => {
      if (!attempt || !paper) throw new Error('No active examination.')
      const question = paper.sections?.flatMap((section) => section.questions ?? []).at(currentQuestion)
      if (!question) throw new Error('This question is unavailable.')
      return saveAssessmentAttemptAnswer(attempt.attemptId, {
        questionNumber: currentQuestion + 1,
        questionVersionId: String(question.questionVersionId),
        answer: answerDraft,
        syncVersion: answerSyncVersion,
        clientUpdatedAt: new Date().toISOString(),
      })
      useEffect(() => {
        if (!attempt || !paper || submitted || Object.keys(answerDraft).length === 0) return
        const timeout = window.setTimeout(() => saveAnswer.mutate(), 1500)
        return () => window.clearTimeout(timeout)
      }, [answerDraft, attempt, paper, submitted])
    },
    onSuccess: (saved) => {
      setAnswerSyncVersion(saved.syncVersion)
    },
  })

  const notEnrolled = heartbeat.error instanceof ApiError && heartbeat.error.status === 401
  const unexpectedError = heartbeat.isError && !notEnrolled
  const status = heartbeat.data?.status
  const remainingSeconds = attempt
    ? createAttemptClock({ serverNow: attempt.serverNow, deadlineAt: attempt.deadlineAt }).remainingSeconds()
    : null
  const paper = attempt ? (() => {
    try { return JSON.parse(attempt.paperJson) as { sections?: Array<{ title?: string; questions?: Array<Record<string, unknown>> }> } }
    catch { return null }
  })() : null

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
                const options = Array.isArray(question.options) ? question.options as Array<{ id?: string; text?: string }> : []
                const questionType = String(question.questionType ?? '')
                return (
                  <div>
                    <p className="mb-2 text-xs font-medium uppercase tracking-wide text-ink-3">Question {currentQuestion + 1} of {questions.length}</p>
                    <h3 className="mb-4 text-base font-semibold text-ink">{promptText || 'Question'}</h3>
                    {questionType === 'SINGLE_CHOICE' && (
                      <div className="space-y-2">
                        {options.map((option) => (
                          <label key={option.id} className="flex cursor-pointer items-center gap-2 rounded-lg border border-line px-3 py-2 text-sm text-ink">
                            <input
                              type="radio"
                              name={`question-${currentQuestion}`}
                              checked={answerDraft.optionId === option.id}
                              onChange={() => setAnswerDraft({ optionId: option.id })}
                              className="h-4 w-4"
                            />
                            {option.text ?? 'Option'}
                          </label>
                        ))}
                      </div>
                    )}
                    {questionType === 'TRUE_FALSE' && (
                      <div className="flex gap-2">
                        {[true, false].map((value) => (
                          <label key={String(value)} className="flex cursor-pointer items-center gap-2 rounded-lg border border-line px-3 py-2 text-sm text-ink">
                            <input type="radio" name={`question-${currentQuestion}`} checked={answerDraft.value === value} onChange={() => setAnswerDraft({ value })} />
                            {value ? 'True' : 'False'}
                          </label>
                        ))}
                      </div>
                    )}
                    {questionType === 'SHORT_ANSWER' && (
                      <Field id="candidate-short-answer" label="Answer">
                        {(a) => <Input {...a} value={typeof answerDraft.text === 'string' ? answerDraft.text : ''} onChange={(event) => setAnswerDraft({ text: event.target.value })} />}
                      </Field>
                    )}
                    {questionType !== 'SINGLE_CHOICE' && questionType !== 'TRUE_FALSE' && questionType !== 'SHORT_ANSWER' && (
                      <p className="rounded-lg border border-line bg-surface-2 p-3 text-sm text-ink-2">This question type requires the manual-review response interface.</p>
                    )}
                    {saveAnswer.isError && <p className="mt-3 text-sm text-danger">{saveAnswer.error.message}</p>}
                    <div className="mt-5 flex flex-wrap justify-between gap-2">
                      <Button variant="secondary" disabled={currentQuestion === 0} onClick={() => setCurrentQuestion((value) => value - 1)}>Previous</Button>
                      <div className="flex gap-2">
                        <Button variant="secondary" loading={saveAnswer.isPending} onClick={() => saveAnswer.mutate()}>Save answer</Button>
                        {currentQuestion < questions.length - 1
                          ? <Button onClick={() => { setAnswerDraft({}); setAnswerSyncVersion(0); setCurrentQuestion((value) => value + 1) }}>Next</Button>
                          : <Button variant="danger" loading={submitAttempt.isPending} onClick={() => {
                              if (window.confirm('Submit this attempt? Answers will be locked.')) submitAttempt.mutate()
                            }}>Submit attempt</Button>}
                      </div>
                    </div>
                  </div>
                )
              })()}
            </Card>
          )}

          {status === 'IN_USE' && !activeCandidate && (
            <Card className="border-brand/40 p-5">
              <h2 className="font-semibold text-ink">A candidate session is active</h2>
              <p className="mt-1 text-sm text-ink-2">This kiosk remains locked to its current candidate until the attempt is submitted and the server confirms release.</p>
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
