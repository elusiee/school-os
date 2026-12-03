import { useEffect, useState } from 'react'
import { MessageSquareText } from 'lucide-react'
import { useUpdateResultStatus } from '@/lib/api/generated/endpoints/report-card-controller/report-card-controller'
import type { ReportCardResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Card, Field, Textarea } from '@/components/ui/primitives'
import { normalizeError } from '@/lib/api/errors'
import { useToasts } from '@/stores/toast'

export function ReportCardRemarksCard({ card, onSaved }: {
  card: ReportCardResponse
  onSaved: () => Promise<unknown>
}) {
  const toast = useToasts((s) => s.push)
  const update = useUpdateResultStatus()
  const [teacherRemark, setTeacherRemark] = useState(card.teacherRemark ?? '')
  const [principalRemark, setPrincipalRemark] = useState(card.principalRemark ?? '')

  useEffect(() => {
    setTeacherRemark(card.teacherRemark ?? '')
    setPrincipalRemark(card.principalRemark ?? '')
  }, [card.id, card.teacherRemark, card.principalRemark])

  const initialTeacher = card.teacherRemark ?? ''
  const initialPrincipal = card.principalRemark ?? ''
  const dirty = teacherRemark !== initialTeacher || principalRemark !== initialPrincipal

  const save = async (event: React.FormEvent) => {
    event.preventDefault()
    if (!card.id) return
    try {
      await update.mutateAsync({
        resultId: card.id,
        data: {
          status: 'DRAFT',
          teacherRemark,
          principalRemark,
        },
      })
      await onSaved()
      toast('Report-card remarks saved.', 'ok')
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    }
  }

  return (
    <Card className="p-4">
      <p className="mb-3 flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-ink-3">
        <MessageSquareText className="h-3.5 w-3.5" aria-hidden />Remarks
      </p>
      <form onSubmit={save} className="space-y-3">
        <Field id="rc-teacher-remark" label="Teacher's remark">
          {(a) => (
            <Textarea
              {...a}
              rows={2}
              value={teacherRemark}
              onChange={(e) => setTeacherRemark(e.target.value)}
              placeholder="Write class teacher's comment…"
            />
          )}
        </Field>
        <Field id="rc-principal-remark" label="Principal's remark">
          {(a) => (
            <Textarea
              {...a}
              rows={2}
              value={principalRemark}
              onChange={(e) => setPrincipalRemark(e.target.value)}
              placeholder="Write principal / head-teacher's comment…"
            />
          )}
        </Field>
        <Button type="submit" className="w-full" variant="secondary" disabled={!dirty || update.isPending} loading={update.isPending}>
          Save remarks
        </Button>
      </form>
    </Card>
  )
}
