import { Loader2 } from 'lucide-react'
export function Splash({ label = 'Loading' }: { label?: string }) {
  return (
    <div role="status" className="flex h-full min-h-64 flex-col items-center justify-center gap-3 text-ink-3">
      <Loader2 className="h-6 w-6 animate-spin text-brand" aria-hidden />
      <p className="text-sm">{label}…</p>
    </div>
  )
}
