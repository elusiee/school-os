import { useEffect, useMemo, useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { PenLine } from 'lucide-react'
import { useRefresh, useRun } from '@/features/shared/actions'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { getMessagesQueryKey, useMessages, useSendCommunication } from '@/lib/api/generated/endpoints/communication-controller/communication-controller'
import type { MessageResponse } from '@/lib/api/generated/model'
import { Pagination } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Combobox, Segmented, Select, type ComboOption } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { AUDIENCES, audienceLabel } from './audience'
import { PersonPicker } from './person-picker'

const PAGE = 20
const schema = z.object({ subject: z.string().trim().min(1, 'Add a subject'), body: z.string().trim().min(1, 'Write your message') })
type Values = z.infer<typeof schema>

function ComposeDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const { has } = usePermissions()
  const send = useSendCommunication(), run = useRun(), refresh = useRefresh()
  const canPick = has('USER_VIEW')
  const [to, setTo] = useState<'role' | 'person'>(canPick ? 'person' : 'role')
  const [personId, setPersonId] = useState(''), [role, setRole] = useState(''), [touched, setTouched] = useState(false)
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema) })
  useEffect(() => { if (open) { reset({ subject: '', body: '' }); setPersonId(''); setRole(''); setTouched(false); setTo(canPick ? 'person' : 'role') } }, [open, reset, canPick])
  const noTarget = to === 'person' ? !personId : !role
  const submit = handleSubmit(async (v) => {
    setTouched(true)
    if (noTarget) return
    const ok = await run(async () => { await send.mutateAsync({ data: { subject: v.subject, body: v.body, ...(to === 'person' ? { recipientId: personId } : { audienceRole: role }) } }); await refresh(getMessagesQueryKey()) }, 'Message sent.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} size="lg" title="New message" description="Reaches people in the branch you are working in."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="msg-form" type="submit" loading={isSubmitting}>Send message</Button></>}>
      <form id="msg-form" onSubmit={submit} noValidate className="space-y-4">
        {canPick && <Segmented label="Send to" value={to} onChange={setTo} options={[{ value: 'person', label: 'One person' }, { value: 'role', label: 'A group' }]} />}
        {to === 'person'
          ? <Field id="msg-person" label="To" required error={touched && !personId ? 'Choose who this is for' : undefined}>{(a) => <PersonPicker id={a.id} invalid={a['aria-invalid']} value={personId} onChange={setPersonId} />}</Field>
          : <Field id="msg-role" label="To" required error={touched && !role ? 'Choose a group' : undefined}>{(a) => <Select {...a} value={role} onChange={(e) => setRole(e.target.value)} placeholder="Choose a group">{AUDIENCES.map((x) => <option key={x.value} value={x.value}>{x.label}</option>)}</Select>}</Field>}
        <Field id="msg-subject" label="Subject" required error={errors.subject?.message}>{(a) => <Input {...a} {...register('subject')} />}</Field>
        <Field id="msg-body" label="Message" required error={errors.body?.message}>{(a) => <Textarea {...a} rows={6} {...register('body')} />}</Field>
      </form>
    </Modal>
  )
}

export function MessagesPage() {
  const { has } = usePermissions()
  const { dateTime } = useLocale()
  const me = useAuth((s) => s.user?.id)
  const [page, setPage] = useState(0), [compose, setCompose] = useState(false), [open, setOpen] = useState<string | null>(null)
  const q = useMessages({ page, size: PAGE }, { query: { placeholderData: keepPreviousData } })
  const rows: MessageResponse[] = q.data?.content ?? []
  return (
    <>
      <PageHeader title="Messages" description="Messages sent to you and to your group." actions={has('MESSAGE_SEND') ? <Button onClick={() => setCompose(true)}><PenLine className="h-4 w-4" aria-hidden />New message</Button> : undefined} />
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : q.isPending ? <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-20 w-full" />)}</div>
        : rows.length === 0 ? <EmptyState title="No messages" description="Messages sent to you or to your group will show here." />
        : (
          <div className={q.isPlaceholderData ? 'space-y-3 opacity-60' : 'space-y-3'}>
            {rows.map((m) => {
              const mine = m.senderId === me, expanded = open === m.id
              return (
                <Card key={m.id} className="p-4">
                  <button type="button" className="block w-full text-left" aria-expanded={expanded} onClick={() => setOpen(expanded ? null : m.id!)}>
                    <div className="flex flex-wrap items-center gap-2"><span className="font-medium text-ink">{m.subject}</span>{mine && <Badge tone="brand">Sent by you</Badge>}{m.audienceRole && <Badge>To {audienceLabel(m.audienceRole)}</Badge>}<span className="flex-1" /><span className="text-xs text-ink-3">{dateTime(m.sentAt)}</span></div>
                    <p className={expanded ? 'mt-2 whitespace-pre-line text-sm text-ink-2' : 'mt-1 line-clamp-1 text-sm text-ink-2'}>{m.body}</p>
                  </button>
                </Card>
              )
            })}
            <Pagination page={page} meta={q.data?.page} size={PAGE} onPage={setPage} />
          </div>
        )}
      <ComposeDialog open={compose} onOpenChange={setCompose} />
    </>
  )
}
