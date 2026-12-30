import { useState, type ReactNode } from 'react'
import * as D from '@radix-ui/react-dialog'
import { X } from 'lucide-react'
import { Button } from './button'
import { cn } from '@/lib/utils'
import { Input } from './primitives'

export function Modal({ open, onOpenChange, title, description, children, footer, size = 'md', dismissible = true }: {
  open: boolean
  onOpenChange: (open: boolean) => void
  title: string
  description?: string
  children: ReactNode
  footer?: ReactNode
  size?: 'sm' | 'md' | 'lg'
  dismissible?: boolean
}) {
  return (
    <D.Root open={open} onOpenChange={(nextOpen) => {
      if (nextOpen || dismissible) onOpenChange(nextOpen)
    }}>
      <D.Portal>
        <D.Overlay className="fixed inset-0 z-50 bg-black/40" />
        <D.Content
          aria-describedby={description ? undefined : undefined}
          onInteractOutside={(event) => {
            if (!dismissible) event.preventDefault()
          }}
          onEscapeKeyDown={(event) => {
            if (!dismissible) event.preventDefault()
          }}
          className={cn(
            'fixed left-1/2 top-1/2 z-50 flex max-h-[90vh] w-[calc(100vw-1.5rem)] -translate-x-1/2 -translate-y-1/2 flex-col rounded-2xl border border-line bg-surface shadow-xl',
            size === 'sm' && 'max-w-md', size === 'md' && 'max-w-xl', size === 'lg' && 'max-w-3xl',
          )}
        >
          <div className="flex items-start justify-between gap-4 border-b border-line px-5 py-4">
            <div>
              <D.Title className="text-base font-semibold text-ink">{title}</D.Title>
              {description && <D.Description className="mt-0.5 text-sm text-ink-2">{description}</D.Description>}
            </div>
            {dismissible && <D.Close className="rounded-lg p-1.5 text-ink-3 hover:bg-surface-2" aria-label="Close"><X className="h-4 w-4" /></D.Close>}
          </div>
          <div className="overflow-y-auto px-5 py-4">{children}</div>
          {footer && <div className="flex justify-end gap-2 border-t border-line px-5 py-3">{footer}</div>}
        </D.Content>
      </D.Portal>
    </D.Root>
  )
}

/** Confirmation step for anything destructive or hard to undo. Says what will happen. */
export function ConfirmDialog({ open, onOpenChange, title, description, confirmLabel, danger, onConfirm }: {
  open: boolean
  onOpenChange: (open: boolean) => void
  title: string
  description: ReactNode
  confirmLabel: string
  danger?: boolean
  onConfirm: () => Promise<unknown> | unknown
}) {
  const [busy, setBusy] = useState(false)
  return (
    <Modal
      open={open} onOpenChange={(o) => !busy && onOpenChange(o)} title={title} size="sm"
      footer={<>
        <Button variant="secondary" onClick={() => onOpenChange(false)} disabled={busy}>Cancel</Button>
        <Button variant={danger ? 'danger' : 'primary'} loading={busy} onClick={async () => { setBusy(true); try { await onConfirm(); onOpenChange(false) } finally { setBusy(false) } }}>{confirmLabel}</Button>
      </>}
    >
      <div className="text-sm text-ink-2">{description}</div>
    </Modal>
  )
}

/** Prompt dialog for text input. */
export function PromptDialog({ open, onOpenChange, title, description, placeholder, defaultValue, onSubmit }: {
  open: boolean
  onOpenChange: (open: boolean) => void
  title: string
  description?: ReactNode
  placeholder?: string
  defaultValue?: string
  onSubmit: (value: string) => Promise<unknown> | unknown
}) {
  const [busy, setBusy] = useState(false)
  const [value, setValue] = useState(defaultValue ?? '')
  const [error, setError] = useState('')

  return (
    <Modal
      open={open} onOpenChange={(o) => !busy && onOpenChange(o)} title={title} size="sm"
      footer={<>
        <Button variant="secondary" onClick={() => { onOpenChange(false); setValue(defaultValue ?? ''); setError('') }} disabled={busy}>Cancel</Button>
        <Button variant="primary" loading={busy} onClick={async () => {
          const trimmed = value.trim()
          if (!trimmed) { setError('Please enter a value'); return }
          setBusy(true)
          try { await onSubmit(trimmed); onOpenChange(false); setValue(defaultValue ?? ''); setError('') }
          finally { setBusy(false) }
        }}>Save</Button>
      </>}
    >
      {description && <div className="mb-3 text-sm text-ink-2">{description}</div>}
      <Input placeholder={placeholder} value={value} onChange={(e) => { setValue(e.target.value); setError('') }} onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); } }} />
      {error && <p role="alert" className="mt-2 text-sm text-danger">{error}</p>}
    </Modal>
  )
}
