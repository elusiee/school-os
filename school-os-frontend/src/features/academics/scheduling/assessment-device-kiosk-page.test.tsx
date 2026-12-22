import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/lib/api/errors'
import {
  assessmentKioskHeartbeat, enrollAssessmentKiosk, redeemKioskCandidateCredential,
} from '@/lib/api/assessment-devices'
import {
  resumeAssessmentAttempt, saveAssessmentAttemptAnswer, startAssessmentAttempt,
  type AssessmentAttemptResume,
} from '@/lib/api/assessment-attempts'
import { AssessmentDeviceKioskPage } from './assessment-device-kiosk-page'

vi.mock('@/lib/api/assessment-devices', () => ({
  assessmentKioskHeartbeat: vi.fn(),
  enrollAssessmentKiosk: vi.fn(),
  redeemKioskCandidateCredential: vi.fn(),
  confirmAssessmentKioskRelease: vi.fn(),
}))
vi.mock('@/lib/api/assessment-attempts', () => ({
  resumeAssessmentAttempt: vi.fn(),
  startAssessmentAttempt: vi.fn(),
  submitAssessmentAttempt: vi.fn(),
  saveAssessmentAttemptAnswer: vi.fn(),
}))

const heartbeat = vi.mocked(assessmentKioskHeartbeat)
const enroll = vi.mocked(enrollAssessmentKiosk)
const redeem = vi.mocked(redeemKioskCandidateCredential)
const resume = vi.mocked(resumeAssessmentAttempt)
const save = vi.mocked(saveAssessmentAttemptAnswer)
const start = vi.mocked(startAssessmentAttempt)

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><AssessmentDeviceKioskPage /></QueryClientProvider>)
}

describe('AssessmentDeviceKioskPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    start.mockResolvedValue({
      attemptId: 'attempt-1',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      attemptNumber: 1,
      status: 'IN_PROGRESS',
      startedAt: '2026-12-19T10:00:00Z',
      deadlineAt: '2026-12-19T11:00:00Z',
      serverNow: '2026-12-19T10:00:00Z',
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
        attemptId: 'attempt-1',
        sessionId: 'session-1',
        candidateId: 'candidate-1',
        attemptNumber: 1,
        status: 'IN_PROGRESS',
        startedAt: '2026-12-19T10:00:00Z',
        deadlineAt: '2026-12-19T11:00:00Z',
        serverNow: '2026-12-19T10:15:00Z',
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
      attemptId: 'attempt-1',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      attemptNumber: 1,
      status: 'IN_PROGRESS',
      startedAt: '2026-12-19T10:00:00Z',
      deadlineAt: '2026-12-19T11:00:00Z',
      serverNow: '2026-12-19T10:00:00Z',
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
