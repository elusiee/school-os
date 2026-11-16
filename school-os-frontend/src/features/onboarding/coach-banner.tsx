import { useEffect, useRef, useState } from 'react'
import { useNavigate, useRouterState } from '@tanstack/react-router'
import { CheckCircle2, Compass } from 'lucide-react'
import { Badge } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { nextOpen, position, type GuideItem, type StepId } from './onboarding-model'
import { useGuide } from './onboarding-store'
import type { useGuideProgress } from './use-guide-progress'
import { StepActions, StepBody } from './step-detail'
import { pulse } from './spotlight'

const samePath = (pathname: string, slug: string, path: string) => pathname === `/${slug}${path}` || pathname === `/${slug}${path}/`

/**
 * Sits at the top of a setup screen and says what to do on it, right now. When the step gets done it says so
 * and offers the next one. Only shown on a screen that belongs to a step still to do (or one that was just finished).
 */
export function CoachBanner({ progress, slug }: { progress: ReturnType<typeof useGuideProgress>; slug: string }) {
  const pathname = useRouterState({ select: (s) => s.location.pathname })
  const navigate = useNavigate()
  const { focusId, panelOpen, focus } = useGuide()
  const [celebrate, setCelebrate] = useState<StepId | null>(null)
  const [open, setOpen] = useState(true)
  const before = useRef(new Map<StepId, string>())

  // Notice a step turning done while the person is on its screen.
  useEffect(() => {
    for (const i of progress.items) {
      const was = before.current.get(i.step.id)
      if (was === 'todo' && i.state === 'done' && samePath(pathname, slug, i.step.path)) setCelebrate(i.step.id)
      before.current.set(i.step.id, i.state)
    }
  }, [progress.items, pathname, slug])
  useEffect(() => { setCelebrate(null) }, [pathname])

  const onPage = progress.items.filter((i) => i.state === 'todo' && samePath(pathname, slug, i.step.path))
  const wanted = focusId ?? progress.current?.step.id
  const step: GuideItem | undefined = onPage.find((i) => i.step.id === wanted) ?? onPage.find((i) => !i.step.optional) ?? onPage[0]
  const stepId = step?.step.id
  const target = step?.step.target

  // Point at the main button once when a step's screen opens.
  useEffect(() => {
    if (!stepId || !target || panelOpen) return
    const t = window.setTimeout(() => { pulse(target) }, 700)
    return () => window.clearTimeout(t)
  }, [stepId, target, panelOpen, pathname])
  useEffect(() => { setOpen(true) }, [stepId])

  if (panelOpen) return null

  if (celebrate) {
    const done = progress.items.find((i) => i.step.id === celebrate)
    const next = done ? nextOpen(progress.items, done.step.id) : null
    if (!done) return null
    return (
      <section data-guide role="status" aria-label="Setup guide" className="mb-6 flex flex-wrap items-center gap-3 rounded-card border border-ok/30 bg-ok-soft p-4 text-sm">
        <CheckCircle2 className="h-5 w-5 shrink-0 text-ok" aria-hidden />
        <p className="min-w-0 flex-1 text-ink"><span className="font-medium">{done.step.title}: done.</span>{next ? <> Next: {next.step.title}.</> : <> That was the last step for you.</>}</p>
        {next && (
          next.step.path === done.step.path
            ? <Button size="sm" onClick={() => { focus(next.step.id); setCelebrate(null) }}>Continue</Button>
            : <Button size="sm" onClick={() => { focus(next.step.id); setCelebrate(null); navigate({ to: `/${slug}${next.step.path}` as never }) }}>Continue</Button>
        )}
        <Button size="sm" variant="ghost" onClick={() => setCelebrate(null)}>Dismiss</Button>
      </section>
    )
  }

  if (!step) return null
  const pos = position(progress.items, step.step.id)
  return (
    <section data-guide aria-label="Setup guide" className="mb-6 rounded-card border border-brand/30 bg-brand-soft p-4">
      <div className="flex flex-wrap items-center gap-2">
        <Compass className="h-4 w-4 text-brand" aria-hidden />
        <p className="text-xs font-semibold uppercase tracking-wider text-brand">Setup guide · step {pos.n} of {pos.of}</p>
        {step.step.optional && <Badge>Optional</Badge>}
        <button className="ml-auto text-xs text-ink-2 underline" onClick={() => setOpen((o) => !o)} aria-expanded={open}>{open ? 'Hide steps' : 'Show steps'}</button>
      </div>
      <h2 className="mt-1 text-base font-semibold text-ink">{step.step.title}</h2>
      {open && <div className="mt-2"><StepBody item={step} /></div>}
      <div className="mt-3">
        <StepActions item={step} slug={slug} here onShow={() => { if (target && !pulse(target)) { /* not on screen yet, the steps say which tab to open */ } }}
          onNext={() => { const n = nextOpen(progress.items, step.step.id); focus(n ? n.step.id : null) }} />
      </div>
    </section>
  )
}
