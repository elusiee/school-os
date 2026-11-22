import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, CheckCheck } from 'lucide-react'
import {
  adminNotificationKeys,
  listAdminNotifications,
  markAdminNotificationRead,
  markAllAdminNotificationsRead,
} from '@/lib/api/admin-notifications'
import { Button } from '@/components/ui/button'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Segmented } from '@/components/ui/controls'
import { Pagination } from '@/components/ui/data-table'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const PAGE = 20

const formatDate = (value: string) => {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

export function NotificationsPage() {
  const [isRead, setIsRead] = useState(false)
  const [page, setPage] = useState(0)
  const queryClient = useQueryClient()

  useEffect(() => setPage(0), [isRead])

  const query = useQuery({
    queryKey: adminNotificationKeys.list(isRead, page),
    queryFn: () => listAdminNotifications({ isRead, page, size: PAGE }),
    staleTime: 30_000,
    retry: false,
  })

  const refresh = () => queryClient.invalidateQueries({ queryKey: adminNotificationKeys.all })
  const markRead = useMutation({
    mutationFn: markAdminNotificationRead,
    onSuccess: refresh,
  })
  const markAll = useMutation({
    mutationFn: markAllAdminNotificationsRead,
    onSuccess: refresh,
  })

  const rows = query.data?.content ?? []

  return (
    <div className="space-y-6">
      <PageHeader
        title="Platform Notifications"
        description="In-app copies of every broadcast dispatched from the platform console."
        actions={
          !isRead && rows.length > 0 ? (
            <Button
              variant="secondary"
              size="sm"
              loading={markAll.isPending}
              onClick={() => markAll.mutate()}
            >
              <CheckCheck className="h-4 w-4" />
              Mark all read
            </Button>
          ) : undefined
        }
      />

      <div className="mb-4 flex flex-wrap items-end gap-3">
        <Segmented
          label="Show"
          value={isRead ? 'read' : 'unread'}
          onChange={(value) => setIsRead(value === 'read')}
          options={[
            { value: 'unread', label: 'Unread' },
            { value: 'read', label: 'Read' },
          ]}
        />
      </div>

      {query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : query.isPending ? (
        <div className="space-y-3">
          {[0, 1, 2].map((i) => <Skeleton key={i} className="h-20 w-full" />)}
        </div>
      ) : rows.length === 0 ? (
        <EmptyState
          title={isRead ? 'No read notifications' : 'You are all caught up'}
          description={isRead ? 'Notifications you have read stay here.' : 'Platform broadcasts appear here as soon as they are dispatched.'}
        />
      ) : (
        <div className="space-y-3">
          {rows.map((notification) => (
            <Card key={notification.id} className="flex items-start gap-3 p-4">
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-2">
                  <p className="font-medium text-ink">{notification.title}</p>
                  <Badge tone={notification.isRead ? undefined : 'brand'}>
                    {notification.audienceScope.replaceAll('_', ' ')}
                  </Badge>
                </div>
                <p className="mt-1 whitespace-pre-line text-sm text-ink-2">{notification.message}</p>
                <p className="mt-1 text-xs text-ink-3">{formatDate(notification.createdAt)}</p>
              </div>
              {!notification.isRead && (
                <Button
                  variant="secondary"
                  size="sm"
                  aria-label={`Mark ${notification.title} as read`}
                  loading={markRead.isPending && markRead.variables === notification.id}
                  onClick={() => markRead.mutate(notification.id)}
                >
                  <Check className="h-4 w-4" />
                  Mark read
                </Button>
              )}
            </Card>
          ))}
          <Pagination
            page={page}
            meta={{
              totalPages: query.data?.totalPages,
              totalElements: query.data?.totalElements,
            }}
            size={PAGE}
            onPage={setPage}
          />
        </div>
      )}
    </div>
  )
}
