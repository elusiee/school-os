import { useState } from 'react'
import {
  Headset,
  Search,
  MessageSquare,
  Paperclip,
  UserCheck,
  Send,
  Lock,
  Tag,
  AlertCircle,
  Clock,
  Building2,
  Download,
} from 'lucide-react'
import {
  useList12,
  useGet10,
  useReply1,
  useChangeStatus,
  useChangePriority,
  useAssign,
  download1,
  getList12QueryKey,
  getGet10QueryKey,
} from '@/lib/api/generated/endpoints/platform-support-controller/platform-support-controller'
import { useGetAllAdmins } from '@/lib/api/generated/endpoints/platform-admin-manager-controller/platform-admin-manager-controller'
import type {
  TicketSummaryResponse,
  TicketDetailResponse,
  TicketStatusChangeRequestStatus,
  TicketPriorityChangeRequestPriority,
} from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field, Textarea } from '@/components/ui/primitives'
import { Select, Switch } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'

export function SupportPage() {
  const { has } = useAdminPermissions()
  const canReply = has('PLATFORM_SUPPORT_REPLY')
  const canManage = has('PLATFORM_SUPPORT_MANAGE')
  const canAssign = has('PLATFORM_SUPPORT_ASSIGN') && has('ADMIN_VIEW')
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<string>('ALL')
  const [priorityFilter, setPriorityFilter] = useState<string>('ALL')

  // Selected ticket for side-drawer or detail modal
  const [activeTicketId, setActiveTicketId] = useState<string | null>(null)
  const [replyMessage, setReplyMessage] = useState('')
  const [isInternal, setIsInternal] = useState(false)

  // Modals for status/priority/assign
  const [assignModalOpen, setAssignModalOpen] = useState(false)
  const [selectedAdminId, setSelectedAdminId] = useState('')

  const { push: toast } = useToasts()

  // Queries
  const { data: tickets, isLoading, error, refetch } = useList12({ pageable: { page: 0, size: 50 } })
  const detailQuery = useGet10(activeTicketId ?? '', {
    query: { enabled: !!activeTicketId },
  })
  const { data: admins } = useGetAllAdmins({ query: { enabled: canAssign } })

  // Mutations
  const replyMutation = useReply1()
  const statusMutation = useChangeStatus()
  const priorityMutation = useChangePriority()
  const assignMutation = useAssign()

  const handleSendReply = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!activeTicketId || !replyMessage.trim()) return

    try {
      await replyMutation.mutateAsync({
        ticketId: activeTicketId,
        data: {
          message: replyMessage.trim(),
          internal: isInternal,
        },
      })
      toast(isInternal ? 'Internal staff note added.' : 'Reply sent to school administrator.', 'ok')
      setReplyMessage('')
      queryClient.invalidateQueries({ queryKey: getGet10QueryKey(activeTicketId) })
      queryClient.invalidateQueries({ queryKey: getList12QueryKey() })
    } catch (err: any) {
      toast(err?.message ?? 'Failed to post reply.', 'danger')
    }
  }

  const handleChangeStatus = async (newStatus: TicketStatusChangeRequestStatus) => {
    if (!activeTicketId) return
    try {
      await statusMutation.mutateAsync({
        ticketId: activeTicketId,
        data: { status: newStatus },
      })
      toast(`Status updated to ${newStatus}.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGet10QueryKey(activeTicketId) })
      queryClient.invalidateQueries({ queryKey: getList12QueryKey() })
    } catch (err: any) {
      toast(err?.message ?? 'Failed to update ticket status.', 'danger')
    }
  }

  const handleChangePriority = async (newPriority: TicketPriorityChangeRequestPriority) => {
    if (!activeTicketId) return
    try {
      await priorityMutation.mutateAsync({
        ticketId: activeTicketId,
        data: { priority: newPriority },
      })
      toast(`Priority adjusted to ${newPriority}.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGet10QueryKey(activeTicketId) })
      queryClient.invalidateQueries({ queryKey: getList12QueryKey() })
    } catch (err: any) {
      toast(err?.message ?? 'Failed to update ticket priority.', 'danger')
    }
  }

  const handleAssignSubmit = async () => {
    if (!activeTicketId || !selectedAdminId) return
    try {
      await assignMutation.mutateAsync({
        ticketId: activeTicketId,
        data: { assignedTo: selectedAdminId },
      })
      toast('Ticket reallocated to agent.', 'ok')
      setAssignModalOpen(false)
      queryClient.invalidateQueries({ queryKey: getGet10QueryKey(activeTicketId) })
      queryClient.invalidateQueries({ queryKey: getList12QueryKey() })
    } catch (err: any) {
      toast(err?.message ?? 'Failed to assign ticket.', 'danger')
    }
  }

  const handleDownloadAttachment = async (attachmentId: string, filename: string) => {
    if (!activeTicketId) return
    try {
      const url = await download1(activeTicketId, attachmentId)
      if (typeof url === 'string') {
        window.open(url, '_blank')
      }
    } catch (err: any) {
      toast(err?.message ?? 'Failed to download attachment.', 'danger')
    }
  }

  const filteredTickets = (tickets?.content ?? []).filter((t: TicketSummaryResponse) => {
    const matchesSearch =
      !search ||
      t.subject?.toLowerCase().includes(search.toLowerCase()) ||
      t.ticketNumber?.toLowerCase().includes(search.toLowerCase()) ||
      t.organization?.name?.toLowerCase().includes(search.toLowerCase())

    const matchesStatus = statusFilter === 'ALL' || t.status === statusFilter
    const matchesPriority = priorityFilter === 'ALL' || t.priority === priorityFilter

    return matchesSearch && matchesStatus && matchesPriority
  })

  const columns: Column<TicketSummaryResponse>[] = [
    {
      header: 'Ticket # & Subject',
      primary: true,
      cell: (row) => (
        <div>
          <button
            type="button"
            onClick={() => setActiveTicketId(row.id ?? null)}
            className="text-left font-semibold text-ink hover:text-brand hover:underline"
          >
            {row.subject ?? 'Untitled Issue'}
          </button>
          <p className="text-xs text-ink-3">
            {row.ticketNumber ?? row.id?.slice(0, 8)} • {row.organization?.name ?? 'School Tenant'}
          </p>
        </div>
      ),
    },
    {
      header: 'Priority',
      cell: (row) => {
        const tone =
          row.priority === 'URGENT' || row.priority === 'HIGH'
            ? 'danger'
            : row.priority === 'NORMAL'
              ? 'warn'
              : 'neutral'
        return <Badge tone={tone}>{row.priority ?? 'NORMAL'}</Badge>
      },
    },
    {
      header: 'Status',
      cell: (row) => {
        const tone =
          row.status === 'RESOLVED' || row.status === 'CLOSED'
            ? 'ok'
            : row.status === 'IN_PROGRESS'
              ? 'brand'
              : 'warn'
        return <Badge tone={tone}>{row.status ?? 'OPEN'}</Badge>
      },
    },
    {
      header: 'Assigned Agent',
      cell: (row) => (
        <span className="text-sm text-ink-2">
          {row.assignedTo?.name || 'Unassigned'}
        </span>
      ),
    },
    {
      header: 'Updated',
      cell: (row) => (
        <span className="text-xs text-ink-3">
          {row.updatedAt ? new Date(row.updatedAt).toLocaleDateString() : '-'}
        </span>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <Button
          variant="secondary"
          size="sm"
          onClick={() => setActiveTicketId(row.id ?? null)}
        >
          View Conversation
        </Button>
      ),
    },
  ]

  const activeTicket = detailQuery.data

  return (
    <div className="space-y-6">
      <PageHeader
        title="Support Desk & Customer Tickets"
        description="Unified help desk across school tenants. Review incident escalations, customer threads, assign platform engineers, and resolve tickets."
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      <Card className="p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search by ticket number, school, or subject..."
              className="pl-9"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="w-36"
            >
              <option value="ALL">All Statuses</option>
              <option value="OPEN">Open</option>
              <option value="IN_PROGRESS">In Progress</option>
              <option value="RESOLVED">Resolved</option>
              <option value="CLOSED">Closed</option>
            </Select>

            <Select
              value={priorityFilter}
              onChange={(e) => setPriorityFilter(e.target.value)}
              className="w-32"
            >
              <option value="ALL">All Priority</option>
              <option value="LOW">Low</option>
              <option value="NORMAL">Normal</option>
              <option value="HIGH">High</option>
              <option value="URGENT">Urgent</option>
            </Select>
          </div>
        </div>
      </Card>

      {filteredTickets.length === 0 && !isLoading ? (
        <EmptyState
          title="No support tickets found"
          description="Tickets submitted from tenant administration dashboards will show up here."
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredTickets}
          loading={isLoading}
          rowKey={(r) => r.id ?? Math.random().toString()}
        />
      )}

      {/* Ticket Conversation Detail Modal */}
      <Modal
        open={!!activeTicketId}
        onOpenChange={(open) => !open && setActiveTicketId(null)}
        title={activeTicket?.subject ?? 'Ticket Conversation'}
        description={`Ticket #${activeTicket?.ticketNumber ?? activeTicketId?.slice(0, 8)} • School: ${activeTicket?.organization?.name ?? 'School Tenant'}`}
        size="lg"
        footer={
          <Button variant="secondary" onClick={() => setActiveTicketId(null)}>
            Close Desk
          </Button>
        }
      >
        <div className="space-y-5">
          {/* Controls Bar */}
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-line bg-surface-2 p-3">
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-xs font-medium text-ink-3">Status:</span>
              {canManage ? (
                <Select
                  value={activeTicket?.status ?? 'OPEN'}
                  onChange={(e) => handleChangeStatus(e.target.value as any)}
                  className="w-36 h-8 text-xs"
                >
                  <option value="OPEN">Open</option>
                  <option value="IN_PROGRESS">In Progress</option>
                  <option value="RESOLVED">Resolved</option>
                  <option value="CLOSED">Closed</option>
                </Select>
              ) : <span className="text-xs text-ink-2">{activeTicket?.status ?? 'OPEN'}</span>}

              <span className="text-xs font-medium text-ink-3 ml-2">Priority:</span>
              {canManage ? (
                <Select
                  value={activeTicket?.priority ?? 'NORMAL'}
                  onChange={(e) => handleChangePriority(e.target.value as any)}
                  className="w-32 h-8 text-xs"
                >
                  <option value="LOW">Low</option>
                  <option value="NORMAL">Normal</option>
                  <option value="HIGH">High</option>
                  <option value="URGENT">Urgent</option>
                </Select>
              ) : <span className="text-xs text-ink-2">{activeTicket?.priority ?? 'NORMAL'}</span>}
            </div>

            {canAssign && (
              <Button
                variant="secondary"
                size="sm"
                onClick={() => setAssignModalOpen(true)}
              >
                <UserCheck className="h-4 w-4 mr-1.5" />
                {activeTicket?.assignedTo?.name ? `Assigned: ${activeTicket.assignedTo.name}` : 'Assign Agent'}
              </Button>
            )}
          </div>

          {/* Description Card */}
          {activeTicket?.description && (
            <div className="rounded-xl border border-line bg-surface p-4">
              <h4 className="text-xs font-semibold uppercase tracking-wider text-ink-3 mb-1.5">
                Initial Issue Description
              </h4>
              <p className="text-sm text-ink whitespace-pre-wrap">{activeTicket.description}</p>
            </div>
          )}

          {/* Attachments */}
          {(activeTicket?.attachments?.length ?? 0) > 0 && (
            <div className="space-y-1.5">
              <h4 className="text-xs font-semibold uppercase tracking-wider text-ink-3">Attachments</h4>
              <div className="flex flex-wrap gap-2">
                {activeTicket?.attachments?.map((att: any) => (
                  <button
                    key={att.id}
                    type="button"
                    onClick={() => handleDownloadAttachment(att.id!, att.fileName ?? 'attachment')}
                    className="flex items-center gap-1.5 rounded-lg border border-line bg-surface px-3 py-1.5 text-xs text-ink hover:border-brand"
                  >
                    <Download className="h-3.5 w-3.5 text-brand" />
                    <span>{att.fileName ?? 'attachment'}</span>
                  </button>
                ))}
              </div>
            </div>
          )}

          {/* Conversation Thread */}
          <div className="space-y-3">
            <h4 className="text-xs font-semibold uppercase tracking-wider text-ink-3">
              Message History ({activeTicket?.messages?.length ?? 0})
            </h4>
            <div className="max-h-72 space-y-3 overflow-y-auto pr-1">
              {(activeTicket?.messages ?? []).map((msg: any, i: number) => {
                const isAdmin = msg.senderType === 'PLATFORM_ADMIN'
                return (
                  <div
                    key={msg.id ?? i}
                    className={`rounded-xl border p-3.5 text-sm ${
                      isAdmin
                        ? 'border-brand/30 bg-brand-soft/40 ml-6'
                        : 'border-line bg-surface mr-6'
                    }`}
                  >
                    <div className="flex items-center justify-between text-xs text-ink-3 mb-1">
                      <span className="font-semibold text-ink">
                        {msg.sender?.name ?? (isAdmin ? 'Platform Support' : 'School Admin')}
                      </span>
                      <span>{msg.createdAt ? new Date(msg.createdAt).toLocaleString() : ''}</span>
                    </div>
                    <p className="text-ink whitespace-pre-wrap">{msg.message}</p>
                  </div>
                )
              })}
            </div>
          </div>

          {/* Reply Box */}
          {canReply && <form onSubmit={handleSendReply} className="space-y-3 border-t border-line pt-4">
            <Textarea
              value={replyMessage}
              onChange={(e) => setReplyMessage(e.target.value)}
              placeholder="Type your response to the school administrator..."
              className="min-h-24"
            />
            <div className="flex items-center justify-between">
              <label className="flex items-center gap-2 cursor-pointer text-xs text-ink-2">
                <input
                  type="checkbox"
                  checked={isInternal}
                  onChange={(e) => setIsInternal(e.target.checked)}
                  className="rounded border-line text-brand focus:ring-brand"
                />
                <Lock className="h-3.5 w-3.5 text-warn" />
                Staff Internal Note (Hidden from school tenant)
              </label>

              <Button type="submit" loading={replyMutation.isPending} disabled={!replyMessage.trim()}>
                <Send className="h-4 w-4 mr-1.5" />
                Send Message
              </Button>
            </div>
          </form>}
        </div>
      </Modal>

      {/* Assign Agent Modal */}
      <Modal
        open={assignModalOpen && canAssign}
        onOpenChange={setAssignModalOpen}
        title="Assign Support Ticket"
        description="Select a platform engineer or support specialist."
        footer={
          <>
            <Button variant="secondary" onClick={() => setAssignModalOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleAssignSubmit} loading={assignMutation.isPending} disabled={!canAssign}>
              Assign Agent
            </Button>
          </>
        }
      >
        <Field id="assignSelect" label="Platform Agent" required>
          {(a) => (
            <Select
              {...a}
              value={selectedAdminId}
              onChange={(e) => setSelectedAdminId(e.target.value)}
              placeholder="Select an administrator..."
            >
              {(admins ?? []).map((admin) => (
                <option key={admin.id} value={admin.id}>
                  {admin.firstName} {admin.lastName} ({admin.email})
                </option>
              ))}
            </Select>
          )}
        </Field>
      </Modal>
    </div>
  )
}

