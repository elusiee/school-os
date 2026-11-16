import { useState } from 'react'
import { Check, Copy, KeyRound } from 'lucide-react'
import { Modal } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'

/** Shows a temporary password exactly once. It is not stored anywhere and cannot be shown again. */
export function SecretDialog({ secret, title, intro, onClose }: { secret: string | null; title: string; intro: string; onClose: () => void }) {
  const [copied, setCopied] = useState(false)
  return (
    <Modal open={!!secret} onOpenChange={(o) => { if (!o) { setCopied(false); onClose() } }} size="sm" title={title}
      footer={<Button onClick={() => { setCopied(false); onClose() }}>I've saved it</Button>}>
      <div className="space-y-3 text-sm text-ink-2">
        <p>{intro}</p>
        <div className="flex items-center gap-2 rounded-lg border border-line bg-surface-2 p-3">
          <KeyRound className="h-4 w-4 shrink-0 text-ink-3" aria-hidden />
          <code className="flex-1 select-all break-all font-mono text-base text-ink">{secret}</code>
          <Button variant="secondary" size="sm" onClick={async () => { await navigator.clipboard?.writeText(secret ?? ''); setCopied(true) }} aria-label="Copy password">{copied ? <Check className="h-4 w-4" aria-hidden /> : <Copy className="h-4 w-4" aria-hidden />}{copied ? 'Copied' : 'Copy'}</Button>
        </div>
        <p className="text-xs text-ink-3">This is the only time it will be shown. They will be asked to use it to sign in.</p>
      </div>
    </Modal>
  )
}
