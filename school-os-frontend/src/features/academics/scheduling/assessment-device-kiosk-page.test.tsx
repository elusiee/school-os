import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/lib/api/errors'
import {
  assessmentKioskHeartbeat, enrollAssessmentKiosk, redeemKioskCandidateCredential,
  prepareAssessmentKioskRelease, confirmAssessmentKioskCleanup,
} from '@/lib/api/assessment-devices'
import {
  navigateAssessmentAttempt, recordAssessmentAttemptEvent, resumeAssessmentAttempt,
  saveAssessmentAttemptAnswer, startAssessmentAttempt,
  type AssessmentAttemptResume,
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
}))
vi.mock('@/lib/api/assessment-attempts', () => ({
  resumeAssessmentAttempt: vi.fn(),
  startAssessmentAttempt: vi.fn(),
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
const recordEvent = vi.mocked(recordAssessmentAttemptEvent)
const prepareRelease = vi.mocked(prepareAssessmentKioskRelease)
const confirmCleanup = vi.mocked(confirmAssessmentKioskCleanup)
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

describe('AssessmentDeviceKioskPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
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
    })

    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByRole('textbox', { name: /Candidate access code/ }), 'candidate-one-time-code')
    await user.click(screen.getByRole('button', { name: 'Start candidate sign-in' }))

    expect(await screen.findByText('Candidate access verified')).toBeInTheDocument()
    expect(screen.getByText('Session session-1 · candidate candidate-1')).toBeInTheDocument()
    expect(redeem).toHaveBeenCalledWith('candidate-one-time-code')
  })

  it('restores a running attempt and the server-saved answer after kiosk reload', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'IN_USE',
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
  })

  it('restores and reconciles an attempt-bound buffered draft after reload', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'IN_USE',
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

  it('clears local candidate state only through the two-step secure cleanup protocol', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'SUBMITTED_PENDING_RELEASE',
      serverTime: new Date(TEST_NOW).toISOString(),
    })

    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Confirm secure release' }))

    await waitFor(() => expect(prepareRelease).toHaveBeenCalledTimes(1))
    await waitFor(() => expect(confirmCleanup).toHaveBeenCalledWith(
      'cleanup-nonce', 'attempt-1',
    ))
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
