import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Skeleton, Textarea } from '@/components/ui/primitives'
import { ErrorState } from '@/components/ui/states'
import { normalizeError } from '@/lib/api/errors'
import { getStudentPickupRequirement, updateStudentPickupRequirement } from '@/lib/api/gate'

export function StudentPickupRequirement({ studentId }: { studentId: string }) {
  const queryClient = useQueryClient()
  const queryKey = ['gate', 'students', studentId, 'pickup-requirement']
  const requirement = useQuery({
    queryKey,
    queryFn: () => getStudentPickupRequirement(studentId),
  })
  const [required, setRequired] = useState(false)
  const [reason, setReason] = useState('')
  const [success, setSuccess] = useState('')

  useEffect(() => {
    if (requirement.data) setRequired(requirement.data.required)
  }, [requirement.data])

  const save = useMutation({
    mutationFn: (request: { required: boolean; reason: string }) =>
      updateStudentPickupRequirement(studentId, request),
    onSuccess: async (_result, request) => {
      await queryClient.invalidateQueries({ queryKey })
      setReason('')
      setSuccess(request.required
        ? 'Pickup verification is now required for this student.'
        : 'The student-specific pickup verification requirement is off.')
    },
  })

  if (requirement.isPending) {
    return <Card className="mt-4 space-y-3 p-5"><Skeleton className="h-6 w-60" /><Skeleton className="h-10 w-full" /></Card>
  }
  if (requirement.isError) {
    return <Card className="mt-4 p-5"><ErrorState error={requirement.error} onRetry={() => void requirement.refetch()} /></Card>
  }

  const isChanged = required !== requirement.data.required
  const error = save.error ? normalizeError(save.error).message : ''

  return (
    <Card className="mt-4 space-y-4 p-5">
      <div>
        <h2 className="font-semibold text-ink">Student pickup verification</h2>
        <p className="mt-1 text-sm text-ink-2">
          Configure the school-imposed pickup verification requirement for this student only.
        </p>
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <div className="rounded-lg bg-surface-2 p-3">
          <p className="text-xs text-ink-3">School rule for this student</p>
          <div className="mt-1">
            <Badge tone={requirement.data.required ? 'warn' : 'neutral'}>
              {requirement.data.required ? 'On' : 'Off (default)'}
            </Badge>
          </div>
        </div>
        <div className="rounded-lg bg-surface-2 p-3">
          <p className="text-xs text-ink-3">Effective pickup status now</p>
          <div className="mt-1 flex flex-wrap gap-1.5">
            {requirement.data.policyEvaluationAvailable
              ? <Badge tone={requirement.data.effectivePickupRequired ? 'warn' : 'neutral'}>
                {requirement.data.effectivePickupRequired ? 'Pickup verification on' : 'Off (default)'}
              </Badge>
              : <Badge tone="warn">Status needs review</Badge>}
            {requirement.data.policyEvaluationAvailable && requirement.data.ordinaryReleaseBlocked
              && <Badge tone="danger">School restriction</Badge>}
          </div>
        </div>
      </div>
      <label className="flex items-start gap-3 rounded-lg border border-line bg-surface-2 p-3 text-sm text-ink">
        <input
          type="checkbox"
          className="mt-0.5 h-4 w-4 rounded border-line accent-[color:var(--brand)]"
          checked={required}
          disabled={save.isPending}
          onChange={(event) => {
            setRequired(event.target.checked)
            setSuccess('')
            save.reset()
          }}
        />
        <span>
          <span className="block font-medium">Require authorized pickup verification</span>
          <span className="mt-0.5 block text-ink-2">
            {requirement.data.required
              ? 'Currently on for this student.'
              : 'Currently off for this student. Independent departure remains the default.'}
          </span>
        </span>
      </label>
      <Field id="student-pickup-reason" label="Reason for this change" required>
        {(aria) => (
          <Textarea
            {...aria}
            maxLength={2000}
            disabled={save.isPending}
            value={reason}
            onChange={(event) => {
              setReason(event.target.value)
              setSuccess('')
            }}
          />
        )}
      </Field>
      <div className="flex flex-wrap items-center gap-3">
        <Button
          type="button"
          loading={save.isPending}
          disabled={!isChanged || !reason.trim()}
          onClick={() => {
            setSuccess('')
            save.mutate({ required, reason: reason.trim() })
          }}
        >
          Save pickup requirement
        </Button>
        <span className="text-xs text-ink-3">
          Turning this off removes only the student-specific rule; other school restrictions and parent preferences still apply. Gate scanning and explicit staff confirmation are still required.
        </span>
      </div>
      {error && <p role="alert" className="text-sm text-danger">{error}</p>}
      {success && <p role="status" className="text-sm text-ink">{success}</p>}
      {requirement.data.reason && (
        <p className="text-xs text-ink-3">Current rule reason: {requirement.data.reason}</p>
      )}
    </Card>
  )
}
