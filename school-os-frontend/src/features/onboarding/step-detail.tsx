import { Link } from '@tanstack/react-router'
import { ArrowRight, CheckCircle2, Lightbulb } from 'lucide-react'
import { Badge } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { GROUPS, type GuideItem } from './onboarding-model'
import { useGuide } from './onboarding-store'

/** Everything a person needs to do one step: why, what to click in order, what to watch for. Shared by the panel and the page banner. */
export function StepBody({ item }: { item: GuideItem }) {
  const s = item.step
  return (
    <div className="space-y-3">
      <p className="text-sm text-ink-2">{s.why}</p>
      <ol className="list-decimal space-y-1.5 pl-5 text-sm text-ink">
        {s.how.map((h) => <li key={h}>{h}</li>)}
      </ol>
      {item.note && <p role="note" className="rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">{item.note}</p>}
      {item.waitingFor.length > 0 && (
        <p className="rounded-lg bg-surface-2 px-3 py-2 text-sm text-ink-2">Do this first: {item.waitingFor.map((p) => p.title).join(', then ')}.</p>
      )}
      {s.tip && <p className="flex gap-2 text-sm text-ink-2"><Lightbulb className="mt-0.5 h-4 w-4 shrink-0 text-brand" aria-hidden /><span>{s.tip}</span></p>}
      {s.bundles && (
        <details className="rounded-lg border border-line px-3 py-2 text-sm">
          <summary className="cursor-pointer font-medium text-ink">Ideas for your first roles</summary>
          <ul className="mt-2 space-y-3">
            {s.bundles.map((b) => (
              <li key={b.name}>
                <p className="font-medium text-ink">{b.name}</p>
                <p className="text-ink-2">{b.for}</p>
                <p className="mt-1 break-words font-mono text-xs text-ink-3">{b.codes.join(', ')}</p>
              </li>
            ))}
          </ul>
        </details>
      )}
    </div>
  )
}

export function StateBadge({ item }: { item: GuideItem }) {
  if (item.state === 'done') return <Badge tone="ok">Done</Badge>
  if (item.state === 'skipped') return <Badge>Skipped</Badge>
  if (item.step.optional) return <Badge>Optional</Badge>
  return null
}

export const groupTitle = (id: string) => GROUPS.find((g) => g.id === id)?.title ?? ''

/** The buttons under a step. `here` is true when the person is already on the step's screen. */
export function StepActions({ item, slug, here, onShow, onNext }: { item: GuideItem; slug: string; here: boolean; onShow: () => void; onNext?: () => void }) {
  const { markDone, unmark, skip, unskip } = useGuide()
  const s = item.step
  if (item.state === 'done') {
    return (
      <div className="flex flex-wrap items-center gap-2">
        <p className="flex items-center gap-1.5 text-sm text-ok"><CheckCircle2 className="h-4 w-4" aria-hidden />{item.auto ? 'We can see this in your school data.' : 'You marked this as done.'}</p>
        {!item.auto && <Button size="sm" variant="ghost" onClick={() => unmark(s.id)}>Undo</Button>}
        {onNext && <Button size="sm" onClick={onNext}>Next step<ArrowRight className="h-4 w-4" aria-hidden /></Button>}
      </div>
    )
  }
  return (
    <div className="flex flex-wrap items-center gap-2">
      {here
        ? (s.target ? <Button size="sm" onClick={onShow}>Show me the button</Button> : null)
        : <Button size="sm" asChild><Link to={`/${slug}${s.path}` as never}>Take me there<ArrowRight className="h-4 w-4" aria-hidden /></Link></Button>}
      {s.manual && <Button size="sm" variant="secondary" onClick={() => markDone(s.id)}>I've done this</Button>}
      {item.state === 'skipped'
        ? <Button size="sm" variant="ghost" onClick={() => unskip(s.id)}>Bring it back</Button>
        : <Button size="sm" variant="ghost" onClick={() => skip(s.id)}>Skip for now</Button>}
    </div>
  )
}
