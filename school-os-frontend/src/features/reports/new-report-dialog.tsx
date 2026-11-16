import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Field, Input, Textarea } from '@/components/ui/primitives'
import { useRefresh, useRun } from '@/features/shared/actions'
import { getListReportJobQueryKey, useCreateReportJob } from '@/lib/api/generated/endpoints/report-job-controller/report-job-controller'
import { emptyJob, jobSchema, toJobRequest, type JobFormValues } from './reports-model'

/** Ask the server to prepare a report (POST /reports/jobs). */
export function NewReportDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateReportJob(), run = useRun(), refresh = useRefresh()
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<JobFormValues>({ resolver: zodResolver(jobSchema), defaultValues: emptyJob })
  useEffect(() => { if (open) reset(emptyJob) }, [open, reset])

  const submit = handleSubmit(async (v) => {
    const ok = await run(async () => {
      await create.mutateAsync({ data: toJobRequest(v) })
      await refresh(getListReportJobQueryKey())
    }, 'Report requested.')
    if (ok) onOpenChange(false)
  })

  return (
    <Modal open={open} onOpenChange={(o) => !isSubmitting && onOpenChange(o)} size="md" title="Request a report"
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={isSubmitting}>Cancel</Button><Button form="report-form" type="submit" loading={isSubmitting}>Request report</Button></>}>
      <form id="report-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="rj-type" label="Report type" required error={errors.reportType?.message}>{(a) => <Input {...a} autoFocus {...register('reportType')} />}</Field>
        <Field id="rj-params" label="Parameters" hint="Optional. Sent to the server exactly as you type it." error={errors.parameters?.message}>{(a) => <Textarea {...a} {...register('parameters')} />}</Field>
      </form>
    </Modal>
  )
}
