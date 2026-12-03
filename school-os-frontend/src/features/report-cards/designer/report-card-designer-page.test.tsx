import type { ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '@/lib/api/client'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { ReportCardDesignerPage } from './report-card-designer-page'

vi.mock('@/features/settings/brand-context', () => ({ useBrand: () => ({ brand: {} }) }))

let client: QueryClient
function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

beforeEach(() => {
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  scope.setSlug('test-school')
  useAuth.setState({
    status: 'authenticated',
    tenantSlug: 'test-school',
    assignments: [{ assignmentId: 'a1', role: { id: 'r', name: 'Tester' }, scope: { type: 'ORGANIZATION' },
      permissions: ['REPORT_CARD_TEMPLATE_VIEW', 'REPORT_CARD_TEMPLATE_CREATE', 'REPORT_CARD_TEMPLATE_UPDATE', 'RESULT_VIEW'] }],
  })
  useWorkspace.setState({ activeBranchId: 'b1' })
  api.defaults.adapter = async (cfg) => {
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (cfg.url === '/report-card/templates') return ok([
      { id: 't1', name: 'School OS Modern', description: 'A modern report card', builtInKey: 'MODERN', active: true, draftVersionNumber: 1, activeVersionNumber: 1, createdAt: '', updatedAt: '' },
    ])
    if (cfg.url?.startsWith('/report-card/')) return ok([])
    throw new Error(`unmocked ${cfg.url}`)
  }
})

describe('report card designer', () => {
  it('shows the built-in gallery and the start-from-scratch option to authorised administrators', async () => {
    render(<ReportCardDesignerPage />, { wrapper })
    expect(await screen.findByText('School OS Modern')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /create my own/i })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /use modern/i })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Designer' })).toBeInTheDocument()
  })

  it('does not expose gallery actions without management permission', async () => {
    useAuth.setState({
      status: 'authenticated', tenantSlug: 'test-school',
      assignments: [{ assignmentId: 'a1', role: { id: 'r', name: 'Tester' }, scope: { type: 'ORGANIZATION' }, permissions: ['RESULT_VIEW'] }],
    })
    render(<ReportCardDesignerPage />, { wrapper })
    expect(await screen.findByText('School OS Modern')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /create my own/i })).toBeNull()
  })
})
