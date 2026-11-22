import { useQuery } from '@tanstack/react-query'
import { adminApi } from './client'

export const adminNotificationKeys = {
  all: ['admin-notifications'] as const,
  unreadCount: () => [...adminNotificationKeys.all, 'unread-count'] as const,
  list: (isRead: boolean, page: number) =>
    [...adminNotificationKeys.all, 'list', { isRead, page }] as const,
}

export interface AdminNotification {
  id: string
  title: string
  message: string
  isRead: boolean
  audienceScope: string
  createdAt: string
}

export interface PagedAdminNotifications {
  content: AdminNotification[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface AdminUnreadCount {
  count: number
}

export const getAdminUnreadNotificationCount = () =>
  adminApi.get<AdminUnreadCount>('/notifications/unread-count').then((r) => r.data)

export const listAdminNotifications = (params: {
  isRead: boolean
  page: number
  size: number
}) => adminApi.get<PagedAdminNotifications>('/notifications', { params }).then((r) => r.data)

export const markAdminNotificationRead = (notificationId: string) =>
  adminApi.patch<void>(`/notifications/${notificationId}/read`).then((r) => r.data)

export const markAllAdminNotificationsRead = () =>
  adminApi.patch<{ updated: number }>('/notifications/read').then((r) => r.data)

export const useAdminUnreadNotificationCount = (enabled = true) =>
  useQuery({
    queryKey: adminNotificationKeys.unreadCount(),
    queryFn: getAdminUnreadNotificationCount,
    enabled,
    staleTime: 30_000,
    refetchInterval: 60_000,
    retry: false,
  })
