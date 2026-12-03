import type { ReactNode } from 'react'
import type { InternalAxiosRequestConfig } from 'axios'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createMemoryHistory, createRootRoute, createRouter, RouterProvider } from '@tanstack/react-router'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '@/lib/api/client'
import { parseBrand } from '@/features/settings/brand'
import { scope } from '@/lib/tenant/scope'
import { useAuth } from '@/stores/auth'
import { BrandProvider } from '@/features/settings/brand-context'
import { ReportCardRemarksCard } from './report-card-remarks-card'
import { ReportCardSignatorySummary } from './report-card-signatory-summary'
import { ReportCardsPage } from './report-cards-page'
import type { ReportCardResponse } from '@/lib/api/generated/model'
import type { ReportCardWithSignatories } from './report-card-document'

const pdfToBlobMock = vi.fn(async () => new Blob(['%PDF-1.4'], { type: 'application/pdf' }))
vi.mock('@react-pdf/renderer', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@react-pdf/renderer')>()
  return {
    ...actual,
    pdf: () => ({ toBlob: pdfToBlobMock }),
  }
})

function renderWithProviders(ui: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  const root = createRootRoute({ component: () => <>{ui}</> })
  const router = createRouter({
    routeTree: root,
    history: createMemoryHistory({ initialEntries: ['/greenfield/report-cards'] }),
  })
  return render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  scope.setSlug('greenfield')
  useAuth.setState({
    status: 'authenticated',
    tenantSlug: 'greenfield',
    organizationId: 'org1',
  })
})

describe('report card draft remarks card', () => {
  it('saves teacher and principal remarks in DRAFT status and refreshes preview', async () => {
    const requests: Array<{ method: string; url: string; body: unknown }> = []
    api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
      requests.push({
        method: (cfg.method ?? '').toUpperCase(),
        url: cfg.url ?? '',
        body: typeof cfg.data === 'string' ? JSON.parse(cfg.data) : cfg.data,
      })
      return { data: { id: 'rc-1', status: 'DRAFT' }, status: 200, statusText: 'OK', headers: {}, config: cfg }
    }
    const onSaved = vi.fn().mockResolvedValue(undefined)
    const card: ReportCardResponse = {
      id: 'rc-1',
      status: 'DRAFT',
      teacherRemark: 'Initial teacher note',
      principalRemark: '',
    }

    renderWithProviders(<ReportCardRemarksCard card={card} onSaved={onSaved} />)

    const teacherInput = await screen.findByLabelText("Teacher's remark")
    const principalInput = screen.getByLabelText("Principal's remark")
    const saveButton = screen.getByRole('button', { name: 'Save remarks' })
    expect(saveButton).toBeDisabled()

    await userEvent.clear(teacherInput)
    await userEvent.type(teacherInput, 'Diligent in class.')
    await userEvent.type(principalInput, 'Excellent term performance.')

    expect(saveButton).toBeEnabled()
    await userEvent.click(saveButton)

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0]).toEqual({
      method: 'PATCH',
      url: '/report-card/results/rc-1/status',
      body: {
        status: 'DRAFT',
        teacherRemark: 'Diligent in class.',
        principalRemark: 'Excellent term performance.',
      },
    })
    expect(onSaved).toHaveBeenCalledTimes(1)
  })
})

describe('report card signatory summary indicator', () => {
  it('shows warning indicators and navigation links when teacher and principal are missing', async () => {
    const card: ReportCardWithSignatories = {
      id: 'rc-1',
      status: 'DRAFT',
      classTeacherName: undefined,
      signatorySnapshot: {},
    }
    const brand = parseBrand({ principalName: '' })

    renderWithProviders(<ReportCardSignatorySummary card={card} brand={brand} />)

    expect(await screen.findByText('Action needed')).toBeInTheDocument()
    expect(screen.getByText('No class teacher assigned')).toBeInTheDocument()
    expect(screen.getByText('No principal / head teacher set')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Assign in Academics/i })).toHaveAttribute('href', '/greenfield/academics/classes')
    expect(screen.getByRole('link', { name: /Configure in Organization Settings/i })).toHaveAttribute('href', '/greenfield/admin/organization?tab=documents')
  })

  it('displays resolved names, signature modes, and principalName fallback on finalized cards', async () => {
    const card: ReportCardWithSignatories = {
      id: 'rc-2',
      status: 'FINALIZED',
      classTeacherName: 'Mrs. Folake Bello',
      signatorySnapshot: {
        teacherName: '',
        teacherSignatureAssetId: 'asset-teacher-1',
        headTeacherName: null,
        headTeacherTitle: 'Principal',
      },
    }
    const brand = parseBrand({ principalName: 'Dr. Adaobi Nwosu' })

    renderWithProviders(<ReportCardSignatorySummary card={card} brand={brand} />)

    expect(await screen.findByText('Mrs. Folake Bello')).toBeInTheDocument()
    expect(screen.getByText('Custom uploaded image')).toBeInTheDocument()
    expect(screen.getByText('Dr. Adaobi Nwosu')).toBeInTheDocument()
    expect(screen.getByText('Generated cursive signature')).toBeInTheDocument()
    expect(screen.queryByText('Action needed')).toBeNull()
  })
})

describe('ReportCardsPage PDF rebuild stability', () => {
  it('builds the PDF once without an infinite re-render loop when renderData returns brandingConfig', async () => {
    pdfToBlobMock.mockClear()
    if (!URL.createObjectURL) {
      Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => 'blob:mock-pdf'), writable: true })
    } else {
      vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:mock-pdf')
    }
    if (!URL.revokeObjectURL) {
      Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), writable: true })
    } else {
      vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
    }

    useAuth.setState({
      status: 'authenticated',
      tenantSlug: 'greenfield',
      organizationId: 'org1',
      assignments: [{
        assignmentId: 'assign-1',
        role: { id: 'role-1', name: 'Teacher' },
        scope: { type: 'ORGANIZATION' },
        permissions: ['STUDENT_VIEW', 'RESULT_VIEW', 'RESULT_UPDATE'],
      }],
    })
    window.history.replaceState({}, '', '/greenfield/report-cards?studentId=s1&termId=t1')

    api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
      const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
      const url = cfg.url ?? ''
      if (url === '/organizations/me') return ok({ id: 'org1', name: 'Greenfield Academy', slug: 'greenfield', brandingConfig: { principalName: 'Dr. Adaobi Nwosu' } })
      if (url === '/academic-sessions') return ok([{ id: 'ses1', name: '2026/2027', isCurrent: true }])
      if (url === '/academic-sessions/ses1/terms') return ok([{ id: 't1', name: 'First Term', academicSessionId: 'ses1', status: 'ACTIVE', sequence: 1 }])
      if (url === '/academics/class-sections') return ok([])
      if (url === '/students') return ok({ content: [{ id: 's1', firstName: 'Ada', lastName: 'Obi', admissionNumber: 'GA/1' }] })
      if (url === '/branding/logo') return ok(new Blob([], { type: 'image/png' }))
      if (url === '/report-card/signatories/me') return ok({ canManageTeacherSignature: false, canManageHeadTeacherSignature: false })
      if (url === '/subscription/me') return ok({ planCode: 'ENTERPRISE', status: 'ACTIVE', entitlements: { report_card_generation: 'true', result_finalization: 'true' } })
      if (url === '/report-card/results/staff/student/s1/term/t1') return ok({
        id: 'rc-1',
        studentName: 'Ada Obi',
        status: 'DRAFT',
        classTeacherName: 'Mrs. Folake Bello',
        subjects: [],
        signatorySnapshot: {},
      })
      if (url === '/report-card/render/students/s1/terms/t1') return ok({
        base: {
          id: 'rc-1',
          studentName: 'Ada Obi',
          status: 'DRAFT',
          classTeacherName: 'Mrs. Folake Bello',
          subjects: [],
          signatorySnapshot: {},
        },
        template: { id: 'tpl1', name: 'Classic', versionNumber: 1 },
        config: { sections: [], signatures: [], studentFields: [], summaryFields: [], customSections: [], schoolIdentity: {} },
        gradingLegend: [],
        assessments: [],
        customSections: [],
        customValues: [],
        staticValues: {},
        brandingConfig: { school: { name: 'Greenfield Academy' }, principalName: '' },
        historical: false,
      })
      return ok({})
    }

    const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
    const root = createRootRoute({ component: () => <BrandProvider><ReportCardsPage /></BrandProvider> })
    const router = createRouter({
      routeTree: root,
      history: createMemoryHistory({ initialEntries: ['/greenfield/report-cards?studentId=s1&termId=t1'] }),
    })
    render(
      <QueryClientProvider client={client}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Mrs. Folake Bello')).toBeInTheDocument()
    expect(screen.getByText('Dr. Adaobi Nwosu')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Return to draft/i })).toBeNull()
    await waitFor(() => expect(pdfToBlobMock).toHaveBeenCalledTimes(1))
    // Give React time to settle and confirm no infinite re-render loop re-triggers pdfToBlobMock
    await new Promise((r) => setTimeout(r, 100))
    expect(pdfToBlobMock).toHaveBeenCalledTimes(1)
  })
})
