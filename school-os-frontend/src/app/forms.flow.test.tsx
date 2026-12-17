import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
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
let seen: { method: string; url: string; body?: any }[] = []
let submitFailure: { status: number; data: unknown } | null = null
const page = (content: unknown[]) => ({ content, page: { totalElements: content.length, totalPages: 1, number: 0, size: 20 } })

const fld = (over: Record<string, unknown>) => ({ active: true, required: false, sensitive: false, sortOrder: 0, type: 'TEXT', ...over })
const userDefinition = {
  id: 'def1', purpose: 'USER_REGISTRATION', status: 'PUBLISHED', title: 'User registration',
  fields: [
    fld({ id: 'd2', fieldKey: 'notes', label: 'Notes', type: 'TEXTAREA', sortOrder: 2 }),
    fld({ id: 'd1', fieldKey: 'blood_group', label: 'Blood group', type: 'SELECT', options: ['O+', 'A+'], required: true, sortOrder: 1 }),
    fld({ id: 'd3', fieldKey: 'legacy', label: 'Legacy field', active: false, sortOrder: 0 }),
  ],
}
const u1 = { id: 'u1', firstName: 'Tunde', lastName: 'Bello', email: 'tunde@school.edu', isActive: true }
const fillForm = {
  id: 'f1', slug: 'sports-day', title: 'Sports day', description: 'Tell us about you.', purpose: 'STANDALONE', status: 'PUBLISHED',
  accessMode: 'PRIVATE', audienceMode: 'ALL', targetRoles: [], allowMultipleSubmissions: false,
  fields: [
    fld({ id: 'a1', fieldKey: 'nickname', label: 'Nickname', required: true, sortOrder: 1 }),
    fld({ id: 'a2', fieldKey: 'age', label: 'Age', type: 'NUMBER', sortOrder: 2 }),
    fld({ id: 'a3', fieldKey: 'newsletter', label: 'Newsletter', type: 'BOOLEAN', sortOrder: 3 }),
    fld({ id: 'a4', fieldKey: 'topics', label: 'Topics', type: 'MULTI_SELECT', options: ['Maths', 'Art'], sortOrder: 4 }),
  ],
}
const draftForm = {
  id: 'f2', slug: 'trip', title: 'Trip', purpose: 'STANDALONE', status: 'DRAFT',
  accessMode: 'PRIVATE', audienceMode: 'SELECTED',
  targetRoles: [{ id: 'role-teacher', name: 'TEACHER', systemRole: true }, { id: 'role-custom', name: 'PTA_CHAIR', systemRole: false }],
  allowMultipleSubmissions: true, fields: [],
}
const withShirt = { ...draftForm, fields: [fld({ id: 'b1', fieldKey: 'shirt_size', label: 'Shirt size', type: 'SELECT', options: ['S', 'M'], sortOrder: 1 })] }
const audienceRoles = [
  { id: 'role-teacher', name: 'TEACHER', description: 'Classroom teachers', systemRole: true },
  { id: 'role-principal', name: 'PRINCIPAL', description: 'School principal', systemRole: true },
  { id: 'role-custom', name: 'PTA_CHAIR', description: 'Custom PTA chair role', systemRole: false },
]

function backend() {
  axios.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const url = cfg.url ?? ''
    if (url.includes('/api/v1/public/schools/resolve')) {
      return { data: { id: 'o1', name: 'Greenfield Academy', slug: SLUG }, status: 200, statusText: 'OK', headers: {}, config: cfg }
    }
    throw new AxiosError(`unmocked axios ${cfg.method} ${url}`, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
  }
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const url = cfg.url ?? ''
    const method = (cfg.method ?? 'get').toLowerCase()
    seen.push({ method, url, body: cfg.data && typeof cfg.data === 'string' ? JSON.parse(cfg.data) : undefined })
    const ok = (data: unknown = {}) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    switch (`${method} ${url}`) {
      case 'get /public/schools/resolve': return ok({ id: 'o1', name: 'Greenfield Academy', slug: SLUG })
      case 'get /public/config': return ok({ recaptchaEnabled: false })
      case 'post /auth/login': return ok({ accessToken: 'A1', refreshToken: 'R1', user: { id: 'me', email: 'ada@school.edu', firstName: 'Ada', lastName: 'Obi', organizationId: 'o1', assignments: [{ assignmentId: 'x', role: { id: 'rr', name: 'Anything' }, scope: { type: 'ORGANIZATION' }, permissions: perms }] } })
      case 'get /branches': return ok([{ id: 'b1', name: 'Main Campus', isDefault: true }])
      case 'get /organizations/me': return ok({ id: 'o1', name: 'Greenfield Academy', slug: SLUG, brandingConfig: {} })
      case 'get /notifications/unread-count': return ok({ count: 0 })
      case 'get /subscription/current': return ok(activeSubscription)
      case 'get /subscription/resources': return ok(entitledResources())
      case 'get /custom-fields/user-registration': return ok(userDefinition)
      case 'get /users': case 'get /users/branch': return ok(page([u1]))
      case 'get /users/u1': return ok({ ...u1, customFields: { blood_group: 'O+', notes: 'Allergic to dust' } })
      case 'post /users': return ok({ ...u1, id: 'u9' })
      case 'put /users/u1': return ok(u1)
      case 'get /forms': return ok([
        { id: 'f1', slug: 'sports-day', title: 'Sports day', status: 'PUBLISHED', accessMode: 'PUBLIC', audienceMode: 'SELECTED', targetRoles: [{ id: 'role-teacher', name: 'TEACHER' }] },
        { id: 'f2', slug: 'trip', title: 'Trip', status: 'DRAFT', accessMode: 'PRIVATE', audienceMode: 'SELECTED', targetRoles: [{ id: 'role-teacher', name: 'TEACHER' }, { id: 'role-custom', name: 'PTA_CHAIR' }] },
      ])
      case 'get /forms/audience-roles': return ok(audienceRoles)
      case 'post /forms': return ok(draftForm)
      case 'get /forms/available': return ok([{ id: 'f1', slug: 'sports-day', title: 'Sports day', description: 'Tell us about you.', status: 'PUBLISHED' }])
      case 'get /forms/f1/fill': return ok(fillForm)
      case 'get /forms/f2': return ok(draftForm)
      case 'post /forms/f2/fields': return ok(withShirt)
      case 'post /forms/f1/submissions':
        if (submitFailure) throw new AxiosError('failed', undefined, cfg, null, { data: submitFailure.data, status: submitFailure.status, statusText: '', headers: {}, config: cfg })
        return ok({ id: 's1' })
      case 'get /forms/f1': return ok(fillForm)
      case 'get /forms/f1/submissions': return ok(page([
        { id: 's1', createdAt: '2026-11-10T09:00:00Z', submittedBy: 'abcdef12-0000-0000-0000-000000000000', answers: { nickname: 'Ada', topics: ['Maths', 'Art'], newsletter: true } },
        { id: 's2', createdAt: '2026-11-11T09:00:00Z', submittedBy: 'abcdef12-0000-0000-0000-000000000000', answers: { nickname: 'Tolu' } },
      ]))
      case 'get /forms/f1/submissions/export': return ok(new Blob(['a,b'], { type: 'text/csv' }))
    }
    throw new AxiosError(`unmocked ${method} ${url}`, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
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

beforeAll(async () => { await import('./router') })

beforeEach(() => {
  seen = []
  submitFailure = null
  if (!URL.createObjectURL) URL.createObjectURL = () => 'blob:x'
  if (!URL.revokeObjectURL) URL.revokeObjectURL = () => {}
  sessionStorage.clear(); localStorage.clear(); tokens.clearAccess(); scope.setSlug(null)
  useAuth.setState({ status: 'idle', tenantSlug: null, user: null, assignments: [], organizationId: null, error: null })
  useWorkspace.setState({ activeBranchId: null })
  bootstrapClient.clear()
  scope.setSlug(SLUG)
  useAuth.getState().switchTenant(SLUG)
  backend()
})

describe('custom fields on people', () => {
  it('shows the active fields in order and sends them with a new user', async () => {
    const user = await go(['USER_VIEW', 'USER_CREATE'], '/admin/users')
    await user.click(await screen.findByRole('button', { name: /Add user/ }))
    const dialog = await screen.findByRole('dialog')
    await within(dialog).findByText('Additional information')
    expect(within(dialog).queryByLabelText(/Legacy field/)).toBeNull()
    await user.type(within(dialog).getByLabelText(/^First name/), 'New')
    await user.type(within(dialog).getByLabelText(/^Last name/), 'Person')
    await user.type(within(dialog).getByLabelText(/^Email/), 'new@school.edu')
    await user.click(within(dialog).getByRole('button', { name: /Generate/ }))
    await user.click(within(dialog).getByRole('button', { name: 'Create user' }))
    expect(await within(dialog).findByText('This field is required.')).toBeInTheDocument()
    expect(calls('post', '/users')).toHaveLength(0)
    await user.selectOptions(within(dialog).getByLabelText(/^Blood group/), 'A+')
    await user.click(within(dialog).getByRole('button', { name: 'Create user' }))
    await waitFor(() => expect(calls('post', '/users')).toHaveLength(1))
    expect(calls('post', '/users')[0].body.customFields).toEqual({ blood_group: 'A+' })
  })

  it('sends only the changed key when editing, and null for a cleared value', async () => {
    const user = await go(['USER_VIEW', 'USER_UPDATE'], '/admin/users')
    await screen.findAllByText('Tunde Bello')
    await user.click(screen.getAllByRole('button', { name: 'Actions for Tunde Bello' })[0])
    await user.click(await screen.findByRole('menuitem', { name: 'Edit details' }))
    const dialog = await screen.findByRole('dialog')
    const notes = await within(dialog).findByLabelText(/^Notes/)
    await waitFor(() => expect(notes).toHaveValue('Allergic to dust'))
    await user.clear(notes)
    await user.click(within(dialog).getByRole('button', { name: 'Save changes' }))
    await waitFor(() => expect(calls('put', '/users/u1')).toHaveLength(1))
    expect(calls('put', '/users/u1')[0].body.customFields).toEqual({ notes: null })
  })
})

describe('forms area', () => {
  it('shows only the forms to fill in when the person may not manage forms', async () => {
    await go(['FORM_SUBMIT'], '/forms')
    expect(await screen.findByText('Sports day')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /New form/ })).toBeNull()
    expect(screen.queryByRole('tab', { name: 'All forms' })).toBeNull()
  })

  it('creates a draft and opens it', async () => {
    const user = await go(['FORM_VIEW', 'FORM_CREATE'], '/forms')
    expect((await screen.findAllByText('Public link overrides role restrictions')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('Teacher, Pta Chair').length).toBeGreaterThan(0)
    await user.click(await screen.findByRole('button', { name: /New form/ }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^Title/), 'Trip')
    await user.click(within(dialog).getByRole('radio', { name: /Selected Roles/i }))
    await user.click(within(dialog).getByRole('button', { name: 'Create form' }))
    expect(await within(dialog).findByText('Select at least one role.')).toBeInTheDocument()
    expect(calls('post', '/forms')).toHaveLength(0)

    await user.type(within(dialog).getByPlaceholderText('Search roles...'), 'PTA')
    await user.click(within(dialog).getByRole('checkbox'))
    await user.click(within(dialog).getByRole('button', { name: 'Create form' }))
    await waitFor(() => expect(calls('post', '/forms')).toHaveLength(1))
    expect(calls('post', '/forms')[0].body).toMatchObject({
      title: 'Trip',
      allowMultipleSubmissions: true,
      accessMode: 'PRIVATE',
      audienceMode: 'SELECTED',
      targetRoleIds: ['role-custom'],
    })
    expect(await screen.findByRole('heading', { name: 'Trip' })).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /Copy private link/i }).length).toBeGreaterThan(0)
  })

  it('adds a field with a suggested key and cannot publish an empty form', async () => {
    const user = await go(['FORM_VIEW', 'FORM_UPDATE', 'FORM_PUBLISH'], '/forms/f2')
    expect(await screen.findByRole('button', { name: 'Publish' })).toBeDisabled()
    await user.click(screen.getAllByRole('button', { name: /Add field/ })[0])
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^Label/), 'Shirt size')
    expect(within(dialog).getByLabelText(/^Key/)).toHaveValue('shirt_size')
    await user.selectOptions(within(dialog).getByLabelText(/^Type/), 'SELECT')
    await user.click(within(dialog).getByRole('button', { name: 'Add option' }))
    await user.type(within(dialog).getByLabelText('Option 1'), 'S')
    await user.click(within(dialog).getByRole('button', { name: 'Add option' }))
    await user.type(within(dialog).getByLabelText('Option 2'), 'M')
    await user.click(within(dialog).getByRole('button', { name: 'Add field' }))
    await waitFor(() => expect(calls('post', '/forms/f2/fields')).toHaveLength(1))
    expect(calls('post', '/forms/f2/fields')[0].body).toMatchObject({ fieldKey: 'shirt_size', label: 'Shirt size', type: 'SELECT', options: ['S', 'M'], required: false, sensitive: false })
    expect((await screen.findAllByText('Shirt size')).length).toBeGreaterThan(0)
  })
})

describe('filling in a form', () => {
  const fillIn = async (user: ReturnType<typeof userEvent.setup>) => {
    await user.type(await screen.findByLabelText(/^Nickname/), 'Ada')
    await user.type(screen.getByLabelText(/^Age/), '12')
    await user.click(screen.getByRole('radio', { name: 'Yes' }))
    await user.click(screen.getByLabelText('Maths'))
  }

  it('checks required answers, then sends JSON types and shows a confirmation', async () => {
    const user = await go(['FORM_SUBMIT'], '/forms/f1/fill')
    await user.click(await screen.findByRole('button', { name: 'Submit' }))
    expect(await screen.findByText('This field is required.')).toBeInTheDocument()
    expect(calls('post', '/forms/f1/submissions')).toHaveLength(0)
    await fillIn(user)
    await user.click(screen.getByRole('button', { name: 'Submit' }))
    await waitFor(() => expect(calls('post', '/forms/f1/submissions')).toHaveLength(1))
    expect(calls('post', '/forms/f1/submissions')[0].body).toEqual({ answers: { nickname: 'Ada', age: 12, newsletter: true, topics: ['Maths'] } })
    expect(await screen.findByText('Thank you')).toBeInTheDocument()
  })

  it('shows the server message when the form no longer accepts responses', async () => {
    submitFailure = { status: 409, data: { message: 'This form is not accepting responses.' } }
    const user = await go(['FORM_SUBMIT'], '/forms/f1/fill')
    await fillIn(user)
    await user.click(screen.getByRole('button', { name: 'Submit' }))
    expect(await screen.findByText('This form is not accepting responses.')).toBeInTheDocument()
  })

  it('puts a server message under its input', async () => {
    submitFailure = { status: 400, data: { message: 'Validation failed', errors: { 'answers.nickname': 'Is not allowed.' } } }
    const user = await go(['FORM_SUBMIT'], '/forms/f1/fill')
    await fillIn(user)
    await user.click(screen.getByRole('button', { name: 'Submit' }))
    expect(await screen.findByText('Is not allowed.')).toBeInTheDocument()
  })

  it('reloads the form when a field was switched off meanwhile, and keeps what was typed', async () => {
    submitFailure = { status: 400, data: { message: 'Validation failed', errors: { 'answers.age': 'Unknown field.' } } }
    const user = await go(['FORM_SUBMIT'], '/forms/f1/fill')
    await fillIn(user)
    await user.click(screen.getByRole('button', { name: 'Submit' }))
    expect(await screen.findByText(/changed while you were filling/)).toBeInTheDocument()
    await waitFor(() => expect(calls('get', '/forms/f1/fill').length).toBeGreaterThan(1))
    expect(screen.getByLabelText(/^Nickname/)).toHaveValue('Ada')
  })
})

describe('responses', () => {
  it('lists each answer by field, and offers no export without the permission', async () => {
    await go(['FORM_VIEW', 'FORM_SUBMISSION_VIEW'], '/forms/f1/submissions')
    expect((await screen.findAllByText('Maths, Art')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('Yes').length).toBeGreaterThan(0)
    expect(screen.queryByRole('button', { name: /Export/ })).toBeNull()
  })

  it('exports when allowed', async () => {
    const user = await go(['FORM_VIEW', 'FORM_SUBMISSION_VIEW', 'FORM_SUBMISSION_EXPORT'], '/forms/f1/submissions')
    await user.click(await screen.findByRole('button', { name: /Export/ }))
    await waitFor(() => expect(calls('get', '/forms/f1/submissions/export')).toHaveLength(1))
  })
})
