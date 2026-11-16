import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Field, Input, Textarea } from '@/components/ui/primitives'
import { useRun } from '@/features/shared/actions'
import { useAdminHistoricalOverride } from '@/lib/api/generated/endpoints/report-card-controller/report-card-controller'
import type { ReportCardResponse } from '@/lib/api/generated/model'
import { overrideSchema, overrideToForm, toOverrideRequest, type OverrideFormValues } from './override-model'

/** Correct a result's totals, position or remarks, with a reason (PATCH /report-card/results/{id}/override). */
export function OverrideDialog({ open, onOpenChange, card, onSaved }: { open: boolean; onOpenChange: (o: boolean) => void; card: ReportCardResponse; onSaved: () => Promise<unknown> }) {
  const override = useAdminHistoricalOverride(), run = useRun()
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<OverrideFormValues>({ resolver: zodResolver(overrideSchema), defaultValues: overrideToForm(card) })
  useEffect(() => { if (open) reset(overrideToForm(card)) }, [open, card, reset])

  const submit = handleSubmit(async (v) => {
    if (!card.id) return
    const ok = await run(async () => {
      await override.mutateAsync({ resultId: card.id!, data: toOverrideRequest(v) })
      await onSaved()
    }, 'Result corrected.')
    if (ok) onOpenChange(false)
  })

  return (
    <Modal open={open} onOpenChange={(o) => !isSubmitting && onOpenChange(o)} size="lg" title="Correct this result" description={`${card.studentName ?? 'Student'} · changes are recorded with your reason.`}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={isSubmitting}>Cancel</Button><Button form="override-form" type="submit" loading={isSubmitting}>Save correction</Button></>}>
      <form id="override-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-3">
          <Field id="ov-total" label="Total score" required error={errors.totalScore?.message}>{(a) => <Input {...a} autoFocus inputMode="decimal" {...register('totalScore')} />}</Field>
          <Field id="ov-average" label="Average score" required error={errors.averageScore?.message}>{(a) => <Input {...a} inputMode="decimal" {...register('averageScore')} />}</Field>
          <Field id="ov-position" label="Position" error={errors.position?.message}>{(a) => <Input {...a} inputMode="numeric" {...register('position')} />}</Field>
        </div>
        <Field id="ov-teacher" label="Teacher's remark" error={errors.teacherRemark?.message}>{(a) => <Textarea {...a} className="min-h-20" {...register('teacherRemark')} />}</Field>
        <Field id="ov-principal" label="Principal's remark" error={errors.principalRemark?.message}>{(a) => <Textarea {...a} className="min-h-20" {...register('principalRemark')} />}</Field>
        <Field id="ov-reason" label="Reason for the change" required error={errors.reason?.message}>{(a) => <Textarea {...a} className="min-h-20" {...register('reason')} />}</Field>
      </form>
    </Modal>
  )
}
