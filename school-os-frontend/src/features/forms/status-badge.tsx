import { Badge } from '@/components/ui/primitives'
import { STATUS_LABEL, STATUS_TONE } from './field-model'

export function FormStatusBadge({ status }: { status?: string }) {
  if (!status) return null
  return <Badge tone={STATUS_TONE[status] ?? 'neutral'}>{STATUS_LABEL[status] ?? status}</Badge>
}
