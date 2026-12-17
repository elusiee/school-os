import type { ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { BroadcastCompose } from './broadcast-compose'

const permissionState = vi.hoisted(() => ({ schoolWidePublish: false }))

vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({
    has: (code: string) => code === 'ANNOUNCEMENT_PUBLISH' || code === 'ROLE_VIEW',
    hasSchoolWide: (code: string) => code === 'ANNOUNCEMENT_PUBLISH' && permissionState.schoolWidePublish,
  }),
}))

vi.mock('@/features/settings/brand-context', () => ({
  useLocale: () => ({ dateTime: (value: string) => value }),
}))

vi.mock('@/features/shared/actions', () => ({
  useRun: () => async (action: () => Promise<unknown>) => { await action(); return true },
}))

vi.mock('@/lib/api/generated/endpoints/role-controller/role-controller', () => ({
  useListRole: () => ({ data: [{ name: 'TEACHER', active: true }] }),
}))

vi.mock('@/lib/api/generated/endpoints/notification-controller/notification-controller', () => ({
  useBroadcastSystemAlert: () => ({ mutateAsync: async () => 'broadcast-id' }),
  useDeleteAttachment: () => ({ mutateAsync: async () => undefined }),
  useGetBroadcast: () => ({ data: undefined, isError: false }),
  useGetTemplateVariables: () => ({ data: { system: [], recipient: [] }, isError: false }),
  useUpdateDraft: () => ({ mutateAsync: async () => undefined }),
}))

let client: QueryClient

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

beforeEach(() => {
  permissionState.schoolWidePublish = false
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
})

describe('announcement recipient visibility', () => {
  it('keeps narrower role recipients available without offering everyone in the school', () => {
    render(<BroadcastCompose onDone={() => undefined} onCancel={() => undefined} />, { wrapper })

    expect(screen.queryByText('Everyone in the school')).toBeNull()
    expect(screen.getByText('Groups')).toBeInTheDocument()
    expect(screen.getByRole('checkbox', { name: 'Teachers' })).toBeInTheDocument()
  })

  it('offers the school-wide recipient only with organization-scoped publish access', () => {
    permissionState.schoolWidePublish = true
    render(<BroadcastCompose onDone={() => undefined} onCancel={() => undefined} />, { wrapper })

    expect(screen.getByText('Everyone in the school')).toBeInTheDocument()
    expect(screen.getByRole('switch', { name: 'Everyone in the school' })).toBeInTheDocument()
  })
})
