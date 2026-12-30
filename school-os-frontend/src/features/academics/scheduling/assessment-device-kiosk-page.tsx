import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ShieldCheck } from 'lucide-react'
import { ApiError } from '@/lib/api/errors'
import {
  assessmentKioskHeartbeat, enrollAssessmentKiosk, redeemKioskCandidateCredential,
  prepareAssessmentKioskRelease, confirmAssessmentKioskCleanup, rescopeAssessmentKioskCredentials,
} from '@/lib/api/assessment-devices'
import {
  resumeAssessmentAttempt, startAssessmentAttempt, startPracticeAssessmentAttempt, submitAssessmentAttempt,
  saveAssessmentAttemptAnswer, navigateAssessmentAttempt, recordAssessmentAttemptEvent,
  type AssessmentAttempt, type AssessmentAttemptResume,
} from '@/lib/api/assessment-attempts'
import { createAttemptClock } from '@/features/academics/cbt/attempt-clock'
import {
  clearBufferedAnswers, readBufferedAnswers, removeBufferedAnswerIfMatches,
  writeBufferedAnswer, type AttemptBufferContext, type BufferedAnswer,
} from '@/features/academics/cbt/attempt-answer-buffer'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Modal } from '@/components/ui/dialog'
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
  const [practiceMode, setPracticeMode] = useState(false)
  const [activeCandidate, setActiveCandidate] = useState<{
    candidateId: string
    sessionId: string
    expiresAt: string
    isPractice: boolean
  } | null>(null)
  const [attempt, setAttempt] = useState<AssessmentAttempt | null>(null)
  const [submitConfirmationOpen, setSubmitConfirmationOpen] = useState(false)
  const [submitted, setSubmitted] = useState(false)
  const [currentQuestion, setCurrentQuestion] = useState(0)
  const [answerDraft, setAnswerDraft] = useState<Record<string, unknown>>({})
  const [savedAnswers, setSavedAnswers] = useState<Record<number, SavedAnswer>>({})
  const [answerDirty, setAnswerDirty] = useState(false)
  const [bufferedAnswers, setBufferedAnswers] = useState<BufferedAnswer[]>([])
  const [bufferError, setBufferError] = useState('')
  const [eventError, setEventError] = useState('')
  const [online, setOnline] = useState(() => typeof navigator === 'undefined' || navigator.onLine)
  const [navigating, setNavigating] = useState(false)
  const [autoSavePaused, setAutoSavePaused] = useState(false)
  const [bufferSyncReady, setBufferSyncReady] = useState(false)
  const [bufferSyncing, setBufferSyncing] = useState(false)
  const [clockTick, setClockTick] = useState(0)
  const syncingBuffer = useRef(false)
  const consecutiveSyncFailures = useRef(0)
  const autoSubmitTriggered = useRef(false)
  const freshStartPending = useRef(false)
  const recoveryStartLeaseId = useRef<string | null>(null)
  const automaticReleaseAttemptId = useRef<string | null>(null)

  const heartbeat = useQuery({
    queryKey: ['assessment-device-kiosk-heartbeat'],
    queryFn: assessmentKioskHeartbeat,
    refetchInterval: HEARTBEAT_INTERVAL,
    retry: false,
  })
  const bufferContext: AttemptBufferContext | null = attempt && heartbeat.data?.computerId
    ? {
        attemptId: attempt.attemptId,
        candidateId: attempt.candidateId,
        sessionId: attempt.sessionId,
        computerId: heartbeat.data.computerId,
        deadlineAt: attempt.deadlineAt,
      }
    : null
  const resumeAttempt = useQuery<AssessmentAttemptResume>({
    queryKey: ['assessment-attempt-resume'],
    queryFn: async () => {
      await rescopeAssessmentKioskCredentials()
      return resumeAssessmentAttempt()
    },
    enabled: heartbeat.data?.leaseStatus === 'IN_USE'
      && heartbeat.data.attemptStatus === 'IN_PROGRESS'
      && !heartbeat.data.recoveryRequired
      && !attempt && !activeCandidate && !freshStartPending.current,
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
    mutationFn: () => redeemKioskCandidateCredential(candidateCode.trim(), practiceMode),
    onError: () => {
      freshStartPending.current = false
    },
    onSuccess: async (access) => {
      setCandidateCode('')
      setActiveCandidate({ ...access, isPractice: access.practiceMode })
      setAttempt(null)
      setSavedAnswers({})
      setCurrentQuestion(0)
      setAnswerDraft({})
      setAnswerDirty(false)
      setSubmitted(false)
      try { clearBufferedAnswers() } catch (error) {
        setBufferError(error instanceof Error ? error.message : 'The temporary answer buffer could not be cleared.')
      }
      setBufferedAnswers([])
      queryClient.removeQueries({ queryKey: ['assessment-attempt-resume'] })
      if (practiceMode) startPracticeAttempt.mutate(access.sessionId)
      else startAttempt.mutate(access.sessionId)
      await queryClient.invalidateQueries({ queryKey: ['assessment-device-kiosk-heartbeat'] })
    },
  })
  const release = useMutation({
    mutationFn: prepareAssessmentKioskRelease,
    onSuccess: async (prepared) => {
      try { clearBufferedAnswers() } catch (error) {
        setBufferError(error instanceof Error ? error.message : 'The temporary answer buffer could not be cleared.')
      }
      setBufferedAnswers([])
      setActiveCandidate(null)
      freshStartPending.current = false
      setAttempt(null)
      setSavedAnswers({})
      setCurrentQuestion(0)
      setAnswerDraft({})
      setAnswerDirty(false)
      setSubmitted(false)
      queryClient.removeQueries({ queryKey: ['assessment-attempt-resume'] })
      try {
        await confirmAssessmentKioskCleanup(prepared.cleanupNonce, prepared.attemptId)
      } catch (error) {
        setBufferError(error instanceof Error
          ? `Candidate data was cleared locally, but secure release could not be confirmed: ${error.message}`
          : 'Candidate data was cleared locally, but secure release could not be confirmed.')
        throw error
      }
      await queryClient.invalidateQueries({ queryKey: ['assessment-device-kiosk-heartbeat'] })
    },
    onError: async () => {
      await queryClient.invalidateQueries({ queryKey: ['assessment-device-kiosk-heartbeat'] })
    },
  })
  const requestAutomaticRelease = useCallback((attemptId?: string | null, retry = false) => {
    if (!attemptId || (!retry && automaticReleaseAttemptId.current === attemptId)) return
    automaticReleaseAttemptId.current = attemptId
    release.mutate()
  }, [release.mutate])
  const startAttempt = useMutation({
    mutationFn: async (sessionId: string) => {
      await rescopeAssessmentKioskCredentials()
      return startAssessmentAttempt(sessionId)
    },
    onSuccess: (value) => {
      freshStartPending.current = false
      autoSubmitTriggered.current = false
      setAttempt(value)
      setSavedAnswers({})
      setCurrentQuestion(0)
      setAnswerDraft({})
      setAnswerDirty(false)
      setSubmitted(false)
    },
    onError: () => {
      freshStartPending.current = false
    },
  })
  const startPracticeAttempt = useMutation({
    mutationFn: async (sessionId: string) => {
      await rescopeAssessmentKioskCredentials()
      return startPracticeAssessmentAttempt(sessionId)
    },
    onSuccess: (value) => {
      freshStartPending.current = false
      autoSubmitTriggered.current = false
      setAttempt(value)
      setSavedAnswers({})
      setCurrentQuestion(0)
      setAnswerDraft({})
      setAnswerDirty(false)
      setSubmitted(false)
    },
    onError: () => {
      freshStartPending.current = false
    },
  })
  const submitAttempt = useMutation({
    mutationFn: () => {
      if (!attempt) throw new Error('No active attempt.')
      return submitAssessmentAttempt(attempt.attemptId)
    },
    onSuccess: async () => {
      setSubmitted(true)
      try { clearBufferedAnswers() } catch (error) {
        setBufferError(error instanceof Error ? error.message : 'The temporary answer buffer could not be cleared.')
      }
      setBufferedAnswers([])
      requestAutomaticRelease(attempt?.attemptId)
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
      consecutiveSyncFailures.current = 0
      setAutoSavePaused(false)
      if (bufferContext) {
        try {
          removeBufferedAnswerIfMatches(
            bufferContext, saved.questionNumber, input.answer, input.syncVersion,
          )
          setBufferedAnswers(readBufferedAnswers(bufferContext))
          setBufferError('')
        } catch (error) {
          setBufferError(error instanceof Error ? error.message : 'The temporary answer buffer could not be updated.')
        }
      }
    },
    onError: (error) => {
      setAutoSavePaused(true)
      consecutiveSyncFailures.current += 1
      if (consecutiveSyncFailures.current === 3 && attempt) {
        void recordAssessmentAttemptEvent(attempt.attemptId, 'SYNC_FAILURE_THRESHOLD')
          .catch(() => setEventError('Repeated synchronization failures could not be recorded for staff review.'))
      }
      const locallyBuffered = bufferedAnswers.some((value) => value.questionNumber === currentQuestion + 1)
      setBufferError((current) => current || (locallyBuffered
        ? 'Answer synchronization failed. It remains stored temporarily on this kiosk.'
        : 'Answer synchronization failed. Do not refresh this page until the answer is confirmed saved.'))
    },
  })

  useEffect(() => {
    const lease = heartbeat.data
    if (lease?.leaseStatus !== 'CREDENTIAL_REDEEMED'
        || lease.recoveryRequired
        || !lease.leaseId
        || !lease.sessionId
        || lease.practiceMode == null
        || attempt
        || activeCandidate
        || freshStartPending.current
        || recoveryStartLeaseId.current === lease.leaseId) return

    recoveryStartLeaseId.current = lease.leaseId
    freshStartPending.current = true
    if (lease.practiceMode) startPracticeAttempt.mutate(lease.sessionId)
    else startAttempt.mutate(lease.sessionId)
  }, [
    activeCandidate,
    attempt,
    heartbeat.data?.leaseId,
    heartbeat.data?.leaseStatus,
    heartbeat.data?.practiceMode,
    heartbeat.data?.recoveryRequired,
    heartbeat.data?.sessionId,
    startAttempt,
    startPracticeAttempt,
  ])

  const notEnrolled = heartbeat.error instanceof ApiError && heartbeat.error.status === 401
  const unexpectedError = heartbeat.isError && !notEnrolled
  const status = heartbeat.data?.status
  const canEnterCandidateCode = !heartbeat.data?.recoveryRequired
    && (status === 'AVAILABLE'
      || (status === 'RESERVED' && heartbeat.data?.leaseStatus === 'CREDENTIAL_ISSUED'))
  useEffect(() => {
    if (heartbeat.data?.leaseStatus === 'SUBMITTED_PENDING_RELEASE') {
      requestAutomaticRelease(heartbeat.data.attemptId)
    }
  }, [heartbeat.data?.attemptId, heartbeat.data?.leaseStatus, requestAutomaticRelease])
  const attemptClock = useMemo(() => attempt
    ? createAttemptClock({ serverNow: attempt.serverNow, deadlineAt: attempt.deadlineAt })
    : null, [attempt?.serverNow, attempt?.deadlineAt])
  const remainingSeconds = attemptClock ? attemptClock.remainingSeconds() : null
  const paper = useMemo(() => {
    if (!attempt) return null
    try { return JSON.parse(attempt.paperJson) as { sections?: Array<{ title?: string; questions?: Array<Record<string, unknown>> }> } }
    catch { return null }
  }, [attempt])
  const questions = useMemo(
    () => paper?.sections?.flatMap((section) => section.questions ?? []) ?? [],
    [paper],
  )
  const recordEvent = useCallback((eventType: string) => {
    if (!attempt) return
    void recordAssessmentAttemptEvent(attempt.attemptId, eventType).catch((error: unknown) => {
      setEventError(error instanceof Error ? error.message : 'A device status event could not be sent.')
    })
  }, [attempt])

  useEffect(() => {
    const timer = window.setInterval(() => setClockTick((value) => value + 1), 1000)
    return () => window.clearInterval(timer)
  }, [])

  useEffect(() => {
    const onOnline = () => {
      setOnline(true)
      setEventError('')
      setBufferSyncReady(true)
      if (attempt) void recordEvent('CONNECTIVITY_RESTORED')
    }
    const onOffline = () => {
      setOnline(false)
      if (attempt) void recordEvent('CONNECTIVITY_LOST')
    }
    const onVisibility = () => {
      if (attempt) void recordEvent(document.visibilityState === 'hidden' ? 'TAB_HIDDEN' : 'TAB_VISIBLE')
    }
    const onBlur = () => { if (attempt) void recordEvent('WINDOW_BLURRED') }
    const onFocus = () => { if (attempt) void recordEvent('WINDOW_FOCUSED') }
    window.addEventListener('online', onOnline)
    window.addEventListener('offline', onOffline)
    window.addEventListener('blur', onBlur)
    window.addEventListener('focus', onFocus)
    document.addEventListener('visibilitychange', onVisibility)
    return () => {
      window.removeEventListener('online', onOnline)
      window.removeEventListener('offline', onOffline)
      window.removeEventListener('blur', onBlur)
      window.removeEventListener('focus', onFocus)
      document.removeEventListener('visibilitychange', onVisibility)
    }
  }, [attempt])

  useEffect(() => {
    if (resumeAttempt.isError) {
      return
    }
    if (!resumeAttempt.data) return
    const restored = Object.fromEntries(resumeAttempt.data.answers.map((answer) => [
      answer.questionNumber,
      { answer: answer.answer, syncVersion: answer.syncVersion },
    ])) as Record<number, SavedAnswer>
    setAttempt(resumeAttempt.data.attempt)
    setSavedAnswers(restored)
    setCurrentQuestion(Math.max(0, resumeAttempt.data.attempt.currentQuestionNumber - 1))
    setAnswerDraft(restored[resumeAttempt.data.attempt.currentQuestionNumber]?.answer ?? {})
    setAnswerDirty(false)
    setSubmitted(resumeAttempt.data.attempt.status !== 'IN_PROGRESS')
    if (resumeAttempt.data.attempt.status !== 'IN_PROGRESS') {
      try { clearBufferedAnswers() } catch (error) {
        setBufferError(error instanceof Error ? error.message : 'The temporary answer buffer could not be cleared.')
      }
    } else {
      setBufferSyncReady(true)
      void recordAssessmentAttemptEvent(resumeAttempt.data.attempt.attemptId, 'ATTEMPT_RESUMED')
        .catch((error: unknown) => setEventError(
          error instanceof Error ? error.message : 'Attempt recovery could not be recorded for staff review.',
        ))
    }
  }, [resumeAttempt.data, resumeAttempt.error, resumeAttempt.isError])

  const resumeErrorMessage = resumeAttempt.error instanceof ApiError && resumeAttempt.error.status === 401
    ? 'The device or candidate credentials were not accepted. Saved answers have not been cleared. Keep this computer assigned, retry, or contact the invigilator.'
    : resumeAttempt.error instanceof Error
      ? resumeAttempt.error.message
      : 'The attempt could not be restored. Saved answers have not been cleared.'

  useEffect(() => {
    if (!bufferContext || !attempt) return
    try {
      const localAnswers = readBufferedAnswers(bufferContext)
      setBufferedAnswers(localAnswers)
      setBufferError('')
      setBufferSyncReady(true)
      const questionNumber = attempt.currentQuestionNumber
      const localDraft = localAnswers.find((value) => value.questionNumber === questionNumber)
      const serverAnswer = savedAnswers[questionNumber]
      if (localDraft && (!serverAnswer || localDraft.syncVersion >= serverAnswer.syncVersion)) {
        setCurrentQuestion(Math.max(0, questionNumber - 1))
        setAnswerDraft(localDraft.answer)
        setAnswerDirty(true)
      }
    } catch (error) {
      setBufferError(error instanceof Error ? error.message : 'The temporary answer buffer could not be read.')
    }
  }, [bufferContext?.attemptId, bufferContext?.candidateId, bufferContext?.sessionId,
    bufferContext?.computerId, bufferContext?.deadlineAt, attempt?.currentQuestionNumber, savedAnswers])

  useEffect(() => {
    if (submitted || attempt?.status === 'SUBMITTED' || attempt?.status === 'AUTO_SUBMITTED'
        || status === 'AVAILABLE' || status === 'SUBMITTED_PENDING_RELEASE') {
      try { clearBufferedAnswers() } catch (error) {
        setBufferError(error instanceof Error ? error.message : 'The temporary answer buffer could not be cleared.')
      }
      setBufferedAnswers([])
    }
  }, [attempt?.status, status, submitted])

  useEffect(() => {
    if (remainingSeconds !== 0 || !attempt || attempt.status !== 'IN_PROGRESS'
        || autoSubmitTriggered.current) return
    autoSubmitTriggered.current = true
    submitAttempt.mutate()
  }, [attempt, remainingSeconds, clockTick])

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

  const confirmSubmission = () => {
    submitAttempt.mutate(undefined, {
      onSuccess: () => setSubmitConfirmationOpen(false),
    })
  }

  useEffect(() => {
    if (!attempt || !paper || submitted || !answerDirty || saveAnswer.isPending || autoSavePaused
        || bufferSyncReady || bufferSyncing
        || bufferedAnswers.some((value) => value.questionNumber === currentQuestion + 1)) return
    const timeout = window.setTimeout(saveCurrentAnswer, 1500)
    return () => window.clearTimeout(timeout)
  }, [answerDirty, attempt, autoSavePaused, bufferSyncReady, bufferSyncing, bufferedAnswers,
    currentQuestion, paper, saveAnswer.isPending, saveCurrentAnswer, submitted])

  const reconcileBufferedAnswers = useCallback(async () => {
    if (!bufferSyncReady || !bufferContext || !attempt || !online
        || attempt.status !== 'IN_PROGRESS' || syncingBuffer.current) return
    let pending: BufferedAnswer[]
    try {
      pending = readBufferedAnswers(bufferContext)
    } catch (error) {
      setBufferError(error instanceof Error ? error.message : 'The temporary answer buffer could not be read.')
      setBufferSyncReady(false)
      return
    }
    if (pending.length === 0) {
      setBufferedAnswers([])
      setBufferSyncReady(false)
      return
    }
    syncingBuffer.current = true
    setBufferSyncReady(false)
    setBufferSyncing(true)
    for (const buffered of pending) {
      try {
        const saved = await saveAssessmentAttemptAnswer(attempt.attemptId, {
          questionNumber: buffered.questionNumber,
          questionVersionId: buffered.questionVersionId,
          answer: buffered.answer,
          syncVersion: buffered.syncVersion,
          clientUpdatedAt: new Date(buffered.updatedAt).toISOString(),
        })
        setSavedAnswers((current) => ({
          ...current,
          [saved.questionNumber]: { answer: saved.answer, syncVersion: saved.syncVersion },
        }))
        if (saved.questionNumber === currentQuestion + 1
            && JSON.stringify(answerDraft) === JSON.stringify(buffered.answer)) {
          setAnswerDirty(false)
        }
        removeBufferedAnswerIfMatches(
          bufferContext, saved.questionNumber, buffered.answer, buffered.syncVersion,
        )
        setBufferedAnswers(readBufferedAnswers(bufferContext))
        setBufferError('')
        consecutiveSyncFailures.current = 0
      } catch (error) {
        if (error instanceof ApiError && error.status === 409) {
          try {
            const latest = await resumeAssessmentAttempt()
            const serverAnswer = latest.answers.find((value) => value.questionNumber === buffered.questionNumber)
            setAttempt(latest.attempt)
            setSavedAnswers(Object.fromEntries(latest.answers.map((value) => [
              value.questionNumber,
              { answer: value.answer, syncVersion: value.syncVersion },
            ])))
            if (serverAnswer && JSON.stringify(serverAnswer.answer) === JSON.stringify(buffered.answer)
                && serverAnswer.syncVersion === buffered.syncVersion + 1) {
              removeBufferedAnswerIfMatches(
                bufferContext, buffered.questionNumber, buffered.answer, buffered.syncVersion,
              )
              setBufferedAnswers(readBufferedAnswers(bufferContext))
              continue
            }
            setBufferError('A newer server answer conflicts with this local answer. The server answer was kept; contact the invigilator before replacing it.')
          } catch {
            setBufferError('Answer synchronization conflicted and the server state could not be refreshed. The local answer remains buffered.')
          }
        } else {
          consecutiveSyncFailures.current += 1
          if (consecutiveSyncFailures.current === 3) void recordEvent('SYNC_FAILURE_THRESHOLD')
          setBufferError('Could not confirm a buffered answer with the school server. It remains stored temporarily on this kiosk.')
        }
        break
      }
    }
    syncingBuffer.current = false
    setBufferSyncing(false)
    try { setBufferedAnswers(readBufferedAnswers(bufferContext)) } catch (error) {
      setBufferError(error instanceof Error ? error.message : 'The temporary answer buffer could not be updated.')
    }
  }, [answerDraft, attempt, bufferContext, bufferSyncReady, currentQuestion, online, recordEvent])

  useEffect(() => {
    void reconcileBufferedAnswers()
  }, [reconcileBufferedAnswers])

  const changeQuestion = useCallback(async (next: number) => {
    if (!attempt || navigating || next < 0 || next >= questions.length) return
    const questionNumber = next + 1
    setNavigating(true)
    try {
      const updated = await navigateAssessmentAttempt(attempt.attemptId, questionNumber)
      setAttempt(updated)
      setCurrentQuestion(next)
      const local = bufferContext
        ? readBufferedAnswers(bufferContext).find((value) => value.questionNumber === questionNumber)
        : undefined
      setAnswerDraft(local?.answer ?? savedAnswers[questionNumber]?.answer ?? {})
      setAnswerDirty(false)
      setBufferSyncReady(true)
      setBufferError('')
    } catch (error) {
      setEventError(error instanceof Error ? error.message : 'The requested question could not be opened.')
    } finally {
      setNavigating(false)
    }
  }, [attempt, bufferContext, navigating, questions.length, savedAnswers])

  const updateAnswer = (next: Record<string, unknown>, question?: Record<string, unknown>) => {
    setAnswerDraft(next)
    setAnswerDirty(true)
    setAutoSavePaused(false)
    if (!attempt || !bufferContext || !question) return
    try {
      writeBufferedAnswer(bufferContext, {
        questionNumber: currentQuestion + 1,
        questionVersionId: String(question.questionVersionId),
        answer: next,
        syncVersion: savedAnswers[currentQuestion + 1]?.syncVersion ?? 0,
      })
      setBufferedAnswers(readBufferedAnswers(bufferContext))
      setBufferError('')
    } catch (error) {
      setBufferError(error instanceof Error
        ? `${error.message} This answer may not survive a page refresh until it reaches the server.`
        : 'The answer could not be stored temporarily; do not refresh this page.')
    }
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

          {canEnterCandidateCode && (
            <Card className="p-5">
              <h2 className="font-semibold text-ink">Candidate sign-in</h2>
              <p className="mb-4 mt-1 text-sm text-ink-2">
                Enter the six-character single-use code issued by the invigilator. Codes expire after five minutes.
              </p>
              <form onSubmit={(event) => {
                event.preventDefault()
                freshStartPending.current = true
                redeem.mutate()
              }} className="space-y-4">
                <Field id="kiosk-candidate-code" label="Candidate access code" required>
                {(a) => <Input {...a} value={candidateCode} onChange={(event) => setCandidateCode(event.target.value)} autoComplete="off" autoCapitalize="characters" inputMode="text" maxLength={43} placeholder="K7M4PX" />}
                </Field>
                <label className="flex items-center gap-2 text-sm text-ink">
                  <input type="checkbox" checked={practiceMode} onChange={(event) => setPracticeMode(event.target.checked)} />
                  Start practice mode (no official attempt or score transfer)
                </label>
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
              {(startAttempt.isPending || startPracticeAttempt.isPending) && <p className="mt-3 text-sm text-ink-2">Loading the server-authoritative attempt…</p>}
              {startAttempt.isError && <p className="mt-3 text-sm text-danger">{startAttempt.error.message}</p>}
              {startPracticeAttempt.isError && <p className="mt-3 text-sm text-danger">{startPracticeAttempt.error.message}</p>}
              {(startAttempt.isError || startPracticeAttempt.isError) && (
                <Button className="mt-3" variant="secondary" onClick={() => {
                  if (activeCandidate.isPractice) startPracticeAttempt.mutate(activeCandidate.sessionId)
                  else startAttempt.mutate(activeCandidate.sessionId)
                }}>
                  Retry opening examination
                </Button>
              )}
            </Card>
          )}

          {status === 'IN_USE' && !attempt
              && heartbeat.data.leaseStatus === 'IN_USE'
              && heartbeat.data.attemptStatus === 'IN_PROGRESS'
              && !heartbeat.data.recoveryRequired && (
            <Card className="border-brand/40 p-5">
              <h2 className="font-semibold text-ink">Restoring your active examination</h2>
              <p className="mt-1 text-sm text-ink-2">Saved answers and the server deadline are being restored. Keep this computer assigned to you.</p>
              {resumeAttempt.isPending && <p role="status" className="mt-3 text-sm text-ink-2">Loading saved attempt…</p>}
              {resumeAttempt.isError && <p role="alert" className="mt-3 text-sm text-danger">{resumeErrorMessage}</p>}
              {resumeAttempt.isError && <Button className="mt-3" variant="secondary" onClick={() => resumeAttempt.refetch()}>Retry restore</Button>}
            </Card>
          )}

          {heartbeat.data.recoveryRequired && (
            <Card role="alert" className="border-danger/40 p-5">
              <h2 className="font-semibold text-danger">Assignment recovery required</h2>
              <p className="mt-1 text-sm text-ink-2">
                {heartbeat.data.recoveryMessage
                  ?? 'The assignment and attempt records do not match. Keep the device assigned and contact an assessment administrator.'}
              </p>
            </Card>
          )}

          {heartbeat.data.leaseStatus === 'CREDENTIAL_REDEEMED'
              && !heartbeat.data.recoveryRequired && !attempt && !activeCandidate
              && heartbeat.data.sessionId && heartbeat.data.practiceMode != null && (
            <Card className="border-brand/40 p-5">
              <h2 className="font-semibold text-ink">Starting your redeemed assignment</h2>
              <p className="mt-1 text-sm text-ink-2">
                The saved assessment mode is being checked with the school server. Keep this computer assigned.
              </p>
              {(startAttempt.isPending || startPracticeAttempt.isPending) && (
                <p role="status" className="mt-3 text-sm text-ink-2">Opening the existing assignment…</p>
              )}
              {(startAttempt.isError || startPracticeAttempt.isError) && (
                <>
                  <p role="alert" className="mt-3 text-sm text-danger">
                    {(startAttempt.error ?? startPracticeAttempt.error)?.message}
                  </p>
                  <Button className="mt-3" variant="secondary" onClick={() => {
                    const sessionId = heartbeat.data.sessionId
                    if (!sessionId) return
                    freshStartPending.current = true
                    if (heartbeat.data.practiceMode) startPracticeAttempt.mutate(sessionId)
                    else startAttempt.mutate(sessionId)
                  }}>
                    Retry opening assignment
                  </Button>
                </>
              )}
            </Card>
          )}

          {attempt && paper && (
            <Card className="p-5">
              <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
                <div>
                  <h2 className="font-semibold text-ink">Examination attempt</h2>
                  <p className="text-sm text-ink-2">Attempt {attempt.attemptNumber} · {attempt.attemptsRemaining} permitted attempt{attempt.attemptsRemaining === 1 ? '' : 's'} remaining · {attempt.navigationMode.toLowerCase()} navigation</p>
                </div>
                <Badge tone={remainingSeconds !== null && remainingSeconds < 300 ? 'danger' : 'brand'}>
                  {remainingSeconds === null ? 'Synchronising' : `${Math.floor(remainingSeconds / 60)}:${String(remainingSeconds % 60).padStart(2, '0')}`}
                </Badge>
              </div>
              <div className="mb-4 flex flex-wrap items-center gap-2 text-sm">
                <Badge tone={online ? 'ok' : 'warn'}>{online ? 'Connected' : 'Offline'}</Badge>
                {bufferSyncing && <span role="status" className="text-ink-2">Reconciling temporary answers with the school server…</span>}
                {!online && <span className="text-warn">Changes are not server-confirmed while offline.</span>}
              </div>
              {bufferError && <p role="alert" className="mb-3 text-sm text-danger">{bufferError}</p>}
              {eventError && <p role="status" className="mb-3 text-xs text-ink-3">{eventError}</p>}
              {submitted ? (
                <EmptyState title="Attempt submitted" description="Your answers are locked. Candidate data is being cleared and the kiosk will release automatically." />
              ) : (() => {
                const question = questions[currentQuestion]
                if (!question) return <EmptyState title="No attempt questions" description="The published candidate paper contains no visible questions." />
                const prompt = question.prompt as { blocks?: Array<{ type?: string; text?: string; latex?: string }> } | undefined
                const promptText = (prompt?.blocks ?? []).map((block) => block.text ?? block.latex ?? '').filter(Boolean).join(' ')
                const promptContent = (prompt?.blocks ?? []).map((block, index) => (
                  block.type === 'equation'
                    ? <span key={index} className="font-mono" aria-label="Mathematical notation">{block.latex ?? ''}</span>
                    : <span key={index}>{block.text ?? block.latex ?? ''}</span>
                ))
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
                const currentBuffered = bufferedAnswers.some((value) => value.questionNumber === currentQuestion + 1)
                return (
                  <div>
                    <p className="mb-2 text-xs font-medium uppercase tracking-wide text-ink-3">Question {currentQuestion + 1} of {questions.length}</p>
                    {attempt.navigationMode === 'FREE' && (
                      <nav aria-label="Question navigation" className="mb-4 flex flex-wrap gap-2">
                        {questions.map((_, index) => (
                          <Button key={index} size="sm" variant={currentQuestion === index ? 'primary' : 'secondary'}
                            aria-current={currentQuestion === index ? 'step' : undefined}
                            disabled={navigating} onClick={() => void changeQuestion(index)}>
                            {index + 1}
                          </Button>
                        ))}
                      </nav>
                    )}
                    {questionType === 'FILL_IN_THE_BLANK'
                      ? <div className="mb-4 flex flex-wrap items-center gap-2 text-base font-semibold text-ink">
                          {promptParts.map((part, index) => {
                            const blankId = part.match(/^\{\{([0-9a-fA-F-]{36})\}\}$/)?.[1]
                            if (!blankId) return <span key={index}>{part}</span>
                            return <label key={blankId} className="inline-flex items-center gap-1">
                              <span className="sr-only">Blank answer</span>
                              <Input className="w-40" value={typeof blankValues[blankId] === 'string' ? blankValues[blankId] as string : ''}
                                onChange={(event) => updateAnswer({ ...answerDraft, blanks: { ...blankValues, [blankId]: event.target.value } }, question)} />
                            </label>
                          })}
                        </div>
                      : <div className="mb-4 text-base font-semibold text-ink">{promptContent.length ? promptContent : 'Question'}</div>}
                    {questionType === 'SINGLE_CHOICE' && (
                      <div className="space-y-2">
                        {options.map((option) => (
                          <label key={option.id} className="flex cursor-pointer items-center gap-2 rounded-lg border border-line px-3 py-2 text-sm text-ink">
                            <input
                              type="radio"
                              name={`question-${currentQuestion}`}
                              checked={answerDraft.optionId === option.id}
                              onChange={() => updateAnswer({ optionId: option.id ?? '' }, question)}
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
                                updateAnswer({ optionIds: next }, question)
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
                            <input type="radio" name={`question-${currentQuestion}`} checked={answerDraft.value === value} onChange={() => updateAnswer({ value }, question)} />
                            {value ? 'True' : 'False'}
                          </label>
                        ))}
                      </div>
                    )}
                    {questionType === 'SHORT_ANSWER' && (
                      <Field id="candidate-short-answer" label="Answer">
                        {(a) => <Input {...a} maxLength={1000} value={typeof answerDraft.text === 'string' ? answerDraft.text : ''} onChange={(event) => updateAnswer({ text: event.target.value }, question)} />}
                      </Field>
                    )}
                    {questionType === 'ESSAY' && (
                      <Field id="candidate-essay-answer" label="Answer">
                        {(a) => <Textarea {...a} rows={8} maxLength={20000}
                          value={typeof answerDraft.text === 'string' ? answerDraft.text : ''}
                          onChange={(event) => updateAnswer({ text: event.target.value }, question)} />}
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
                            }, question)} />}
                        </Field>
                        <Field id="candidate-numerical-unit" label="Unit" hint="Use the unit shown or expected by the question.">
                          {(a) => <Input {...a} maxLength={80}
                            value={typeof answerDraft.unit === 'string' ? answerDraft.unit : ''}
                            onChange={(event) => updateAnswer({ ...answerDraft, unit: event.target.value }, question)} />}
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
                                updateAnswer({ pairs }, question)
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
                                  updateAnswer({ order: next }, question)
                                }}>Up</Button>
                              <Button type="button" variant="secondary" size="sm" disabled={index === currentOrder.length - 1}
                                aria-label={`Move item ${index + 1} down`} onClick={() => {
                                  const next = [...currentOrder]
                                  ;[next[index], next[index + 1]] = [next[index + 1], next[index]]
                                  updateAnswer({ order: next }, question)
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
                    {saveAnswer.isError && (
                      <div className="mt-3 flex flex-wrap items-center gap-2">
                        <p role="alert" className="text-sm text-danger">{saveAnswer.error.message}</p>
                        <Button variant="secondary" size="sm" disabled={!online || saveAnswer.isPending}
                          onClick={saveCurrentAnswer}>Retry answer sync</Button>
                      </div>
                    )}
                    {!saveAnswer.isError && <p role="status" className="mt-3 text-xs text-ink-3">
                      {saveAnswer.isPending || bufferSyncing ? 'Saving answer…'
                        : currentBuffered ? 'Temporarily stored on this kiosk; not yet confirmed by the school server.'
                          : savedAnswers[currentQuestion + 1] ? 'Answer saved on the school server.'
                            : answerDirty ? 'Answer changed; saving shortly…' : 'No answer saved yet.'}
                    </p>}
                    <div className="mt-5 flex flex-wrap justify-between gap-2">
                      <Button variant="secondary" disabled={navigating || currentQuestion === 0 || attempt.navigationMode === 'SEQUENTIAL'}
                        onClick={() => void changeQuestion(currentQuestion - 1)}>Previous</Button>
                      <div className="flex gap-2">
                        <Button variant="secondary" loading={saveAnswer.isPending} disabled={!answerDirty} onClick={saveCurrentAnswer}>Save answer</Button>
                        {currentQuestion < questions.length - 1
                          ? <Button loading={navigating} disabled={navigating || (attempt.navigationMode === 'SEQUENTIAL'
                              && (answerDirty || saveAnswer.isPending || currentBuffered))}
                              onClick={() => void changeQuestion(currentQuestion + 1)}>Next</Button>
                          : <Button variant="danger" loading={submitAttempt.isPending}
                              disabled={!online || answerDirty || saveAnswer.isPending || bufferedAnswers.length > 0 || bufferSyncing}
                              onClick={() => {
                                submitAttempt.reset()
                                setSubmitConfirmationOpen(true)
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
              <p className="mt-1 text-sm text-ink-2">The server has confirmed the submission. Candidate data is being cleared and the kiosk is releasing automatically.</p>
              {release.isPending && <p role="status" className="mt-3 text-sm text-ink-2">Completing secure kiosk cleanup…</p>}
              {release.isSuccess && <p role="status" className="mt-3 text-sm text-ink-2">Secure cleanup is confirmed. Updating kiosk availability…</p>}
              {release.isError && (
                <div className="mt-3 space-y-3">
                  <p role="alert" className="text-sm text-danger">
                    Automatic release could not be confirmed, so this kiosk remains unavailable. {release.error.message}
                  </p>
                  <Button variant="secondary" onClick={() => {
                    release.reset()
                    requestAutomaticRelease(heartbeat.data?.attemptId, true)
                  }}>Retry secure cleanup</Button>
                </div>
              )}
            </Card>
          )}

          {status === 'RECOVERY_REQUIRED' && (
            <Card className="border-danger/40 p-5">
              <h2 className="font-semibold text-ink">Kiosk locked for recovery</h2>
              <p className="mt-1 text-sm text-ink-2">An administrator must verify the candidate in person before this computer can be reassigned.</p>
            </Card>
          )}

          {status === 'RESERVED' && heartbeat.data.leaseStatus !== 'CREDENTIAL_ISSUED' && (
            <EmptyState title="Waiting for candidate code" description="The invigilator has reserved this kiosk. Ask them to issue the one-time candidate access code." />
          )}
        </div>
      )}

      <Modal
        open={submitConfirmationOpen}
        onOpenChange={setSubmitConfirmationOpen}
        title="Submit this attempt?"
        description="Submitting locks your saved answers for marking. You cannot change them after submission."
        dismissible={!submitAttempt.isPending}
        footer={<>
          <Button
            variant="secondary"
            disabled={submitAttempt.isPending}
            onClick={() => setSubmitConfirmationOpen(false)}
          >
            Continue examination
          </Button>
          <Button
            variant="danger"
            loading={submitAttempt.isPending}
            disabled={!online || answerDirty || saveAnswer.isPending || bufferedAnswers.length > 0 || bufferSyncing}
            onClick={confirmSubmission}
          >
            Submit now
          </Button>
        </>}
      >
        {submitAttempt.isError && (
          <p role="alert" className="mb-3 rounded-lg border border-danger/30 bg-danger/5 p-3 text-sm text-danger">
            Submission failed: {submitAttempt.error.message || 'The server did not confirm your submission. You can retry.'}
          </p>
        )}
        <p className="text-sm text-ink-2">
          Confirm only when you have finished and all answers are saved on the school server.
        </p>
      </Modal>
    </main>
  )
}
