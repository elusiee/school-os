import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/lib/api/errors'
import {
  assessmentKioskHeartbeat, enrollAssessmentKiosk, redeemKioskCandidateCredential,
  prepareAssessmentKioskRelease, confirmAssessmentKioskCleanup, rescopeAssessmentKioskCredentials,
} from '@/lib/api/assessment-devices'
import {
  navigateAssessmentAttempt, recordAssessmentAttemptEvent, resumeAssessmentAttempt,
  saveAssessmentAttemptAnswer, startAssessmentAttempt, startPracticeAssessmentAttempt,
  submitAssessmentAttempt, type AssessmentAttemptResume,
} from '@/lib/api/assessment-attempts'
import { writeBufferedAnswer } from '@/features/academics/cbt/attempt-answer-buffer'
import { AssessmentDeviceKioskPage } from './assessment-device-kiosk-page'

vi.mock('@/lib/api/assessment-devices', () => ({
  assessmentKioskHeartbeat: vi.fn(),
  enrollAssessmentKiosk: vi.fn(),
  redeemKioskCandidateCredential: vi.fn(),
  confirmAssessmentKioskRelease: vi.fn(),
  prepareAssessmentKioskRelease: vi.fn(),
  confirmAssessmentKioskCleanup: vi.fn(),
  rescopeAssessmentKioskCredentials: vi.fn(),
}))
vi.mock('@/lib/api/assessment-attempts', () => ({
  resumeAssessmentAttempt: vi.fn(),
  startAssessmentAttempt: vi.fn(),
  startPracticeAssessmentAttempt: vi.fn(),
  submitAssessmentAttempt: vi.fn(),
  saveAssessmentAttemptAnswer: vi.fn(),
  navigateAssessmentAttempt: vi.fn(),
  recordAssessmentAttemptEvent: vi.fn(),
}))

const heartbeat = vi.mocked(assessmentKioskHeartbeat)
const enroll = vi.mocked(enrollAssessmentKiosk)
const redeem = vi.mocked(redeemKioskCandidateCredential)
const resume = vi.mocked(resumeAssessmentAttempt)
const save = vi.mocked(saveAssessmentAttemptAnswer)
const start = vi.mocked(startAssessmentAttempt)
const navigate = vi.mocked(navigateAssessmentAttempt)
const submit = vi.mocked(submitAssessmentAttempt)
const recordEvent = vi.mocked(recordAssessmentAttemptEvent)
const prepareRelease = vi.mocked(prepareAssessmentKioskRelease)
const confirmCleanup = vi.mocked(confirmAssessmentKioskCleanup)
const rescope = vi.mocked(rescopeAssessmentKioskCredentials)
const startPractice = vi.mocked(startPracticeAssessmentAttempt)
const TEST_NOW = Date.now()

const activeAttemptDefaults = {
  attemptId: 'attempt-1',
  sessionId: 'session-1',
  candidateId: 'candidate-1',
  attemptNumber: 1,
  attemptsUsed: 1,
  maxAttempts: 1,
  attemptsRemaining: 0,
  status: 'IN_PROGRESS' as const,
  isPractice: false,
  navigationMode: 'FREE' as const,
  currentQuestionNumber: 1,
  startedAt: new Date(TEST_NOW).toISOString(),
  deadlineAt: new Date(TEST_NOW + 60 * 60 * 1000).toISOString(),
  serverNow: new Date(TEST_NOW).toISOString(),
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><AssessmentDeviceKioskPage /></QueryClientProvider>)
}

function mockRunningAttempt() {
  const paperJson = JSON.stringify({
    sections: [{
      title: 'Section A',
      questions: [{
        questionVersionId: 'question-version-1',
        questionType: 'SHORT_ANSWER',
        prompt: { blocks: [{ text: 'Name the capital city.' }] },
        options: [],
      }],
    }],
  })
  heartbeat.mockResolvedValue({
    computerId: 'computer-1',
    computerCode: 'LAB-01',
    displayName: 'Lab computer 1',
    status: 'IN_USE',
    leaseStatus: 'IN_USE',
    leaseId: 'lease-1',
    sessionId: 'session-1',
    candidateId: 'candidate-1',
    practiceMode: false,
    attemptId: 'attempt-1',
    attemptStatus: 'IN_PROGRESS',
    serverTime: new Date(TEST_NOW).toISOString(),
  })
  resume.mockResolvedValue({
    attempt: { ...activeAttemptDefaults, paperJson },
    answers: [],
  })
}

describe('AssessmentDeviceKioskPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    submit.mockReset()
    sessionStorage.clear()
    prepareRelease.mockResolvedValue({
      attemptId: 'attempt-1',
      leaseId: 'lease-1',
      cleanupNonce: 'cleanup-nonce',
      expiresAt: new Date(TEST_NOW + 10 * 60 * 1000).toISOString(),
    })
    confirmCleanup.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'AVAILABLE',
      leaseId: 'lease-1',
      serverTime: new Date(TEST_NOW + 15 * 60 * 1000).toISOString(),
    })
    recordEvent.mockResolvedValue()
    rescope.mockResolvedValue()
    navigate.mockImplementation(async (_attemptId, questionNumber) => ({
      ...activeAttemptDefaults,
      currentQuestionNumber: questionNumber,
      paperJson: JSON.stringify({ sections: [] }),
    }))
    start.mockResolvedValue({
      ...activeAttemptDefaults,
      paperJson: JSON.stringify({ sections: [] }),
    })
  })

  it('enrolls a kiosk after an unauthenticated heartbeat and then shows its ready state', async () => {
    heartbeat
      .mockRejectedValueOnce(new ApiError({ message: 'Not enrolled', status: 401, kind: 'unauthorized' }))
      .mockResolvedValue({
        computerId: 'computer-1',
        computerCode: 'LAB-01',
        displayName: 'Lab computer 1',
        status: 'AVAILABLE',
        serverTime: '2026-12-19T10:00:00Z',
      })
    enroll.mockResolvedValue({
      id: 'computer-1',
      venueId: 'venue-1',
      venueName: 'Exam hall',
      code: 'LAB-01',
      displayName: 'Lab computer 1',
      operationalStatus: 'ACTIVE',
      liveStatus: 'AVAILABLE',
      enrolled: true,
    })

    const user = userEvent.setup()
    renderPage()

    await screen.findByRole('heading', { name: 'Enroll this computer' })
    await user.type(screen.getByRole('textbox', { name: /Enrollment code/ }), 'short-lived-code')
    await user.click(screen.getByRole('button', { name: 'Enroll kiosk' }))

    expect(await screen.findByText('Candidate sign-in')).toBeInTheDocument()
    expect(enroll).toHaveBeenCalledWith('short-lived-code')
    expect(heartbeat).toHaveBeenCalledTimes(2)
    expect(screen.getByText('Lab computer 1 · LAB-01')).toBeInTheDocument()
  })

  it('shows candidate code entry after issuance while the device lease remains reserved', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'DEV-PC-01',
      displayName: 'Development PC – CBT Kiosk',
      status: 'RESERVED',
      leaseStatus: 'CREDENTIAL_ISSUED',
      leaseId: 'lease-1',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      practiceMode: false,
      serverTime: '2026-12-19T10:00:00Z',
    })

    renderPage()

    expect(await screen.findByRole('textbox', { name: /Candidate access code/ })).toBeInTheDocument()
    expect(screen.queryByText('Waiting for candidate code')).not.toBeInTheDocument()
  })

  it('keeps candidate code entry hidden until a code is issued', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'DEV-PC-01',
      displayName: 'Development PC – CBT Kiosk',
      status: 'RESERVED',
      leaseStatus: 'RESERVED',
      leaseId: 'lease-1',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      practiceMode: false,
      serverTime: '2026-12-19T10:00:00Z',
    })

    renderPage()

    expect(await screen.findByText('Waiting for candidate code')).toBeInTheDocument()
    expect(screen.queryByRole('textbox', { name: /Candidate access code/ })).not.toBeInTheDocument()
  })

  it('shows candidate session details only after the one-time code is redeemed', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'AVAILABLE',
      serverTime: '2026-12-19T10:00:00Z',
    })
    redeem.mockResolvedValue({
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      expiresAt: '2026-12-19T12:00:00Z',
      practiceMode: false,
    })

    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByRole('textbox', { name: /Candidate access code/ }), 'candidate-one-time-code')
    await user.click(screen.getByRole('button', { name: 'Start candidate sign-in' }))

    expect(await screen.findByText('Candidate access verified')).toBeInTheDocument()
    expect(screen.getByText('Session session-1 · candidate candidate-1')).toBeInTheDocument()
    expect(redeem).toHaveBeenCalledWith('candidate-one-time-code', false)
  })

  it('uses an in-app confirmation dialog and shows successful submission', async () => {
    mockRunningAttempt()
    heartbeat.mockResolvedValueOnce({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'IN_USE',
      leaseStatus: 'IN_USE',
      leaseId: 'lease-1',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      practiceMode: false,
      attemptId: 'attempt-1',
      attemptStatus: 'IN_PROGRESS',
      serverTime: new Date(TEST_NOW).toISOString(),
    }).mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'AVAILABLE',
      leaseStatus: 'RELEASED',
      serverTime: new Date(TEST_NOW + 1_000).toISOString(),
    })
    submit.mockResolvedValue({
      resultId: 'result-1',
      attemptId: 'attempt-1',
      status: 'DRAFT',
      awardedMarks: 0,
      maximumMarks: 1,
      submittedAt: new Date(TEST_NOW).toISOString(),
    })
    const user = userEvent.setup()

    renderPage()
    await screen.findByText('Name the capital city.')
    await user.click(screen.getByRole('button', { name: 'Submit attempt' }))

    expect(screen.getByRole('dialog')).toHaveTextContent('Submitting locks your saved answers')
    await user.click(screen.getByRole('button', { name: 'Submit now' }))

    expect(submit).toHaveBeenCalledWith('attempt-1')
    await waitFor(() => expect(prepareRelease).toHaveBeenCalledTimes(1))
    await waitFor(() => expect(confirmCleanup).toHaveBeenCalledWith(
      'cleanup-nonce', 'attempt-1',
    ))
    expect(await screen.findByRole('textbox', { name: /Candidate access code/ })).toBeInTheDocument()
  })

  it('keeps the confirmation open and displays submission failures', async () => {
    mockRunningAttempt()
    submit.mockRejectedValue(new Error('The server refused this submission.'))
    const user = userEvent.setup()

    renderPage()
    await screen.findByText('Name the capital city.')
    await user.click(screen.getByRole('button', { name: 'Submit attempt' }))
    await user.click(screen.getByRole('button', { name: 'Submit now' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('The server refused this submission.')
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    expect(screen.getByText('Name the capital city.')).toBeInTheDocument()
  })

  it('restores a running attempt and the server-saved answer after kiosk reload', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'IN_USE',
      leaseStatus: 'IN_USE',
      leaseId: 'lease-1',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      practiceMode: false,
      attemptId: 'attempt-1',
      attemptStatus: 'IN_PROGRESS',
      serverTime: '2026-12-19T10:15:00Z',
    })
    const restored: AssessmentAttemptResume = {
      attempt: {
        ...activeAttemptDefaults,
        serverNow: new Date(TEST_NOW + 15 * 60 * 1000).toISOString(),
        paperJson: JSON.stringify({
          sections: [{
            title: 'Section A',
            questions: [{
              questionVersionId: 'question-version-1',
              questionType: 'SHORT_ANSWER',
              prompt: { blocks: [{ text: 'Name the capital city.' }] },
              options: [],
            }],
          }],
        }),
      },
      answers: [{
        attemptId: 'attempt-1',
        questionNumber: 1,
        questionVersionId: 'question-version-1',
        answer: { text: 'Nairobi' },
        syncVersion: 3,
        updatedAt: '2026-12-19T10:12:00Z',
      }],
    }
    resume.mockResolvedValue(restored)

    renderPage()

    expect(await screen.findByText('Name the capital city.')).toBeInTheDocument()
    expect(await screen.findByRole('textbox', { name: 'Answer' })).toHaveValue('Nairobi')
    expect(screen.getByText('Answer saved on the school server.')).toBeInTheDocument()
    expect(resume).toHaveBeenCalledTimes(1)
    expect(rescope.mock.invocationCallOrder[0]).toBeLessThan(resume.mock.invocationCallOrder[0])
  })

  it('does not race resume against a fresh start after candidate-code redemption', async () => {
    heartbeat
      .mockResolvedValueOnce({
        computerId: 'computer-1',
        computerCode: 'LAB-01',
        displayName: 'Lab computer 1',
        status: 'AVAILABLE',
        serverTime: new Date(TEST_NOW).toISOString(),
      })
      .mockResolvedValue({
        computerId: 'computer-1',
        computerCode: 'LAB-01',
        displayName: 'Lab computer 1',
        status: 'IN_USE',
        leaseStatus: 'IN_USE',
        leaseId: 'lease-1',
        sessionId: 'session-1',
        candidateId: 'candidate-1',
        practiceMode: false,
        attemptId: 'attempt-1',
        attemptStatus: 'IN_PROGRESS',
        serverTime: new Date(TEST_NOW).toISOString(),
      })
    redeem.mockResolvedValue({
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      expiresAt: new Date(TEST_NOW + 60 * 60 * 1000).toISOString(),
      practiceMode: false,
    })
    start.mockImplementation(() => new Promise(() => undefined))

    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByRole('textbox', { name: /Candidate access code/ }), 'candidate-code')
    await user.click(screen.getByRole('button', { name: 'Start candidate sign-in' }))

    await waitFor(() => expect(start).toHaveBeenCalledWith('session-1'))
    await waitFor(() => expect(heartbeat).toHaveBeenCalledTimes(2))
    expect(resume).not.toHaveBeenCalled()
    expect(rescope).toHaveBeenCalledTimes(1)
    expect(rescope.mock.invocationCallOrder[0]).toBeLessThan(start.mock.invocationCallOrder[0])
  })

  it('starts a redeemed practice assignment after reload without offering resume', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'IN_USE',
      leaseId: 'lease-redeemed',
      leaseStatus: 'CREDENTIAL_REDEEMED',
      sessionId: 'session-practice',
      candidateId: 'candidate-1',
      practiceMode: true,
      attemptStatus: null,
      recoveryRequired: false,
      serverTime: new Date(TEST_NOW).toISOString(),
    })
    startPractice.mockResolvedValue({
      ...activeAttemptDefaults,
      isPractice: true,
      sessionId: 'session-practice',
      paperJson: JSON.stringify({ sections: [] }),
    })

    renderPage()

    await waitFor(() => expect(startPractice).toHaveBeenCalledWith('session-practice'))
    expect(await screen.findByText('Examination attempt')).toBeInTheDocument()
    expect(start).not.toHaveBeenCalled()
    expect(resume).not.toHaveBeenCalled()
    expect(rescope.mock.invocationCallOrder[0]).toBeLessThan(startPractice.mock.invocationCallOrder[0])
  })

  it('blocks recovery when the lease mode is unknown instead of guessing official or practice', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'IN_USE',
      leaseId: 'legacy-redeemed-lease',
      leaseStatus: 'CREDENTIAL_REDEEMED',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      practiceMode: null,
      recoveryRequired: true,
      recoveryMessage: 'This older redeemed assignment has no saved practice/official mode.',
      serverTime: new Date(TEST_NOW).toISOString(),
    })

    renderPage()

    expect(await screen.findByText('This older redeemed assignment has no saved practice/official mode.')).toBeInTheDocument()
    expect(start).not.toHaveBeenCalled()
    expect(startPractice).not.toHaveBeenCalled()
    expect(resume).not.toHaveBeenCalled()
  })

  it('shows a retryable practice-start failure', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'AVAILABLE',
      serverTime: new Date(TEST_NOW).toISOString(),
    })
    redeem.mockResolvedValue({
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      expiresAt: new Date(TEST_NOW + 60 * 60 * 1000).toISOString(),
      practiceMode: true,
    })
    startPractice.mockRejectedValue(new Error('Practice attempt could not be started.'))

    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('checkbox', { name: /Start practice mode/ }))
    await user.type(screen.getByRole('textbox', { name: /Candidate access code/ }), 'candidate-code')
    await user.click(screen.getByRole('button', { name: 'Start candidate sign-in' }))

    expect(await screen.findByText('Practice attempt could not be started.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Retry opening examination' })).toBeInTheDocument()
  })

  it('preserves local answers after a resume authentication failure', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'IN_USE',
      leaseStatus: 'IN_USE',
      leaseId: 'lease-1',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      practiceMode: false,
      attemptId: 'attempt-1',
      attemptStatus: 'IN_PROGRESS',
      serverTime: new Date(TEST_NOW).toISOString(),
    })
    resume.mockRejectedValue(new ApiError({
      message: 'Registered device authentication is required.',
      status: 401,
      kind: 'unauthorized',
    }))
    writeBufferedAnswer({
      attemptId: 'attempt-1',
      candidateId: 'candidate-1',
      sessionId: 'session-1',
      computerId: 'computer-1',
      deadlineAt: activeAttemptDefaults.deadlineAt,
    }, {
      questionNumber: 1,
      questionVersionId: 'question-version-1',
      answer: { text: 'Unsynced response' },
      syncVersion: 1,
    }, TEST_NOW)

    renderPage()

    expect(await screen.findByText(/Saved answers have not been cleared/)).toBeInTheDocument()
    expect(sessionStorage.length).toBeGreaterThan(0)
    expect(rescope).toHaveBeenCalledTimes(1)
  })

  it('restores and reconciles an attempt-bound buffered draft after reload', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'IN_USE',
      leaseStatus: 'IN_USE',
      leaseId: 'lease-1',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      practiceMode: false,
      attemptId: 'attempt-1',
      attemptStatus: 'IN_PROGRESS',
      serverTime: new Date(TEST_NOW + 15 * 60 * 1000).toISOString(),
    })
    const paperJson = JSON.stringify({
      sections: [{
        questions: [{
          questionVersionId: 'question-version-1',
          questionType: 'SHORT_ANSWER',
          prompt: { blocks: [{ text: 'Name the capital city.' }] },
          options: [],
        }],
      }],
    })
    resume.mockResolvedValue({
      attempt: { ...activeAttemptDefaults, paperJson },
      answers: [],
    })
    save.mockResolvedValue({
      attemptId: 'attempt-1',
      questionNumber: 1,
      questionVersionId: 'question-version-1',
      answer: { text: 'Kampala' },
      syncVersion: 2,
      updatedAt: '2026-12-19T10:15:02Z',
    })
    writeBufferedAnswer({
      attemptId: 'attempt-1',
      candidateId: 'candidate-1',
      sessionId: 'session-1',
      computerId: 'computer-1',
      deadlineAt: activeAttemptDefaults.deadlineAt,
    }, {
      questionNumber: 1,
      questionVersionId: 'question-version-1',
      answer: { text: 'Kampala' },
      syncVersion: 1,
    }, TEST_NOW + 15 * 60 * 1000)

    renderPage()

    await waitFor(() => expect(screen.getByRole('textbox', { name: 'Answer' })).toHaveValue('Kampala'))
    expect(await screen.findByText('Answer saved on the school server.')).toBeInTheDocument()
    expect(save).toHaveBeenCalledWith('attempt-1', expect.objectContaining({
      questionNumber: 1,
      questionVersionId: 'question-version-1',
      answer: { text: 'Kampala' },
      syncVersion: 1,
    }))
  })

  it('automatically completes secure cleanup when a submitted lease is restored after reload', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'SUBMITTED_PENDING_RELEASE',
      leaseStatus: 'SUBMITTED_PENDING_RELEASE',
      leaseId: 'lease-1',
      attemptId: 'attempt-1',
      serverTime: new Date(TEST_NOW).toISOString(),
    })

    renderPage()

    expect(await screen.findByText('Submission received')).toBeInTheDocument()
    await waitFor(() => expect(prepareRelease).toHaveBeenCalledTimes(1))
    await waitFor(() => expect(confirmCleanup).toHaveBeenCalledWith(
      'cleanup-nonce', 'attempt-1',
    ))
    expect(screen.queryByRole('button', { name: 'Confirm secure release' })).not.toBeInTheDocument()
  })

  it('surfaces automatic cleanup failures and retries only when requested', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'SUBMITTED_PENDING_RELEASE',
      leaseStatus: 'SUBMITTED_PENDING_RELEASE',
      leaseId: 'lease-1',
      attemptId: 'attempt-1',
      serverTime: new Date(TEST_NOW).toISOString(),
    })
    confirmCleanup.mockRejectedValueOnce(new Error('Release confirmation failed.'))

    const user = userEvent.setup()
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Release confirmation failed.')
    await user.click(await screen.findByRole('button', { name: 'Retry secure cleanup' }))

    await waitFor(() => expect(confirmCleanup).toHaveBeenCalledTimes(2))
    expect(await screen.findByText('Secure cleanup is confirmed. Updating kiosk availability…')).toBeInTheDocument()
  })

  it('records multiple-choice responses as option identifiers for server-side marking', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'AVAILABLE',
      serverTime: '2026-12-19T10:00:00Z',
    })
    redeem.mockResolvedValue({
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      expiresAt: '2026-12-19T12:00:00Z',
      practiceMode: false,
    })
    start.mockResolvedValue({
      ...activeAttemptDefaults,
      paperJson: JSON.stringify({
        sections: [{
          title: 'Section A',
          questions: [{
            questionVersionId: 'question-version-1',
            questionType: 'MULTIPLE_CHOICE',
            prompt: { blocks: [{ text: 'Select all correct options.' }] },
            options: [
              { id: 'option-1', text: 'Option A' },
              { id: 'option-2', text: 'Option B' },
            ],
          }],
        }],
      }),
    })
    save.mockResolvedValue({
      attemptId: 'attempt-1',
      questionNumber: 1,
      questionVersionId: 'question-version-1',
      answer: { optionIds: ['option-1'] },
      syncVersion: 1,
      updatedAt: '2026-12-19T10:00:02Z',
    })

    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByRole('textbox', { name: /Candidate access code/ }), 'candidate-code')
    await user.click(screen.getByRole('button', { name: 'Start candidate sign-in' }))
    await user.click(await screen.findByRole('checkbox', { name: 'Option A' }))
    await user.click(screen.getByRole('button', { name: 'Save answer' }))

    expect(save).toHaveBeenCalledWith('attempt-1', expect.objectContaining({
      questionNumber: 1,
      questionVersionId: 'question-version-1',
      answer: { optionIds: ['option-1'] },
      syncVersion: 0,
    }))
  })
})
