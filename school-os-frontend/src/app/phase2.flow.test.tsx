import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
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
import type { TenantPlanResource } from '@/lib/api/subscription'
import { resetGuide } from '@/features/onboarding/onboarding-store'

const SLUG = 'greenfield-academy'
let perms: string[] = []
let seen: { method: string; url: string; body?: any; params?: any }[] = []
let brandingLogo: Record<string, unknown> | null = null
let parentLinks: { here: boolean; elsewhere: boolean } = { here: true, elsewhere: false }
let guideNewSchool = false
let guideWithBranches = false
let guideFees = false
const makeTicket = (over: Record<string, unknown> = {}) => ({
  id: 't1', ticketNumber: 'SUP-1001', subject: 'Cannot print report cards', description: 'The PDF is blank.\nPlease help.', category: 'TECHNICAL_ISSUE', priority: 'HIGH', status: 'WAITING_FOR_CUSTOMER',
  createdBy: { id: 'u9', name: 'Ada Obi' }, branch: { id: 'b1', name: 'Main Campus' }, assignedTo: { id: 'p1', name: 'Sade from support' },
  createdAt: '2026-11-02T09:00:00Z', updatedAt: '2026-11-03T10:00:00Z', messageCount: 1,
  messages: [
    { id: 'm0', senderType: 'PLATFORM_ADMIN', sender: { name: 'Sade' }, message: 'SECRET INTERNAL NOTE', internal: true, createdAt: '2026-11-03T09:00:00Z' },
    { id: 'm1', senderType: 'PLATFORM_ADMIN', sender: { name: 'Sade' }, message: 'Which browser are you using?', internal: false, createdAt: '2026-11-03T10:00:00Z' },
  ],
  attachments: [{ id: 'a1', fileName: 'screenshot.png', fileSize: 2048 }, { id: 'a2', messageId: 'm1', fileName: 'steps.pdf', fileSize: 1048576 }],
  history: [
    { id: 'h1', action: 'CREATED', createdAt: '2026-11-02T09:00:00Z' },
    { id: 'h2', action: 'STATUS_CHANGED', oldValue: 'OPEN', newValue: 'WAITING_FOR_CUSTOMER', createdAt: '2026-11-03T10:00:00Z' },
  ],
  ...over,
})
let ticket: ReturnType<typeof makeTicket> = makeTicket()
const book1 = { id: 'bk1', title: 'Things Fall Apart', author: 'Chinua Achebe', isbn: '9780385474542', category: 'Fiction', publishedYear: 1958, totalCopies: 5, availableCopies: 3, archived: false, createdAt: '2026-09-01T09:00:00Z', updatedAt: '2026-09-02T09:00:00Z' }
const book2 = { id: 'bk2', title: 'Half of a Yellow Sun', author: 'Chimamanda Adichie', category: 'Fiction', publishedYear: 2006, totalCopies: 2, availableCopies: 0, archived: false }
const book3 = { id: 'bk3', title: 'Old Atlas', totalCopies: 1, availableCopies: 1, archived: true }
const loan1 = { id: 'ln1', bookId: 'bk1', bookTitle: 'Things Fall Apart', borrowerId: 's1', borrowerName: 'Ngozi Eze', dueDate: '2020-01-01', issuedAt: '2019-12-01T09:00:00Z', status: 'ISSUED' }
const loan2 = { id: 'ln2', bookId: 'bk2', bookTitle: 'Half of a Yellow Sun', borrowerId: 'u1', borrowerName: 'Tunde Bello', dueDate: '2026-12-31', issuedAt: '2026-11-01T09:00:00Z', returnedAt: '2026-11-05T09:00:00Z', status: 'RETURNED' }
const job1 = { id: 'j1', branchId: 'b1', reportType: 'Attendance summary', parameters: 'class=JSS1', status: 'COMPLETED', createdAt: '2026-11-09T09:00:00Z', completedAt: '2026-11-09T09:01:00Z' }
const job2 = { id: 'j2', branchId: 'b1', reportType: 'Fee collection', status: 'QUEUED', createdAt: '2026-11-10T09:00:00Z' }
const job3 = { id: 'j3', branchId: 'b1', reportType: 'Class performance', status: 'FAILED', createdAt: '2026-11-08T09:00:00Z', completedAt: '2026-11-08T09:02:00Z' }
const auditRows = [
  { id: 'au1', branchId: 'b1', actorId: 'aaaaaaaa-1111-2222-3333-444444444444', action: 'STUDENT_UPDATED', entityType: 'Student', entityId: 'eeeeeeee-1111-2222-3333-444444444444', details: '{"firstName":"Ada"}', createdAt: '2026-11-09T10:00:00Z' },
  { id: 'au2', actorId: 'bbbbbbbb-1111-2222-3333-444444444444', action: 'LOGIN', entityType: 'User', details: 'Signed in', createdAt: '2026-11-09T08:00:00Z' },
]
const reportCard = { id: 'rc1', studentName: 'Ada Obi', admissionNumber: 'GA/2026/0001', totalScore: 540, averageScore: 67.5, position: 3, status: 'DRAFT', subjects: [], teacherRemark: 'Good effort', principalRemark: 'Keep going', term: { id: 't1', name: 'First Term' }, academicSession: { id: 'x', name: '2026/2027' } }
const asset1 = { id: 'as1', name: 'Term calendar', fileName: 'calendar.pdf', category: 'DOCUMENT', contentType: 'application/pdf', sizeBytes: 204800, sha256: 'abc123def', uploadedBy: { id: 'u1', name: 'Folake Bello' }, schoolLogo: false, createdAt: '2026-11-01T09:00:00Z' }
const asset2 = { id: 'as2', name: 'crest.png', fileName: 'crest.png', category: 'LOGO', contentType: 'image/png', sizeBytes: 2048, sha256: 'ffee00', schoolLogo: true, createdAt: '2026-10-01T09:00:00Z' }
const legalReqs = [
  { documentKey: 'terms', title: 'Terms of Service', versionId: 'v1', versionLabel: '2.0', effectiveDate: '2026-10-01', scope: 'ORGANIZATION', accepted: false, canAccept: true },
  { documentKey: 'privacy', title: 'Privacy Policy', versionId: 'v2', versionLabel: '1.4', effectiveDate: '2026-09-01', scope: 'USER', accepted: true, acceptedAt: '2026-10-05T09:00:00Z', canAccept: true },
]

const user1 = { id: 'u1', firstName: 'Tunde', lastName: 'Bello', email: 'tunde@school.edu', isActive: true, createdAt: '2026-09-01T09:00:00Z' }
const page = (content: unknown[]) => ({ content, page: { totalElements: content.length, totalPages: 1, number: 0, size: 20 } })
const planResources: TenantPlanResource[] = [
  { code: 'academic_sessions', name: 'Academic sessions', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'student_bulk_import', name: 'Bulk student import', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'report_generation', name: 'Report generation', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'report_card_generation', name: 'Report card generation', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'report_export', name: 'Report export', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'asset_upload', name: 'File uploads', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'max_users', name: 'Maximum users', type: 'LIMIT', limit: 100, used: 2, remaining: 98, allowed: true },
  { code: 'max_students', name: 'Maximum students', type: 'LIMIT', limit: 500, used: 10, remaining: 490, allowed: true },
  { code: 'max_branches', name: 'Maximum branches', type: 'LIMIT', limit: 5, used: 1, remaining: 4, allowed: true },
  { code: 'storage_limit_mb', name: 'Storage limit', type: 'LIMIT', limit: 1024, used: 50, remaining: 974, allowed: true },
]
const roles = [
  { id: 'r1', name: 'Teacher', description: 'Teaches classes', systemRole: true, active: true, permissionCodes: ['STUDENT_VIEW', 'ATTENDANCE_MARK'] },
  { id: 'r2', name: 'Accountant', description: 'Handles fees', systemRole: false, active: true, permissionCodes: ['PAYMENT_VIEW'] },
]
const catalogue = [
  { id: 'p1', code: 'STUDENT_VIEW', name: 'View students', description: 'See the student list', module: 'STUDENT' },
  { id: 'p2', code: 'STUDENT_CREATE', name: 'Enroll students', module: 'STUDENT' },
  { id: 'p3', code: 'FEE_VIEW', name: 'View fees', module: 'FEE' },
]
const assignment = { id: 'a1', role: { id: 'r1', name: 'Teacher' }, scopeType: 'BRANCH', branchId: 'b1', branchName: 'Main Campus', resources: [{ id: 'x1', resourceType: 'CLASS_SECTION', resourceId: 'sec1', name: 'JSS 1 A' }], createdAt: '2026-09-02T09:00:00Z' }

function backend() {
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const url = cfg.url ?? ''
    const method = (cfg.method ?? 'get').toLowerCase()
    seen.push({ method, url, params: cfg.params, body: typeof cfg.data === 'string' ? JSON.parse(cfg.data) : cfg.data instanceof FormData ? { file: (cfg.data.get('file') as File | null)?.name } : undefined })
    const ok = (data: unknown = {}) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    const key = `${method} ${url}`
    switch (key) {
      case 'get /public/schools/resolve': return ok({ id: 'o1', name: 'Greenfield Academy', slug: SLUG })
      case 'get /public/config': return ok({ recaptchaEnabled: false })
      case 'post /auth/login': return ok({ accessToken: 'A1', refreshToken: 'R1', user: { id: 'me', email: 'ada@school.edu', firstName: 'Ada', lastName: 'Obi', organizationId: 'o1', assignments: [{ assignmentId: 'x', role: { id: 'rr', name: 'Anything' }, scope: { type: 'ORGANIZATION' }, permissions: perms }] } })
      case 'get /notifications/unread-count': return ok({ count: 0 })
      case 'get /subscription/current': return ok(activeSubscription)
      case 'get /subscription/resources': return ok(entitledResources(planResources))
      case 'get /legal/requirements': return ok(legalReqs)
      case 'post /legal/acceptances': return ok({ id: 'ac1' })
      case 'get /legal/acceptances': return ok(page([{ id: 'ac0', documentKey: 'privacy', title: 'Privacy Policy', versionLabel: '1.4', userEmail: 'ada@school.edu', acceptedAt: '2026-10-05T09:00:00Z', ipAddress: '10.0.0.7' }]))
      case 'post /legal/data-requests': return ok({ reference: 'DSR-1001', dueAt: '2026-12-08T00:00:00Z', message: 'We have your request.' })
      case 'get /public/legal/documents': return ok([{ key: 'terms', title: 'Terms of Service', category: 'TERMS', versionLabel: '2.0', effectiveDate: '2026-10-01' }])
      case 'get /public/legal/documents/terms': return ok({ key: 'terms', title: 'Terms of Service', versionLabel: '2.0', format: 'MARKDOWN', content: '# Terms\n\nYou agree to **be kind**.\n\n[bad](javascript:alert(1))\n\n- one\n- two' })
      case 'post /public/legal/data-requests': return ok({ reference: 'DSR-2002', message: 'Request received.' })
      case 'get /branding': return ok(brandingLogo ? { logo: brandingLogo } : {})
      case 'get /branding/logo': return ok(new Blob(['x'], { type: 'image/png' }))
      case 'post /assets': return ok({ id: 'as1', name: 'crest.png', fileName: 'crest.png' })
      case 'get /assets': return ok(page(cfg.params?.q === 'nothing' ? [] : [asset1, asset2]))
      case 'get /assets/usage': return ok({ usedBytes: 52428800, limitBytes: 104857600 })
      case 'get /assets/as1': return ok(asset1)
      case 'get /assets/as2': return ok(asset2)
      case 'get /assets/as1/content': return ok(new Blob(['pdf'], { type: 'application/pdf' }))
      case 'get /assets/as2/content': return ok(new Blob(['x'], { type: 'image/png' }))
      case 'delete /assets/as1': return ok()
      case 'put /branding/logo': brandingLogo = { id: 'as1', name: 'crest.png', fileName: 'crest.png', sizeBytes: 2048 }; return ok({ logo: brandingLogo })
      case 'delete /branding/logo': brandingLogo = null; return ok()
      case 'get /support/tickets': return ok(page([{ ...ticket, messages: undefined, attachments: undefined, history: undefined }, { ...makeTicket({ id: 't2', ticketNumber: 'SUP-1000', subject: 'Fee receipts', status: 'RESOLVED', priority: 'LOW', category: 'BILLING', messageCount: 3 }), messages: undefined, attachments: undefined, history: undefined }]))
      case 'post /support/tickets': return ok(makeTicket({ id: 't9', ticketNumber: 'SUP-1009', subject: JSON.parse(cfg.data).subject, status: 'OPEN', messages: [], attachments: [], history: [] }))
      case 'get /support/tickets/t1': return ok(ticket)
      case 'get /support/tickets/t9': return ok(makeTicket({ id: 't9', ticketNumber: 'SUP-1009', subject: 'Printer jams', status: 'OPEN', messages: [], attachments: [], history: [] }))
      case 'post /support/tickets/t1/messages': ticket = { ...ticket, messages: [...ticket.messages, { id: 'm2', senderType: 'SCHOOL_USER', sender: { name: 'Ada Obi' }, message: JSON.parse(cfg.data).message, internal: false, createdAt: '2026-11-04T08:00:00Z' }] }; return ok(ticket)
      case 'post /support/tickets/t1/reopen': ticket = { ...ticket, status: 'OPEN' }; return ok(ticket)
      case 'post /support/tickets/t1/attachments':
      case 'post /support/tickets/t9/attachments': return ok({ id: 'a9', fileName: 'log.txt' })
      case 'get /support/tickets/t1/attachments/a1': return ok(new Blob(['png'], { type: 'image/png' }))
      case 'get /library/books': return ok(page(cfg.params?.includeArchived ? [book1, book2, book3] : [book1, book2]))
      case 'get /library/books/bk1': return ok(book1)
      case 'post /library/books': return ok({ ...book1, id: 'bk9' })
      case 'put /library/books/bk1': return ok(book1)
      case 'post /library/books/bk1/archive': return ok({ ...book1, archived: true })
      case 'post /library/books/bk1/issue': return ok(loan1)
      case 'get /library/loans': return ok(page([loan1, loan2]))
      case 'post /library/loans/ln1/return': return ok({ ...loan1, status: 'RETURNED' })
      case 'get /library/reports': return ok({ totalBooks: 12, totalCopies: 40, availableCopies: 31, activeLoans: 9, overdueLoans: 2, generatedAt: '2026-11-10T08:00:00Z' })
      case 'get /report-card/results/staff/student/s1/term/t1': return ok(reportCard)
      case 'post /report-card/results/finalize': return ok()
      case 'patch /report-card/results/rc1/override': return ok({ ...reportCard, totalScore: 545 })
      case 'get /reports/jobs': return ok(page([job1, job2, job3]))
      case 'post /reports/jobs': return ok({ id: 'j9', reportType: 'Term summary', status: 'QUEUED' })
      case 'get /reports/jobs/j1': return ok(job1)
      case 'get /reports/jobs/j2': return ok(job2)
      case 'get /reports/jobs/j1/print': return ok(new Blob(['%PDF-1.4'], { type: 'application/pdf' }))
      case 'get /reports/jobs/j1/export': return ok(new Blob(['a,b'], { type: 'text/csv' }))
      case 'get /audit/logs': return ok(page(cfg.params?.action === 'NOPE' ? [] : auditRows))
      case 'get /branches': return ok(guideNewSchool && !guideWithBranches ? [] : [{ id: 'b1', name: 'Main Campus', isDefault: true, address: '1 School Rd', timezone: 'Africa/Lagos' }, { id: 'b2', name: 'Annex Campus' }])
      case 'get /organizations/me': return ok({ id: 'o1', name: 'Greenfield Academy', slug: SLUG, brandingConfig: {} })
      case 'get /users/branch': return ok(page([user1]))
      case 'get /users': return ok(page([user1]))
      case 'get /users/u1': return ok(user1)
      case 'get /users/u9': return ok({ ...user1, id: 'u9', firstName: 'New', lastName: 'Person' })
      case 'post /users': return ok({ ...user1, id: 'u9', firstName: 'New', lastName: 'Person' })
      case 'post /users/u1/disable': return ok({ ...user1, isActive: false })
      case 'get /users/u1/roles': case 'get /users/u1/roles/effective': case 'get /users/u9/roles': case 'get /users/u9/roles/effective': return ok(url.includes('u9') ? [] : [assignment])
      case 'post /users/u1/roles': return ok(assignment)
      case 'delete /users/u1/roles/a1': return ok()
      case 'get /roles': return ok(roles)
      case 'get /roles/permissions': return ok(catalogue)
      case 'post /roles': return ok({ id: 'r9' })
      case 'get /academic-sessions': return ok(guideNewSchool ? [] : [{ id: 'x', name: '2026/2027', isCurrent: true, startDate: '2026-09-01', endDate: '2027-07-31' }, { id: 'y', name: '2025/2026', startDate: '2025-09-01', endDate: '2026-07-31' }, ...(cfg.params?.includeArchived ? [{ id: 'z', name: '2024/2025', isArchived: true, startDate: '2024-09-01', endDate: '2025-07-31' }] : [])])
      case 'get /academic-sessions/z/terms': return ok([])
      case 'post /academic-sessions/z/reactivate': return ok({ id: 'z', isArchived: false })
      case 'delete /academic-sessions/terms/t5': return ok()
      case 'get /academic-sessions/x/terms': return ok([{ id: 't1', name: 'First Term', sequence: 1, status: 'ACTIVE', startDate: '2026-09-01', endDate: '2026-12-15' }])
      case 'get /academic-sessions/y/terms': return ok([{ id: 't5', name: 'Second Term', sequence: 2, status: 'SOFT_LOCKED' }, { id: 't6', name: 'Third Term', sequence: 3, status: 'ARCHIVED' }])
      case 'patch /academic-sessions/terms/t1/status': case 'put /academic-sessions/terms/t1/status': case 'patch /academic-sessions/terms/t5/status': case 'put /academic-sessions/terms/t5/status': return ok({})
      case 'delete /academic-sessions/y': return ok()
      case 'post /academic-sessions/y/activate': return ok({ id: 'y', isCurrent: true })
      case 'post /academic-sessions/x/terms': return ok({ id: 't2' })
      case 'get /academics/classes': return ok([{ id: 'c1', name: 'JSS 1', sectionCategory: 'JUNIOR_SECONDARY', sequence: 1, isActive: true }, ...(cfg.params?.includeArchived ? [{ id: 'c0', name: 'Old Class', sectionCategory: 'PRIMARY', sequence: 0, isActive: false }] : [])])
      case 'post /academics/classes/c0/reactivate': return ok({ id: 'c0', isActive: true })
      case 'post /academics/classes': return ok({ id: 'c2' })
      case 'get /academics/class-sections': return ok([{ id: 'sec1', name: 'A', capacity: 30, isActive: true, classId: 'c1', className: 'JSS 1', academicSessionId: 'x', academicSessionName: '2026/2027', classTeacherId: 'st1', classTeacherName: 'Mrs Bello' }, ...(cfg.params?.includeArchived ? [{ id: 'sec0', name: 'B', capacity: 25, isActive: false, classId: 'c1', className: 'JSS 1', academicSessionId: 'x', academicSessionName: '2026/2027' }] : [])])
      case 'post /academics/class-sections/sec0/reactivate': return ok({ id: 'sec0', isActive: true })
      case 'get /academics/class-sections/sec1/subjects': return ok([{ id: 'ss1', classSectionId: 'sec1', subjectId: 'sub1', subjectName: 'Mathematics', teacherId: 't1', teacherName: 'Folake Bello' }])
      case 'get /academics/subjects': return ok([{ id: 'sub1', name: 'Mathematics', code: 'MTH', isActive: true }, { id: 'sub2', name: 'English', code: 'ENG', isActive: true }, ...(cfg.params?.includeArchived ? [{ id: 'sub0', name: 'Latin', code: 'LAT', isActive: false }] : [])])
      case 'post /academics/subjects/sub0/reactivate': return ok({ id: 'sub0', isActive: true })
      case 'get /parents/par1/students': return ok(parentLinks.here ? [{ studentProfileId: 's1', firstName: 'Ada', lastName: 'Obi', admissionNumber: 'GA/2026/0001', classSectionName: 'JSS 1 A', relationship: 'MOTHER', isPrimaryContact: true }] : [])
      case 'get /parents/par1/has-children': return ok(parentLinks.elsewhere)
      case 'delete /parents/par1/students/s1': return ok()
      case 'post /branches': return ok({ id: 'b3' })
      case 'put /branches/b2': return ok({ id: 'b2' })
      case 'get /users/branch/parents': return ok(page([{ id: 'par1', firstName: 'Ngozi', lastName: 'Eze', email: 'ngozi@x.com', isActive: true }]))
      case 'get /students': return ok(page([{ id: 's1', firstName: 'Ada', lastName: 'Obi', admissionNumber: 'GA/2026/0001' }]))
      case 'post /parents/map-student': return ok({ id: 'm1' })
      case 'get /fee-structures': return ok(guideFees ? [{ id: 'fee1', name: 'Tuition', amount: 50000, isMandatory: true }] : [])
      case 'get /staff': return ok(page([{ id: 'st1', firstName: 'Folake', lastName: 'Bello', email: 'f@school.edu', active: true, roles: ['Teacher'] }]))
    }
    throw new AxiosError(`unmocked ${key}`, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
  }
}

async function go(permissions: string[], path: string) {
  perms = permissions
  const { router } = await import('./router')
  render(<QueryClientProvider client={bootstrapClient}><RouterProvider router={router} /></QueryClientProvider>)
  await act(async () => { await new Promise((r) => setTimeout(r, 60)) })
  await act(() => router.navigate({ to: `/${SLUG}/login` as never, replace: true }))
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
  await user.type(screen.getByLabelText(/^password/i), 'x-password')
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
  await screen.findAllByText(/Ada/)
  await act(() => router.navigate({ to: `/${SLUG}${path}` as never }))
  return user
}
const calls = (method: string, url: string) => seen.filter((r) => r.method === method && r.url === url)

// Load the whole app once, before the first test starts its clock.
beforeAll(async () => { await import('./router') })

beforeEach(() => {
  seen = []
  brandingLogo = null
  parentLinks = { here: true, elsewhere: false }
  guideNewSchool = false
  guideWithBranches = false
  guideFees = false
  ticket = makeTicket()
  if (!URL.createObjectURL) URL.createObjectURL = () => 'blob:logo'
  if (!URL.revokeObjectURL) URL.revokeObjectURL = () => {}
  sessionStorage.clear(); localStorage.clear(); tokens.clearAccess(); scope.setSlug(null)
  useAuth.setState({ status: 'idle', tenantSlug: null, user: null, assignments: [], organizationId: null, error: null })
  useWorkspace.setState({ activeBranchId: 'b1' })
  bootstrapClient.clear()
  scope.setSlug(SLUG)
  useAuth.getState().switchTenant(SLUG)
  backend()
})

describe('roles and permissions', () => {
  it('builds a role from searchable, grouped permissions', async () => {
    const user = await go(['ROLE_VIEW', 'ROLE_CREATE', 'PERMISSION_VIEW'], '/admin/roles')
    expect((await screen.findAllByText('Teacher')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('Built-in').length).toBeGreaterThan(0)
    await user.click(screen.getByRole('button', { name: /New role/ }))
    await user.type(await screen.findByLabelText(/^Role name/), 'Registrar')
    await user.type(await screen.findByLabelText('Search permissions'), 'student')
    expect(screen.queryByText('View fees')).toBeNull()
    await user.click(await screen.findByLabelText('Select all Student permissions'))
    expect(screen.getByText('2 selected')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Create role' }))
    await waitFor(() => expect(calls('post', '/roles')).toHaveLength(1))
    expect(calls('post', '/roles')[0].body).toMatchObject({ name: 'Registrar', permissionCodes: expect.arrayContaining(['STUDENT_VIEW', 'STUDENT_CREATE']) })
  })

  it('requires a name', async () => {
    const user = await go(['ROLE_VIEW', 'ROLE_CREATE'], '/admin/roles')
    await user.click(await screen.findByRole('button', { name: /New role/ }))
    await user.click(await screen.findByRole('button', { name: 'Create role' }))
    expect(await screen.findByText('Enter a role name')).toBeInTheDocument()
    expect(calls('post', '/roles')).toHaveLength(0)
  })

  it('imports missing recommended roles and refreshes existing ones', async () => {
    const user = await go(['ROLE_VIEW', 'ROLE_CREATE', 'PERMISSION_VIEW'], '/admin/roles')
    await user.click(await screen.findByRole('button', { name: /Import recommended roles/ }))
    expect(await screen.findByText(/All 11 presets are selected by default/)).toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: 'Import SCHOOL_OWNER' })).toBeNull()
    expect(await screen.findByText(/preset permissions are not in the current catalogue/)).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Import / update 10 roles' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Import / update 10 roles' }))
    await waitFor(() => expect(calls('post', '/roles')).toHaveLength(9))
    expect(calls('patch', '/roles/r1')).toHaveLength(0)
    await waitFor(() => expect(calls('patch', '/roles/r2')).toHaveLength(1))
    const names = calls('post', '/roles').map((c) => c.body.name)
    expect(names).not.toContain('SCHOOL_OWNER')
    expect(names).not.toContain('TEACHER')
    expect(names).not.toContain('ACCOUNTANT')
    expect(names).toContain('SCHOOL_ADMINISTRATOR')
    expect(new Set(names).size).toBe(9)
    expect(calls('post', '/users/u1/roles')).toHaveLength(0)
  })

  it('leaves a deselected recommended role out of the import', async () => {
    const user = await go(['ROLE_VIEW', 'ROLE_CREATE', 'PERMISSION_VIEW'], '/admin/roles')
    await user.click(await screen.findByRole('button', { name: /Import recommended roles/ }))
    await user.click(await screen.findByRole('checkbox', { name: 'Import LIBRARIAN' }))
    expect(await screen.findByRole('button', { name: 'Import / update 9 roles' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Import / update 9 roles' }))
    await waitFor(() => expect(calls('post', '/roles')).toHaveLength(8))
    expect(calls('post', '/roles').map((c) => c.body.name)).not.toContain('LIBRARIAN')
  })

  it('is read-only without the update permission', async () => {
    const user = await go(['ROLE_VIEW'], '/admin/roles')
    expect(screen.queryByRole('button', { name: /New role/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /Import recommended roles/ })).toBeNull()
    await user.click((await screen.findAllByText('Accountant'))[0])
    expect(await screen.findByText('You can see this role but not change it.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save role' })).toBeNull()
  })
})

describe('users', () => {
  it('only offers the actions the person is allowed to take', async () => {
    const user = await go(['USER_VIEW', 'USER_DISABLE'], '/admin/users')
    await screen.findAllByText('Tunde Bello')
    expect(screen.queryByRole('button', { name: /Add user/ })).toBeNull()
    await user.click(screen.getAllByRole('button', { name: 'Actions for Tunde Bello' })[0])
    expect(await screen.findByRole('menuitem', { name: 'Manage access' })).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: 'Disable account' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Reset password' })).toBeNull()
    expect(screen.queryByRole('menuitem', { name: 'Edit details' })).toBeNull()
  })

  it('asks before disabling an account and says what happens', async () => {
    const user = await go(['USER_VIEW', 'USER_DISABLE'], '/admin/users')
    await screen.findAllByText('Tunde Bello')
    await user.click(screen.getAllByRole('button', { name: 'Actions for Tunde Bello' })[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Disable account' }))
    expect(await screen.findByText(/will not be able to sign in/)).toBeInTheDocument()
    expect(calls('post', '/users/u1/disable')).toHaveLength(0)
    await user.click(screen.getByRole('button', { name: 'Disable account' }))
    await waitFor(() => expect(calls('post', '/users/u1/disable')).toHaveLength(1))
  })

  it('creates a user with a generated password and shows it once', async () => {
    const user = await go(['USER_VIEW', 'USER_CREATE'], '/admin/users')
    await user.click(await screen.findByRole('button', { name: /Add user/ }))
    await user.type(await screen.findByLabelText(/^First name/), 'New')
    await user.type(screen.getByLabelText(/^Last name/), 'Person')
    await user.type(screen.getByLabelText(/^Email/), 'new@school.edu')
    await user.click(screen.getByRole('button', { name: /Generate/ }))
    await user.click(screen.getByRole('button', { name: 'Create user' }))
    await waitFor(() => expect(calls('post', '/users')).toHaveLength(1))
    const sent = calls('post', '/users')[0].body
    expect(sent.password.length).toBeGreaterThanOrEqual(8)
    expect(sent).toMatchObject({ firstName: 'New', lastName: 'Person', email: 'new@school.edu' })
    expect(await screen.findByText('This is the only time it will be shown. They will be asked to use it to sign in.')).toBeInTheDocument()
    expect(screen.getByText(sent.password)).toBeInTheDocument()
  })

  it('rejects a short password before sending', async () => {
    const user = await go(['USER_VIEW', 'USER_CREATE'], '/admin/users')
    await user.click(await screen.findByRole('button', { name: /Add user/ }))
    await user.type(await screen.findByLabelText(/^First name/), 'A')
    await user.type(screen.getByLabelText(/^Last name/), 'B')
    await user.type(screen.getByLabelText(/^Email/), 'a@b.co')
    await user.type(screen.getByLabelText(/^Temporary password/), 'short')
    await user.click(screen.getByRole('button', { name: 'Create user' }))
    expect(await screen.findByText('Use at least 8 characters')).toBeInTheDocument()
    expect(calls('post', '/users')).toHaveLength(0)
  })
})

describe('assigning roles', () => {
  it('assigns a role to one branch and explains the result', async () => {
    const user = await go(['USER_VIEW', 'ROLE_VIEW', 'ROLE_ASSIGN'], '/admin/users/u1')
    await user.click(await screen.findByRole('button', { name: /Assign a role/ }))
    await user.click(await screen.findByLabelText(/^Role/))
    await user.click(await screen.findByRole('option', { name: /Accountant/ }))
    expect(await screen.findByText(/will have/)).toHaveTextContent('Tunde Bello will have Accountant in Main Campus')
    await user.click(screen.getAllByRole('button', { name: 'Assign role' }).at(-1)!)
    await waitFor(() => expect(calls('post', '/users/u1/roles')).toHaveLength(1))
    expect(calls('post', '/users/u1/roles')[0].body).toEqual({ roleId: 'r2', scopeType: 'BRANCH', branchId: 'b1' })
  })

  it('can assign across the whole school, with no branch', async () => {
    const user = await go(['USER_VIEW', 'ROLE_VIEW', 'ROLE_ASSIGN'], '/admin/users/u1')
    await user.click(await screen.findByRole('button', { name: /Assign a role/ }))
    await user.click(await screen.findByLabelText(/^Role/))
    await user.click(await screen.findByRole('option', { name: /Teacher/ }))
    await user.click(screen.getByRole('radio', { name: 'Whole school' }))
    expect(screen.queryByLabelText(/^Branch/)).toBeNull()
    await user.click(screen.getAllByRole('button', { name: 'Assign role' }).at(-1)!)
    await waitFor(() => expect(calls('post', '/users/u1/roles')).toHaveLength(1))
    expect(calls('post', '/users/u1/roles')[0].body).toEqual({ roleId: 'r1', scopeType: 'ORGANIZATION' })
  })

  it('will not assign without choosing a role', async () => {
    const user = await go(['USER_VIEW', 'ROLE_VIEW', 'ROLE_ASSIGN'], '/admin/users/u1')
    await user.click(await screen.findByRole('button', { name: /Assign a role/ }))
    await user.click(screen.getAllByRole('button', { name: 'Assign role' }).at(-1)!)
    expect(await screen.findByText('Choose a role')).toBeInTheDocument()
    expect(calls('post', '/users/u1/roles')).toHaveLength(0)
  })

  it('summarises what a person can do, in plain words', async () => {
    await go(['USER_VIEW', 'ROLE_VIEW'], '/admin/users/u1')
    const heading = await screen.findByRole('heading', { name: /What Tunde can do in Main Campus/ })
    const section = heading.closest('section')!
    expect(await within(section).findByText('Teacher')).toBeInTheDocument()
    expect(within(section).getByText('Students')).toBeInTheDocument()
    expect(within(section).getByText('Attendance')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Assign a role/ })).toBeNull()
  })

  it('confirms before revoking', async () => {
    const user = await go(['USER_VIEW', 'ROLE_VIEW', 'ROLE_REVOKE'], '/admin/users/u1')
    const heading = await screen.findByRole('heading', { name: 'All role assignments' })
    const section = heading.closest('section')!
    await user.click((await within(section).findAllByRole('button', { name: 'Actions for Teacher' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Revoke' }))
    expect(await screen.findByText(/will lose what/)).toBeInTheDocument()
    expect(calls('delete', '/users/u1/roles/a1')).toHaveLength(0)
    await user.click(screen.getByRole('button', { name: 'Revoke role' }))
    await waitFor(() => expect(calls('delete', '/users/u1/roles/a1')).toHaveLength(1))
  })
})

describe('academics', () => {
  it('makes a session current only after confirming', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'ACADEMIC_SESSION_UPDATE'], '/academics/sessions')
    await screen.findByText('2025/2026')
    await user.click(screen.getAllByRole('button', { name: 'Actions for 2025/2026' })[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Make current' }))
    expect(await screen.findByText(/stops being current/)).toBeInTheDocument()
    expect(calls('post', '/academic-sessions/y/activate')).toHaveLength(0)
    await user.click(screen.getByRole('button', { name: 'Make current' }))
    await waitFor(() => expect(calls('post', '/academic-sessions/y/activate')).toHaveLength(1))
  })

  it('offers nothing to re-activate on the current session', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'ACADEMIC_SESSION_UPDATE'], '/academics/sessions')
    await screen.findByText('2026/2027')
    // The current session can still be edited, but it cannot be reactivated.
    await user.click(screen.getByRole('button', { name: 'Actions for 2026/2027' }))
    expect(await screen.findByRole('menuitem', { name: 'Edit session' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Reactivate session' })).toBeNull()
    await user.keyboard('{Escape}')
    expect(screen.getAllByRole('button', { name: 'Actions for 2025/2026' }).length).toBeGreaterThan(0)
  })

  it('rejects a term that ends before it starts', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'TERM_VIEW', 'TERM_CREATE'], '/academics/sessions')
    await user.click(await screen.findByRole('button', { name: /Add term/ }))
    await user.type(await screen.findByLabelText(/^Name/), 'Second Term')
    const [start, end] = [screen.getByLabelText(/^Starts/), screen.getByLabelText(/^Ends/)]
    await user.clear(start); await user.type(start, '2027-01-10')
    await user.type(end, '2026-12-01')
    await user.click(screen.getByRole('button', { name: 'Add term' }))
    expect(await screen.findByText('The end date must be on or after the start date')).toBeInTheDocument()
    expect(calls('post', '/academic-sessions/x/terms')).toHaveLength(0)
  })

  it('creates a class with a level and an order', async () => {
    const user = await go(['CLASS_VIEW', 'CLASS_CREATE'], '/academics/classes')
    await screen.findAllByText('JSS 1')
    await user.click(screen.getByRole('button', { name: /New class/ }))
    await user.click(await screen.findByRole('button', { name: 'Create class' }))
    expect(await screen.findByText(/Enter a class name/)).toBeInTheDocument()
    await user.type(screen.getByLabelText(/^Name/), 'JSS 2')
    await user.selectOptions(screen.getByLabelText(/^Level/), 'JUNIOR_SECONDARY')
    await user.click(screen.getByRole('button', { name: 'Create class' }))
    await waitFor(() => expect(calls('post', '/academics/classes')).toHaveLength(1))
    expect(calls('post', '/academics/classes')[0].body).toEqual({ name: 'JSS 2', sectionCategory: 'JUNIOR_SECONDARY', sequence: 2 })
  })
})

describe('parents', () => {
  it('links a parent to a student with a relationship', async () => {
    const user = await go(['USER_VIEW', 'PARENT_VIEW', 'PARENT_CREATE', 'STUDENT_VIEW'], '/parents')
    await screen.findAllByText('Ngozi Eze')
    await user.click(screen.getAllByRole('button', { name: 'Actions for Ngozi Eze' })[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Link to a student' }))
    await user.click(screen.getByRole('button', { name: 'Link student' }))
    expect(await screen.findByText('Choose a student')).toBeInTheDocument()
    await user.click(await screen.findByLabelText(/^Student/))
    await user.click(await screen.findByRole('option', { name: /Ada Obi/ }))
    await user.selectOptions(screen.getByLabelText(/^Relationship/), 'GUARDIAN')
    await user.click(screen.getByRole('button', { name: 'Link student' }))
    await waitFor(() => expect(calls('post', '/parents/map-student')).toHaveLength(1))
    expect(calls('post', '/parents/map-student')[0].body).toEqual({ parentUserId: 'par1', studentProfileId: 's1', relationship: 'GUARDIAN', isPrimaryContact: false })
  })
})

describe('navigation follows exact permissions', () => {
  it('shows only the areas the permissions open', async () => {
    await go(['STAFF_VIEW', 'ROLE_VIEW'], '/')
    const nav = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(nav).getByText('Staff')).toBeInTheDocument()
    expect(within(nav).getByText('Roles & permissions')).toBeInTheDocument()
    expect(within(nav).queryByText('Users')).toBeNull()
    expect(within(nav).queryByText('Students')).toBeNull()
    expect(within(nav).queryByText('Calendar')).toBeNull()
  })
})

describe('terms follow the backend rules', () => {
  const openTermMenu = async (user: ReturnType<typeof userEvent.setup>, term: string) => user.click((await screen.findAllByRole('button', { name: `Actions for ${term}` }))[0])
  it('an active term can only be locked', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'TERM_VIEW', 'TERM_UPDATE'], '/academics/sessions')
    await openTermMenu(user, 'First Term')
    expect(await screen.findByRole('menuitem', { name: 'Lock term' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Archive term' })).toBeNull()
    expect(screen.queryByRole('menuitem', { name: /Reopen/ })).toBeNull()
  })
  it('warns that locking cannot be undone, then sends the new status', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'TERM_VIEW', 'TERM_UPDATE'], '/academics/sessions')
    await openTermMenu(user, 'First Term')
    await user.click(await screen.findByRole('menuitem', { name: 'Lock term' }))
    expect(await screen.findByText(/Make active/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Lock term' }))
    await waitFor(() => expect(seen.some((r) => r.url === '/academic-sessions/terms/t1/status')).toBe(true))
    expect(seen.find((r) => r.url === '/academic-sessions/terms/t1/status')!.body).toEqual({ status: 'SOFT_LOCKED' })
  })
  it('a locked term can be archived, and an archived term can be restored', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'TERM_VIEW', 'TERM_UPDATE'], '/academics/sessions')
    await user.click((await screen.findAllByText('2025/2026'))[0])
    await openTermMenu(user, 'Second Term')
    expect(await screen.findByRole('menuitem', { name: 'Archive term' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Lock term' })).toBeNull()
    await user.keyboard('{Escape}')
    await screen.findByText('Third Term')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Third Term' }))[0])
    expect(await screen.findByRole('menuitem', { name: 'Restore term' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Archive term' })).toBeNull()
  })
  it('never offers to archive the current session', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'ACADEMIC_SESSION_DELETE'], '/academics/sessions')
    await screen.findAllByText('2026/2027')
    expect(screen.queryByRole('button', { name: 'Actions for 2026/2027' })).toBeNull()
    await user.click(screen.getAllByRole('button', { name: 'Actions for 2025/2026' })[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Archive session' }))
    expect(await screen.findByText(/kept for the record/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Archive session' }))
    await waitFor(() => expect(calls('delete', '/academic-sessions/y')).toHaveLength(1))
  })
})

describe('class sections', () => {
  it('shows the class, session and teacher of each section', async () => {
    const user = await go(['CLASS_VIEW', 'CLASS_SECTION_VIEW'], '/academics/classes')
    await user.click(await screen.findByRole('tab', { name: 'Sections' }))
    expect((await screen.findAllByText('JSS 1 A')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('2026/2027').length).toBeGreaterThan(0)
    expect(screen.getAllByText('Mrs Bello').length).toBeGreaterThan(0)
    expect(screen.queryByText(/doesn't say which class/)).toBeNull()
  })
  it('lists subjects only with curriculum access, and adds them only with manage access', async () => {
    let user = await go(['CLASS_VIEW', 'CLASS_SECTION_VIEW', 'CLASS_SECTION_UPDATE', 'CLASS_UPDATE'], '/academics/classes')
    await user.click(await screen.findByRole('tab', { name: 'Sections' }))
    await user.click((await screen.findAllByRole('button', { name: 'Actions for JSS 1 A' }))[0])
    expect(screen.queryByRole('menuitem', { name: 'Subjects & teachers' })).toBeNull()
  })
  it('shows subjects and teachers with CURRICULUM_VIEW, read-only', async () => {
    const user = await go(['CLASS_VIEW', 'CLASS_SECTION_VIEW', 'CURRICULUM_VIEW'], '/academics/classes')
    await user.click(await screen.findByRole('tab', { name: 'Sections' }))
    await user.click((await screen.findAllByRole('button', { name: 'Actions for JSS 1 A' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Subjects & teachers' }))
    expect(await screen.findByText('Mathematics')).toBeInTheDocument()
    expect(screen.getByText('Folake Bello')).toBeInTheDocument()
    expect(screen.queryByText('Add a subject')).toBeNull()
  })
  it('offers adding a subject with CURRICULUM_MANAGE', async () => {
    const user = await go(['CLASS_VIEW', 'CLASS_SECTION_VIEW', 'CURRICULUM_VIEW', 'CURRICULUM_MANAGE', 'CLASS_CREATE'], '/academics/classes')
    await user.click(await screen.findByRole('tab', { name: 'Sections' }))
    await user.click((await screen.findAllByRole('button', { name: 'Actions for JSS 1 A' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Subjects & teachers' }))
    expect(await screen.findByText('Add a subject')).toBeInTheDocument()
  })
  it('archives rather than deletes, and says what that means', async () => {
    const user = await go(['CLASS_VIEW', 'CLASS_SECTION_VIEW', 'CLASS_SECTION_DELETE'], '/academics/classes')
    await user.click(await screen.findByRole('tab', { name: 'Sections' }))
    await user.click((await screen.findAllByRole('button', { name: 'Actions for JSS 1 A' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Archive section' }))
    expect(await screen.findByText(/hidden from lists and pickers/)).toBeInTheDocument()
  })
})

describe('archived items can be shown and reactivated', () => {
  const showArchived = async (user: ReturnType<typeof userEvent.setup>) => user.click(await screen.findByRole('switch', { name: 'Show archived' }))
  it('lists only active classes until asked, then reactivates an archived one', async () => {
    const user = await go(['CLASS_VIEW', 'CLASS_UPDATE'], '/academics/classes')
    await screen.findAllByText('JSS 1')
    expect(screen.queryByText('Old Class')).toBeNull()
    expect(screen.getByText('Show archived')).toBeInTheDocument()
    await showArchived(user)
    expect((await screen.findAllByText('Old Class')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('Archived').length).toBeGreaterThan(0)
    await user.click(screen.getAllByRole('button', { name: 'Actions for Old Class' })[0])
    expect(screen.queryByRole('menuitem', { name: 'Edit class' })).toBeNull()
    await user.click(await screen.findByRole('menuitem', { name: 'Reactivate class' }))
    await waitFor(() => expect(calls('post', '/academics/classes/c0/reactivate')).toHaveLength(1))
  })
  it('reactivates an archived section', async () => {
    const user = await go(['CLASS_VIEW', 'CLASS_SECTION_VIEW', 'CLASS_SECTION_UPDATE'], '/academics/classes')
    await user.click(await screen.findByRole('tab', { name: 'Sections' }))
    await showArchived(user)
    await user.click((await screen.findAllByRole('button', { name: 'Actions for JSS 1 B' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Reactivate section' }))
    await waitFor(() => expect(calls('post', '/academics/class-sections/sec0/reactivate')).toHaveLength(1))
  })
  it('reactivates an archived subject', async () => {
    const user = await go(['CLASS_VIEW', 'SUBJECT_VIEW', 'SUBJECT_UPDATE'], '/academics/subjects')
    await screen.findAllByText('Mathematics')
    expect(screen.queryByText('Latin')).toBeNull()
    await showArchived(user)
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Latin' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Reactivate subject' }))
    await waitFor(() => expect(calls('post', '/academics/subjects/sub0/reactivate')).toHaveLength(1))
  })
  it('reactivates an archived session only after confirming', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'ACADEMIC_SESSION_UPDATE'], '/academics/sessions')
    await screen.findByText('2025/2026')
    expect(screen.queryByText('2024/2025')).toBeNull()
    await showArchived(user)
    await screen.findByText('2024/2025')
    await user.click(screen.getAllByRole('button', { name: 'Actions for 2024/2025' })[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Reactivate session' }))
    expect(calls('post', '/academic-sessions/z/reactivate')).toHaveLength(0)
    await user.click(screen.getByRole('button', { name: 'Reactivate session' }))
    await waitFor(() => expect(calls('post', '/academic-sessions/z/reactivate')).toHaveLength(1))
  })
  it('falls back to the current session when the open archived one is hidden again', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'TERM_VIEW'], '/academics/sessions')
    await screen.findByText('2025/2026')
    await showArchived(user)
    await user.click((await screen.findAllByText('2024/2025'))[0])
    expect(await screen.findByRole('heading', { name: 'Terms in 2024/2025' })).toBeInTheDocument()
    await showArchived(user)
    expect(await screen.findByRole('heading', { name: 'Terms in 2026/2027' })).toBeInTheDocument()
  })
  it('deletes a term only after confirming', async () => {
    const user = await go(['ACADEMIC_SESSION_VIEW', 'TERM_VIEW', 'TERM_DELETE'], '/academics/sessions')
    await user.click((await screen.findAllByText('2025/2026'))[0])
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Second Term' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Delete term' }))
    expect(calls('delete', '/academic-sessions/terms/t5')).toHaveLength(0)
    await user.click(screen.getByRole('button', { name: 'Archive term' }))
    await waitFor(() => expect(calls('delete', '/academic-sessions/terms/t5')).toHaveLength(1))
  })
})

describe('bulk upload template', () => {
  const openBulk = async (permissions: string[]) => {
    const user = await go(permissions, '/students')
    await user.click(await screen.findByRole('button', { name: /Bulk upload/ }))
    await screen.findByText('Bulk upload students')
  }
  it('is only offered to people allowed to export', async () => {
    await openBulk(['STUDENT_VIEW', 'STUDENT_CREATE', 'STUDENT_EXPORT'])
    expect(screen.getByRole('button', { name: /Download template/ })).toBeInTheDocument()
  })
  it('explains the situation when they are not', async () => {
    await openBulk(['STUDENT_VIEW', 'STUDENT_CREATE'])
    expect(screen.queryByRole('button', { name: /Download template/ })).toBeNull()
    expect(screen.getByText(/doesn't include downloading the template/)).toBeInTheDocument()
  })
})

describe('branches', () => {
  it('is read-only without create or update permission', async () => {
    await go(['BRANCH_VIEW'], '/admin/branches')
    expect((await screen.findAllByText('Annex Campus')).length).toBeGreaterThan(0)
    expect(screen.queryByRole('button', { name: /Add branch/ })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Actions for Annex Campus' })).toBeNull()
  })
  it('adds a branch, needing only a name', async () => {
    const user = await go(['BRANCH_VIEW', 'BRANCH_CREATE'], '/admin/branches')
    await user.click(await screen.findByRole('button', { name: /Add branch/ }))
    await user.click(await screen.findByRole('button', { name: 'Add branch', hidden: false }).then(() => screen.getAllByRole('button', { name: 'Add branch' }).at(-1)!))
    expect(await screen.findByText('Enter a branch name')).toBeInTheDocument()
    await user.type(screen.getByLabelText(/^Name/), 'North Campus')
    await user.click(screen.getAllByRole('button', { name: 'Add branch' }).at(-1)!)
    await waitFor(() => expect(calls('post', '/branches')).toHaveLength(1))
    expect(calls('post', '/branches')[0].body).toEqual({ name: 'North Campus' })
  })
  it('edits a branch', async () => {
    const user = await go(['BRANCH_VIEW', 'BRANCH_UPDATE'], '/admin/branches')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Annex Campus' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Edit branch' }))
    const name = await screen.findByLabelText(/^Name/)
    await user.clear(name)
    await user.type(name, 'Annex Campus East')
    await user.click(screen.getByRole('button', { name: 'Save branch' }))
    await waitFor(() => expect(calls('put', '/branches/b2')).toHaveLength(1))
    expect(calls('put', '/branches/b2')[0].body).toMatchObject({ name: 'Annex Campus East' })
  })
})

describe('parents and their linked students', () => {
  it('lists who a parent is linked to, with relationship and primary contact', async () => {
    const user = await go(['USER_VIEW', 'PARENT_VIEW'], '/parents')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Ngozi Eze' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Linked students' }))
    expect(await screen.findByText('Ada Obi')).toBeInTheDocument()
    expect(screen.getByText('Mother')).toBeInTheDocument()
    expect(screen.getByText('Primary contact')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Unlink Ada Obi' })).toBeNull()
  })
  it('says when the parent has no students here but is linked in another branch', async () => {
    parentLinks = { here: false, elsewhere: true }
    const user = await go(['USER_VIEW', 'PARENT_VIEW'], '/parents')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Ngozi Eze' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Linked students' }))
    expect(await screen.findByText(/linked to students in another branch/)).toBeInTheDocument()
    expect(calls('get', '/parents/par1/has-children')).toHaveLength(1)
  })
  it('keeps the plain message when the parent has no students anywhere', async () => {
    parentLinks = { here: false, elsewhere: false }
    const user = await go(['USER_VIEW', 'PARENT_VIEW'], '/parents')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Ngozi Eze' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Linked students' }))
    expect(await screen.findByText('Link a student so this parent can follow them.')).toBeInTheDocument()
    await waitFor(() => expect(calls('get', '/parents/par1/has-children')).toHaveLength(1))
  })
  it('does not ask whether the parent is linked elsewhere while students are listed', async () => {
    const user = await go(['USER_VIEW', 'PARENT_VIEW'], '/parents')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Ngozi Eze' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Linked students' }))
    await screen.findByText('Ada Obi')
    expect(calls('get', '/parents/par1/has-children')).toHaveLength(0)
  })
  it('unlinks one student after confirming, using PARENT_UPDATE', async () => {
    const user = await go(['USER_VIEW', 'PARENT_VIEW', 'PARENT_UPDATE'], '/parents')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Ngozi Eze' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Linked students' }))
    await user.click(await screen.findByRole('button', { name: 'Unlink Ada Obi' }))
    expect(await screen.findByText(/will stop seeing/)).toBeInTheDocument()
    expect(calls('delete', '/parents/par1/students/s1')).toHaveLength(0)
    await user.click(screen.getByRole('button', { name: 'Unlink student' }))
    await waitFor(() => expect(calls('delete', '/parents/par1/students/s1')).toHaveLength(1))
  })
  it('does not offer unlinking with PARENT_DELETE alone (the backend wants PARENT_UPDATE)', async () => {
    const user = await go(['USER_VIEW', 'PARENT_VIEW', 'PARENT_DELETE'], '/parents')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Ngozi Eze' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Linked students' }))
    await screen.findByText('Ada Obi')
    expect(screen.queryByRole('button', { name: 'Unlink Ada Obi' })).toBeNull()
  })
})

describe('what an assignment is limited to', () => {
  it('names the class, subject or student on each assignment', async () => {
    await go(['USER_VIEW', 'ROLE_VIEW'], '/admin/users/u1')
    const heading = await screen.findByRole('heading', { name: 'All role assignments' })
    const section = heading.closest('section')!
    expect((await within(section).findAllByText('JSS 1 A')).length).toBeGreaterThan(0)
    const effective = (await screen.findByRole('heading', { name: /What Tunde can do/ })).closest('section')!
    expect(await within(effective).findByText(/Limited to/)).toBeInTheDocument()
  })
})

describe('branding and legal', () => {
  it('uploads a logo, then points the school at it', async () => {
    const user = await go(['SCHOOL_VIEW', 'SCHOOL_SETTINGS_VIEW', 'BRANDING_MANAGE', 'ASSET_UPLOAD'], '/admin/organization')
    await user.click(await screen.findByRole('tab', { name: 'Names & documents' }))
    const file = new File(['png'], 'crest.png', { type: 'image/png' })
    const input = await screen.findByLabelText('Choose logo file')
    await user.upload(input, file)
    await waitFor(() => expect(calls('post', '/assets')).toHaveLength(1))
    expect(calls('post', '/assets')[0].body).toEqual({ file: 'crest.png' })
    await waitFor(() => expect(calls('put', '/branding/logo')).toHaveLength(1))
    expect(calls('put', '/branding/logo')[0].body).toEqual({ assetId: 'as1' })
  })
  it('turns away a file that is not an image before sending it', async () => {
    await go(['SCHOOL_VIEW', 'SCHOOL_SETTINGS_VIEW', 'BRANDING_MANAGE', 'ASSET_UPLOAD'], '/admin/organization')
    const user = userEvent.setup({ applyAccept: false })
    await user.click(await screen.findByRole('tab', { name: 'Names & documents' }))
    const input = await screen.findByLabelText('Choose logo file')
    await user.upload(input, new File(['x'], 'notes.pdf', { type: 'application/pdf' }))
    expect(await screen.findByText(/Choose a PNG, JPG, WebP or SVG image/)).toBeInTheDocument()
    expect(calls('post', '/assets')).toHaveLength(0)
  })
  it('removes the logo after confirmation', async () => {
    brandingLogo = { id: 'as1', name: 'crest.png', sizeBytes: 2048 }
    const user = await go(['SCHOOL_VIEW', 'SCHOOL_SETTINGS_VIEW', 'BRANDING_MANAGE', 'ASSET_UPLOAD'], '/admin/organization')
    await user.click(await screen.findByRole('tab', { name: 'Names & documents' }))
    await user.click(await screen.findByRole('button', { name: 'Remove logo' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Remove logo' }))
    await waitFor(() => expect(calls('delete', '/branding/logo')).toHaveLength(1))
  })
  it('asks the person to accept a waiting agreement, once they have ticked the box', async () => {
    const user = await go(['LEGAL_VIEW', 'LEGAL_ACCEPT'], '')
    expect(await screen.findByText('Terms of Service')).toBeInTheDocument()
    await waitFor(() => expect(calls('get', '/public/legal/documents/terms')).not.toHaveLength(0))
    expect(calls('get', '/public/legal/documents/terms')[0]).toBeTruthy()
    const accept = await screen.findByRole('button', { name: 'Accept' })
    expect(accept).toBeDisabled()
    await user.click(screen.getByRole('checkbox'))
    await user.click(accept)
    await waitFor(() => expect(calls('post', '/legal/acceptances')).toHaveLength(1))
    expect(calls('post', '/legal/acceptances')[0].body).toEqual({ versionId: 'v1' })
  })
  it('lets "remind me later" close the prompt without accepting', async () => {
    const user = await go(['LEGAL_VIEW', 'LEGAL_ACCEPT'], '')
    await user.click(await screen.findByRole('button', { name: 'Remind me later' }))
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Accept' })).toBeNull())
    expect(calls('post', '/legal/acceptances')).toHaveLength(0)
  })
  it('does not ask people who hold no legal permission', async () => {
    await go(['STUDENT_VIEW'], '')
    await new Promise((r) => setTimeout(r, 100))
    expect(calls('get', '/legal/requirements')).toHaveLength(0)
  })
  it('shows agreements, the acceptance history and sends a data request', async () => {
    const user = await go(['LEGAL_VIEW', 'LEGAL_ACCEPT'], '/legal')
    // The waiting Terms of Service prompt opens over the page; set it aside first.
    await user.click(await screen.findByRole('button', { name: 'Remind me later' }))
    expect((await screen.findAllByText('Privacy Policy')).length).toBeGreaterThan(0)
    await user.click(await screen.findByRole('tab', { name: 'Acceptance history' }))
    expect((await screen.findAllByText('10.0.0.7')).length).toBeGreaterThan(0)
    expect(calls('get', '/legal/acceptances')[0]).toBeTruthy()
    await user.click(screen.getByRole('button', { name: /Data request/ }))
    await user.selectOptions(await screen.findByLabelText(/What would you like to do/), 'ACCESS')
    await user.click(screen.getByRole('button', { name: 'Send request' }))
    await waitFor(() => expect(calls('post', '/legal/data-requests')).toHaveLength(1))
    expect(calls('post', '/legal/data-requests')[0].body).toEqual({ requestType: 'ACCESS' })
    expect(await screen.findByText('DSR-1001')).toBeInTheDocument()
  })
  it('hides the acceptance history from people who cannot view it', async () => {
    const user = await go(['LEGAL_ACCEPT'], '/legal')
    await user.click(await screen.findByRole('button', { name: 'Remind me later' }))
    expect(await screen.findByRole('tab', { name: 'Agreements' })).toBeInTheDocument()
    expect(screen.queryByRole('tab', { name: 'Acceptance history' })).toBeNull()
  })
})

describe('public legal pages', () => {
  const open = async (path: string) => {
    const { router } = await import('./router')
    render(<QueryClientProvider client={bootstrapClient}><RouterProvider router={router} /></QueryClientProvider>)
    await act(async () => { await new Promise((r) => setTimeout(r, 60)) })
    await act(() => router.navigate({ to: path as never, replace: true }))
    return userEvent.setup()
  }
  it('lists the published documents and shows one safely', async () => {
    const user = await open(`/${SLUG}/policies`)
    await user.click(await screen.findByRole('link', { name: 'Terms of Service' }))
    expect(await screen.findByText('be kind')).toBeInTheDocument()
    expect(document.querySelector('a[href^="javascript"]')).toBeNull()
    expect(screen.getByText(/bad/)).toBeInTheDocument()
  })
  it('works before any school is chosen', async () => {
    await open('/policies')
    expect(await screen.findByRole('link', { name: 'Terms of Service' })).toBeInTheDocument()
  })
  it('sends a public data request with the fields the server requires', async () => {
    const user = await open(`/${SLUG}/privacy-request`)
    await user.type(await screen.findByLabelText(/Full name/), 'Ngozi Eze')
    await user.type(screen.getByLabelText(/^Email/), 'ngozi@x.com')
    await user.click(screen.getByRole('button', { name: 'Send request' }))
    expect(await screen.findByText('Choose how you are connected to the school')).toBeInTheDocument()
    expect(calls('post', '/public/legal/data-requests')).toHaveLength(0)
    await user.selectOptions(screen.getByLabelText(/Your connection/), 'PARENT')
    await user.selectOptions(screen.getByLabelText(/What would you like to do/), 'DELETION')
    await user.click(screen.getByRole('button', { name: 'Send request' }))
    await waitFor(() => expect(calls('post', '/public/legal/data-requests')).toHaveLength(1))
    expect(calls('post', '/public/legal/data-requests')[0].body).toMatchObject({ name: 'Ngozi Eze', email: 'ngozi@x.com', relationship: 'PARENT', requestType: 'DELETION' })
    expect(await screen.findByText('DSR-2002')).toBeInTheDocument()
  })
  it('links to them from the sign-in page', async () => {
    await open(`/${SLUG}/login`)
    expect(await screen.findByRole('link', { name: 'Terms and privacy' })).toHaveAttribute('href', `/${SLUG}/policies`)
  })
})

describe('support tickets', () => {
  const SUPPORT = ['SUPPORT_TICKET_CREATE', 'SUPPORT_TICKET_VIEW', 'SUPPORT_TICKET_REPLY', 'SUPPORT_TICKET_REOPEN']
  it('is not in the menu without a support permission', async () => {
    await go(['STUDENT_VIEW'], '/')
    const nav = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(nav).queryByText('Support')).toBeNull()
  })
  it('lists tickets with their status, and filters on the server', async () => {
    const user = await go(SUPPORT, '/support')
    expect((await screen.findAllByText('Cannot print report cards')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('Waiting for you').length).toBeGreaterThan(0)
    expect(screen.getAllByText('Resolved').length).toBeGreaterThan(0)
    const first = calls('get', '/support/tickets')[0]
    expect(first.params.pageable).toMatchObject({ page: 0, size: 20, sort: ['createdAt,desc'] })
    expect(first.params.status).toBeUndefined()
    await user.selectOptions(screen.getByLabelText('Status'), 'RESOLVED')
    await waitFor(() => expect(seen.some((r) => r.url === '/support/tickets' && r.params?.status === 'RESOLVED')).toBe(true))
    await user.type(screen.getByLabelText('Search tickets'), 'fee')
    await waitFor(() => expect(seen.some((r) => r.url === '/support/tickets' && r.params?.q === 'fee')).toBe(true), { timeout: 3000 })
  })
  it('lets someone who can only open tickets do that, without asking for a list they cannot see', async () => {
    await go(['SUPPORT_TICKET_CREATE'], '/support')
    expect(await screen.findByText('You can open tickets, but not list them')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /New ticket/ })).toBeInTheDocument()
    expect(calls('get', '/support/tickets')).toHaveLength(0)
  })
  it('hides New ticket without the create permission', async () => {
    await go(['SUPPORT_TICKET_VIEW_OWN'], '/support')
    await screen.findAllByText('Cannot print report cards')
    expect(screen.queryByRole('button', { name: /New ticket/ })).toBeNull()
  })
  it('checks the form first, then opens the ticket, sends the file and shows the new ticket', async () => {
    const user = await go(SUPPORT, '/support')
    await user.click(await screen.findByRole('button', { name: /New ticket/ }))
    await user.click(await screen.findByRole('button', { name: 'Send ticket' }))
    expect(await screen.findByText('Say briefly what it is about')).toBeInTheDocument()
    expect(screen.getByText('Choose what it is about')).toBeInTheDocument()
    expect(screen.getByText('Describe what you need help with')).toBeInTheDocument()
    expect(calls('post', '/support/tickets')).toHaveLength(0)
    await user.type(screen.getByLabelText(/Subject/), 'Printer jams')
    await user.selectOptions(screen.getByLabelText(/What is it about/), 'TECHNICAL_ISSUE')
    await user.type(screen.getByLabelText(/Details/), 'It jams on page two.')
    await user.upload(screen.getByLabelText('Attach files'), new File(['log'], 'log.txt', { type: 'text/plain' }))
    expect(await screen.findByText(/log\.txt/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Send ticket' }))
    await waitFor(() => expect(calls('post', '/support/tickets')).toHaveLength(1))
    expect(calls('post', '/support/tickets')[0].body).toEqual({ subject: 'Printer jams', description: 'It jams on page two.', category: 'TECHNICAL_ISSUE', branchId: 'b1' })
    await waitFor(() => expect(calls('post', '/support/tickets/t9/attachments')).toHaveLength(1))
    expect(calls('post', '/support/tickets/t9/attachments')[0].body).toEqual({ file: 'log.txt' })
    expect(await screen.findByText('SUP-1009')).toBeInTheDocument()
  })
  it('shows the conversation, hides internal notes, and downloads a file', async () => {
    const user = await go(SUPPORT, '/support/t1')
    expect(await screen.findByRole('heading', { name: 'Cannot print report cards' })).toBeInTheDocument()
    expect(screen.getByText(/The PDF is blank\./)).toBeInTheDocument()
    expect(screen.getByText('Which browser are you using?')).toBeInTheDocument()
    expect(screen.getByText('School OS support')).toBeInTheDocument()
    expect(screen.queryByText('SECRET INTERNAL NOTE')).toBeNull()
    expect(screen.getByText('Status changed from Open to Waiting for you')).toBeInTheDocument()
    expect(screen.getByText('Sade from support')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Download screenshot.png' }))
    await waitFor(() => expect(calls('get', '/support/tickets/t1/attachments/a1')).toHaveLength(1))
    expect(screen.getByRole('button', { name: 'Download steps.pdf' })).toBeInTheDocument()
  })
  it('sends a reply, attaches the file to that reply, and shows it', async () => {
    const user = await go(SUPPORT, '/support/t1')
    const send = await screen.findByRole('button', { name: 'Send reply' })
    expect(send).toBeDisabled()
    await user.type(screen.getByLabelText('Reply'), 'Thanks, using Chrome')
    await user.upload(screen.getByLabelText('Attach files'), new File(['log'], 'log.txt', { type: 'text/plain' }))
    await user.click(screen.getByRole('button', { name: 'Send reply' }))
    await waitFor(() => expect(calls('post', '/support/tickets/t1/messages')).toHaveLength(1))
    expect(calls('post', '/support/tickets/t1/messages')[0].body).toEqual({ message: 'Thanks, using Chrome' })
    await waitFor(() => expect(calls('post', '/support/tickets/t1/attachments')).toHaveLength(1))
    expect(calls('post', '/support/tickets/t1/attachments')[0].params).toEqual({ messageId: 'm2' })
    expect(await screen.findByText('Thanks, using Chrome')).toBeInTheDocument()
  })
  it('does not offer a reply box without the reply permission', async () => {
    await go(['SUPPORT_TICKET_VIEW'], '/support/t1')
    expect(await screen.findByText('You can read this ticket but not reply to it.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Send reply' })).toBeNull()
  })
  it('offers reopening on a resolved ticket instead of a reply box, and needs a reason', async () => {
    ticket = makeTicket({ status: 'RESOLVED' })
    const user = await go(SUPPORT, '/support/t1')
    expect(await screen.findByText(/This ticket is marked as resolved/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Send reply' })).toBeNull()
    await user.click(screen.getByRole('button', { name: /Reopen ticket/ }))
    const confirm = await screen.findByRole('button', { name: 'Confirm reopen' })
    expect(confirm).toBeDisabled()
    await user.type(screen.getByLabelText('Why are you reopening it?'), 'It happened again')
    await user.click(confirm)
    await waitFor(() => expect(calls('post', '/support/tickets/t1/reopen')).toHaveLength(1))
    expect(calls('post', '/support/tickets/t1/reopen')[0].body).toEqual({ reason: 'It happened again' })
    expect(await screen.findByRole('button', { name: 'Send reply' })).toBeInTheDocument()
  })
  it('does not offer reopening without the reopen permission', async () => {
    ticket = makeTicket({ status: 'CLOSED' })
    await go(['SUPPORT_TICKET_VIEW', 'SUPPORT_TICKET_REPLY'], '/support/t1')
    expect(await screen.findByText('This ticket is closed.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Reopen ticket/ })).toBeNull()
  })
})

describe('library', () => {
  const ALL = ['BOOK_VIEW', 'BOOK_CREATE', 'BOOK_UPDATE', 'BOOK_DELETE', 'BOOK_ISSUE', 'BOOK_RETURN', 'LIBRARY_REPORT_VIEW', 'STUDENT_VIEW', 'USER_VIEW']
  it('is not in the menu without a library permission', async () => {
    await go(['STUDENT_VIEW'], '/')
    const nav = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(nav).queryByText('Library')).toBeNull()
  })
  it('lists books with their copies and status, and offers nothing to a viewer', async () => {
    const user = await go(['BOOK_VIEW'], '/library')
    expect((await screen.findAllByText('Things Fall Apart')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('3 of 5 in').length).toBeGreaterThan(0)
    expect(screen.getAllByText('All copies out').length).toBeGreaterThan(0)
    expect(calls('get', '/library/books')[0].params).toEqual({ page: 0, size: 20 })
    expect(screen.queryByRole('button', { name: /Add book/ })).toBeNull()
    await user.click(screen.getAllByRole('button', { name: 'Actions for Things Fall Apart' })[0])
    expect(await screen.findByRole('menuitem', { name: 'View details' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Edit' })).toBeNull()
    expect(screen.queryByRole('menuitem', { name: 'Lend book' })).toBeNull()
    expect(screen.queryByRole('menuitem', { name: 'Archive' })).toBeNull()
    expect(screen.queryByRole('tab', { name: 'Report' })).toBeNull()
  })
  it('shows archived books only when asked, with nothing to do to them', async () => {
    const user = await go(ALL, '/library')
    await screen.findAllByText('Things Fall Apart')
    expect(screen.queryByText('Old Atlas')).toBeNull()
    await user.click(await screen.findByRole('switch', { name: 'Show archived' }))
    expect((await screen.findAllByText('Old Atlas')).length).toBeGreaterThan(0)
    expect(calls('get', '/library/books').some((r) => r.params.includeArchived === true)).toBe(true)
    await user.click(screen.getAllByRole('button', { name: 'Actions for Old Atlas' })[0])
    expect(await screen.findByRole('menuitem', { name: 'View details' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Edit' })).toBeNull()
    expect(screen.queryByRole('menuitem', { name: 'Archive' })).toBeNull()
  })
  it('checks the book form, then adds a book with only the filled boxes', async () => {
    const user = await go(ALL, '/library')
    await user.click(await screen.findByRole('button', { name: /Add book/ }))
    await user.clear(await screen.findByLabelText(/Number of copies/))
    await user.type(screen.getByLabelText(/Year published/), '3001')
    await user.click(screen.getByRole('button', { name: 'Add book' }))
    expect(await screen.findByText('Enter the title')).toBeInTheDocument()
    expect(screen.getByText('Enter a whole number from 1 to 100,000')).toBeInTheDocument()
    expect(screen.getByText('Enter a year from 0 to 3000')).toBeInTheDocument()
    expect(calls('post', '/library/books')).toHaveLength(0)
    await user.type(screen.getByLabelText(/Title/), 'Purple Hibiscus')
    await user.clear(screen.getByLabelText(/Year published/))
    await user.type(screen.getByLabelText(/Number of copies/), '4')
    await user.click(screen.getByRole('button', { name: 'Add book' }))
    await waitFor(() => expect(calls('post', '/library/books')).toHaveLength(1))
    expect(calls('post', '/library/books')[0].body).toEqual({ title: 'Purple Hibiscus', totalCopies: 4 })
  })
  it('edits a book from the details, sending the whole record', async () => {
    const user = await go(ALL, '/library')
    await user.click((await screen.findAllByText('Things Fall Apart'))[0])
    const detail = await screen.findByRole('dialog')
    expect(await within(detail).findByText('9780385474542')).toBeInTheDocument()
    await waitFor(() => expect(calls('get', '/library/books/bk1')).toHaveLength(1))
    await user.click(within(detail).getByRole('button', { name: 'Edit' }))
    const copies = await screen.findByLabelText(/Number of copies/)
    expect(copies).toHaveValue('5')
    await user.clear(copies)
    await user.type(copies, '6')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))
    await waitFor(() => expect(calls('put', '/library/books/bk1')).toHaveLength(1))
    expect(calls('put', '/library/books/bk1')[0].body).toEqual({ title: 'Things Fall Apart', author: 'Chinua Achebe', isbn: '9780385474542', category: 'Fiction', publishedYear: 1958, totalCopies: 6 })
  })
  it('archives only after confirming', async () => {
    const user = await go(ALL, '/library')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Things Fall Apart' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Archive' }))
    expect(calls('post', '/library/books/bk1/archive')).toHaveLength(0)
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Archive book' }))
    await waitFor(() => expect(calls('post', '/library/books/bk1/archive')).toHaveLength(1))
  })
  it('does not offer lending a book with no copies in', async () => {
    const user = await go(ALL, '/library')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Half of a Yellow Sun' }))[0])
    expect(await screen.findByRole('menuitem', { name: 'View details' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Lend book' })).toBeNull()
  })
  it('lends a book to a student, after choosing one', async () => {
    const user = await go(ALL, '/library')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Things Fall Apart' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Lend book' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Lend book' }))
    expect(await within(dialog).findByText('Choose who is borrowing the book')).toBeInTheDocument()
    expect(calls('post', '/library/books/bk1/issue')).toHaveLength(0)
    await user.click(await within(dialog).findByRole('combobox', { name: /Student/ }))
    await user.click(await screen.findByRole('option', { name: /Ada Obi/ }))
    await user.click(within(dialog).getByRole('button', { name: 'Lend book' }))
    await waitFor(() => expect(calls('post', '/library/books/bk1/issue')).toHaveLength(1))
    expect(calls('post', '/library/books/bk1/issue')[0].body).toEqual({ borrowerId: 's1', borrowerType: 'STUDENT' })
  })
  it('lends to a member of staff when that is chosen, with a due date', async () => {
    const user = await go(ALL, '/library')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Things Fall Apart' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Lend book' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('radio', { name: 'Staff member' }))
    await user.click(await within(dialog).findByRole('combobox', { name: /Staff member/ }))
    await user.click(await screen.findByRole('option', { name: /Tunde Bello/ }))
    await user.type(within(dialog).getByLabelText(/Due date/), '2099-01-31')
    await user.click(within(dialog).getByRole('button', { name: 'Lend book' }))
    await waitFor(() => expect(calls('post', '/library/books/bk1/issue')).toHaveLength(1))
    expect(calls('post', '/library/books/bk1/issue')[0].body).toEqual({ borrowerId: 'u1', borrowerType: 'USER', dueDate: '2099-01-31' })
  })
  it('explains why lending is unavailable without permission to see who could borrow', async () => {
    const user = await go(['BOOK_VIEW', 'BOOK_ISSUE'], '/library')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Things Fall Apart' }))[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Lend book' }))
    expect(await screen.findByText(/you need permission to view students or staff/)).toBeInTheDocument()
  })
  it('shows loans with overdue flagged, and marks one returned after confirming', async () => {
    const user = await go(ALL, '/library')
    await user.click(await screen.findByRole('tab', { name: 'Loans' }))
    expect((await screen.findAllByText('Ngozi Eze')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('Overdue').length).toBeGreaterThan(0)
    expect(screen.getAllByText(/Returned/).length).toBeGreaterThan(0)
    expect(calls('get', '/library/loans')[0].params).toEqual({ page: 0, size: 20 })
    await user.click(screen.getAllByRole('button', { name: 'Actions for Things Fall Apart' })[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Mark as returned' }))
    expect(calls('post', '/library/loans/ln1/return')).toHaveLength(0)
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Mark as returned' }))
    await waitFor(() => expect(calls('post', '/library/loans/ln1/return')).toHaveLength(1))
  })
  it('does not offer returning without the return permission', async () => {
    const user = await go(['BOOK_VIEW'], '/library')
    await user.click(await screen.findByRole('tab', { name: 'Loans' }))
    await screen.findAllByText('Ngozi Eze')
    expect(screen.queryByRole('button', { name: 'Actions for Things Fall Apart' })).toBeNull()
  })
  it('shows the library report to someone who may see it', async () => {
    await go(['LIBRARY_REPORT_VIEW'], '/library')
    expect(await screen.findByText('Overdue')).toBeInTheDocument()
    expect(screen.getByText('12')).toBeInTheDocument()
    expect(screen.getByText('31')).toBeInTheDocument()
    expect(calls('get', '/library/books')).toHaveLength(0)
    expect(calls('get', '/library/loans')).toHaveLength(0)
  })
})

describe('reports', () => {
  const ALL = ['REPORT_VIEW', 'REPORT_GENERATE', 'REPORT_PRINT', 'REPORT_EXPORT']
  it('lists report jobs with their status', async () => {
    await go(['REPORT_VIEW'], '/reports')
    expect((await screen.findAllByText('Attendance summary')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('Ready').length).toBeGreaterThan(0)
    expect(screen.getAllByText('Queued').length).toBeGreaterThan(0)
    expect(screen.getAllByText('Failed').length).toBeGreaterThan(0)
    expect(calls('get', '/reports/jobs')[0].params).toEqual({ page: 0, size: 20 })
    expect(screen.queryByRole('button', { name: 'Request report' })).toBeNull()
  })
  it('offers print and export only on a finished report, and only with those permissions', async () => {
    const user = await go(ALL, '/reports')
    await screen.findAllByText('Attendance summary')
    await user.click(screen.getAllByRole('button', { name: 'Actions for Attendance summary' })[0])
    expect(await screen.findByRole('menuitem', { name: 'Print' })).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: 'Export' })).toBeInTheDocument()
    await user.keyboard('{Escape}')
    await user.click(screen.getAllByRole('button', { name: 'Actions for Fee collection' })[0])
    expect(await screen.findByRole('menuitem', { name: 'View details' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Print' })).toBeNull()
    expect(screen.queryByRole('menuitem', { name: 'Export' })).toBeNull()
  })
  it('hides print and export without their permissions', async () => {
    const user = await go(['REPORT_VIEW'], '/reports')
    await screen.findAllByText('Attendance summary')
    await user.click(screen.getAllByRole('button', { name: 'Actions for Attendance summary' })[0])
    expect(await screen.findByRole('menuitem', { name: 'View details' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Print' })).toBeNull()
    expect(screen.queryByRole('menuitem', { name: 'Export' })).toBeNull()
  })
  it('opens a printable PDF in a new tab', async () => {
    const opened: string[] = []
    const realOpen = window.open
    window.open = ((u?: string | URL) => { opened.push(String(u)); return {} as Window }) as typeof window.open
    try {
      const user = await go(ALL, '/reports')
      await screen.findAllByText('Attendance summary')
      await user.click(screen.getAllByRole('button', { name: 'Actions for Attendance summary' })[0])
      await user.click(await screen.findByRole('menuitem', { name: 'Print' }))
      await waitFor(() => expect(calls('get', '/reports/jobs/j1/print')).toHaveLength(1))
      await waitFor(() => expect(opened).toHaveLength(1))
    } finally { window.open = realOpen }
  })
  it('exports a finished report', async () => {
    const user = await go(ALL, '/reports')
    await screen.findAllByText('Attendance summary')
    await user.click(screen.getAllByRole('button', { name: 'Actions for Attendance summary' })[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Export' }))
    await waitFor(() => expect(calls('get', '/reports/jobs/j1/export')).toHaveLength(1))
  })
  it('shows one job fresh from the server, with its parameters', async () => {
    const user = await go(ALL, '/reports')
    await user.click((await screen.findAllByText('Attendance summary'))[0])
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText('class=JSS1')).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: /Print/ })).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: /Export/ })).toBeInTheDocument()
    expect(calls('get', '/reports/jobs/j1')).toHaveLength(1)
  })
  it('does not offer print or export for a job that is still queued', async () => {
    const user = await go(ALL, '/reports')
    await user.click((await screen.findAllByText('Fee collection'))[0])
    const dialog = await screen.findByRole('dialog')
    await waitFor(() => expect(calls('get', '/reports/jobs/j2')).toHaveLength(1))
    expect(await within(dialog).findByText('Queued')).toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: /Print/ })).toBeNull()
    expect(within(dialog).queryByRole('button', { name: /Export/ })).toBeNull()
  })
  it('needs a report type, then sends the type and parameters', async () => {
    const user = await go(ALL, '/reports')
    await user.click(await screen.findByRole('button', { name: /Request report/ }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Request report' }))
    expect(await within(dialog).findByText('Enter the report type')).toBeInTheDocument()
    expect(calls('post', '/reports/jobs')).toHaveLength(0)
    await user.type(within(dialog).getByLabelText(/^Report type/), 'Term summary')
    await user.type(within(dialog).getByLabelText('Parameters'), 'term=1')
    await user.click(within(dialog).getByRole('button', { name: 'Request report' }))
    await waitFor(() => expect(calls('post', '/reports/jobs')).toHaveLength(1))
    expect(calls('post', '/reports/jobs')[0].body).toEqual({ reportType: 'Term summary', parameters: 'term=1' })
    await waitFor(() => expect(calls('get', '/reports/jobs').length).toBeGreaterThan(1))
  })
  it('leaves empty parameters out of the request', async () => {
    const user = await go(ALL, '/reports')
    await user.click(await screen.findByRole('button', { name: /Request report/ }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^Report type/), '  Term summary ')
    await user.click(within(dialog).getByRole('button', { name: 'Request report' }))
    await waitFor(() => expect(calls('post', '/reports/jobs')).toHaveLength(1))
    expect(calls('post', '/reports/jobs')[0].body).toEqual({ reportType: 'Term summary' })
  })
})

describe('audit history', () => {
  it('lists entries and shows one in full, with JSON details laid out', async () => {
    const user = await go(['AUDIT_LOG_VIEW'], '/audit')
    expect((await screen.findAllByText('STUDENT_UPDATED')).length).toBeGreaterThan(0)
    expect(calls('get', '/audit/logs')[0].params).toEqual({ page: 0, size: 20 })
    expect(screen.getAllByText('aaaaaaaa').length).toBeGreaterThan(0)
    await user.click(screen.getAllByText('STUDENT_UPDATED')[0])
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText(/"firstName": "Ada"/)).toBeInTheDocument()
    expect(within(dialog).getByText('aaaaaaaa-1111-2222-3333-444444444444')).toBeInTheDocument()
  })
  it('sends only the filters that are filled in, with whole days, and clears them', async () => {
    const user = await go(['AUDIT_LOG_VIEW'], '/audit')
    await screen.findAllByText('STUDENT_UPDATED')
    await user.type(screen.getByLabelText('Action'), ' LOGIN ')
    fireEvent.change(screen.getByLabelText('From'), { target: { value: '2026-11-01' } })
    fireEvent.change(screen.getByLabelText('To'), { target: { value: '2026-11-05' } })
    await user.click(screen.getByRole('button', { name: 'Apply' }))
    await waitFor(() => expect(calls('get', '/audit/logs').length).toBeGreaterThan(1))
    const last = () => { const c = calls('get', '/audit/logs'); return c[c.length - 1].params }
    expect(last()).toEqual({ page: 0, size: 20, action: 'LOGIN', from: new Date(2026, 10, 1, 0, 0, 0, 0).toISOString(), to: new Date(2026, 10, 5, 23, 59, 59, 999).toISOString() })
    await user.click(screen.getByRole('button', { name: 'Clear' }))
    // Back to the unfiltered query, whose result is already cached, so no new request is needed: check what the person sees.
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Clear' })).toBeNull())
    expect(screen.getByLabelText('Action')).toHaveValue('')
    expect(screen.getByLabelText('From')).toHaveValue('')
    expect(screen.getByLabelText('To')).toHaveValue('')
    expect((await screen.findAllByText('STUDENT_UPDATED')).length).toBeGreaterThan(0)
  })
  it('does not apply a start date that is after the end date', async () => {
    const user = await go(['AUDIT_LOG_VIEW'], '/audit')
    await screen.findAllByText('STUDENT_UPDATED')
    fireEvent.change(screen.getByLabelText('From'), { target: { value: '2026-11-05' } })
    fireEvent.change(screen.getByLabelText('To'), { target: { value: '2026-11-01' } })
    expect(await screen.findByText('The start date must not be after the end date.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Apply' })).toBeDisabled()
    expect(calls('get', '/audit/logs')).toHaveLength(1)
    await user.click(screen.getByRole('button', { name: 'Clear' }))
    expect(screen.queryByText('The start date must not be after the end date.')).toBeNull()
  })
  it('says so when nothing matches the filters', async () => {
    const user = await go(['AUDIT_LOG_VIEW'], '/audit')
    await screen.findAllByText('STUDENT_UPDATED')
    await user.type(screen.getByLabelText('Action'), 'NOPE')
    await user.click(screen.getByRole('button', { name: 'Apply' }))
    expect(await screen.findByText('Nothing matches these filters')).toBeInTheDocument()
  })
})

describe('report cards: finalize a term and correct a result', () => {
  const BASE = ['RESULT_VIEW', 'STUDENT_VIEW']
  it('finalizes the term only after confirming, sending the term', async () => {
    const user = await go([...BASE, 'RESULT_PUBLISH'], '/report-cards')
    await user.click(await screen.findByRole('button', { name: /Finalize term results/ }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText(/The class chosen above is not used/)).toBeInTheDocument()
    expect(calls('post', '/report-card/results/finalize')).toHaveLength(0)
    await user.click(within(dialog).getByRole('button', { name: 'Finalize term results' }))
    await waitFor(() => expect(calls('post', '/report-card/results/finalize')).toHaveLength(1))
    expect(calls('post', '/report-card/results/finalize')[0].body).toBe('t1')
  })
  it('does not offer finalizing a term without the publish permission', async () => {
    await go(BASE, '/report-cards')
    expect(await screen.findByRole('combobox', { name: /Student/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Finalize term results/ })).toBeNull()
  })
  it('corrects a result: needs a reason, then sends the numbers and the reason', async () => {
    const user = await go([...BASE, 'RESULT_OVERRIDE'], '/report-cards')
    await user.click(await screen.findByRole('combobox', { name: /Student/ }))
    await user.click(await screen.findByRole('option', { name: /Ada Obi/ }))
    await user.click(await screen.findByRole('button', { name: 'Correct this result' }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByLabelText(/^Total score/)).toHaveValue('540')
    expect(within(dialog).getByLabelText(/^Position/)).toHaveValue('3')
    await user.click(within(dialog).getByRole('button', { name: 'Save correction' }))
    expect(await within(dialog).findByText('Say why this result is being changed')).toBeInTheDocument()
    expect(calls('patch', '/report-card/results/rc1/override')).toHaveLength(0)
    await user.clear(within(dialog).getByLabelText(/^Total score/))
    await user.type(within(dialog).getByLabelText(/^Total score/), '545')
    await user.type(within(dialog).getByLabelText(/^Reason for the change/), 'Score sheet was mis-keyed')
    await user.click(within(dialog).getByRole('button', { name: 'Save correction' }))
    await waitFor(() => expect(calls('patch', '/report-card/results/rc1/override')).toHaveLength(1))
    expect(calls('patch', '/report-card/results/rc1/override')[0].body).toEqual({ totalScore: 545, averageScore: 67.5, position: 3, teacherRemark: 'Good effort', principalRemark: 'Keep going', reason: 'Score sheet was mis-keyed' })
  })
  it('does not offer a correction without the override permission', async () => {
    const user = await go(BASE, '/report-cards')
    await user.click(await screen.findByRole('combobox', { name: /Student/ }))
    await user.click(await screen.findByRole('option', { name: /Ada Obi/ }))
    expect(await screen.findByText('Subjects')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Correct this result' })).toBeNull()
  })
})

describe('files', () => {
  const BOTH = ['ASSET_VIEW', 'ASSET_UPLOAD', 'ASSET_DELETE']
  const menu = async (user: ReturnType<typeof userEvent.setup>, title: string) => user.click((await screen.findAllByRole('button', { name: `Actions for ${title}` }))[0])
  it('lists files with their category and size, and shows how much storage is used', async () => {
    await go(BOTH, '/files')
    expect((await screen.findAllByText('Term calendar')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('200 KB').length).toBeGreaterThan(0)
    expect(await screen.findByText('50.0 MB of 100.0 MB used')).toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: 'Storage used' })).toHaveAttribute('aria-valuenow', '50')
    const first = calls('get', '/assets')[0]
    expect(first.params.pageable).toMatchObject({ page: 0, size: 20 })
    expect(first.params.q).toBeUndefined()
    expect(first.params.category).toBeUndefined()
  })
  it('filters by category and by name on the server, and says so when nothing matches', async () => {
    const user = await go(BOTH, '/files')
    await screen.findAllByText('Term calendar')
    await user.selectOptions(screen.getByLabelText('Category'), 'DOCUMENT')
    await waitFor(() => expect(seen.some((r) => r.url === '/assets' && r.params?.category === 'DOCUMENT')).toBe(true))
    await user.type(screen.getByLabelText('Search files'), 'nothing')
    await waitFor(() => expect(seen.some((r) => r.url === '/assets' && r.params?.q === 'nothing')).toBe(true), { timeout: 3000 })
    expect(await screen.findByText('No files match')).toBeInTheDocument()
  })
  it('uploads a file with a category and an optional name', async () => {
    const user = await go(BOTH, '/files')
    await user.click(await screen.findByRole('button', { name: /Upload a file/ }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Upload' }))
    expect(await within(dialog).findByText('Choose a file to upload')).toBeInTheDocument()
    expect(calls('post', '/assets')).toHaveLength(0)
    await user.upload(within(dialog).getByLabelText('Choose a file'), new File(['pdf'], 'report.pdf', { type: 'application/pdf' }))
    await user.selectOptions(within(dialog).getByLabelText('Category'), 'IMAGE')
    await user.type(within(dialog).getByLabelText(/^Name/), 'Crest')
    await user.click(within(dialog).getByRole('button', { name: 'Upload' }))
    await waitFor(() => expect(calls('post', '/assets')).toHaveLength(1))
    expect(calls('post', '/assets')[0].body).toEqual({ file: 'report.pdf' })
    expect(calls('post', '/assets')[0].params).toEqual({ category: 'IMAGE', name: 'Crest' })
    await waitFor(() => expect(calls('get', '/assets/usage').length).toBeGreaterThan(1))
  })
  it('does not offer uploading without the upload permission', async () => {
    await go(['ASSET_VIEW', 'ASSET_DELETE'], '/files')
    await screen.findAllByText('Term calendar')
    expect(screen.queryByRole('button', { name: /Upload a file/ })).toBeNull()
  })
  it('deletes a file only after confirming', async () => {
    const user = await go(BOTH, '/files')
    await menu(user, 'Term calendar')
    await user.click(await screen.findByRole('menuitem', { name: 'Delete' }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText(/"Term calendar" will be deleted/)).toBeInTheDocument()
    expect(calls('delete', '/assets/as1')).toHaveLength(0)
    await user.click(within(dialog).getByRole('button', { name: 'Delete file' }))
    await waitFor(() => expect(calls('delete', '/assets/as1')).toHaveLength(1))
  })
  it('does not offer deleting the school logo, or deleting without the permission', async () => {
    const user = await go(BOTH, '/files')
    await menu(user, 'crest.png')
    expect(await screen.findByRole('menuitem', { name: 'View details' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Delete' })).toBeNull()
  })
  it('hides deleting from someone who may only upload', async () => {
    const user = await go(['ASSET_VIEW', 'ASSET_UPLOAD'], '/files')
    await menu(user, 'Term calendar')
    expect(await screen.findByRole('menuitem', { name: 'Download' })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: 'Delete' })).toBeNull()
  })
  it('downloads a file', async () => {
    const user = await go(BOTH, '/files')
    await menu(user, 'Term calendar')
    await user.click(await screen.findByRole('menuitem', { name: 'Download' }))
    await waitFor(() => expect(calls('get', '/assets/as1/content')).toHaveLength(1))
  })
  it('shows one file fresh from the server, with no preview for a document', async () => {
    const user = await go(BOTH, '/files')
    await user.click((await screen.findAllByText('Term calendar'))[0])
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText('Folake Bello')).toBeInTheDocument()
    expect(within(dialog).getByText('abc123def')).toBeInTheDocument()
    expect(within(dialog).queryByRole('img')).toBeNull()
    expect(calls('get', '/assets/as1')).toHaveLength(1)
    expect(calls('get', '/assets/as1/content')).toHaveLength(0)
  })
  it('previews a picture, and explains that the school logo cannot be deleted', async () => {
    const user = await go(BOTH, '/files')
    await user.click((await screen.findAllByText('crest.png'))[0])
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByRole('img', { name: /Preview of crest.png/ })).toBeInTheDocument()
    expect(calls('get', '/assets/as2/content')[0].params).toEqual({ inline: true })
    expect(within(dialog).getByText(/cannot be deleted here/)).toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: /Delete/ })).toBeNull()
  })
})

describe('screens follow the permission matrix', () => {
  const forbidden = async () => expect(await screen.findByText(/don't have access to this page/i)).toBeInTheDocument()
  it('subjects need CLASS_VIEW as well as SUBJECT_VIEW to open', async () => {
    await go(['SUBJECT_VIEW'], '/academics/subjects')
    await forbidden()
  })
  it('adding a subject needs CLASS_CREATE as well as SUBJECT_CREATE', async () => {
    await go(['CLASS_VIEW', 'SUBJECT_VIEW', 'SUBJECT_CREATE'], '/academics/subjects')
    await screen.findAllByText('Mathematics')
    expect(screen.queryByRole('button', { name: /New subject/ })).toBeNull()
  })
  it('offers a new subject once both permissions are held', async () => {
    await go(['CLASS_VIEW', 'SUBJECT_VIEW', 'SUBJECT_CREATE', 'CLASS_CREATE'], '/academics/subjects')
    expect(await screen.findByRole('button', { name: /New subject/ })).toBeInTheDocument()
  })
  it('editing a subject needs CLASS_UPDATE as well as SUBJECT_UPDATE', async () => {
    const user = await go(['CLASS_VIEW', 'SUBJECT_VIEW', 'SUBJECT_UPDATE', 'SUBJECT_DELETE'], '/academics/subjects')
    await user.click((await screen.findAllByRole('button', { name: 'Actions for Mathematics' }))[0])
    expect(screen.queryByRole('menuitem', { name: 'Edit subject' })).toBeNull()
  })
  it('a new section needs CLASS_CREATE as well as CLASS_SECTION_CREATE', async () => {
    const user = await go(['CLASS_VIEW', 'CLASS_SECTION_VIEW', 'CLASS_SECTION_CREATE'], '/academics/classes')
    await user.click(await screen.findByRole('tab', { name: 'Sections' }))
    await screen.findAllByText('JSS 1 A')
    expect(screen.queryByRole('button', { name: /New section/ })).toBeNull()
  })
  it('editing a section needs CLASS_UPDATE as well as CLASS_SECTION_UPDATE', async () => {
    const user = await go(['CLASS_VIEW', 'CLASS_SECTION_VIEW', 'CLASS_SECTION_UPDATE', 'CLASS_SECTION_DELETE'], '/academics/classes')
    await user.click(await screen.findByRole('tab', { name: 'Sections' }))
    await user.click((await screen.findAllByRole('button', { name: 'Actions for JSS 1 A' }))[0])
    expect(screen.queryByRole('menuitem', { name: 'Edit section' })).toBeNull()
  })
  it('the parents list needs USER_VIEW as well as PARENT_VIEW', async () => {
    await go(['PARENT_VIEW'], '/parents')
    await forbidden()
  })
  it('files need ASSET_VIEW to open, whatever else is held', async () => {
    await go(['ASSET_UPLOAD', 'ASSET_DELETE'], '/files')
    await forbidden()
  })
  it('sessions open with ACADEMIC_SESSION_VIEW, not with TERM_VIEW alone', async () => {
    await go(['TERM_VIEW'], '/academics/sessions')
    await forbidden()
  })
  it('classes open with CLASS_VIEW, not with CLASS_SECTION_VIEW alone', async () => {
    await go(['CLASS_SECTION_VIEW'], '/academics/classes')
    await forbidden()
  })
})

describe('first-time setup guide', () => {
  // Everything needed for the eight core steps (session to giving a role).
  const SETUP = [
    'BRANCH_VIEW', 'BRANCH_CREATE',
    'ACADEMIC_SESSION_VIEW', 'ACADEMIC_SESSION_CREATE', 'TERM_VIEW', 'TERM_CREATE', 'CLASS_VIEW', 'CLASS_CREATE', 'CLASS_SECTION_VIEW', 'CLASS_SECTION_CREATE',
    'SUBJECT_VIEW', 'SUBJECT_CREATE', 'ROLE_VIEW', 'ROLE_CREATE', 'STAFF_VIEW', 'STAFF_CREATE', 'STAFF_ASSIGN_ROLE',
  ]
  const STORE_KEY = `aula:guide:${SLUG}:me`
  beforeEach(() => resetGuide())
  const launcher = () => screen.findByRole('button', { name: /Setup guide|Setup complete/ })
  const openPanel = async (user: ReturnType<typeof userEvent.setup>) => {
    await user.click(await launcher())
    return screen.findByRole('complementary', { name: 'Setup guide' })
  }

  it('greets a brand-new school once, on the dashboard', async () => {
    guideNewSchool = true
    await go(SETUP, '/')
    const dialog = await screen.findByRole('dialog', { name: /Your school is ready/ })
    expect(within(dialog).getByText(/Your school year/)).toBeInTheDocument()
    expect(within(dialog).getByText(/People and access/)).toBeInTheDocument()
  })
  it('starting the guide opens the first screen and the panel on the first step', async () => {
    guideNewSchool = true
    const user = await go(SETUP, '/')
    await user.click(await screen.findByRole('button', { name: 'Start the guide' }))
    const panel = await screen.findByRole('complementary', { name: 'Setup guide' })
    expect(await within(panel).findByRole('heading', { name: 'Create your first branch' })).toBeInTheDocument()
    expect(within(panel).getAllByText(/Click Add branch/).length).toBeGreaterThan(0)
    await waitFor(() => expect(window.location.pathname).toContain('/admin/branches'))
  })
  it('does not greet again after "Not now"', async () => {
    guideNewSchool = true
    const user = await go(SETUP, '/')
    await user.click(await screen.findByRole('button', { name: 'Not now' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    expect(JSON.parse(localStorage.getItem(STORE_KEY) ?? '{}').welcomed).toBe(true)
  })
  it('does not greet a school that already has a session', async () => {
    await go(SETUP, '/')
    await launcher()
    expect(screen.queryByRole('dialog', { name: /Your school is ready/ })).toBeNull()
  })

  it('ticks steps off from the school data and leads with the first one still open', async () => {
    guideNewSchool = true
    const user = await go(SETUP, '/')
    await user.click(await screen.findByRole('button', { name: 'Not now' }))
    const panel = await openPanel(user)
    expect(await within(panel).findByText('6 of 9 steps done')).toBeInTheDocument()
    expect(within(panel).getByRole('progressbar', { name: 'Setup progress' })).toHaveAttribute('aria-valuenow', '67')
    expect(within(panel).getByRole('heading', { name: 'Create your first branch' })).toBeInTheDocument()
    expect(within(panel).getByRole('link', { name: /Take me there/ })).toHaveAttribute('href', expect.stringContaining('/admin/branches'))
  })
  it('says the whole setup is done when the data shows it', async () => {
    await go(SETUP, '/')
    expect(await screen.findByRole('button', { name: /Setup complete/ })).toBeInTheDocument()
  })
  it('shows no fee step progress while there are no fees', async () => {
    const withFees = [...SETUP, 'FEE_STRUCTURE_VIEW', 'FEE_STRUCTURE_MANAGE']
    const user = await go(withFees, '/')
    const panel = await openPanel(user)
    expect(await within(panel).findByText('9 of 9 steps done')).toBeInTheDocument()
  })
  it('counts a fee that exists as a finished step', async () => {
    guideFees = true
    const user = await go([...SETUP, 'FEE_STRUCTURE_VIEW', 'FEE_STRUCTURE_MANAGE'], '/')
    const panel = await openPanel(user)
    expect(await within(panel).findByText('10 of 10 steps done')).toBeInTheDocument()
  })
  it('lets someone look at any step in the list', async () => {
    const user = await go(SETUP, '/')
    const panel = await openPanel(user)
    await user.click(within(panel).getByRole('button', { name: /Create a role and choose its permissions/ }))
    expect(await within(panel).findByRole('heading', { name: 'Create a role and choose its permissions' })).toBeInTheDocument()
    expect(within(panel).getByText(/Ideas for your first roles/)).toBeInTheDocument()
    expect(within(panel).getByText('Class teacher')).toBeInTheDocument()
  })
  it('skipping a step moves to the next and is remembered', async () => {
    guideNewSchool = true
    const user = await go(SETUP, '/')
    await user.click(await screen.findByRole('button', { name: 'Not now' }))
    const panel = await openPanel(user)
    await user.click(await within(panel).findByRole('button', { name: 'Skip for now' }))
    expect(await within(panel).findByRole('heading', { name: 'Create your academic session' })).toBeInTheDocument()
    expect(JSON.parse(localStorage.getItem(STORE_KEY) ?? '{}').skipped).toEqual(['branch'])
  })

  it('shows a hint on the screen of the step and points at its button', async () => {
    guideNewSchool = true
    guideWithBranches = true
    await go(SETUP, '/academics/sessions')
    const hint = await screen.findByRole('region', { name: 'Setup guide' })
    expect(within(hint).getByText(/step 2 of 9/)).toBeInTheDocument()
    expect(within(hint).getByRole('heading', { name: 'Create your academic session' })).toBeInTheDocument()
    const showButton = within(hint).queryByRole('button', { name: 'Show me the button' })
    if (showButton) await userEvent.click(showButton)
    // The guided target must exist on the page as a real control and be highlighted.
    expect((await screen.findAllByRole('button', { name: 'New session' })).length).toBeGreaterThan(0)
    expect(document.querySelector('.guide-pulse')?.textContent).toContain('New session')
  })
  it('says nothing on a screen that is not part of the setup', async () => {
    guideNewSchool = true
    await go([...SETUP, 'STUDENT_VIEW'], '/students')
    await launcher()
    expect(screen.queryByRole('region', { name: 'Setup guide' })).toBeNull()
  })
  it('when a step is marked done it says so and offers the next', async () => {
    const user = await go([...SETUP, 'USER_VIEW'], '/staff')
    const hint = await screen.findByRole('region', { name: 'Setup guide' })
    expect(within(hint).getByRole('heading', { name: 'Check what they can see' })).toBeInTheDocument()
    await user.click(within(hint).getByRole('button', { name: "I've done this" }))
    expect(await screen.findByText(/Check what they can see: done/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Dismiss' }))
    await waitFor(() => expect(screen.queryByText(/Check what they can see: done/)).toBeNull())
  })

  it('can be hidden and brought back from the account menu', async () => {
    const user = await go(SETUP, '/')
    const panel = await openPanel(user)
    await user.click(within(panel).getByRole('button', { name: 'Hide guide' }))
    await waitFor(() => expect(screen.queryByRole('button', { name: /Setup complete|Setup guide/ })).toBeNull())
    await user.click(screen.getByRole('button', { name: 'Account menu' }))
    await user.click(await screen.findByRole('menuitem', { name: 'Setup guide' }))
    expect(await screen.findByRole('complementary', { name: 'Setup guide' })).toBeInTheDocument()
  })
  it('is never shown to someone with only a few setup permissions, and asks the server for nothing', async () => {
    await go(['STUDENT_VIEW', 'ATTENDANCE_MARK', 'CLASS_VIEW'], '/')
    await screen.findAllByText(/Ada/)
    await act(() => new Promise((r) => setTimeout(r, 300)))
    expect(screen.queryByRole('button', { name: /Setup guide|Setup complete/ })).toBeNull()
    expect(calls('get', '/academic-sessions')).toHaveLength(0)
    expect(calls('get', '/roles')).toHaveLength(0)
    expect(calls('get', '/staff')).toHaveLength(0)
  })
})
