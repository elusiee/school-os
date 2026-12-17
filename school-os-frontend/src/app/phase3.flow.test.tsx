import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from '@tanstack/react-router'
import { beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { api } from '@/lib/api/client'
import { bootstrapClient } from '@/lib/api/query-client'
import { tokens } from '@/lib/auth/tokens'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { activeSubscription, entitledResources } from '@/testing/subscription-fixtures'

const SLUG = 'greenfield-academy'
let perms: string[] = []
let roleName = 'Anything'
let seen: { method: string; url: string; body?: any; params?: any }[] = []
let pollCount = 0
const page = (content: unknown[]) => ({ content, page: { totalElements: content.length, totalPages: 1, number: 0, size: 20 } })
const today = () => { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}` }
const students = [{ id: 's1', firstName: 'Ada', lastName: 'Obi', admissionNumber: 'GA/1' }, { id: 's2', firstName: 'Tolu', lastName: 'Eze', admissionNumber: 'GA/2' }]

function backend() {
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const url = cfg.url ?? ''
    const method = (cfg.method ?? 'get').toLowerCase()
    seen.push({ method, url, params: cfg.params, body: cfg.data && typeof cfg.data === 'string' ? JSON.parse(cfg.data) : undefined })
    const ok = (data: unknown = {}) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    switch (`${method} ${url}`) {
      case 'get /public/schools/resolve': return ok({ id: 'o1', name: 'Greenfield Academy', slug: SLUG })
      case 'get /public/config': return ok({ recaptchaEnabled: false })
      case 'post /auth/login': return ok({ accessToken: 'A1', refreshToken: 'R1', user: { id: 'me', email: 'ada@school.edu', firstName: 'Ada', lastName: 'Obi', organizationId: 'o1', assignments: [{ assignmentId: 'x', role: { id: 'rr', name: roleName, systemRole: roleName === 'SCHOOL_OWNER' }, scope: { type: 'ORGANIZATION' }, permissions: perms }] } })
      case 'get /branches': return ok([{ id: 'b1', name: 'Main Campus', isDefault: true }])
      case 'get /organizations/me': return ok({ id: 'o1', name: 'Greenfield Academy', slug: SLUG, brandingConfig: {} })
      case 'get /academic-sessions': return ok([{ id: 'x', name: '2026/2027', isCurrent: true }])
      case 'get /academic-sessions/x/terms': return ok([{ id: 't1', name: 'First Term', sequence: 1, status: 'ACTIVE' }])
      case 'get /academics/classes': return ok([{ id: 'c1', name: 'JSS 1', isActive: true }])
      case 'get /academics/subjects': return ok([{ id: 'sub1', name: 'Mathematics', code: 'MTH', isActive: true }])
      case 'get /academics/class-sections': return ok([{ id: 'sec1', name: 'A', className: 'JSS 1', isActive: true }])
      case 'get /academics/class-sections/sec1/subjects': return ok([{ id: 'ss1', subjectId: 'sub1', subjectName: 'Mathematics', teacherName: 'Folake Bello' }])
      case 'get /students': return ok(page(students))
      case 'get /fee-structures': return ok([{ id: 'f1', name: 'Tuition Fee', amount: 150000, isMandatory: true, isActive: true, classes: { id: 'c1', name: 'JSS 1' } }])
      case 'post /fee-structures': return ok({ id: 'f2' })
      case 'get /finance/bills': return ok([{ id: 'bill1', feeName: 'Tuition Fee', totalAmount: 100, amountPaid: 40, balanceDue: 60, status: 'PARTIALLY_PAID' }])
      case 'post /finance/transactions/initialize': return ok({ transactionId: 'tx9', checkoutUrl: 'about:blank', reference: 'R9' })
      case 'get /finance/transactions': return ok(page([{ id: 'tx1', paymentReference: 'REF-1', amount: 5000, status: 'PENDING', paymentMethod: 'CASH', createdAt: '2026-10-01T10:00:00Z' }]))
      case 'post /finance/transactions/tx1/verify-manual': return ok({ id: 'tx1', status: 'MANUALLY_VERIFIED' })
      case 'post /attendance/daily': return ok([])
      case 'get /grading/assessments': return ok(page([]))
      case 'post /grading/assessments': return ok([])
      case 'get /grading/scores/subject/assessments': return ok({ termActive: true, unconfirmedCount: 0, assessments: [{ id: 'cfg1', name: 'CA 1', maxScore: 20, weightPercentage: 40, sequence: 1 }, { id: 'cfg2', name: 'Exam', maxScore: 60, weightPercentage: 60, sequence: 2 }] })
      case 'get /grading/scores/subject': return ok([{ id: 'sc1', studentProfileId: 's1', assessmentConfigId: 'cfg1', scoreEarned: 15, submitted: false }])
      case 'post /grading/scores/subject/batch': return ok([])
      case 'post /grading/scores/subject': return ok([])
      case 'delete /grading/scores/sc1': return ok()
      case 'post /grading/scores/sc1/submit': return ok({ id: 'sc1', submitted: true })
      case 'get /grade-scales': return ok([{ id: 'g1', gradeLabel: 'A', minScore: 70, maxScore: 100, name: 'Excellent' }])
      case 'post /grade-scales': return ok({ id: 'g2' })
      case 'get /communication/announcements': return ok(page([{ id: 'an1', title: 'Open day', body: 'Come and see.', status: 'DRAFT', createdAt: '2026-10-01T10:00:00Z' }]))
      case 'post /communication/announcements': return ok({ id: 'an2' })
      case 'post /communication/announcements/an1/publish': return ok({ id: 'an1', status: 'PUBLISHED' })
      case 'get /communication/messages': return ok(page([]))
      case 'post /communication/messages': return ok({ id: 'm1' })
      case 'get /notifications': return ok({ content: [{ id: 'n1', title: 'Fee overdue', message: 'Check bills', createdAt: '2026-10-01T10:00:00Z' }], page: 0, size: 20, totalElements: 1, totalPages: 1 })
      case 'get /notifications/unread-count': return ok({ count: 1 })
      case 'get /subscription/current': return ok(activeSubscription)
      case 'get /subscription/resources': return ok(entitledResources())
      case 'patch /notifications/n1/read': return ok()
      case 'post /auth/forgot-password': return ok()
      case 'get /notifications/template-variables': return ok({ system: [{ name: 'school_name', label: 'School name' }], recipient: [{ name: 'first_name', label: 'First name' }], customVariablesSupported: true })
      case 'get /notifications/broadcasts': {
        const all = [
          { id: 'b1', title: 'Resumption', channel: 'EMAIL', dispatchStatus: 'DRAFT', createdAt: '2026-10-03T10:00:00Z', totalDeliveries: 0 },
          { id: 'b2', title: 'Fees reminder', channel: 'SMS', dispatchStatus: 'PROCESSING', createdAt: '2026-10-02T10:00:00Z', totalDeliveries: 10, sentDeliveries: 4 },
          { id: 'b3', title: 'Trip notice', channel: 'EMAIL', dispatchStatus: 'FAILED', createdAt: '2026-10-01T10:00:00Z', totalDeliveries: 3, sentDeliveries: 0, failedDeliveries: 3 },
          { id: 'b4', title: 'Sports day', channel: 'WHATSAPP', dispatchStatus: 'PARTIALLY_FAILED', createdAt: '2026-09-30T10:00:00Z', totalDeliveries: 5, sentDeliveries: 3, failedDeliveries: 2 },
        ]
        const st = cfg.params?.status
        return ok(page(st ? all.filter((x) => x.dispatchStatus === st) : all))
      }
      case 'get /notifications/broadcasts/b1': return ok({ id: 'b1', title: 'Resumption', channel: 'EMAIL', dispatchStatus: 'DRAFT', createdAt: '2026-10-03T10:00:00Z', message: 'Dear Greenfield parents', plainTextMessage: 'Dear Greenfield parents', recipients: ['ROLE:PARENT:EMAIL', 'office@school.edu'], emailTemplateName: 'custom-notification', templateVariables: { customHtmlContent: '<p>Hi</p>' }, customVariables: { term: 'Second Term' }, attachments: [{ id: 'at1', fileName: 'letter.pdf', contentType: 'application/pdf', sizeBytes: 2048 }] })
      case 'get /notifications/broadcasts/b2': { pollCount += 1; const done = pollCount > 1; return ok({ id: 'b2', title: 'Fees reminder', channel: 'SMS', dispatchStatus: done ? 'COMPLETED' : 'PROCESSING', createdAt: '2026-10-02T10:00:00Z', message: 'Please pay', totalDeliveries: 10, sentDeliveries: done ? 10 : 4, failedDeliveries: 0, pendingDeliveries: done ? 0 : 6 }) }
      case 'get /notifications/broadcasts/b2/deliveries': return ok([])
      case 'get /notifications/broadcasts/b3': return ok({ id: 'b3', title: 'Trip notice', channel: 'EMAIL', dispatchStatus: 'FAILED', dispatchError: 'Mail server refused the connection', attemptCount: 5, createdAt: '2026-10-01T10:00:00Z', message: 'Trip on Friday', totalDeliveries: 3, sentDeliveries: 0, failedDeliveries: 3 })
      case 'get /notifications/broadcasts/b3/deliveries': return ok([{ id: 'd1', channel: 'EMAIL', recipient: 'ngozi@mail.com', status: 'FAILED', attemptCount: 5, lastError: 'Mailbox full' }])
      case 'post /notifications/broadcasts/b3/retry': return ok({ id: 'b3', dispatchStatus: 'PENDING' })
      case 'put /notifications/broadcasts/b1': return ok({ id: 'b1', dispatchStatus: 'DRAFT' })
      case 'post /notifications/broadcasts/b1/send': return ok({ id: 'b1', dispatchStatus: 'PENDING' })
      case 'post /notifications/broadcast': return ok('b9')
      case 'get /notifications/settings/EMAIL': return ok({ SMTP_HOST: 'mail.x.com', SMTP_PORT: '25', SMTP_PASSWORD: '********' })
      case 'post /notifications/settings': return ok()
      case 'post /notifications/test/email': return ok('Test email sent to ada@school.edu')
      case 'get /notifications/broadcasts/b9': return ok({ id: 'b9', title: 'Resumption notice', channel: 'EMAIL', dispatchStatus: 'PENDING', createdAt: '2026-10-04T10:00:00Z', message: 'See you Monday', totalDeliveries: 0 })
      case 'get /notifications/broadcasts/b9/deliveries': return ok([])
    }
    throw new AxiosError(`unmocked ${method} ${url}`, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
  }
}

async function go(permissions: string[], path: string, role = 'Anything') {
  perms = permissions
  roleName = role
  const { router } = await import('./router')
  render(<QueryClientProvider client={bootstrapClient}><RouterProvider router={router} /></QueryClientProvider>)
  await act(async () => { await new Promise((r) => setTimeout(r, 60)) })
  await act(() => router.navigate({ to: `/${SLUG}/login` as never, replace: true }))
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
  await user.type(screen.getByLabelText(/^password/i), 'x-password')
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
  await screen.findAllByText(/Ada/)
  // Wait for the login screen's post-auth redirect to finish before navigating elsewhere,
  // otherwise that redirect can overwrite the target route under parallel test load.
  await waitFor(() => expect(router.state.location.pathname).not.toContain('/login'))
  await act(() => router.navigate({ to: `/${SLUG}${path}` as never }))
  await waitFor(() => expect(router.state.location.pathname).toBe(`/${SLUG}${path}`))
  return user
}
const calls = (method: string, url: string) => seen.filter((r) => r.method === method && r.url === url)
const pick = async (user: ReturnType<typeof userEvent.setup>, field: RegExp, option: RegExp, scope?: HTMLElement) => {
  const root = scope ? within(scope) : screen
  await user.click(await root.findByRole('combobox', { name: field }))
  await user.click(await screen.findByRole('option', { name: option }))
}

// Load the whole app once, before the first test starts its clock.
beforeAll(async () => { await import('./router') })

beforeEach(() => {
  seen = []
  pollCount = 0
  sessionStorage.clear(); localStorage.clear(); tokens.clearAccess(); scope.setSlug(null)
  useAuth.setState({ status: 'idle', tenantSlug: null, user: null, assignments: [], organizationId: null, error: null })
  useWorkspace.setState({ activeBranchId: null })
  bootstrapClient.clear()
  scope.setSlug(SLUG)
  useAuth.getState().switchTenant(SLUG)
  backend()
})

describe('finance', () => {
  it('lists the fee catalogue and adds a fee to the current session', async () => {
    const user = await go(['FEE_STRUCTURE_VIEW', 'FEE_STRUCTURE_MANAGE', 'FEE_UPDATE'], '/finance/fees')
    expect((await screen.findAllByText('Tuition Fee')).length).toBeGreaterThan(0)
    await user.click(screen.getAllByRole('button', { name: /Add fee/ })[0])
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^Name/), 'Lab Fee')
    await user.type(within(dialog).getByLabelText(/^Amount/), '5000')
    await user.click(within(dialog).getByRole('button', { name: 'Add fee' }))
    await waitFor(() => expect(calls('post', '/fee-structures')).toHaveLength(1))
    expect(calls('post', '/fee-structures')[0].body).toMatchObject({ academicSessionId: 'x', name: 'Lab Fee', amount: 5000, isMandatory: true })
  })

  it('sends the chosen bills and amounts to checkout', async () => {
    const user = await go(['FEE_VIEW', 'PAYMENT_VIEW', 'STUDENT_VIEW'], '/finance/bills')
    await user.click(await screen.findByRole('combobox', { name: /Student/ }))
    await user.click(await screen.findByRole('option', { name: /Ada Obi/ }))
    await user.click(await screen.findByRole('checkbox', { name: 'Pay Tuition Fee' }))
    await user.click(screen.getByRole('button', { name: 'Pay online' }))
    await waitFor(() => expect(calls('post', '/finance/transactions/initialize')).toHaveLength(1))
    expect(calls('post', '/finance/transactions/initialize')[0].body.selectedPayments).toEqual([{ studentProfileId: 's1', studentBillId: 'bill1', amountToPay: 60 }])
  })

  it('verifies a waiting payment with a note', async () => {
    const user = await go(['PAYMENT_VIEW', 'PAYMENT_UPDATE', 'RECEIPT_VIEW'], '/finance/payments')
    await screen.findAllByText('REF-1')
    await user.click(screen.getAllByRole('button', { name: 'Actions for REF-1' })[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Verify payment' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Mark as verified' }))
    expect(await within(dialog).findByText('Add a short note')).toBeInTheDocument()
    expect(calls('post', '/finance/transactions/tx1/verify-manual')).toHaveLength(0)
    await user.type(within(dialog).getByLabelText(/How did you confirm/), 'Bank statement')
    await user.click(within(dialog).getByRole('button', { name: 'Mark as verified' }))
    await waitFor(() => expect(calls('post', '/finance/transactions/tx1/verify-manual')[0]?.body).toEqual({ note: 'Bank statement' }))
  })
})

describe('attendance', () => {
  it('opens a register where everyone starts present and saves one absence', async () => {
    const user = await go(['ATTENDANCE_MARK', 'ATTENDANCE_VIEW'], '/attendance')
    await pick(user, /Class section/, /JSS 1 A/)
    const ada = await screen.findByRole('radiogroup', { name: 'Attendance for Ada Obi' })
    expect(within(ada).getByRole('radio', { name: 'Present' })).toHaveAttribute('aria-checked', 'true')
    await user.click(within(ada).getByRole('radio', { name: 'Absent' }))
    await user.click(screen.getByRole('button', { name: 'Save register' }))
    await waitFor(() => expect(calls('post', '/attendance/daily')).toHaveLength(1))
    expect(calls('post', '/attendance/daily')[0].body).toEqual({ classSectionId: 'sec1', date: today(), records: [{ studentProfileId: 's2', status: 'PRESENT' }, { studentProfileId: 's1', status: 'ABSENT' }] })
  })
})

describe('grading', () => {
  it('refuses assessment weights that do not total 100 and then saves them', async () => {
    const user = await go(['ASSESSMENT_VIEW', 'ASSESSMENT_CONFIG_MANAGE'], '/grading')
    // The button waits for the current session/term to load; give that a little room under parallel test load.
    const setup = await screen.findAllByRole('button', { name: /Set up assessments/ }, { timeout: 5000 })
    await user.click(setup[0])
    const dialog = await screen.findByRole('dialog')
    await pick(user, /^Class/, /JSS 1/, dialog)
    await user.click(within(dialog).getByRole('checkbox', { name: 'Mathematics' }))
    const exam = within(dialog).getByLabelText('Assessment 3 weight')
    await user.clear(exam); await user.type(exam, '50')
    await user.click(within(dialog).getByRole('button', { name: 'Save assessments' }))
    expect(await within(dialog).findByText(/add up to exactly 100%/)).toBeInTheDocument()
    expect(calls('post', '/grading/assessments')).toHaveLength(0)
    await user.clear(exam); await user.type(exam, '60')
    await user.click(within(dialog).getByRole('button', { name: 'Save assessments' }))
    await waitFor(() => expect(calls('post', '/grading/assessments')).toHaveLength(1))
    expect(calls('post', '/grading/assessments')[0].body).toMatchObject({ termId: 't1', classId: 'c1', subjectIds: ['sub1'] })
    expect(calls('post', '/grading/assessments')[0].body.items.map((i: any) => [i.name, i.weightPercentage, i.maxScore])).toEqual([['CA 1', 20, 20], ['CA 2', 20, 20], ['Exam', 60, 60]])
  })

  it('blocks a score above the maximum, saves only what changed, then submits', async () => {
    const user = await go(['SCORE_VIEW', 'SCORE_CREATE', 'SCORE_SUBMIT'], '/grading')
    await pick(user, /Class section/, /JSS 1 A/)
    await pick(user, /^Subject/, /Mathematics/)
    const exam = await screen.findByLabelText('Exam score for Ada Obi')
    expect(screen.getByLabelText('CA 1 score for Ada Obi')).toHaveValue(15)
    await user.type(exam, '70')
    expect(screen.getByRole('button', { name: 'Save scores' })).toBeDisabled()
    expect(screen.getByRole('alert')).toHaveTextContent(/above the maximum/)
    await user.clear(exam); await user.type(exam, '55')
    await user.click(screen.getByRole('button', { name: 'Save scores' }))
    await waitFor(() => expect(calls('post', '/grading/scores/subject/batch')).toHaveLength(1))
    expect(calls('post', '/grading/scores/subject/batch')[0].body).toEqual({ classSectionId: 'sec1', subjectId: 'sub1', termId: 't1', students: [{ studentProfileId: 's1', scores: [{ assessmentConfigId: 'cfg2', scoreEarned: 55 }] }] })
    await user.click(await screen.findByRole('button', { name: 'Submit 1 scores' }))
    await waitFor(() => expect(calls('post', '/grading/scores/sc1/submit')).toHaveLength(1))
  })

  it('saves one student\'s boxes on their own, leaving the others unsaved', async () => {
    const user = await go(['SCORE_VIEW', 'SCORE_CREATE'], '/grading')
    await pick(user, /Class section/, /JSS 1 A/)
    await pick(user, /^Subject/, /Mathematics/)
    await user.type(await screen.findByLabelText('Exam score for Ada Obi'), '55')
    await user.type(screen.getByLabelText('Exam score for Tolu Eze'), '40')
    await user.click(screen.getByRole('button', { name: 'Save scores for Ada Obi' }))
    await waitFor(() => expect(calls('post', '/grading/scores/subject')).toHaveLength(1))
    expect(calls('post', '/grading/scores/subject')[0].body).toEqual({ classSectionId: 'sec1', subjectId: 'sub1', termId: 't1', studentProfileId: 's1', scores: [{ assessmentConfigId: 'cfg2', scoreEarned: 55 }] })
    expect(calls('post', '/grading/scores/subject/batch')).toHaveLength(0)
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Save scores for Ada Obi' })).toBeNull())
    expect(screen.getByLabelText('Exam score for Tolu Eze')).toHaveValue(40)
    expect(screen.getByRole('button', { name: 'Save scores for Tolu Eze' })).toBeInTheDocument()
  })

  it('does not let a row be saved while one of its boxes is above the maximum', async () => {
    const user = await go(['SCORE_VIEW', 'SCORE_CREATE'], '/grading')
    await pick(user, /Class section/, /JSS 1 A/)
    await pick(user, /^Subject/, /Mathematics/)
    await user.type(await screen.findByLabelText('Exam score for Ada Obi'), '70')
    expect(screen.getByRole('button', { name: 'Save scores for Ada Obi' })).toBeDisabled()
    expect(calls('post', '/grading/scores/subject')).toHaveLength(0)
  })

  it('removes a saved score only after confirming', async () => {
    const user = await go(['SCORE_VIEW', 'SCORE_CREATE', 'SCORE_DELETE'], '/grading')
    await pick(user, /Class section/, /JSS 1 A/)
    await pick(user, /^Subject/, /Mathematics/)
    await user.click(await screen.findByRole('button', { name: 'Remove CA 1 score for Ada Obi' }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText(/CA 1 for Ada Obi \(15\) will be removed/)).toBeInTheDocument()
    expect(calls('delete', '/grading/scores/sc1')).toHaveLength(0)
    await user.click(within(dialog).getByRole('button', { name: 'Remove score' }))
    await waitFor(() => expect(calls('delete', '/grading/scores/sc1')).toHaveLength(1))
  })

  it('does not offer removing a score without the delete permission', async () => {
    const user = await go(['SCORE_VIEW', 'SCORE_CREATE'], '/grading')
    await pick(user, /Class section/, /JSS 1 A/)
    await pick(user, /^Subject/, /Mathematics/)
    expect(await screen.findByLabelText('CA 1 score for Ada Obi')).toHaveValue(15)
    expect(screen.queryByRole('button', { name: /^Remove / })).toBeNull()
  })

  it('shows the gap in the grade scale and adds a grade', async () => {
    const user = await go(['GRADE_SCALE_VIEW', 'GRADE_SCALE_MANAGE'], '/grading')
    expect(await screen.findByText(/Some scores have no grade yet: 0 to 70/)).toBeInTheDocument()
    await user.click(screen.getAllByRole('button', { name: /Add grade/ })[0])
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^Grade/), 'B')
    await user.type(within(dialog).getByLabelText(/^From/), '60')
    await user.type(within(dialog).getByLabelText(/^To/), '69.99')
    await user.type(within(dialog).getByLabelText(/^Name/), 'Good')
    await user.click(within(dialog).getByRole('button', { name: 'Add grade' }))
    await waitFor(() => expect(calls('post', '/grade-scales')[0]?.body).toEqual({ name: 'Good', gradeLabel: 'B', minScore: 60, maxScore: 69.99 }))
  })
})

describe('communication and notifications', () => {
  it('saves a news post as a draft, then publishes the existing one', async () => {
    const user = await go(['ANNOUNCEMENT_VIEW', 'ANNOUNCEMENT_CREATE', 'ANNOUNCEMENT_PUBLISH'], '/communication/news')
    expect(await screen.findByText('Open day')).toBeInTheDocument()
    await user.click(screen.getAllByRole('button', { name: /New post/ })[0])
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^Title/), 'Sports day')
    await user.type(within(dialog).getByLabelText(/^Post/), 'Friday at 9.')
    await user.click(within(dialog).getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(calls('post', '/communication/announcements')[0]?.body).toEqual({ title: 'Sports day', body: 'Friday at 9.' }))
    await user.click(await screen.findByRole('button', { name: 'Actions for Open day' }))
    await user.click(await screen.findByRole('menuitem', { name: 'Publish' }))
    await waitFor(() => expect(calls('post', '/communication/announcements/an1/publish')).toHaveLength(1))
  })

  it('sends a message to a group when the sender cannot browse users', async () => {
    const user = await go(['MESSAGE_VIEW', 'MESSAGE_SEND'], '/communication/messages')
    await user.click((await screen.findAllByRole('button', { name: /New message/ }))[0])
    const dialog = await screen.findByRole('dialog')
    await user.selectOptions(within(dialog).getByLabelText(/^To/), 'PARENT')
    await user.type(within(dialog).getByLabelText(/^Subject/), 'Trip')
    await user.type(within(dialog).getByLabelText(/^Message/), 'Pay by Friday.')
    await user.click(within(dialog).getByRole('button', { name: 'Send message' }))
    await waitFor(() => expect(calls('post', '/communication/messages')[0]?.body).toEqual({ subject: 'Trip', body: 'Pay by Friday.', audienceRole: 'PARENT' }))
  })

  it('marks an alert as read', async () => {
    const user = await go(['NOTIFICATION_VIEW'], '/notifications')
    expect(await screen.findByRole('link', { name: 'Notifications, 1 unread' })).toBeInTheDocument()
    expect(await screen.findByText('Fee overdue')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Mark Fee overdue as read' }))
    await waitFor(() => expect(calls('patch', '/notifications/n1/read')).toHaveLength(1))
  })
})

describe('password recovery', () => {
  it('asks for a reset link and sends the security-check placeholder when the check is off', async () => {
    const user = await go([], '/forgot-password')
    await user.type(await screen.findByLabelText(/^Email/), 'ada@school.edu')
    await user.click(screen.getByRole('button', { name: 'Send reset link' }))
    await waitFor(() => expect(calls('post', '/auth/forgot-password')[0]?.body).toEqual({ email: 'ada@school.edu', recaptchaToken: 'recaptcha-not-required' }))
    expect(await screen.findByText('Check your email')).toBeInTheDocument()
  })
})

describe('announcements (broadcasts)', () => {
  const PUBLISH = ['NOTIFICATION_VIEW', 'ANNOUNCEMENT_VIEW', 'ANNOUNCEMENT_PUBLISH']

  it('lists them with a status chip and delivery count, and has its own sidebar entry', async () => {
    await go(PUBLISH, '/communication/broadcasts')
    const nav = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(nav).getByRole('link', { name: 'Announcements' })).toBeInTheDocument()
    expect(within(nav).getByRole('link', { name: 'News' })).toBeInTheDocument()
    const sending = await screen.findByRole('button', { name: 'Open Fees reminder' })
    expect(within(sending).getByText('Sending')).toBeInTheDocument()
    expect(within(sending).getByText('4/10')).toBeInTheDocument()
    expect(within(screen.getByRole('button', { name: 'Open Resumption' })).getByText('Draft')).toBeInTheDocument()
    expect(within(screen.getByRole('button', { name: 'Open Trip notice' })).getByText('Failed')).toBeInTheDocument()
    expect(within(screen.getByRole('button', { name: 'Open Sports day' })).getByText('Partly failed')).toBeInTheDocument()
  })

  it('asks for both failed statuses under the Failed filter', async () => {
    const user = await go(PUBLISH, '/communication/broadcasts')
    await screen.findByRole('button', { name: 'Open Resumption' })
    await user.click(screen.getByRole('radio', { name: 'Failed' }))
    await screen.findByRole('button', { name: 'Open Trip notice' })
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Open Resumption' })).toBeNull(), { timeout: 4000 })
    const asked = seen.filter((r) => r.url === '/notifications/broadcasts').map((r) => r.params?.status)
    expect(asked).toEqual(expect.arrayContaining(['FAILED', 'PARTIALLY_FAILED']))
    expect(screen.getByRole('button', { name: 'Open Trip notice' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Open Sports day' })).toBeInTheDocument()
  })

  it('checks the form before sending anything', async () => {
    const user = await go(PUBLISH, '/communication/broadcasts')
    await user.click((await screen.findAllByRole('button', { name: /New announcement/ }))[0])
    await user.click(await screen.findByRole('button', { name: 'Send now' }))
    const alerts = (await screen.findAllByRole('alert')).map((a) => a.textContent).join(' | ')
    expect(alerts).toContain('Add a title.'); expect(alerts).toContain('Write the message.'); expect(alerts).toContain('Choose who it is for')
    expect(calls('post', '/notifications/broadcast')).toHaveLength(0)
  })

  it('saves a draft with the channel-specific recipient token and the required action', async () => {
    const user = await go(PUBLISH, '/communication/broadcasts')
    await user.click((await screen.findAllByRole('button', { name: /New announcement/ }))[0])
    await user.click(await screen.findByRole('checkbox', { name: 'Parents' }))
    await user.type(screen.getByLabelText(/^Title/), 'Resumption notice')
    await user.click(screen.getByLabelText(/^Message/))
    await user.paste('Dear {{school_name}} parents')
    await user.click(screen.getByRole('button', { name: 'Save as draft' }))
    await waitFor(() => expect(calls('post', '/notifications/broadcast')).toHaveLength(1))
    expect(calls('post', '/notifications/broadcast')[0].body).toEqual({
      action: 'SAVE_DRAFT', channel: 'EMAIL', title: 'Resumption notice', plainTextMessage: 'Dear {{school_name}} parents',
      recipients: ['ROLE:PARENT:EMAIL'], emailTemplateName: 'custom-notification',
    })
  })

  it('confirms before sending, queues it, and then shows the queued status instead of "sent"', async () => {
    const user = await go(PUBLISH, '/communication/broadcasts')
    await user.click((await screen.findAllByRole('button', { name: /New announcement/ }))[0])
    await user.click(await screen.findByRole('radio', { name: 'SMS' }))
    await user.click(screen.getByRole('checkbox', { name: 'Parents' }))
    await user.type(screen.getByLabelText(/^Title/), 'Resumption notice')
    await user.type(screen.getByLabelText(/^Message/), 'See you Monday')
    await user.click(screen.getByRole('button', { name: 'Send now' }))
    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent('by SMS to Parents')
    expect(calls('post', '/notifications/broadcast')).toHaveLength(0)
    await user.click(within(dialog).getByRole('button', { name: 'Send now' }))
    await waitFor(() => expect(calls('post', '/notifications/broadcast')).toHaveLength(1))
    expect(calls('post', '/notifications/broadcast')[0].body).toMatchObject({ action: 'SEND_NOW', channel: 'SMS', recipients: ['ROLE:PARENT:PHONE'] })
    expect((await screen.findAllByText(/Queued for sending/)).length).toBeGreaterThan(0)
    expect(screen.queryByRole('button', { name: /^Retry/ })).toBeNull()
    expect(screen.queryByText(/^Sent\.?$/)).toBeNull()
  })

  it('reopens a draft from the server, with its saved details, and keeps attachments when saving', async () => {
    const user = await go(PUBLISH, '/communication/broadcasts')
    await user.click(await screen.findByRole('button', { name: 'Open Resumption' }))
    await user.click(await screen.findByRole('button', { name: /Edit draft/ }))
    expect(await screen.findByDisplayValue('Resumption')).toBeInTheDocument()
    expect(screen.getByDisplayValue('Dear Greenfield parents')).toBeInTheDocument()
    expect(screen.getByDisplayValue('<p>Hi</p>')).toBeInTheDocument()
    expect(screen.getByDisplayValue('Second Term')).toBeInTheDocument()
    expect(screen.getByDisplayValue('office@school.edu')).toBeInTheDocument()
    expect(screen.getByRole('checkbox', { name: 'Parents' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByText('letter.pdf')).toBeInTheDocument()
    expect(calls('get', '/notifications/broadcasts/b1').length).toBeGreaterThan(0)
    await user.click(screen.getByRole('button', { name: 'Save as draft' }))
    await waitFor(() => expect(calls('put', '/notifications/broadcasts/b1')).toHaveLength(1))
    const body = calls('put', '/notifications/broadcasts/b1')[0].body
    expect(body).toMatchObject({ action: 'SAVE_DRAFT', recipients: ['ROLE:PARENT:EMAIL', 'office@school.edu'], customVariables: { term: 'Second Term' }, templateVariables: { customHtmlContent: '<p>Hi</p>' } })
    expect(body).not.toHaveProperty('attachments') // omitted means the server keeps the existing ones
  })

  it('shows why it failed, who it failed for, and retries only from a failed status', async () => {
    const user = await go(PUBLISH, '/communication/broadcasts')
    await user.click(await screen.findByRole('button', { name: 'Open Trip notice' }))
    expect(await screen.findByText('Mail server refused the connection')).toBeInTheDocument()
    expect(await screen.findByText('ngozi@mail.com')).toBeInTheDocument()
    expect(screen.getByText('Mailbox full')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Edit draft/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /Delete draft/ })).toBeNull()
    await user.click(screen.getByRole('button', { name: /Retry/ }))
    await waitFor(() => expect(calls('post', '/notifications/broadcasts/b3/retry')).toHaveLength(1))
  })

  it('follows a sending announcement on its own and stops once it is delivered', async () => {
    const user = await go(PUBLISH, '/communication/broadcasts')
    await user.click(await screen.findByRole('button', { name: 'Open Fees reminder' }))
    expect((await screen.findAllByText('Sending'))[0]).toBeInTheDocument()
    await waitFor(() => expect(screen.getByText('10/10')).toBeInTheDocument(), { timeout: 9000 })
    expect(screen.queryAllByText('Sending')).toHaveLength(0)
    const asked = calls('get', '/notifications/broadcasts/b2').length
    await new Promise((r) => setTimeout(r, 5600))
    expect(calls('get', '/notifications/broadcasts/b2').length).toBe(asked) // a final status is never polled again
  }, 25000)

  it('needs NOTIFICATION_VIEW as well, because the server asks for both', async () => {
    await go(['ANNOUNCEMENT_VIEW', 'ANNOUNCEMENT_PUBLISH'], '/communication/broadcasts')
    expect(await screen.findByText(/You don.t have access/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Open Resumption' })).toBeNull()
  })
  it('lets someone who can only view see everything but change nothing', async () => {
    const user = await go(['NOTIFICATION_VIEW', 'ANNOUNCEMENT_VIEW'], '/communication/broadcasts')
    await screen.findByRole('button', { name: 'Open Resumption' })
    expect(screen.queryByRole('button', { name: /New announcement/ })).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Open Resumption' }))
    expect(await screen.findByText(/needs permission to publish/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Send now/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /Edit draft/ })).toBeNull()
  })

  it('does not send a role when listing your own alerts, so the server uses your roles', async () => {
    const user = await go(['NOTIFICATION_VIEW'], '/notifications')
    await screen.findByText('Fee overdue')
    expect(seen.filter((r) => r.url === '/notifications').every((r) => r.params?.role === undefined)).toBe(true)
    expect(screen.queryByLabelText('Alerts for')).toBeNull()
    void user
  })
})

describe('delivery settings', () => {
  const open = async (permissions: string[] = ['NOTIFICATION_VIEW', 'ANNOUNCEMENT_VIEW', 'ANNOUNCEMENT_PUBLISH']) => {
    const user = await go(permissions, '/notifications', 'SCHOOL_OWNER')
    await user.click(await screen.findByRole('tab', { name: 'Delivery settings' }))
    await screen.findByRole('heading', { name: 'Delivery settings' })
    return user
  }
  const loaded = async () => {
    expect(await screen.findByLabelText(/^SMTP Host/)).toHaveValue('mail.x.com')
  }
  const customLoaded = async (user: ReturnType<typeof userEvent.setup>) => {
    await user.click(screen.getByRole('radio', { name: 'Custom group' }))
    await user.type(screen.getByLabelText(/^Setting group/), 'EMAIL')
    await user.click(screen.getByRole('button', { name: 'Load settings' }))
    await user.click(await screen.findByRole('button', { name: /Show additional settings/ }))
    expect(await screen.findByLabelText('SMTP_HOST')).toHaveValue('mail.x.com')
  }
  it('is hidden from non-owners even when they can read and publish announcements', async () => {
    await go(['NOTIFICATION_VIEW', 'ANNOUNCEMENT_VIEW', 'ANNOUNCEMENT_PUBLISH'], '/notifications')
    expect(await screen.findByRole('tab', { name: 'My alerts' })).toBeInTheDocument()
    expect(screen.queryByRole('tab', { name: 'Delivery settings' })).toBeNull()
  })
  it('is not offered with NOTIFICATION_SEND alone', async () => {
    await go(['NOTIFICATION_SEND'], '/notifications')
    expect(await screen.findByRole('tab', { name: 'Send & sent' })).toBeInTheDocument()
    expect(screen.queryByRole('tab', { name: 'Delivery settings' })).toBeNull()
  })
  it('is not offered with NOTIFICATION_MANAGE alone (the server asks for NOTIFICATION_VIEW and ANNOUNCEMENT_VIEW)', async () => {
    await go(['NOTIFICATION_VIEW', 'NOTIFICATION_MANAGE'], '/notifications')
    expect(await screen.findByRole('tab', { name: 'My alerts' })).toBeInTheDocument()
    expect(screen.queryByRole('tab', { name: 'Delivery settings' })).toBeNull()
  })
  it('lets an owner without ANNOUNCEMENT_PUBLISH read the settings but not change them or send a test', async () => {
    const user = await open(['NOTIFICATION_VIEW', 'ANNOUNCEMENT_VIEW'])
    await loaded()
    expect(screen.getByLabelText(/^SMTP Host/)).toHaveAttribute('readonly')
    expect(screen.getByLabelText(/^Password \/ API Token/)).toHaveAttribute('type', 'password')
    expect(screen.queryByRole('button', { name: 'Save settings' })).toBeNull()
    expect(screen.queryByRole('button', { name: /Add custom key/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /Test SMTP Connection/ })).toBeNull()
    void user
  })
  it('asks for a group before loading anything', async () => {
    const user = await open()
    const before = seen.filter((r) => r.url.startsWith('/notifications/settings')).length
    await user.click(screen.getByRole('radio', { name: 'Custom group' }))
    await user.click(screen.getByRole('button', { name: 'Load settings' }))
    expect(await screen.findByText('Enter the setting group')).toBeInTheDocument()
    expect(seen.filter((r) => r.url.startsWith('/notifications/settings'))).toHaveLength(before)
  })
  it('shows a group, hides secret values, and sends only what was changed', async () => {
    const user = await open()
    await loaded()
    expect(screen.getByLabelText(/^SMTP Host/)).toHaveAttribute('type', 'text')
    expect(screen.getByLabelText(/^Password \/ API Token/)).toHaveAttribute('type', 'password')
    expect(screen.getByRole('button', { name: 'Save settings' })).toBeDisabled()
    const port = screen.getByLabelText(/^Port/)
    await user.clear(port); await user.type(port, '587')
    await user.click(screen.getByRole('button', { name: 'Save settings' }))
    await waitFor(() => expect(calls('post', '/notifications/settings')).toHaveLength(1))
    expect(calls('post', '/notifications/settings')[0].body).toEqual({ settingGroup: 'EMAIL', configurations: { SMTP_PORT: '587' } })
  })
  it('adds a new setting', async () => {
    const user = await open()
    await customLoaded(user)
    await user.click(screen.getByRole('button', { name: /Add custom key/ }))
    await user.type(screen.getByLabelText('New setting name'), 'CUSTOM_FROM')
    await user.type(screen.getByLabelText('New setting value'), 'noreply@x.com')
    await user.click(screen.getByRole('button', { name: 'Save settings' }))
    await waitFor(() => expect(calls('post', '/notifications/settings')).toHaveLength(1))
    expect(calls('post', '/notifications/settings')[0].body).toEqual({ settingGroup: 'EMAIL', configurations: { CUSTOM_FROM: 'noreply@x.com' } })
  })
  it('refuses a new setting whose name is already listed', async () => {
    const user = await open()
    await customLoaded(user)
    await user.click(screen.getByRole('button', { name: /Add custom key/ }))
    await user.type(screen.getByLabelText('New setting name'), 'SMTP_HOST')
    await user.type(screen.getByLabelText('New setting value'), 'other.com')
    await user.click(screen.getByRole('button', { name: 'Save settings' }))
    expect(await screen.findByText('"SMTP_HOST" is already listed.')).toBeInTheDocument()
    expect(calls('post', '/notifications/settings')).toHaveLength(0)
  })
  it('sends a test email and shows the server\'s answer', async () => {
    const user = await open()
    await loaded()
    await user.click(await screen.findByRole('button', { name: /Test SMTP Connection/ }))
    expect(await screen.findByText('Test email sent to ada@school.edu')).toBeInTheDocument()
    expect(calls('post', '/notifications/test/email')).toHaveLength(1)
  })
})
