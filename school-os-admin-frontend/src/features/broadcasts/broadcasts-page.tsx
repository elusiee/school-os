import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import {
  Megaphone,
  Send,
  Mail,
  Bell,
  MessageSquare,
  Users,
  Building2,
  CheckCircle2,
  AlertTriangle,
  Eye,
} from 'lucide-react'
import { useExecutePlatformBroadcast } from '@/lib/api/generated/endpoints/platform-notification-engine-controller/platform-notification-engine-controller'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import type { PlatformBroadcastRequest } from '@/lib/api/generated/model'
import { Card, Badge, Input, Field, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { adminNotificationKeys } from '@/lib/api/admin-notifications'

export function BroadcastsPage() {
  const [form, setForm] = useState<PlatformBroadcastRequest>({
    title: '',
    body: '',
    channels: ['IN_APP', 'EMAIL'],
    audienceScope: 'ALL_TENANTS',
    customEmailRecipients: [],
  })
  const [customEmails, setCustomEmails] = useState('')
  const [confirmOpen, setConfirmOpen] = useState(false)
  const [previewOpen, setPreviewOpen] = useState(false)
  const [lastSent, setLastSent] = useState<PlatformBroadcastRequest | null>(null)

  const { push: toast } = useToasts()
  const queryClient = useQueryClient()
  const broadcastMutation = useExecutePlatformBroadcast()
  const { data: orgs } = useGetAll()

  const handleChannelToggle = (channel: string) => {
    setForm((prev) => {
      const exists = prev.channels.includes(channel)
      const next = exists ? prev.channels.filter((c) => c !== channel) : [...prev.channels, channel]
      return { ...prev, channels: next.length > 0 ? next : [channel] }
    })
  }

  const handleDispatch = async () => {
    try {
      const emailList = customEmails
        .split(',')
        .map((e) => e.trim())
        .filter((e) => e.length > 0)

      const payload: PlatformBroadcastRequest = {
        ...form,
        customEmailRecipients: emailList.length > 0 ? emailList : undefined,
      }

      await broadcastMutation.mutateAsync({ data: payload })
      await queryClient.invalidateQueries({ queryKey: adminNotificationKeys.all })
      toast('Platform broadcast dispatched successfully to targeted recipients.', 'ok')
      setLastSent(payload)
      setForm({
        title: '',
        body: '',
        channels: ['IN_APP', 'EMAIL'],
        audienceScope: 'ALL_TENANTS',
      })
      setCustomEmails('')
      setConfirmOpen(false)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to execute platform broadcast.', 'danger')
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Platform Urgent Broadcasts"
        description="Dispatch critical system announcements, scheduled maintenance alerts, and legal updates across tenant schools and administrators."
      />

      <div className="grid gap-6 lg:grid-cols-[1.5fr_1fr]">
        {/* Composer Form */}
        <Card className="p-6">
          <form
            onSubmit={(e) => {
              e.preventDefault()
              if (!form.title || !form.body) return
              setConfirmOpen(true)
            }}
            className="space-y-5"
          >
            <div className="flex items-center gap-2 border-b border-line pb-3">
              <Megaphone className="h-5 w-5 text-brand" />
              <h2 className="text-base font-semibold text-ink">Broadcast Composer</h2>
            </div>

            <Field id="bTitle" label="Announcement Title / Subject" required>
              {(a) => (
                <Input
                  {...a}
                  value={form.title}
                  onChange={(e) => setForm((p) => ({ ...p, title: e.target.value }))}
                  placeholder="e.g. Scheduled System Maintenance on Sunday 02:00 UTC"
                />
              )}
            </Field>

            <Field id="bBody" label="Message Content" required hint="Markdown formatting supported.">
              {(a) => (
                <Textarea
                  {...a}
                  value={form.body}
                  onChange={(e) => setForm((p) => ({ ...p, body: e.target.value }))}
                  placeholder="Please be advised that the platform will undergo a planned infrastructure upgrade..."
                  className="min-h-36"
                />
              )}
            </Field>

            {/* Channels Selector */}
            <div className="space-y-2">
              <label className="text-sm font-medium text-ink">Delivery Channels</label>
              <div className="grid grid-cols-3 gap-3">
                {[
                  { id: 'IN_APP', label: 'In-App Banner', icon: Bell },
                  { id: 'EMAIL', label: 'Direct Email', icon: Mail },
                  { id: 'SMS', label: 'Urgent SMS', icon: MessageSquare },
                ].map((item) => {
                  const selected = form.channels.includes(item.id)
                  const Icon = item.icon
                  return (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => handleChannelToggle(item.id)}
                      className={`flex flex-col items-center justify-center gap-2 rounded-xl border p-4 text-center transition-all ${
                        selected
                          ? 'border-brand bg-brand-soft text-brand font-medium'
                          : 'border-line bg-surface-2 text-ink-3 hover:text-ink hover:border-ink-3'
                      }`}
                    >
                      <Icon className="h-5 w-5" />
                      <span className="text-xs">{item.label}</span>
                    </button>
                  )
                })}
              </div>
            </div>

            {/* Target Audience Scope */}
            <div className="space-y-3 border-t border-line pt-4">
              <Field id="bAudience" label="Target Audience Scope" required>
                {(a) => (
                  <Select
                    {...a}
                    value={form.audienceScope}
                    onChange={(e) => setForm((p) => ({ ...p, audienceScope: e.target.value }))}
                  >
                    <option value="ALL_TENANTS">All School Tenants & Staff (Global)</option>
                    <option value="ACTIVE_TENANTS_ONLY">Active Paying Subscribers Only</option>
                    <option value="SCHOOL_ADMINS_ONLY">School Headmasters & Super Admins Only</option>
                    <option value="CUSTOM_LIST">Custom Recipient List</option>
                  </Select>
                )}
              </Field>

              {form.audienceScope === 'CUSTOM_LIST' && (
                <Field id="customList" label="Custom Email Addresses (comma separated)">
                  {(a) => (
                    <Input
                      {...a}
                      value={customEmails}
                      onChange={(e) => setCustomEmails(e.target.value)}
                      placeholder="principal@school1.edu, it-head@school2.edu"
                    />
                  )}
                </Field>
              )}
            </div>

            <div className="flex items-center justify-end gap-3 border-t border-line pt-4">
              <Button
                type="button"
                variant="secondary"
                onClick={() => setPreviewOpen(true)}
                disabled={!form.title || !form.body}
              >
                <Eye className="h-4 w-4 mr-1.5" />
                Preview Notice
              </Button>

              <Button
                type="submit"
                disabled={!form.title.trim() || !form.body.trim()}
                loading={broadcastMutation.isPending}
              >
                <Send className="h-4 w-4 mr-1.5" />
                Dispatch Broadcast
              </Button>
            </div>
          </form>
        </Card>

        {/* Live Audience & Transmission Overview */}
        <div className="space-y-4">
          <Card className="p-5 space-y-4">
            <h3 className="text-sm font-semibold text-ink">Transmission Scope</h3>
            <div className="space-y-2.5 text-xs text-ink-2">
              <div className="flex justify-between py-1.5 border-b border-line">
                <span>Eligible Tenant Schools</span>
                <span className="font-semibold text-ink">{orgs?.length ?? 0} institutions</span>
              </div>
              <div className="flex justify-between py-1.5 border-b border-line">
                <span>Selected Channels</span>
                <div className="flex gap-1">
                  {form.channels.map((c) => (
                    <Badge key={c} tone="brand">{c}</Badge>
                  ))}
                </div>
              </div>
              <div className="flex justify-between py-1.5">
                <span>Delivery SLA</span>
                <span className="font-semibold text-ok">Immediate Pipeline (RabbitMQ)</span>
              </div>
            </div>
          </Card>

          {lastSent && (
            <Card className="p-5 border-brand/30 bg-brand-soft/20 space-y-2">
              <div className="flex items-center gap-2 text-brand">
                <CheckCircle2 className="h-4 w-4" />
                <span className="text-xs font-semibold uppercase tracking-wider">Recently Dispatched</span>
              </div>
              <p className="text-sm font-medium text-ink">{lastSent.title}</p>
              <p className="text-xs text-ink-2 line-clamp-2">{lastSent.body}</p>
            </Card>
          )}
        </div>
      </div>

      {/* Confirmation Dialog */}
      <ConfirmDialog
        open={confirmOpen}
        onOpenChange={setConfirmOpen}
        title="Confirm Platform Transmission"
        description={
          <>
            Are you sure you want to broadcast <strong>"{form.title}"</strong> via{' '}
            {form.channels.join(', ')} to <strong>{form.audienceScope}</strong>?
            This will push alerts immediately across school dashboards.
          </>
        }
        confirmLabel="Broadcast Now"
        danger={form.channels.includes('SMS')}
        onConfirm={handleDispatch}
      />

      {/* Preview Modal */}
      <Modal
        open={previewOpen}
        onOpenChange={setPreviewOpen}
        title="Broadcast Preview"
        description="Rendered format as seen by school staff and educators."
        footer={
          <Button variant="secondary" onClick={() => setPreviewOpen(false)}>
            Close Preview
          </Button>
        }
      >
        <div className="rounded-xl border border-line bg-surface-2 p-5 space-y-3">
          <div className="flex items-center justify-between border-b border-line pb-2">
            <span className="text-xs font-bold text-brand uppercase tracking-wider">
              Platform Announcement
            </span>
            <div className="flex gap-1">
              {form.channels.map((c) => (
                <Badge key={c} tone="brand">{c}</Badge>
              ))}
            </div>
          </div>
          <h3 className="text-base font-semibold text-ink">{form.title || 'Untitled Notification'}</h3>
          <p className="text-sm text-ink whitespace-pre-wrap">{form.body || 'No message body entered.'}</p>
        </div>
      </Modal>
    </div>
  )
}

