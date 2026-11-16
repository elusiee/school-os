import { useEffect, useMemo, useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus } from 'lucide-react'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { getAnnouncementsQueryKey, useAnnouncements, useArchiveCommunication, useCreateCommunication, usePublish, useUpdateCommunication } from '@/lib/api/generated/endpoints/communication-controller/communication-controller'
import type { AnnouncementResponse } from '@/lib/api/generated/model'
import { Pagination } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Segmented, Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { AUDIENCES, audienceLabel } from './audience'

const PAGE = 20
const STATUS = { DRAFT: { label: 'Draft', tone: 'warn' as const }, PUBLISHED: { label: 'Published', tone: 'ok' as const }, ARCHIVED: { label: 'Archived', tone: 'neutral' as const } }
const schema = z.object({ title: z.string().trim().min(1, 'Give it a title'), body: z.string().trim().min(1, 'Write the announcement'), audienceRole: z.string().optional() })
type Values = z.infer<typeof schema>

function EditDialog({ item, open, onOpenChange }: { item: AnnouncementResponse | null; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateCommunication(), update = useUpdateCommunication(), run = useRun(), refresh = useRefresh()
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { title: '', body: '', audienceRole: '' } })
  useEffect(() => { if (open) reset({ title: item?.title ?? '', body: item?.body ?? '', audienceRole: item?.audienceRole ?? '' }) }, [open, item, reset])
  const submit = handleSubmit(async (v) => {
    const data = { title: v.title, body: v.body, audienceRole: v.audienceRole || undefined }
    const ok = await run(async () => { if (item?.id) await update.mutateAsync({ id: item.id, data }); else await create.mutateAsync({ data }); await refresh(getAnnouncementsQueryKey()) }, item ? 'News post saved.' : 'Saved as a draft. Publish it when you are ready.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} size="lg" title={item ? 'Edit news post' : 'New news post'} description="News stays private as a draft until you publish it."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="an-form" type="submit" loading={isSubmitting}>{item ? 'Save changes' : 'Save draft'}</Button></>}>
      <form id="an-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="an-title" label="Title" required error={errors.title?.message}>{(a) => <Input {...a} autoFocus {...register('title')} />}</Field>
        <Field id="an-aud" label="Who is it for?">{(a) => <Select {...a} {...register('audienceRole')}><option value="">Everyone</option>{AUDIENCES.map((x) => <option key={x.value} value={x.value}>{x.label}</option>)}</Select>}</Field>
        <Field id="an-body" label="Post" required error={errors.body?.message}>{(a) => <Textarea {...a} rows={7} {...register('body')} />}</Field>
      </form>
    </Modal>
  )
}

export function NewsPage() {
  const { has } = usePermissions()
  const { dateTime } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const [page, setPage] = useState(0), [filter, setFilter] = useState<'ALL' | keyof typeof STATUS>('ALL')
  const q = useAnnouncements({ page, size: PAGE }, { query: { placeholderData: keepPreviousData } })
  const publish = usePublish(), archive = useArchiveCommunication()
  const [dialog, setDialog] = useState<{ item: AnnouncementResponse | null } | null>(null)
  const [archiving, setArchiving] = useState<AnnouncementResponse | null>(null)
  const [open, setOpen] = useState<string | null>(null)
  const rows = useMemo(() => (q.data?.content ?? []).filter((a) => filter === 'ALL' || a.status === filter), [q.data, filter])
  const reload = () => refresh(getAnnouncementsQueryKey())
  return (
    <>
      <PageHeader title="News" description="News posts for the whole school or for one group. This is what the mobile app shows as News." actions={has('ANNOUNCEMENT_CREATE') ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New post</Button> : undefined} />
      <div className="mb-4"><Segmented label="Show" value={filter} onChange={setFilter} options={[{ value: 'ALL', label: 'All' }, { value: 'DRAFT', label: 'Drafts' }, { value: 'PUBLISHED', label: 'Published' }, { value: 'ARCHIVED', label: 'Archived' }]} /></div>
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : q.isPending ? <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-24 w-full" />)}</div>
        : rows.length === 0 ? <EmptyState title={filter === 'ALL' ? 'No news yet' : 'Nothing here'} description={filter === 'ALL' ? 'Write the first post to reach parents and staff.' : 'No posts with this status on this page.'} action={filter === 'ALL' && has('ANNOUNCEMENT_CREATE') ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New post</Button> : undefined} />
        : (
          <div className={q.isPlaceholderData ? 'space-y-3 opacity-60' : 'space-y-3'}>
            {rows.map((a) => {
              const s = STATUS[(a.status as keyof typeof STATUS) ?? 'DRAFT'] ?? STATUS.DRAFT
              const long = (a.body?.length ?? 0) > 220, expanded = open === a.id
              return (
                <Card key={a.id} className="p-4">
                  <div className="flex items-start gap-3">
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2"><h3 className="font-medium text-ink">{a.title}</h3><Badge tone={s.tone}>{s.label}</Badge><Badge>{audienceLabel(a.audienceRole)}</Badge></div>
                      <p className="mt-1 whitespace-pre-line text-sm text-ink-2">{expanded || !long ? a.body : `${a.body?.slice(0, 220)}…`}</p>
                      {long && <button type="button" className="mt-1 text-xs font-medium text-brand hover:underline" onClick={() => setOpen(expanded ? null : a.id!)}>{expanded ? 'Show less' : 'Read more'}</button>}
                      <p className="mt-2 text-xs text-ink-3">{a.status === 'PUBLISHED' && a.publishedAt ? `Published ${dateTime(a.publishedAt)}` : `Created ${dateTime(a.createdAt)}`}</p>
                    </div>
                    <RowMenu label={a.title ?? 'news post'} actions={[
                      { label: 'Edit', hidden: !has('ANNOUNCEMENT_UPDATE') || a.status === 'ARCHIVED', onSelect: () => setDialog({ item: a }) },
                      { label: 'Publish', hidden: !has('ANNOUNCEMENT_PUBLISH') || a.status !== 'DRAFT', onSelect: () => void run(async () => { await publish.mutateAsync({ id: a.id! }); await reload() }, 'News post published.') },
                      { label: 'Archive', danger: true, separatorBefore: true, hidden: !has('ANNOUNCEMENT_DELETE') || a.status === 'ARCHIVED', onSelect: () => setArchiving(a) },
                    ]} />
                  </div>
                </Card>
              )
            })}
            <Pagination page={page} meta={q.data?.page} size={PAGE} onPage={setPage} />
          </div>
        )}
      <EditDialog item={dialog?.item ?? null} open={!!dialog} onOpenChange={(o) => !o && setDialog(null)} />
      <ConfirmDialog open={!!archiving} onOpenChange={(o) => !o && setArchiving(null)} danger title={`Archive "${archiving?.title}"?`} confirmLabel="Archive" description="It stops showing as current news. You cannot edit it afterwards."
        onConfirm={async () => { if (archiving?.id) await run(async () => { await archive.mutateAsync({ id: archiving.id! }); await reload() }, 'News post archived.') }} />
    </>
  )
}
