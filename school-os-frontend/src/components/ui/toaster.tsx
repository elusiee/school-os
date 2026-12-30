import { X } from 'lucide-react'
import { useToasts } from '@/stores/toast'

export function Toaster() {
  const { toasts, dismiss } = useToasts()
  const tone = { ok: 'border-ok text-ok', danger: 'border-danger text-danger', neutral: 'border-line text-ink' }
  return (
    <div aria-live="polite" className="pointer-events-none fixed bottom-4 right-4 z-[60] flex w-96 max-w-[calc(100vw-2rem)] flex-col gap-2">
      {toasts.map((t) => (
        <div key={t.id} role={t.tone === 'danger' ? 'alert' : 'status'} className={`pointer-events-auto flex items-start justify-between gap-3 rounded-xl border bg-surface p-3 text-sm leading-relaxed shadow-lg ${tone[t.tone]}`}>
          <span className="break-words text-ink">{t.message}</span>
          <button aria-label="Dismiss" onClick={() => dismiss(t.id)} className="text-ink-3 hover:text-ink"><X className="h-4 w-4" /></button>
        </div>
      ))}
    </div>
  )
}
