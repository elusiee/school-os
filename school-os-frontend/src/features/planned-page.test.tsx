import type { ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import { RouterProvider, createMemoryHistory, createRootRoute, createRoute, createRouter } from '@tanstack/react-router'
import { beforeEach, describe, expect, it } from 'vitest'
import { api } from '@/lib/api/client'
import { ALL_ITEMS } from '@/app/navigation'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { activeSubscription, entitledResources, inactiveSubscription } from '@/testing/subscription-fixtures'
import { RouteGuard } from './planned-page'

let subscription = activeSubscription
let resources = entitledResources()
let assignedSessions: Array<{ assessmentId: string; assessmentName: string; sessionId: string }> = []

let client: QueryClient
let content: ReactNode = null
const rootRoute = createRootRoute({ component: () => <>{content}</> })
const testRoute = createRoute({ getParentRoute: () => rootRoute, path: '/', component: () => null })
const testRouter = createRouter({ routeTree: rootRoute.addChildren([testRoute]), history: createMemoryHistory({ initialEntries: ['/'] }) })

function wrapper({ children }: { children: ReactNode }) {
  content = children
  return <QueryClientProvider client={client}><RouterProvider router={testRouter} /></QueryClientProvider>
}

function signIn(permissions: string[]) {
  useAuth.setState({
    status: 'authenticated',
    tenantSlug: 'test-school',
    assignments: [{ assignmentId: 'a1', role: { id: 'r', name: 'Tester' }, scope: { type: 'ORGANIZATION' }, permissions }],
  })
  useWorkspace.setState({ activeBranchId: 'b1' })
}

function renderRoute(path: string) {
  const item = ALL_ITEMS.find((i) => i.path === path)!
  return render(<RouteGuard item={item}><p>Protected content</p></RouteGuard>, { wrapper })
}

beforeEach(() => {
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  scope.setSlug('test-school')
  subscription = activeSubscription
  resources = entitledResources()
  assignedSessions = []
  signIn(['REPORT_VIEW'])
  api.defaults.adapter = async (cfg) => {
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (cfg.url === '/subscription/current') return ok(subscription)
    if (cfg.url === '/subscription/resources') return ok(resources)
    if (cfg.url === '/assessment-invigilations/my-sessions') return ok(assignedSessions)
    throw new Error(`unmocked ${cfg.url}`)
  }
})

describe('RouteGuard entitlement checks', () => {
  it('opens a restricted route when both RBAC and the plan allow it', async () => {
    renderRoute('/reports')
    expect(await screen.findByText('Protected content')).toBeInTheDocument()
  })

  it('shows an RBAC denial when the plan allows the feature but the user has no permission', async () => {
    signIn([])
    renderRoute('/reports')
    await waitFor(() => expect(screen.getByText("You don't have access to this page")).toBeInTheDocument())
    expect(screen.queryByText(/locked by your plan/i)).toBeNull()
    expect(screen.queryByText('Protected content')).toBeNull()
  })

  it('allows every feature while the organization subscription is active', async () => {
    resources = entitledResources([{ code: ENTITLEMENTS.REPORTS, name: 'Reports', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: false }])
    renderRoute('/reports')
    expect(await screen.findByText('Protected content')).toBeInTheDocument()
    expect(screen.queryByText(/locked by your plan/i)).toBeNull()
  })

  it('shows a subscription restriction when the subscription is inactive', async () => {
    subscription = inactiveSubscription
    renderRoute('/reports')
    expect(await screen.findByText(/locked by your plan/i)).toBeInTheDocument()
    expect(screen.queryByText('Protected content')).toBeNull()
  })

  it('leaves plan-independent routes open', async () => {
    renderRoute('/account/profile')
    expect(await screen.findByText('Protected content')).toBeInTheDocument()
  })

  it('hides a restricted route until entitlement data has loaded', () => {
    api.defaults.adapter = async (cfg) => {
      const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
      if (cfg.url === '/subscription/current') return ok(subscription)
      if (cfg.url === '/subscription/resources') return await new Promise(() => { /* pending */ })
      throw new Error(`unmocked ${cfg.url}`)
    }
    renderRoute('/reports')
    expect(screen.queryByText('Protected content')).toBeNull()
    expect(screen.queryByText(/locked by your plan/i)).toBeNull()
  })

  it('opens Examination Devices for an assigned invigilator without management permissions', async () => {
    signIn([])
    assignedSessions = [{
      assessmentId: 'assessment-1',
      assessmentName: 'Mathematics CBT',
      sessionId: 'session-1',
    }]

    renderRoute('/academics/assessment-devices')

    expect(await screen.findByText('Protected content')).toBeInTheDocument()
  })

  it('denies Examination Devices when the authenticated user has no eligible assignment', async () => {
    signIn([])
    renderRoute('/academics/assessment-devices')

    expect(await screen.findByText("You don't have access to this page")).toBeInTheDocument()
    expect(screen.queryByText('Protected content')).toBeNull()
  })
})
