import { useMutation, useQuery, type UseQueryOptions } from '@tanstack/react-query'
import { adminApiRequest } from './mutator'
import type { PlatformPreloaderConfig } from '@/lib/platform-preloader'

export interface PlatformPreloaderRequest {
  enabled?: boolean
  name?: string
  tagline?: string
  variant?: 'RING' | 'PULSE' | 'MINIMAL'
  showProgressBar?: boolean
  transitionOnRouteChange?: boolean
  accentColor?: string
}

export const getGetPreloaderQueryKey = () => ['/settings/preloader'] as const

export const getPreloader = (signal?: AbortSignal) =>
  adminApiRequest<PlatformPreloaderConfig>({ url: '/settings/preloader', method: 'GET', signal })

export const updatePreloader = (data: PlatformPreloaderRequest) =>
  adminApiRequest<PlatformPreloaderConfig>({
    url: '/settings/preloader',
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    data,
  })

export function useGetPreloader(
  options?: { query?: Partial<UseQueryOptions<PlatformPreloaderConfig>> }
) {
  return useQuery({
    queryKey: getGetPreloaderQueryKey(),
    queryFn: ({ signal }) => getPreloader(signal),
    ...options?.query,
  })
}

export function useUpdatePreloader() {
  return useMutation({
    mutationKey: ['updatePreloader'],
    mutationFn: ({ data }: { data: PlatformPreloaderRequest }) => updatePreloader(data),
  })
}
