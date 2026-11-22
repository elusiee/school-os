import { useQuery } from '@tanstack/react-query'
import { apiRequest } from './mutator'

export const unreadNotificationCountKey = ['/notifications', 'unread-count'] as const

export type UnreadNotificationCount = { count: number }

export const getUnreadNotificationCount = () =>
  apiRequest<UnreadNotificationCount>({ url: '/notifications/unread-count', method: 'GET' })

/**
 * Header-bell count. Cache key starts with `/notifications` so the existing
 * `refresh(getGetBranchAlertsQueryKey())` calls also refresh this count.
 */
export const useUnreadNotificationCount = (enabled = true) =>
  useQuery({
    queryKey: unreadNotificationCountKey,
    queryFn: getUnreadNotificationCount,
    enabled,
    staleTime: 30_000,
    refetchInterval: 60_000,
    retry: false,
  })
