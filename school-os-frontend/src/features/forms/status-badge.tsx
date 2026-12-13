import { Badge } from '@/components/ui/primitives'
import { ACCESS_LABEL, ACCESS_TONE, STATUS_LABEL, STATUS_TONE, type FormAccessMode } from './field-model'

export function FormStatusBadge({ status }: { status?: string }) {
  if (!status) return null
  return <Badge tone={STATUS_TONE[status] ?? 'neutral'}>{STATUS_LABEL[status] ?? status}</Badge>
}

export function FormAccessBadge({ accessMode }: { accessMode?: FormAccessMode | string }) {
  const mode: FormAccessMode = accessMode === 'PUBLIC' ? 'PUBLIC' : 'PRIVATE'
  return <Badge tone={ACCESS_TONE[mode]}>{ACCESS_LABEL[mode]}</Badge>
}
