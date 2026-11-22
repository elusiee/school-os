import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { useBranches } from '@/app/workspace'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Field, Input, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { useRefresh } from '@/features/shared/actions'
import { useToasts } from '@/stores/toast'
import { normalizeError } from '@/lib/api/errors'
import { getListSupportTicketQueryKey, useCreateSupportTicket } from '@/lib/api/generated/endpoints/support-ticket-controller/support-ticket-controller'
import type { TicketDetailResponse } from '@/lib/api/generated/model'
import { useAttachFiles, FilePicker } from './attachments'
import { CATEGORIES, CATEGORY_LABEL, type TicketCategory } from './support-model'

// Mirrors CreateTicketRequest: subject up to 200, description up to 10000, a category, and an optional branch.
export const newTicketSchema = z.object({
  subject: z.string().trim().min(1, 'Say briefly what it is about').max(200, 'Use 200 characters or fewer'),
  category: z.enum(CATEGORIES as unknown as [TicketCategory, ...TicketCategory[]], { message: 'Choose what it is about' }),
  description: z.string().trim().min(1, 'Describe what you need help with').max(10000, 'Use 10,000 characters or fewer'),
  branchId: z.string().optional(),
})
type Values = z.infer<typeof newTicketSchema>

export function NewTicketDialog({ open, onOpenChange, onCreated }: { open: boolean; onOpenChange: (o: boolean) => void; onCreated: (t: TicketDetailResponse) => void }) {
  const create = useCreateSupportTicket(), refresh = useRefresh(), attach = useAttachFiles()
  const toast = useToasts((s) => s.push)
  const { branches, active } = useBranches()
  const [files, setFiles] = useState<File[]>([])
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(newTicketSchema), defaultValues: { subject: '', description: '', branchId: active?.id ?? '' } })
  useEffect(() => { if (open) { reset({ subject: '', description: '', branchId: active?.id ?? '' }); setFiles([]) } }, [open, reset, active?.id])

  const submit = handleSubmit(async (v) => {
    let made: TicketDetailResponse
    try {
      made = await create.mutateAsync({ data: { subject: v.subject, description: v.description, category: v.category, branchId: v.branchId || undefined } })
      await refresh(getListSupportTicketQueryKey())
    } catch (e) { toast(normalizeError(e).message, 'danger'); return }
    // The ticket exists now. Files go afterwards, and a refused file never undoes the ticket.
    const failed = made.id && files.length ? await attach(made.id, files) : 0
    const number = made.ticketNumber ?? ''
    if (failed) toast(`Ticket ${number} sent, but ${failed} ${failed === 1 ? 'file was' : 'files were'} not attached. Open the ticket to try again.`, 'danger')
    else toast(`Ticket ${number} sent. We will reply here.`, 'ok')
    onOpenChange(false)
    onCreated(made)
  })

  return (
    <Modal open={open} onOpenChange={(o) => !isSubmitting && onOpenChange(o)} size="lg" title="New support ticket" description="Tell the School OS support team what you need. Replies appear on the ticket."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={isSubmitting}>Cancel</Button><Button form="ticket-form" type="submit" loading={isSubmitting}>Send ticket</Button></>}>
      <form id="ticket-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="tk-subject" label="Subject" required error={errors.subject?.message}>{(a) => <Input {...a} autoFocus maxLength={200} {...register('subject')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="tk-category" label="What is it about?" required error={errors.category?.message}>
            {(a) => <Select {...a} placeholder="Choose one" {...register('category')}>{CATEGORIES.map((c) => <option key={c} value={c}>{CATEGORY_LABEL[c]}</option>)}</Select>}
          </Field>
          <Field id="tk-branch" label="Which campus?" hint="Leave on the whole school if it is not about one campus.">
            {(a) => <Select {...a} {...register('branchId')}><option value="">Whole school</option>{branches.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}</Select>}
          </Field>
        </div>
        <Field id="tk-description" label="Details" required hint="What happened, what you expected, and any names or numbers that help." error={errors.description?.message}>
          {(a) => <Textarea {...a} rows={6} maxLength={10000} {...register('description')} />}
        </Field>
        <FilePicker files={files} onChange={setFiles} disabled={isSubmitting} />
      </form>
    </Modal>
  )
}
